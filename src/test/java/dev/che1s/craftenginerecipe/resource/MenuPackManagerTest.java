package dev.che1s.craftenginerecipe.resource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MenuPackManagerTest {
    @TempDir Path temporary;
    private static final List<String> AVAILABLE = List.of(
            "cer_menu_cute", "cer_menu_map", "cer_menu_rough");

    @Test
    void disabledBookRecipeStaysDisabledAcrossRepeatedReplenishmentAndCanBeEnabledAgain() throws Exception {
        Path jar = this.temporary.resolve("core.jar");
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar))) {
            for (String pack : MenuPackManager.selectedPacks(ResourcePackInstaller.REQUIRED_CORE_PACKS,
                    List.of("cer_menu_cute"), List.of())) {
                entry(output, "resources/" + pack + "/pack.yml", "namespace: " + pack + "\n");
            }
            entry(output, "resources/cer_menu_cute/menu/browse.yml", "Title: Example\n");
            entry(output, "resources/cer_recipe_book/configuration/recipes.yml",
                    "recipes: {'cer_recipe_book:crafting/recipe_book': {type: shaped}}\n");
        }
        Path local = this.temporary.resolve("local");
        Path target = this.temporary.resolve("CraftEngine/resources");
        MenuPackManager.InstallPlan disabled = new MenuPackManager.InstallPlan(1, jar, local, target,
                "CER", "1", List.of("cer_menu_cute"), "cer_menu_cute", List.of(), false);

        MenuPackManager.installFiles(disabled, () -> true, false);
        MenuPackManager.installFiles(disabled, () -> true, false);
        Path published = target.resolve("CraftEngineRecipe/subpacks/cer_recipe_book/configuration/recipes.yml");
        assertFalse(Files.exists(published));
        assertTrue(Files.isRegularFile(local.resolve("cer_recipe_book/configuration/recipes.yml")));

        MenuPackManager.InstallPlan enabled = new MenuPackManager.InstallPlan(2, jar, local, target,
                "CER", "1", List.of("cer_menu_cute"), "cer_menu_cute", List.of(), true);
        MenuPackManager.installFiles(enabled, () -> true, false);
        assertTrue(Files.isRegularFile(published));
    }

    @Test
    void disablingBookCraftingPreservesOtherRecipesInThePublishedFile() throws Exception {
        Path root = this.temporary.resolve("staging/subpacks");
        Path file = root.resolve("cer_recipe_book/configuration/recipes.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "recipes: {'cer_recipe_book:crafting/recipe_book': {}, 'owner:custom': {type: shaped}}\n");
        MenuPackManager.applyRecipeBookPolicy(root, false);
        var yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file.toFile());
        assertFalse(yaml.contains("recipes.cer_recipe_book:crafting/recipe_book"));
        assertTrue(yaml.contains("recipes.owner:custom"));
    }

    private static void entry(JarOutputStream jar, String name, String content) throws Exception {
        jar.putNextEntry(new JarEntry(name));
        jar.write(content.getBytes(StandardCharsets.UTF_8));
        jar.closeEntry();
    }

    @Test
    void managementToggleEnablesAndDisablesAvailablePacks() {
        MenuPackManager.ManagementToggle enabled = MenuPackManager.planManagementToggle(
                AVAILABLE, List.of("cer_menu_cute"), "map", "cer_menu_cute");
        assertTrue(enabled.turnedOn());
        assertEquals(List.of("cer_menu_cute", "cer_menu_map"), enabled.enabled());
        assertEquals("cer_menu_cute", enabled.defaultPack());

        MenuPackManager.ManagementToggle disabled = MenuPackManager.planManagementToggle(
                AVAILABLE, enabled.enabled(), "cer_menu_map", "cer_menu_cute");
        assertFalse(disabled.turnedOn());
        assertEquals(List.of("cer_menu_cute"), disabled.enabled());
        assertEquals("cer_menu_cute", disabled.defaultPack());
    }

    @Test
    void disablingTheDefaultChoosesAnotherEnabledPack() {
        MenuPackManager.ManagementToggle toggle = MenuPackManager.planManagementToggle(
                AVAILABLE,
                List.of("cer_menu_cute", "cer_menu_map", "cer_menu_rough"),
                "cer_menu_cute",
                "cer_menu_cute");

        assertEquals(List.of("cer_menu_map", "cer_menu_rough"), toggle.enabled());
        assertEquals("cer_menu_map", toggle.defaultPack());
    }

    @Test
    void lastEnabledPackCannotBeDisabledAndUnknownPacksAreRejected() {
        assertNull(MenuPackManager.planManagementToggle(
                AVAILABLE, List.of("cer_menu_cute"), "cer_menu_cute", "cer_menu_cute"));
        assertNull(MenuPackManager.planManagementToggle(
                AVAILABLE, List.of("cer_menu_cute"), "missing", "cer_menu_cute"));
    }
}
