package dev.che1s.craftenginerecipe.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;

import org.bukkit.configuration.file.YamlConfiguration;
import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NavigationFoldersTest {
    @TempDir Path directory;

    @Test
    void projectsOnlyDirectChildrenAndPreservesFirstAppearanceOrder() {
        var paths = Map.of("craft", "vanilla", "smelt", "vanilla/heat", "smoke", "vanilla/heat",
                "smeltery", "slimefun/heat", "blast", "vanilla/heat/high", "button", "");
        var leaves = List.of("craft", "smelt", "smoke", "smeltery", "blast", "button");
        assertEquals(List.of("vanilla", "slimefun", "button"),
                NavigationFolders.children("", leaves, paths::get, folder -> folder));
        assertEquals(List.of("craft", "vanilla/heat"),
                NavigationFolders.children("vanilla", leaves, paths::get, folder -> folder));
        assertEquals(List.of("smelt", "smoke", "vanilla/heat/high"),
                NavigationFolders.children("vanilla/heat", leaves, paths::get, folder -> folder));
    }

    @Test
    void relocatingASubtreeIncludesFuturePresetMembersAndExplicitNestedMembers() {
        var logger = Logger.getAnonymousLogger();
        var folders = new NavigationFolders(this.directory, NavigationPersistence.direct(logger), null, logger);
        var kind = NavigationFolders.Kind.WORKSTATION;
        folders.move(kind, "minecraft:smoking", "minecraft", "minecraft/heat").join();
        folders.moveFolder(kind, "minecraft", "mods", folders.revision()).join();
        assertEquals("mods/minecraft/heat", folders.folder(kind, "minecraft:smoking"));
        assertEquals("mods/minecraft", folders.folder(kind, "minecraft:future_station"));
        assertEquals("", folders.folder(NavigationFolders.Kind.CATEGORY, "minecraft"));
        assertThrows(CompletionException.class, () ->
                folders.moveFolder(kind, "mods", "mods/minecraft", folders.revision()).join());
        folders.moveFolder(kind, "mods/minecraft/heat", "", folders.revision()).join();
        folders.load();
        assertEquals("heat", folders.folder(kind, "minecraft:smoking"));
        assertEquals("mods/minecraft", folders.folder(kind, "minecraft:future_station"));
    }

    @Test
    void vanillaItemsStartAtTheRootAndInheritAdministratorPlacement() {
        var logger = Logger.getAnonymousLogger();
        var folders = new NavigationFolders(this.directory, NavigationPersistence.direct(logger), null, logger);
        var kind = NavigationFolders.Kind.CATEGORY;
        assertEquals("", folders.folder(kind, "minecraft"));
        assertEquals("", folders.folder(kind, "minecraft:building_blocks"));
        assertEquals("minecraft", folders.folder(NavigationFolders.Kind.WORKSTATION, "minecraft:crafting"));
        folders.move(kind, "minecraft", "", "collections/minecraft").join();
        folders.load();
        assertEquals("collections/minecraft", folders.folder(kind, "minecraft"));
        folders.move(kind, "minecraft", "collections/minecraft", "custom").join();
        assertEquals("custom", folders.folder(kind, "minecraft:building_blocks"));
        folders.move(kind, "minecraft:building_blocks", "custom", "").join();
        folders.load();
        assertEquals("", folders.folder(kind, "minecraft:building_blocks"));
        assertEquals("custom", folders.folder(kind, "minecraft"));
    }

    @Test
    void staleDestinationCannotRecreateAFolderThatAnotherAdministratorMoved() {
        var logger = Logger.getAnonymousLogger();
        var folders = new NavigationFolders(this.directory, NavigationPersistence.direct(logger), null, logger);
        var kind = NavigationFolders.Kind.WORKSTATION;
        folders.move(kind, "minecraft:smoking", "minecraft", "heat").join();
        long snapshot = folders.revision();
        folders.moveFolder(kind, "heat", "stations", snapshot).join();
        assertThrows(CompletionException.class, () ->
                folders.move(kind, "minecraft:smelting", "minecraft", "heat", snapshot).join());
        assertEquals("minecraft", folders.folder(kind, "minecraft:smelting"));
    }

    @Test
    void administratorMovesPersistAndStaleViewsCannotOverrideThem() {
        var logger = Logger.getAnonymousLogger();
        var folders = new NavigationFolders(this.directory, NavigationPersistence.direct(logger), null, logger);
        var kind = NavigationFolders.Kind.WORKSTATION;
        folders.move(kind, "minecraft:smoking", "minecraft", "/ cooking /heat//").join();
        assertEquals("cooking/heat", folders.folder(kind, "minecraft:smoking"));
        assertThrows(CompletionException.class,
                () -> folders.move(kind, "minecraft:smoking", "minecraft", "other").join());
        var restored = new NavigationFolders(this.directory, NavigationPersistence.direct(logger), null, logger);
        restored.load();
        assertEquals("cooking/heat", restored.folder(kind, "minecraft:smoking"));
        restored.move(kind, "minecraft:smoking", "cooking/heat", "").join();
        restored.load();
        assertEquals("", restored.folder(kind, "minecraft:smoking"));
    }

    @Test
    void readsNestedStationsAndButtonsAndKeepsThemTogetherAfterMovingAndSaving() throws Exception {
        var navigation = Files.createDirectories(directory.resolve("navigation"));
        var menu = navigation.resolve("workstations.yml");
        Files.writeString(menu, """
                tree:
                  - folder: 商店
                    icon: minecraft:barrel
                    name:
                      zh_CN: 商店
                      en_US: Shops
                    lore:
                      zh_CN:
                        - 浏览商店分类
                      en_US:
                        - Browse shop categories
                    children:
                      - folder: 箱子商店
                        icon: minecraft:chest
                        name:
                          zh_CN: 箱子商店
                          en_US: Chest Shops
                        lore:
                          zh_CN:
                            - 查看出售与收购
                          en_US:
                            - Browse offers and requests
                        children:
                          - id: quickshop_hikari:selling
                            cer-managed-by: shops.jar
                          - display:
                              material: minecraft:compass
                          - id: quickshop_hikari:buying
                  - id: minecraft:smelting
                """);
        var logger = Logger.getAnonymousLogger();
        var folders = new NavigationFolders(directory, NavigationPersistence.direct(logger), null, logger);
        var kind = NavigationFolders.Kind.WORKSTATION;
        folders.load();
        var language = new LanguageManager(directory,
                resource -> getClass().getClassLoader().getResourceAsStream(resource), logger);
        language.load("zh_CN");
        assertEquals("minecraft:chest", folders.icon(kind, "商店/箱子商店"));
        assertEquals("箱子商店", folders.label(kind, "商店/箱子商店", language.view("zh_CN")));
        assertEquals(List.of("查看出售与收购"), folders.lore(kind, "商店/箱子商店", language.view("zh_CN")));
        var config = new WorkstationConfig(directory, logger, folders);
        config.load();
        var button = ((WorkstationConfig.ButtonEntry) config.entries().get(1)).button();
        assertEquals("商店/箱子商店", folders.folder(kind, button.placement()));
        assertEquals("", folders.folder(kind, "minecraft:smelting"));
        assertEquals("shops.jar", ((WorkstationConfig.StationEntry) config.entries().getFirst()).managedBy());
        folders.moveFolder(kind, "商店/箱子商店", "市场", folders.revision()).join();
        assertEquals("市场/箱子商店", folders.folder(kind, button.placement()));
        assertEquals("minecraft:chest", folders.icon(kind, "市场/箱子商店"));
        config.sync(List.of("minecraft:smoking"));
        config.pendingWrites().join();
        folders.load();
        config.load();
        var restored = ((WorkstationConfig.ButtonEntry) config.entries().get(1)).button();
        assertEquals("市场/箱子商店", folders.folder(kind, restored.placement()));
        assertEquals("市场/箱子商店", folders.folder(kind, "quickshop_hikari:buying"));
        assertEquals("minecraft", folders.folder(kind, "minecraft:smoking"));
        assertEquals("", folders.folder(kind, "minecraft:smelting"));
        assertFalse(NavigationPersistence.readYaml(menu).contains("entries"));
        var tree = NavigationPersistence.readYaml(menu).getMapList("tree");
        var moved = (Map<?, ?>) tree.stream().filter(row -> row instanceof Map<?, ?> map
                && "市场".equals(map.get("folder"))).findFirst().orElseThrow();
        var children = (List<?>) moved.get("children");
        var movedChild = (Map<?, ?>) children.getFirst();
        assertEquals("minecraft:chest", movedChild.get("icon"));
        assertEquals(Map.of("zh_CN", "箱子商店", "en_US", "Chest Shops"), movedChild.get("name"));
        assertEquals(Map.of("zh_CN", List.of("查看出售与收购"),
                "en_US", List.of("Browse offers and requests")), movedChild.get("lore"));
    }

    @Test
    void queuedOrderChangesAndFolderMovesKeepEachOthersFields() throws Exception {
        var logger = Logger.getAnonymousLogger();
        var worker = new ArrayDeque<Runnable>();
        var persistence = new NavigationPersistence(logger, worker::add);
        var folders = new NavigationFolders(directory, persistence, null, logger);
        var kind = NavigationFolders.Kind.WORKSTATION;

        var entries = new YamlConfiguration();
        entries.set("tree", List.of(Map.of("id", "minecraft:smoking"), Map.of("id", "minecraft:smelting")));
        var initialWrite = folders.writeEntries(kind, List.of("minecraft:smoking", "minecraft:smelting"), ignored -> entries);
        var folderWrite = folders.moveFolder(kind, "minecraft", "cooking", folders.revision());
        var reordered = new YamlConfiguration();
        reordered.set("tree", List.of(Map.of("id", "minecraft:smelting"), Map.of("id", "minecraft:smoking")));
        var orderWrite = folders.writeEntries(kind, List.of("minecraft:smelting", "minecraft:smoking"), ignored -> reordered);
        var leafWrite = folders.move(kind, "minecraft:smoking", "cooking/minecraft", "");

        while (!worker.isEmpty()) worker.remove().run();
        for (var write : List.of(initialWrite, folderWrite, orderWrite, leafWrite)) write.join();
        var result = NavigationPersistence.readYaml(directory.resolve("navigation/workstations.yml"));
        assertEquals(List.of(Map.of("folder", "cooking", "children", List.of(
                Map.of("folder", "minecraft", "children", List.of(Map.of("id", "minecraft:smelting"))))),
                Map.of("id", "minecraft:smoking")), result.getMapList("tree"));
        folders.load();
        assertEquals("", folders.folder(kind, "minecraft:smoking"));
        assertEquals(List.of(Map.of("from", "minecraft", "to", "cooking/minecraft")),
                result.getMapList("folder-moves"));
    }
}
