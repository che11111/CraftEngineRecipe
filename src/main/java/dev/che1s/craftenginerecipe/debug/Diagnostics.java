package dev.che1s.craftenginerecipe.debug;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/** 固定大小的聚合计时器。不保留玩家标识、采样明细或磁盘写入。 */
public final class Diagnostics {
    public enum Operation {
        MENU_ACTION, BROWSER_OPEN, RECIPE_OPEN, RECIPE_QUERY, VISIBLE_ITEMS, WORKSTATION_OPEN,
        HOTKEY, SOURCE_REFRESH, RECIPE_PARSE, RECIPE_INDEX_PUBLISH, DATA_REBUILD, CONFIG_RELOAD,
        RESOURCE_PACK_INSTALL, EXPORT_SNAPSHOT, EXPORT_WRITE
    }
    public enum Counter {
        MENU_CLICKS, CLICK_THROTTLED, DATA_NOT_READY, RECIPE_LOAD_FAILED,
        PACK_TRANSLATION_FAILED, MENU_OPEN_FAILED
    }

    private static final long MINUTE_NANOS = 60_000_000_000L;
    private static final long FIVE_MINUTES_NANOS = 5 * MINUTE_NANOS;
    private static final int MAX_RECENT_SAMPLES = 8_192;

    private volatile State state = new State();

    public Scope measure(Operation operation) {
        return new Scope(this.state.timings.get(operation), System.nanoTime());
    }

    public void record(Operation operation, long nanos) {
        this.state.timings.get(operation).record(nanos);
    }

    public void increment(Counter counter) { this.state.counters.get(counter).increment(); }

    /** 整体切换到新数据版本；正在执行的计时范围仍会在旧版本中结束。 */
    public void reset() { this.state = new State(); }

    public Snapshot snapshot() {
        State current = this.state;
        List<Timing> timings = new ArrayList<>();
        current.timings.forEach((operation, aggregate) -> {
            long count = aggregate.count.sum();
            if (count > 0) timings.add(new Timing(operation, count, aggregate.nanos.sum(), aggregate.max.get()));
        });
        Map<Counter, Long> counters = new EnumMap<>(Counter.class);
        current.counters.forEach((counter, value) -> counters.put(counter, value.sum()));
        long now = System.nanoTime();
        List<RecentTiming> recent = new ArrayList<>();
        current.timings.forEach((operation, aggregate) -> {
            RecentStats oneMinute = aggregate.recent.stats(now, MINUTE_NANOS);
            if (oneMinute.samples() > 0) recent.add(new RecentTiming(operation, 1, oneMinute));
            RecentStats fiveMinutes = aggregate.recent.stats(now, FIVE_MINUTES_NANOS);
            if (fiveMinutes.samples() > 0) recent.add(new RecentTiming(operation, 5, fiveMinutes));
        });
        return new Snapshot(Math.max(0, now - current.started), List.copyOf(timings),
                Map.copyOf(counters), List.copyOf(recent));
    }

    public record Timing(Operation operation, long count, long totalNanos, long maxNanos) {
        public double totalMillis() { return this.totalNanos / 1_000_000.0; }
        public double averageMillis() { return this.count == 0 ? 0 : this.totalMillis() / this.count; }
        public double maximumMillis() { return this.maxNanos / 1_000_000.0; }
    }
    public record RecentStats(int samples, double p50Millis, double p95Millis,
                              double p99Millis, double maximumMillis) {}
    public record RecentTiming(Operation operation, int windowMinutes, RecentStats stats) {}
    public record Snapshot(long elapsedNanos, List<Timing> timings, Map<Counter, Long> counters,
                           List<RecentTiming> recent) {}

    public static final class Scope implements AutoCloseable {
        private final Aggregate aggregate;
        private final long started;
        private boolean closed;

        private Scope(Aggregate aggregate, long started) { this.aggregate = aggregate; this.started = started; }

        @Override public void close() {
            if (this.closed) return;
            this.closed = true;
            this.aggregate.record(System.nanoTime() - this.started);
        }
    }

    private static final class Aggregate {
        private final LongAdder count = new LongAdder();
        private final LongAdder nanos = new LongAdder();
        private final AtomicLong max = new AtomicLong();
        private final RecentSamples recent = new RecentSamples();

        private void record(long duration) {
            long nanos = Math.max(0, duration);
            this.count.increment();
            this.nanos.add(nanos);
            this.max.accumulateAndGet(nanos, Math::max);
            this.recent.record(nanos);
        }
    }

    private static final class RecentSamples {
        private final ArrayDeque<Sample> samples = new ArrayDeque<>();

        private synchronized void record(long nanos) {
            long now = System.nanoTime();
            this.expire(now);
            if (this.samples.size() >= MAX_RECENT_SAMPLES) this.samples.removeFirst();
            this.samples.addLast(new Sample(now, nanos));
        }

        private synchronized RecentStats stats(long now, long windowNanos) {
            this.expire(now);
            long cutoff = now - windowNanos;
            long[] values = this.samples.stream()
                    .filter(sample -> sample.recordedAt() >= cutoff)
                    .mapToLong(Sample::nanos).sorted().toArray();
            if (values.length == 0) return new RecentStats(0, 0, 0, 0, 0);
            return new RecentStats(values.length,
                    millis(percentile(values, 0.50)),
                    millis(percentile(values, 0.95)),
                    millis(percentile(values, 0.99)),
                    millis(values[values.length - 1]));
        }

        private void expire(long now) {
            long cutoff = now - FIVE_MINUTES_NANOS;
            while (!this.samples.isEmpty() && this.samples.getFirst().recordedAt() < cutoff) {
                this.samples.removeFirst();
            }
        }

        private static long percentile(long[] sorted, double percentile) {
            int index = (int) Math.ceil(percentile * sorted.length) - 1;
            return sorted[Math.max(0, Math.min(sorted.length - 1, index))];
        }

        private static double millis(long nanos) {
            return nanos / 1_000_000.0;
        }
    }

    private record Sample(long recordedAt, long nanos) {}

    private static final class State {
        private final long started = System.nanoTime();
        private final Map<Operation, Aggregate> timings = new EnumMap<>(Operation.class);
        private final Map<Counter, LongAdder> counters = new EnumMap<>(Counter.class);
        private State() {
            for (Operation operation : Operation.values()) this.timings.put(operation, new Aggregate());
            for (Counter counter : Counter.values()) this.counters.put(counter, new LongAdder());
        }
    }
}
