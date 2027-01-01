package dev.che1s.craftenginerecipe.gui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import dev.che1s.craftenginerecipe.preferences.PlayerPreferences;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuiSessionStoreTest {
    @TempDir Path directory;

    @Test
    void quittingWithoutOpeningTheBrowserPreservesThePreviouslyStoredPosition() {
        UUID player = UUID.randomUUID();
        GuiSession.Snapshot saved = new GuiSession.Snapshot("test:category", 2, null, false,
                null, 0, null, null, 0, false, false, List.of(), 3, null);
        try (PlayerPreferences database = new PlayerPreferences(this.directory, Logger.getAnonymousLogger())) {
            GuiSessionStore store = new GuiSessionStore(database);
            store.remember(player, saved);
            store.rememberExisting(player);
            assertEquals(saved, store.get(player, 0));
        }
        try (PlayerPreferences database = new PlayerPreferences(this.directory, Logger.getAnonymousLogger())) {
            assertEquals(saved, new GuiSessionStore(database).get(player, 0));
        }
    }
    @Test
    void threeMinuteRememberLifetimeExpiresStrictlyAfterTheConfiguredWindow() {
        long lifetime = TimeUnit.MINUTES.toMillis(3);
        long savedAt = 1_000_000L;

        assertFalse(GuiSessionStore.expired(savedAt, lifetime, savedAt + lifetime));
        assertTrue(GuiSessionStore.expired(savedAt, lifetime, savedAt + lifetime + 1));
        assertTrue(GuiSessionStore.expired(0L, lifetime, savedAt));
    }

    @Test
    void oldWorkstationSnapshotsDefaultToTheFirstDirectoryPosition() {
        var restored = GuiSessionStore.parseSnapshot("workstation-id: minecraft:crafting\nworkstation-page: 2\n");
        assertEquals(0, restored.workstationOffset());
        assertEquals(2, restored.workstationPage());
        assertEquals(null, restored.workstationFolder());
    }

    @Test
    void sessionSnapshotsRoundTripThroughTheDatabasePayload() {
        GuiSession.Snapshot snapshot = new GuiSession.Snapshot(
                "test:category", 3, "test:parent", true,
                "farmersdelight:cooking", 2, "soup",
                "test:result", 1, false, true,
                List.of(new GuiSession.HistoryPage("test:previous", true, 2, false)),
                4, "鳕鱼", 8, "processing/heat", "farming/bakery", null);

        GuiSession.Snapshot restored = GuiSessionStore.parseSnapshot(
                GuiSessionStore.snapshotYaml(snapshot));

        assertEquals(snapshot, restored);
    }
}
