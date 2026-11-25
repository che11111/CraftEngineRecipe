package dev.che1s.craftenginerecipe.resource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class ResourceChangeTest {
    @Test
    void cancelledManagementRequestCompletesOnceAndIgnoresItsLateWorker() {
        AtomicBoolean changing = new AtomicBoolean(true);
        List<Boolean> completions = new ArrayList<>();
        ResourceChange change = new ResourceChange(() -> changing.set(false), completions::add);
        change.complete(false);
        change.complete(true);
        assertFalse(changing.get());
        assertTrue(change.completed());
        assertEquals(List.of(false), completions);
    }

    @Test
    void throwingCompletionCannotKeepTheManagementBusyFlagSet() {
        AtomicBoolean changing = new AtomicBoolean(true);
        ResourceChange change = new ResourceChange(() -> changing.set(false), success -> {
            throw new IllegalStateException("callback failed");
        });
        assertThrows(IllegalStateException.class, () -> change.complete(false));
        assertFalse(changing.get());
        assertTrue(change.completed());
        assertDoesNotThrow(() -> change.complete(false));
    }
}
