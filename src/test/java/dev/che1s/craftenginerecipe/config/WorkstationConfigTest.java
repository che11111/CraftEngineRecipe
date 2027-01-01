package dev.che1s.craftenginerecipe.config;

import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.category.CategoryNamespaces;
import dev.che1s.craftenginerecipe.integration.extension.ExtensionManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class WorkstationConfigTest {
    @TempDir Path directory;

    @Test
    void configuredStationsComeFirstAndUnlistedStationsKeepTheirOrder() throws Exception {
        Path navigation = Files.createDirectories(this.directory.resolve("navigation"));
        Files.writeString(navigation.resolve("workstations.yml"), """
                tree:
                  - id: test:b
                  - id: test:missing
                  - id: test:a
                  - id: test:b
                """);
        WorkstationConfig config = new WorkstationConfig(this.directory, Logger.getAnonymousLogger());
        config.load();

        List<RecipeWorkstation> sorted = config.sort(List.of(
                station("test:a"), station("test:c"), station("test:b")));

        assertEquals(List.of("test:b", "test:a", "test:c"),
                sorted.stream().map(RecipeWorkstation::id).toList());
    }

    @Test
    void missingConfigurationKeepsAllStationsInSourceOrder() {
        WorkstationConfig config = new WorkstationConfig(this.directory, Logger.getAnonymousLogger());
        config.load();

        List<RecipeWorkstation> stations = List.of(station("test:b"), station("test:a"));

        assertEquals(stations, config.sort(stations));
    }

    @Test
    void rootFolderMovesAcrossSiblingsWithNestedAndInterleavedStations() {
        var config = new WorkstationConfig(directory, Logger.getAnonymousLogger());
        config.sync(List.of("a:one", "root:station", "b:one", "a:two", "b:two"));
        java.util.function.Function<WorkstationConfig.Entry, String> folder = entry -> switch (
                ((WorkstationConfig.StationEntry) entry).id()) {
            case "a:one" -> "a";
            case "a:two" -> "a/nested";
            case "root:station" -> "";
            default -> "b";
        };
        assertFalse(config.moveRootFolder("a", -1, folder));
        assertTrue(config.moveRootFolder("a", 1, folder));
        assertTrue(config.moveRootFolder("b", -1, folder));
        config.load();
        assertEquals(List.of("root:station", "b:one", "b:two", "a:one", "a:two"),
                config.entries().stream().map(entry -> ((WorkstationConfig.StationEntry) entry).id()).toList());
        assertFalse(config.moveRootFolder("a", 1, folder));
    }

    @Test
    void newStationsAreAppendedWithoutMovingConfiguredButtons() throws Exception {
        Path file = this.directory.resolve("navigation/workstations.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                tree:
                - id: test:b
                - display:
                    material: minecraft:compass
                    name: 'Navigation'
                  visibility: admin
                  permission: ''
                  hide-inaccessible: true
                  actions:
                    all:
                      - 'command: cer manage'
                - id: test:a
                """);
        WorkstationConfig config = new WorkstationConfig(this.directory, Logger.getAnonymousLogger());
        config.load();

        assertEquals(1, config.sync(List.of("test:b", "test:c", "test:a")));
        assertEquals(List.of("test:b", "test:a", "test:c"),
                config.sort(List.of(station("test:a"), station("test:c"), station("test:b")))
                        .stream().map(RecipeWorkstation::id).toList());
        assertTrue(config.entries().get(1) instanceof WorkstationConfig.ButtonEntry);
        String saved = Files.readString(file);
        assertTrue(saved.contains("id: test:c"));
        assertTrue(saved.contains("hide-inaccessible: true"));
        assertTrue(saved.contains("command: cer manage"));
    }

    @Test
    void administratorsCanReorderEntriesAndEditButtonsWithoutLosingOtherEntries() throws Exception {
        Path file = this.directory.resolve("navigation/workstations.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                tree:
                - id: test:a
                - display:
                    material: minecraft:compass
                    name: Navigation
                  visibility: admin
                  actions:
                    all:
                      - 'command: cer manage'
                - id: test:b
                """);
        WorkstationConfig config = new WorkstationConfig(this.directory, Logger.getAnonymousLogger());
        config.load();

        assertTrue(config.moveEntry(2, -2));
        CategoryNamespaces.ButtonEntry updated = new CategoryNamespaces.ButtonEntry(
                new CategoryNamespaces.ButtonDisplay("minecraft:book", "Help",
                        List.of("Open help")),
                java.util.Map.of("all", List.of("command: cer help")),
                CategoryNamespaces.Visibility.PLAYER, "", false);
        assertTrue(config.updateButton(2, updated));

        assertTrue(config.entries().get(0) instanceof WorkstationConfig.StationEntry first
                && first.id().equals("test:b"));
        assertTrue(config.entries().get(2) instanceof WorkstationConfig.ButtonEntry button
                && button.button().display().name().yamlValue().equals("Help"));
        String saved = Files.readString(file);
        assertTrue(saved.contains("material: minecraft:book"));
        assertTrue(saved.contains("command: cer help"));
        assertTrue(Files.isRegularFile(file.resolveSibling("workstations.yml.bak")));
    }

    @Test
    void sharedWorldgenStationKeepsPlacementWhenItsActiveOwnerChanges() throws Exception {
        String mc = "cer-ext-minecraft-worldgen.jar";
        String ce = "cer-ext-craftengine-worldgen.jar";
        String id = "minecraft_worldgen:natural_generation";
        String other = "cer-station:other/" + id;
        Path file = this.directory.resolve("navigation/workstations.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                tree:
                - folder: minecraft
                  children:
                  - id: local:press
                - folder: personal
                  name: My Items
                  children:
                  - id: minecraft_worldgen:natural_generation
                    cer-managed-by: cer-ext-craftengine-worldgen.jar
                  - id: cer-station:other/minecraft_worldgen:natural_generation
                """);
        Logger logger = Logger.getAnonymousLogger();
        var folders = new NavigationFolders(this.directory, NavigationPersistence.direct(logger), null, logger);
        folders.load();
        var config = new WorkstationConfig(this.directory, logger, folders);
        config.load();
        assertEquals("personal", folders.folder(NavigationFolders.Kind.WORKSTATION, id));
        var order = List.of("local:press", id, other);
        for (var jars : List.of(Set.of(mc), Set.of(ce), Set.of(mc, ce))) {
            String owner = jars.contains(mc) ? mc : ce;
            var presets = jars.stream().map(jar -> new ExtensionManager.ManagedWorkstationPreset(id, jar)).toList();
            config.reconcile(order, presets, jars, key -> key.equals(id) ? owner : "");
            assertEquals(order, config.entries().stream().map(WorkstationConfig.StationEntry.class::cast)
                    .map(WorkstationConfig.StationEntry::id).toList());
            assertEquals(owner, ((WorkstationConfig.StationEntry) config.entries().get(1)).managedBy());
            assertTrue(Files.readString(file).contains("name: My Items"));
        }
        config.load();
        assertEquals(order, config.entries().stream().map(WorkstationConfig.StationEntry.class::cast)
                .map(WorkstationConfig.StationEntry::id).toList());
    }

    @Test
    void extensionPresetsAssignOwnershipAndInactiveJarsAreRemoved() throws Exception {
        Path file = this.directory.resolve("navigation/workstations.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                tree:
                - id: local:station
                - id: removed:station
                  cer-managed-by: cer-ext-old.jar
                """);
        WorkstationConfig config = new WorkstationConfig(this.directory, Logger.getAnonymousLogger());
        config.load();

        WorkstationConfig.Reconciliation reconciliation = config.reconcile(
                List.of("farmersdelight:cooking_pot", "local:station", "removed:station"),
                List.of(new ExtensionManager.ManagedWorkstationPreset(
                        "farmersdelight:cooking_pot", "cer-ext-farmersdelight.jar")),
                Set.of("cer-ext-farmersdelight.jar"),
                id -> id.startsWith("farmersdelight:")
                        ? "cer-ext-farmersdelight.jar" : "");

        assertEquals(1, reconciliation.added());
        assertEquals(1, reconciliation.removed());
        assertTrue(config.entries().stream().anyMatch(entry ->
                entry instanceof WorkstationConfig.StationEntry station
                        && station.id().equals("farmersdelight:cooking_pot")
                        && station.managedBy().equals("cer-ext-farmersdelight.jar")));
        assertTrue(config.entries().stream().noneMatch(entry ->
                entry instanceof WorkstationConfig.StationEntry station
                        && station.id().equals("removed:station")));
        String saved = Files.readString(file);
        assertTrue(saved.contains("cer-managed-by: cer-ext-farmersdelight.jar"));
        assertTrue(saved.contains("id: local:station"));
    }

    @Test
    void staleWorkstationAndButtonCallbacksCannotMutateTheNewOccupantOfTheirSlot() throws Exception {
        Path file = this.directory.resolve("navigation/workstations.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                tree:
                  - display:
                      material: minecraft:book
                      name: First
                  - display:
                      material: minecraft:compass
                      name: Second
                """);
        WorkstationConfig config = new WorkstationConfig(this.directory, Logger.getAnonymousLogger());
        config.load();
        var first = (WorkstationConfig.ButtonEntry) config.entries().getFirst();
        var second = config.entries().get(1);
        assertTrue(config.moveEntry(1, -1, second));
        assertFalse(config.updateButton(0, first.button(), first.button()));
        assertFalse(config.moveEntry(0, 1, first));
        assertEquals(second, config.entries().getFirst());
    }

    @Test
    void configurationMutationsPublishImmutableSnapshotsBeforeDiskWorkStarts() throws Exception {
        java.util.Queue<Runnable> worker = new java.util.ArrayDeque<>();
        var persistence = new NavigationPersistence(Logger.getAnonymousLogger(), worker::add);
        WorkstationConfig config = new WorkstationConfig(this.directory, Logger.getAnonymousLogger(), persistence);
        config.load();
        assertEquals(1, config.sync(List.of("test:first")));
        assertEquals(1, config.sync(List.of("test:first", "test:second")));
        assertEquals(2, config.entries().size());
        Path file = this.directory.resolve("navigation/workstations.yml");
        assertFalse(Files.exists(file));
        worker.remove().run();
        assertFalse(Files.readString(file).contains("test:second"));
        worker.remove().run();
        assertTrue(Files.readString(file).contains("test:second"));
        assertTrue(config.pendingWrites().isDone());
    }

    private static RecipeWorkstation station(String id) {
        return new RecipeWorkstation(id, RecipeItem.of("minecraft:paper"), id);
    }
}
