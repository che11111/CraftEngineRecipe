package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.category.CategoryGraph;
import dev.che1s.craftenginerecipe.config.IntegrationSettings;
import net.momirealms.craftengine.core.plugin.gui.category.Category;
import net.momirealms.craftengine.core.util.Key;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManagementBrowserServiceTest {
    @Test
    void managementPageKeepsItsFixedControlsAcrossMenuStyles() {
        String[] structure = ManagementBrowserService.managementStructure();

        assertEquals(6, structure.length);
        assertEquals("<CCCCCCC>", structure[0]);
        assertEquals('<', structure[0].charAt(0));
        assertEquals('>', structure[0].charAt(8));
        for (int row = 1; row <= 4; row++) assertEquals("XXXXXXXXX", structure[row]);
        assertEquals('B', structure[5].charAt(0));
        assertEquals('L', structure[5].charAt(1));
        assertEquals('R', structure[5].charAt(2));
        assertEquals('J', structure[5].charAt(8));
    }

    @Test
    void orderingAStationOnlySelectsItsAdjacentSiblingInThatFolder() {
        var folders = List.of("slimefun", "minecraft", "slimefun/advanced", "minecraft", "slimefun");
        assertEquals(4, ManagementBrowserService.siblingIndex(folders, 0, 1, path -> path));
        assertEquals(0, ManagementBrowserService.siblingIndex(folders, 4, -1, path -> path));
        assertEquals(-1, ManagementBrowserService.siblingIndex(folders, 2, 1, path -> path));
    }

    @Test
    void newFolderAcceptsOneNamedLevel() {
        assertTrue(FolderMovePicker.validName("进阶合成"));
        for (String path : List.of("", ".", "..", "A/B", "A\nB")) {
            assertFalse(FolderMovePicker.validName(path), path);
        }
    }

    @Test
    void integrationChoiceCyclesForwardAndBackward() {
        assertEquals(IntegrationSettings.Mode.ASK,
                ManagementBrowserService.cycleIntegrationMode(
                        IntegrationSettings.Mode.ENABLED, false));
        assertEquals(IntegrationSettings.Mode.DISABLED,
                ManagementBrowserService.cycleIntegrationMode(
                        IntegrationSettings.Mode.ENABLED, true));
        assertEquals(IntegrationSettings.Mode.ENABLED,
                ManagementBrowserService.cycleIntegrationMode(
                        IntegrationSettings.Mode.DISABLED, false));
        assertEquals(IntegrationSettings.Mode.ASK,
                ManagementBrowserService.cycleIntegrationMode(
                        IntegrationSettings.Mode.DISABLED, true));
    }

    @Test
    void enteringDefaultAssetsShowsItsThreeCategoriesWithoutRepeatingTheContainer() {
        List<Category> categories = List.of(
                category("default:default", "#default:palm_tree", "#default:topaz", "#default:misc"),
                category("default:misc", "default:chinese_lantern"),
                category("default:palm_tree", "default:palm_log"),
                category("default:topaz", "default:topaz"));

        assertEquals(List.of("default:misc", "default:palm_tree", "default:topaz"),
                managedIds(categories, Set.of()));
    }

    @Test
    void parentWithItsOwnItemsKeepsAnEntryForManagingThoseItems() {
        List<Category> categories = List.of(
                category("default:default", "#default:misc", "default:topaz"),
                category("default:misc", "default:chinese_lantern"));

        assertEquals(ids(categories), managedIds(categories, Set.of()));
    }

    @Test
    void configuredContainerKeepsAnEntryForRemovingItsExistingHiddenRules() {
        List<Category> categories = List.of(
                category("default:default", "#default:misc"),
                category("default:misc", "default:chinese_lantern"));

        assertEquals(ids(categories), managedIds(categories, Set.of(Key.of("default:default"))));
        assertEquals(List.of("default:misc"),
                managedIds(categories, Set.of(Key.of("default:misc"))));
    }

    @Test
    void independentRootsAreNotMistakenForOneWrappingContainer() {
        List<Category> categories = List.of(
                category("default:first", "#default:misc"),
                category("default:misc", "default:chinese_lantern"),
                category("default:second", "default:topaz"));

        assertEquals(ids(categories), managedIds(categories, Set.of()));
    }

    @Test
    void missingChildReferencesKeepAllExistingManagementEntries() {
        List<Category> categories = List.of(
                category("default:default", "#default:misc", "#default:missing"),
                category("default:misc", "default:chinese_lantern"));

        assertEquals(ids(categories), managedIds(categories, Set.of()));
    }

    @Test
    void cyclicAndDisconnectedCategoriesKeepTheirManagementEntries() {
        List<List<Category>> graphs = List.of(
                List.of(category("default:default", "#default:default", "#default:misc"),
                        category("default:misc", "default:chinese_lantern")),
                List.of(category("default:default", "#default:first"),
                        category("default:first", "#default:second"),
                        category("default:second", "#default:first")),
                List.of(category("default:default", "#default:misc"),
                        category("default:misc", "default:chinese_lantern"),
                        category("default:first", "#default:second"),
                        category("default:second", "#default:first")));

        for (List<Category> categories : graphs) {
            assertEquals(ids(categories), managedIds(categories, Set.of()), ids(categories).toString());
        }
    }

    @Test
    void explicitlyConfiguredForeignCategoriesRemainAvailableAfterRemovingTheContainer() {
        List<Category> categories = List.of(
                category("default:default", "#default:misc"),
                category("default:misc", "default:chinese_lantern"),
                category("other:managed", "other:custom_item"));

        assertEquals(List.of("default:misc", "other:managed"),
                managedIds(categories, Set.of(Key.of("other:managed"))));
    }

    @Test
    void crossNamespaceChildrenDoNotCauseTheirParentEntryToDisappear() {
        List<Category> categories = List.of(
                category("default:default", "#default:misc", "#other:managed"),
                category("default:misc", "default:chinese_lantern"),
                category("other:managed", "other:custom_item"));

        assertEquals(ids(categories), managedIds(categories, Set.of(Key.of("other:managed"))));
    }

    private static List<String> managedIds(List<Category> categories, Set<Key> configured) {
        Map<Key, Category> graph = new LinkedHashMap<>();
        categories.forEach(category -> graph.put(category.id(), category));
        return ids(ManagementBrowserService.categoryManagementEntries(
                "default", categories, CategoryGraph.compile(graph), configured));
    }

    private static List<String> ids(List<Category> categories) {
        return categories.stream().map(category -> category.id().toString()).toList();
    }

    private static Category category(String id, String... members) {
        return new Category(Key.of(id), id, List.of(), Key.of("minecraft:book"),
                List.of(members), 0, false, context -> true);
    }
}
