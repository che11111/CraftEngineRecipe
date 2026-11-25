package dev.che1s.craftenginerecipe.resource;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;

/** 本地资源更新和 CraftEngine 资源集合发布共用同一个写入器。 */
final class ResourceInstallCoordinator {
    private final ReentrantLock writer = new ReentrantLock();
    private final AtomicLong revision = new AtomicLong();
    private volatile boolean stopped;

    long request() {
        if (this.stopped) throw new IllegalStateException("Resource installer is stopped");
        return this.revision.incrementAndGet();
    }

    boolean current(long expected) {
        return !this.stopped && this.revision.get() == expected;
    }

    boolean write(long expected, Work work) throws IOException {
        this.writer.lock();
        try {
            if (!this.current(expected)) return false;
            work.run(() -> this.current(expected));
            return this.current(expected);
        } finally {
            this.writer.unlock();
        }
    }

    /** 使待处理任务失效，并等待当前写入器完成正在处理的文件。 */
    boolean shutdown() {
        return this.shutdown(5, TimeUnit.SECONDS);
    }

    boolean shutdown(long timeout, TimeUnit unit) {
        this.stopped = true;
        this.revision.incrementAndGet();
        try {
            if (!this.writer.tryLock(timeout, unit)) return false;
            this.writer.unlock();
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    @FunctionalInterface
    interface Work {
        void run(BooleanSupplier current) throws IOException;
    }
}
