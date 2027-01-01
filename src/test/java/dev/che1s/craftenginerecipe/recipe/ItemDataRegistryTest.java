package dev.che1s.craftenginerecipe.recipe;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemDataRegistryTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void storesProviderIdentitiesUnderTheirSourceAndKeepsCanonicalReferences() throws Exception {
        var snapshot = item("slimefun", "slimefun_item", "slimefun_item:gem", "cer-item:minecraft/minecraft:diamond");
        ItemDataRegistry.persist(temporaryDirectory.resolve("item"), List.of(snapshot));

        Path file = temporaryDirectory.resolve("item/slimefun/items.yml");
        var yaml = YamlConfiguration.loadConfiguration(file.toFile());
        assertEquals(2, yaml.getInt("schema"));
        assertEquals("slimefun", yaml.getString("source"));
        var row = yaml.getMapList("items").getFirst();
        assertEquals("slimefun_item", row.get("provider"));
        assertEquals("slimefun_item:gem", row.get("id"));
        assertEquals("cer-item:slimefun_item/slimefun_item:gem", row.get("cer-id"));
        assertEquals("cer-item:minecraft/minecraft:diamond", row.get("canonical-id"));
        assertFalse(Files.exists(temporaryDirectory.resolve("item/slimefun_item")));
    }

    @Test
    void leavesUnsupportedArchivesUntouched() throws Exception {
        Path root = temporaryDirectory.resolve("item");
        Path old = root.resolve("slimefun/items.yml");
        writeLegacy(old, "slimefun:first");
        String original = Files.readString(old);
        ItemDataRegistry.persist(root, List.of());
        var first = item("slimefun", "slimefun", "slimefun:first", "cer-item:slimefun/slimefun:first");
        assertThrows(IOException.class, () -> ItemDataRegistry.persist(root, List.of(first)));
        assertEquals(original, Files.readString(old));
    }

    @Test
    void replacingTheSnapshotDropsRemovedItemsAndDoesNotRewriteIdenticalData() throws Exception {
        Path root = temporaryDirectory.resolve("item");
        var first = item("slimefun", "slimefun", "slimefun:first", "cer-item:slimefun/slimefun:first");
        var second = item("slimefun", "slimefun", "slimefun:second", "cer-item:slimefun/slimefun:second");
        ItemDataRegistry.persist(root, List.of(second, first, first));
        Path file = root.resolve("slimefun/items.yml");
        var yaml = YamlConfiguration.loadConfiguration(file.toFile());
        assertEquals(List.of("slimefun:first", "slimefun:second"), yaml.getMapList("items").stream()
                .map(row -> row.get("id")).toList());
        FileTime originalTime = FileTime.fromMillis(1_000_000L);
        Files.setLastModifiedTime(file, originalTime);
        ItemDataRegistry.persist(root, List.of(first, second));
        assertEquals(originalTime, Files.getLastModifiedTime(file));

        ItemDataRegistry.persist(root, List.of(second));
        yaml = YamlConfiguration.loadConfiguration(file.toFile());
        assertEquals(List.of("slimefun:second"), yaml.getMapList("items").stream().map(row -> row.get("id")).toList());
        ItemDataRegistry.persist(root, List.of());
        assertFalse(Files.exists(file.getParent()));
        assertFalse(Files.exists(temporaryDirectory.resolve("backups")));
    }

    @Test
    void invalidSourcesAndSymlinkTargetsLeaveExistingFilesIntact() throws Exception {
        Path root = temporaryDirectory.resolve("item");
        Path original = root.resolve("slimefun/items.yml");
        writeLegacy(original, "slimefun:first");
        String bytes = Files.readString(original);
        for (String source : List.of("../outside", "/absolute", "nested/source", ".", "..")) {
            assertThrows(IOException.class, () -> ItemDataRegistry.persist(root,
                    List.of(item(source, "slimefun", "slimefun:first", "cer-item:slimefun/slimefun:first"))));
        }
        Path outside = temporaryDirectory.resolve("outside");
        Files.createDirectories(outside);
        Files.createSymbolicLink(root.resolve("linked"), outside);
        assertThrows(IOException.class, () -> ItemDataRegistry.persist(root,
                List.of(item("linked", "slimefun", "slimefun:first", "cer-item:slimefun/slimefun:first"))));
        assertEquals(bytes, Files.readString(original));
        assertFalse(Files.exists(outside.resolve("items.yml")));
    }

    @Test
    void refusesToReplaceUnknownDataFilesOrConflictingDuplicates() throws Exception {
        Path root = temporaryDirectory.resolve("item");
        Path file = root.resolve("slimefun/items.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "schema: 99\nitems: []\n");
        var first = item("slimefun", "slimefun", "slimefun:first", "cer-item:slimefun/slimefun:first");
        assertThrows(IOException.class, () -> ItemDataRegistry.persist(root, List.of(first)));
        assertEquals("schema: 99\nitems: []\n", Files.readString(file));
        var conflicting = new ExternalRecipeSnapshot.ItemDataRecord("slimefun", "slimefun", "slimefun:first",
                "b".repeat(64), "b3RoZXI=", "cer-item:slimefun/slimefun:first");
        assertThrows(IOException.class, () -> ItemDataRegistry.persist(root, List.of(first, conflicting)));
        assertEquals("schema: 99\nitems: []\n", Files.readString(file));
    }

    @Test
    void outdatedSnapshotsDoNotCreateOrRemoveArchives() throws Exception {
        Path root = temporaryDirectory.resolve("item");
        var next = item("slimefun", "slimefun", "slimefun:next", "cer-item:slimefun/slimefun:next");
        ItemDataRegistry.persist(root, List.of(next), () -> false);
        assertFalse(Files.exists(root));

        Path file = root.resolve("slimefun/items.yml");
        writeLegacy(file, "slimefun:current");
        String original = Files.readString(file);
        ItemDataRegistry.persist(root, List.of(), () -> false);
        assertEquals(original, Files.readString(file));
        assertFalse(Files.exists(temporaryDirectory.resolve("backups")));
    }

    @Test
    void becomingOutdatedDuringStagingLeavesThePublishedSnapshotIntact() throws Exception {
        Path root = temporaryDirectory.resolve("item");
        Path file = root.resolve("slimefun/items.yml");
        ItemDataRegistry.persist(root, List.of(item("slimefun", "slimefun", "slimefun:current", "cer-item:slimefun/slimefun:current")));
        String original = Files.readString(file);
        var next = item("slimefun", "slimefun", "slimefun:next", "cer-item:slimefun/slimefun:next");
        var calls = new java.util.concurrent.atomic.AtomicInteger();

        ItemDataRegistry.persist(root, List.of(next), () -> calls.incrementAndGet() == 1);

        assertEquals(2, calls.get());
        assertEquals(original, Files.readString(file));
        assertFalse(Files.exists(temporaryDirectory.resolve("backups")));
        try (var paths = Files.list(temporaryDirectory)) {
            assertFalse(paths.anyMatch(path -> path.getFileName().toString().startsWith(".item-data-")));
        }
    }

    private static ExternalRecipeSnapshot.ItemDataRecord item(String source, String provider, String id,
                                                              String canonical) {
        return new ExternalRecipeSnapshot.ItemDataRecord(source, provider, id, "a".repeat(64), "ZGF0YQ==", canonical);
    }

    private static void writeLegacy(Path file, String id) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, "schema: 1\nitems:\n- id: " + id + "\n  fingerprint: abc\n  data: ZGF0YQ==\n");
    }
}
