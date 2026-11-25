package dev.che1s.craftenginerecipe.resource;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class ResourceInstallCoordinatorTest {
    @Test
    void newerRequestsSupersedeActiveWorkAndWritersRemainSerialized() throws Exception {
        ResourceInstallCoordinator coordinator = new ResourceInstallCoordinator();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        List<String> writes = new ArrayList<>();
        long firstRequest = coordinator.request();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> coordinator.write(firstRequest, current -> {
                writes.add("first-start");
                entered.countDown();
                await(release);
                if (current.getAsBoolean()) writes.add("first-publish");
                writes.add("first-end");
            }));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            long secondRequest = coordinator.request();
            var second = executor.submit(() -> coordinator.write(secondRequest,
                    current -> writes.add("second-publish")));
            release.countDown();

            assertFalse(first.get(5, TimeUnit.SECONDS));
            assertTrue(second.get(5, TimeUnit.SECONDS));
            assertEquals(List.of("first-start", "first-end", "second-publish"), writes);
        } finally {
            release.countDown();
        }
    }

    @Test
    void shutdownInvalidatesPreparedRequests() throws Exception {
        ResourceInstallCoordinator coordinator = new ResourceInstallCoordinator();
        long request = coordinator.request();
        coordinator.shutdown();
        assertFalse(coordinator.write(request, current -> fail("stopped work must not execute")));
        assertThrows(IllegalStateException.class, coordinator::request);
    }

    @Test
    void shutdownReturnsWhenAnActiveDiskOperationCannotFinishBeforeItsDeadline() throws Exception {
        ResourceInstallCoordinator coordinator = new ResourceInstallCoordinator();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        long request = coordinator.request();
        try (var executor = Executors.newSingleThreadExecutor()) {
            var writer = executor.submit(() -> coordinator.write(request, current -> {
                entered.countDown();
                await(release);
            }));
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                assertTimeoutPreemptively(Duration.ofSeconds(1),
                        () -> assertFalse(coordinator.shutdown(10, TimeUnit.MILLISECONDS)));
                assertFalse(coordinator.current(request));
            } finally {
                release.countDown();
            }
            assertFalse(writer.get(5, TimeUnit.SECONDS));
        }
    }

    private static void await(CountDownLatch latch) throws IOException {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) throw new IOException("writer was not released");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException(interrupted);
        }
    }
}
