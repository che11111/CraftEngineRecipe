package dev.che1s.craftenginerecipe.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class NavigationPersistenceTest {
    @TempDir Path directory;

    @Test
    void deferredWritesKeepOrderAndFlushWaitsForTheLastAcceptedSnapshot() throws Exception {
        Queue<Runnable> worker = new ArrayDeque<>();
        NavigationPersistence persistence = new NavigationPersistence(Logger.getAnonymousLogger(), worker::add);
        Path target = this.directory.resolve("navigation.yml");
        var first = persistence.write(target, () -> yaml("first"));
        var last = persistence.write(target, () -> yaml("last"));
        var flush = persistence.flushAsync();

        assertFalse(Files.exists(target));
        assertFalse(first.isDone());
        assertFalse(flush.isDone());
        worker.remove().run();
        assertEquals("first", YamlConfiguration.loadConfiguration(target.toFile()).getString("value"));
        assertFalse(last.isDone());
        worker.remove().run();

        assertTrue(flush.isDone());
        assertEquals("last", YamlConfiguration.loadConfiguration(target.toFile()).getString("value"));
        assertEquals("first", YamlConfiguration.loadConfiguration(target.resolveSibling("navigation.yml.bak").toFile())
                .getString("value"));
    }

    @Test
    void failedSaveIsReportedAndDoesNotPoisonFollowingWrites() throws Exception {
        Queue<Runnable> worker = new ArrayDeque<>();
        NavigationPersistence persistence = new NavigationPersistence(Logger.getAnonymousLogger(), worker::add);
        Path blockedParent = this.directory.resolve("file-instead-of-directory");
        Files.writeString(blockedParent, "blocked");
        var failed = persistence.write(blockedParent.resolve("navigation.yml"), () -> yaml("bad"));
        Path valid = this.directory.resolve("valid.yml");
        var recovered = persistence.write(valid, () -> yaml("good"));
        while (!worker.isEmpty()) worker.remove().run();

        assertTrue(failed.isCompletedExceptionally());
        assertFalse(recovered.isCompletedExceptionally());
        assertEquals("good", YamlConfiguration.loadConfiguration(valid.toFile()).getString("value"));
        persistence.close();
        assertTrue(persistence.write(valid, () -> yaml("late")).isCompletedExceptionally());
    }

    private static YamlConfiguration yaml(String value) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("value", value);
        return yaml;
    }
}
