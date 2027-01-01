package dev.che1s.craftenginerecipe.recipe;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.recipe.io.RecipeFileExporter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class RecipeExportCoordinatorTest {
    @TempDir Path directory;

    @Test
    void missingOnlyChecksDiskOnTheWriterAndNeverRecapturesAnExistingExport() throws Exception {
        Harness harness = new Harness(this.directory);
        Files.createDirectories(this.directory.resolve("source"));
        Files.writeString(this.directory.resolve("source/existing.yml"), "preserved");
        List<ExternalRecipeService.ExportReport> results = new ArrayList<>();
        harness.coordinator.export(List.of("source"), true, results::add);
        assertTrue(harness.coordinator.inProgress(), "file polling must wait for all export checks");
        assertEquals(0, harness.sources.captures);
        assertEquals(1, harness.writer.pending.size());
        harness.pump();
        assertFalse(harness.coordinator.inProgress());
        assertEquals(0, harness.sources.captures);
        assertEquals(1, results.size());
        assertTrue(results.getFirst().failures().isEmpty());
        assertEquals("preserved", Files.readString(this.directory.resolve("source/existing.yml")));
        harness.close();
    }

    @Test
    void queuedExportsRetainTheirCapturedSourceAfterTheFirstExportRetiresItsAdapter() {
        Harness harness = new Harness(this.directory);
        harness.sources.retireAdapter = true;
        List<ExternalRecipeService.ExportReport> results = new ArrayList<>();
        harness.coordinator.export(List.of("source"), false, results::add);
        harness.coordinator.export(List.of("source"), false, results::add);
        harness.pump();
        assertEquals(2, harness.sources.captures);
        assertEquals(2, results.size());
        assertTrue(results.stream().allMatch(report -> report.sources() == 1 && report.failures().isEmpty()));
        assertTrue(harness.runtime.snapshotMeasurements > 0);
        assertEquals(2, harness.runtime.writeMeasurements);
        harness.close();
    }

    @Test
    void captureAndPreparationRunInGlobalBatchesBeforeAnyWriterInstall() {
        Harness harness = new Harness(this.directory);
        List<RecipeResult> outputs = new ArrayList<>();
        for (int index = 0; index < 45; index++) outputs.add(new RecipeResult(RecipeItem.of("test:item_" + index), 1, -1, null));
        harness.sources.recipes = List.of(new DisplayRecipe("test:many", station(), RecipeLayout.defaults(),
                List.of(), outputs, List.of(), null, null));
        List<ExternalRecipeService.ExportReport> results = new ArrayList<>();
        harness.coordinator.export(List.of("source"), false, results::add);
        assertEquals(1, harness.sources.captures);
        assertTrue(harness.writer.pending.isEmpty(), "more than 32 serialized items must yield first");
        assertFalse(harness.runtime.pending.isEmpty());
        harness.pump();
        assertEquals(1, results.size());
        assertEquals(1, results.getFirst().sources());
        harness.close();
    }

    @Test
    void invalidationCompletesActiveAndQueuedRequestsAndStopsOldHandlesFromCommitting() throws Exception {
        Harness harness = new Harness(this.directory);
        Files.createDirectories(this.directory.resolve("source"));
        Files.writeString(this.directory.resolve("source/old.yml"), "old directory");
        List<ExternalRecipeService.ExportReport> results = new ArrayList<>();
        harness.coordinator.export(List.of("source"), false, results::add);
        harness.coordinator.export(List.of("source"), false, results::add);
        assertEquals(1, harness.sources.captures);
        harness.coordinator.invalidate();
        assertEquals(2, results.size());
        assertTrue(results.stream().allMatch(report -> report.failures().containsKey("sources")));
        harness.pump();
        assertEquals(1, harness.sources.captures, "retired queued source handles cannot capture again");
        assertEquals("old directory", Files.readString(this.directory.resolve("source/old.yml")));
        assertEquals(2, results.size(), "late writer callbacks cannot complete the request twice");
        harness.close();
    }

    @Test
    void generationChangeCancelsAReadyWriteAndKeepsTheOldDirectory() throws Exception {
        Harness harness = new Harness(this.directory);
        Files.createDirectories(this.directory.resolve("source"));
        Files.writeString(this.directory.resolve("source/old.yml"), "old directory");
        List<ExternalRecipeService.ExportReport> results = new ArrayList<>();
        harness.coordinator.export(List.of("source"), false, results::add);
        harness.runtime.generation++;
        harness.pump();
        assertEquals(1, results.size());
        assertFalse(results.getFirst().failures().isEmpty());
        assertEquals("old directory", Files.readString(this.directory.resolve("source/old.yml")));
        harness.close();
    }

    @Test
    void closeDrainsEveryCallbackEvenWhenOneCallbackThrowsAndQueuedWritesRemain() {
        Harness harness = new Harness(this.directory);
        List<ExternalRecipeService.ExportReport> results = new ArrayList<>();
        harness.coordinator.export(List.of("source"), false, report -> {
            results.add(report);
            throw new IllegalStateException("completion callback failed");
        });
        harness.coordinator.export(List.of("source"), false, results::add);
        harness.close();
        assertTrue(harness.writer.shutdown);
        assertEquals(2, results.size());
        assertTrue(results.stream().allMatch(report -> report.failures().containsKey("sources")));
        harness.pump();
        assertEquals(2, results.size());
        assertFalse(Files.exists(this.directory.resolve("source")));
    }

    @Test
    void throwingHostExportAndErrorCallbacksDoNotStrandLaterRequests() {
        Harness harness = new Harness(this.directory);
        harness.sources.exportedThrows = true;
        harness.sources.failedThrows = true;
        List<ExternalRecipeService.ExportReport> results = new ArrayList<>();
        harness.coordinator.export(List.of("source"), false, results::add);
        harness.coordinator.export(List.of("source"), false, results::add);
        harness.pump();
        assertEquals(2, results.size());
        assertTrue(results.stream().allMatch(report -> report.failures().containsKey("source")));
        assertEquals(2, harness.sources.captures);
        harness.close();
    }

    @Test
    void rejectedContinuationDoesNotLeaveTheActiveQueueBlocked() {
        Harness harness = new Harness(this.directory);
        List<ExternalRecipeService.ExportReport> results = new ArrayList<>();
        harness.coordinator.export(List.of("source"), false, results::add);
        harness.coordinator.export(List.of("source"), false, results::add);
        harness.runtime.rejectLater = true;
        harness.pump();
        assertEquals(2, results.size());
        assertTrue(results.stream().allMatch(report -> report.failures().containsKey("scheduler")));
        harness.close();
    }

    private static RecipeWorkstation station() {
        return new RecipeWorkstation("test:station", RecipeItem.of("minecraft:crafting_table"), "Station");
    }

    private static DisplayRecipe recipe() {
        return new DisplayRecipe("test:recipe", station(), RecipeLayout.defaults(), List.of(),
                List.of(new RecipeResult(RecipeItem.of("minecraft:stone"), 1, -1, null)), List.of(), null, null);
    }

    private static final class Harness {
        private final FakeRuntime runtime;
        private final FakeSources sources;
        private final FakeWriter writer;
        private final RecipeExportCoordinator coordinator;
        private Harness(Path directory) {
            this.runtime = new FakeRuntime(directory);
            this.sources = new FakeSources(this.runtime);
            this.writer = new FakeWriter(this.runtime);
            this.coordinator = new RecipeExportCoordinator(this.runtime, this.sources, this.writer);
        }
        private void pump() {
            int remaining = 10_000;
            while (!this.runtime.pending.isEmpty() || !this.writer.pending.isEmpty()) {
                assertTrue(--remaining > 0, "export queue did not settle");
                if (!this.runtime.pending.isEmpty()) this.runtime.pending.remove().run();
                else this.writer.runNext();
            }
        }
        private void close() { this.coordinator.close(); }
    }

    private static final class FakeRuntime implements RecipeExportCoordinator.Runtime {
        private final Path directory;
        private final ArrayDeque<Runnable> pending = new ArrayDeque<>();
        private long generation = 1;
        private boolean worker;
        private boolean rejectLater;
        private int snapshotMeasurements;
        private int writeMeasurements;
        private FakeRuntime(Path directory) { this.directory = directory; }
        @Override public Path directory() { return this.directory; }
        @Override public boolean ready() { return true; }
        @Override public long generation() { return this.generation; }
        @Override public void global(Runnable action) { this.pending.add(action); }
        @Override public void later(Runnable action) {
            assertFalse(this.worker);
            if (this.rejectLater) throw new RejectedExecutionException();
            this.pending.add(action);
        }
        @Override public void warning(String message, Throwable error) {}
        @Override public void snapshotNanos(long nanos) { assertFalse(this.worker); this.snapshotMeasurements++; }
        @Override public void writeNanos(long nanos) { assertTrue(this.worker); this.writeMeasurements++; }
    }

    private static final class FakeSources implements RecipeExportCoordinator.Sources {
        private final FakeRuntime runtime;
        private int captures;
        private boolean available = true;
        private boolean retireAdapter;
        private boolean exportedThrows;
        private boolean failedThrows;
        private List<DisplayRecipe> recipes = List.of(recipe());
        private final RecipeSource source = new RecipeSource() {
            @Override public String id() { return "source"; }
            @Override public boolean ready() { assertFalse(runtime.worker); return true; }
            @Override public long revision() { return 0; }
            @Override public List<DisplayRecipe> capture() {
                assertFalse(runtime.worker);
                captures++;
                return recipes;
            }
        };
        private FakeSources(FakeRuntime runtime) { this.runtime = runtime; }
        @Override public boolean enabled(String id) { assertFalse(this.runtime.worker); return true; }
        @Override public RecipeSource source(String id) { assertFalse(this.runtime.worker); return this.available ? this.source : null; }
        @Override public String outputDirectory(RecipeSource source) { assertFalse(this.runtime.worker); return "source"; }
        @Override public boolean directoryEnabled(String directory) { return true; }
        @Override public void exported(String id, RecipeSource source, RecipeFileExporter.Result result) {
            assertFalse(this.runtime.worker);
            if (this.retireAdapter) this.available = false;
            if (this.exportedThrows) throw new IllegalStateException("export callback failed");
        }
        @Override public void failed(String id, Throwable error) {
            assertFalse(this.runtime.worker);
            if (this.failedThrows) throw new IllegalStateException("error callback failed");
        }
    }

    private static final class FakeWriter extends AbstractExecutorService {
        private final FakeRuntime runtime;
        private final ArrayDeque<Runnable> pending = new ArrayDeque<>();
        private boolean shutdown;
        private FakeWriter(FakeRuntime runtime) { this.runtime = runtime; }
        @Override public void execute(Runnable command) {
            if (this.shutdown) throw new RejectedExecutionException();
            this.pending.add(command);
        }
        private void runNext() {
            this.runtime.worker = true;
            try { this.pending.remove().run(); }
            finally { this.runtime.worker = false; }
        }
        @Override public void shutdown() { this.shutdown = true; }
        @Override public List<Runnable> shutdownNow() { this.shutdown = true; return List.copyOf(this.pending); }
        @Override public boolean isShutdown() { return this.shutdown; }
        @Override public boolean isTerminated() { return this.shutdown && this.pending.isEmpty(); }
        @Override public boolean awaitTermination(long timeout, TimeUnit unit) { return this.isTerminated(); }
    }
}
