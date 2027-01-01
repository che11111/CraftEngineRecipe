package dev.che1s.craftenginerecipe.recipe.io;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.QueryPolicy;
import dev.che1s.craftenginerecipe.recipe.ExternalRecipeSnapshot;
import dev.che1s.craftenginerecipe.recipe.RecipeEntry;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.LocalizedText;
import dev.che1s.craftenginerecipe.recipe.presentation.KaleidoscopePresentation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CustomRecipeLoaderTest {
    @TempDir Path dataFolder;

    @Test
    void exportedItemLoreAndWorkstationNamesRetainAllLanguagesAfterReload() throws Exception {
        RecipeItem input = new RecipeItem("minecraft", "minecraft:beef", null, "Default", List.of("Default lore"),
                Map.of("en", "Beef", "zh_CN", "牛肉", "*", "Fallback"),
                List.of(LocalizedText.of(Map.of("en", "Cook this", "zh_CN", "用于烹饪", "*", "Fallback lore"))));
        RecipeWorkstation station = new RecipeWorkstation("custom:station", RecipeItem.of("minecraft:crafting_table"),
                "Default station", LocalizedText.of(Map.of("en", "Kitchen", "zh_CN", "厨房")));
        DisplayRecipe source = new DisplayRecipe("custom:localized", station,
                new RecipeLayout(3, "Recipe", -1, -1, -1, -1, -1),
                List.of(new RecipeIngredient(List.of(input), 1, 10, RecipeIngredient.Role.INGREDIENT)),
                List.of(new RecipeResult(RecipeItem.of("minecraft:cooked_beef"), 1, 16, null)),
                List.of(), null, null);
        RecipeFileExporter.export(this.dataFolder.resolve("recipes"), "custom", List.of(source));

        DisplayRecipe loaded = this.loader().load().getFirst();
        RecipeItem loadedInput = loaded.ingredients().getFirst().choices().getFirst();
        assertEquals("牛肉", loadedInput.localizedName("zh_CN"));
        assertEquals("Beef", loadedInput.localizedName("en_US"));
        assertEquals(List.of("用于烹饪"), loadedInput.localizedLore("zh_CN"));
        assertEquals(List.of("Cook this"), loadedInput.localizedLore("en_US"));
        assertEquals("厨房", loaded.workstation().localizedName("zh_CN"));
        assertEquals("Kitchen", loaded.workstation().localizedName("en_US"));
    }

    @Test
    void absentDirectoryHasNoPhantomRecipes() throws Exception {
        assertEquals(List.of(), this.loader().load());
    }

    @Test
    void cultivationMenusKeepConfiguredSlots() throws Exception {
        String recipe = """
                Title: Cultivation
                Workstation:
                  id: minecraft:cultivation
                  icon: minecraft:farmland
                Layout:
                  - '         '
                  - '         '
                  - ' S B XY  '
                  - '     ZW  '
                  - '         '
                  - '         '
                Icons:
                  S: { Usage: ingredient, Display: { Material: minecraft:wheat_seeds } }
                  B: { Usage: decoration, Display: { Material: minecraft:farmland } }
                  X: { Usage: result, Display: { Material: minecraft:wheat } }
                  Y: { Usage: result, Display: { Material: minecraft:wheat_seeds } }
                  Z: { Usage: result, Display: { Material: minecraft:potato } }
                  W: { Usage: result, Display: { Material: minecraft:carrot } }
                Recipes:
                  minecraft_cultivation:wheat: {}
                  cultivation_default:flower: {}
                  minecraft_cultivation:custom_art: { Title: '<image:custom:field>' }
                """;
        this.write("cultivation.yml", recipe);
        List<DisplayRecipe> menus = this.loader().load();
        assertEquals(3, menus.size());
        for (DisplayRecipe menu : menus) {
            assertEquals(List.of(19, 21),
                    menu.ingredients().stream().map(RecipeIngredient::slot).toList());
            assertEquals(List.of(23, 24, 32, 33),
                    menu.results().stream().map(RecipeResult::slot).toList());
            assertEquals('S', menu.layout().symbolAt(menu.ingredients().getFirst().slot()));
        }
    }

    @Test
    void minecraftCultivationDirectoryIsLoaded() throws Exception {
        this.write("minecraft-cultivation/cultivation.yml",
                minimal("minecraft_cultivation:wheat"));

        List<DisplayRecipe> loaded = this.loader().load();

        assertEquals(List.of("minecraft_cultivation:wheat"),
                loaded.stream().map(DisplayRecipe::id).toList());
    }

    @Test
    void localizedItemNamesLoadAndResolveByPlayerLanguage() throws Exception {
        this.write("cultivation.yml", """
                recipes:
                  cultivation:wheat:
                    layout: {rows: 3}
                    workstation:
                      id: minecraft:cultivation
                      icon: minecraft:farmland
                    results:
                      - id: minecraft:wheat
                        slot: 16
                        name:
                          en_US: Wheat
                          zh_CN: 小麦
                          ja_JP: コムギ
                    ingredients:
                      - id: minecraft:wheat_seeds
                        name:
                          en_US: Wheat Seeds
                          zh_CN: 小麦种子
                        slot: 10
                """);

        DisplayRecipe recipe = this.loader().load().getFirst();
        RecipeItem result = recipe.results().getFirst().item();
        RecipeItem ingredient = recipe.ingredients().getFirst().choices().getFirst();

        assertEquals("小麦", result.localizedName("zh_CN"));
        assertEquals("コムギ", result.localizedName("ja-JP"));
        assertEquals("Wheat", result.localizedName("de_DE"));
        assertEquals("小麦种子", ingredient.localizedName("zh_CN"));
    }

    @Test
    void readsNestedFilesMultipleRecipesChoicesOutputsAndFileLocalTemplates() throws Exception {
        this.write("garden/stews.yaml", """
                layouts:
                  pot:
                    type: chest
                    rows: 3
                    title: '<gold>锅'
                recipes:
                  garden:stew_1:
                    layout: pot
                    workstation:
                      id: garden:pot
                      slot: 4
                      icon: minecraft:cauldron
                    results:
                      - id: garden:stew
                        amount: 3
                        slot: 16
                      - id: minecraft:bowl
                        slot: 15
                        note: '<gray>返回容器'
                    ingredients:
                      - choices:
                          - minecraft:carrot
                          - provider: craftengine
                            id: garden:cabbage
                        amount: 2
                        slot: 10
                      - item: minecraft:wooden_sword
                        role: tool
                        slot: 11
                    decorations:
                      - id: minecraft:clock
                        slot: 7
                    permission: garden.recipe
                    description: ['耗时 10 秒', '']
                  garden:stew_2:
                    layout:
                      template: pot
                      title: '<green>替代配方'
                    workstation:
                      id: garden:pot
                      icon: minecraft:cauldron
                    results:
                      - id: garden:stew
                    ingredients:
                      - id: minecraft:potato
                """);
        this.write("z.yml", minimal("garden:salad"));
        List<DisplayRecipe> loaded = this.loader().load();
        assertEquals(List.of("garden:stew_1", "garden:stew_2", "garden:salad"), loaded.stream().map(DisplayRecipe::id).toList());
        DisplayRecipe first = loaded.getFirst();
        assertEquals(2, first.results().size());
        assertEquals(3, first.results().getFirst().amount());
        assertEquals("garden:stew", first.results().getFirst().item().id());
        assertEquals(2, first.ingredients().getFirst().choices().size());
        assertEquals("craftengine", first.ingredients().getFirst().choices().getLast().provider());
        assertEquals(RecipeIngredient.Role.TOOL, first.ingredients().get(1).role());
        assertEquals(RecipeIngredient.Role.INFO, first.ingredients().get(2).role());
        assertEquals(22, first.layout().informationSlot());
        assertEquals("<green>替代配方", loaded.get(1).layout().title());
        assertEquals("garden.recipe", first.permission());
        assertEquals(List.of("耗时 10 秒", ""), first.description());
    }

    @Test
    void readsRecipesFromArbitrarilyDeepSubdirectories() throws Exception {
        this.write("111/222/333/abc.yml", minimal("deep:nested_recipe"));

        List<DisplayRecipe> loaded = this.loader().load();

        assertEquals(List.of("deep:nested_recipe"), loaded.stream().map(DisplayRecipe::id).toList());
    }

    @Test
    void readsTrMenuLikeTitleLayoutIconsDocumentsAndSharedWorkstationMetadata() throws Exception {
        this.write("farmersdelight/cooking_pot.yml", """
                Title: '<gold>农夫乐事 · 烹饪锅'
                Layout:
                  - '#########'
                  - '#A#####B#'
                  - '####T####'
                  - '####I####'
                Icons:
                  T:
                    Usage: button
                    Button: workstation
                    Display:
                      Material: farmersdelight:cooking_pot
                  I:
                    Usage: button
                    Button: information
                    Information: ['烹饪时间：10 秒']
                Workstation:
                  id: farmersdelight:cooking_pot
                  name: '<gold>烹饪锅'
                  icon:
                    Material: farmersdelight:cooking_pot
                Recipes:
                  farmersdelight:cooking_pot/soup:
                    Icons:
                      A:
                        Usage: ingredient
                        Amount: 2
                        Choices:
                          - Display:
                              Material: minecraft:carrot
                          - Display:
                              Material: minecraft:potato
                      B:
                        Display:
                          Material: farmersdelight:stew
                          Name: '<green>蔬菜炖汤'
                        Usage: result
                        Amount: 3
                        Note: '<gray>热食'
                """);

        DisplayRecipe recipe = this.loader().load().getFirst();

        assertEquals("farmersdelight:cooking_pot/soup", recipe.id());
        assertEquals("farmersdelight:cooking_pot", recipe.workstation().id());
        assertEquals(10, recipe.ingredients().getFirst().slot());
        assertEquals(2, recipe.ingredients().getFirst().choices().size());
        assertEquals(16, recipe.results().getFirst().slot());
        assertEquals(3, recipe.results().getFirst().amount());
        assertEquals(List.of("烹饪时间：10 秒"), recipe.description());
    }

    @Test
    void craftorithmAnvilKeepsTheDeclaredChestPage() throws Exception {
        this.write("craftorithm/anvil.yml", """
                Title: '<cer-lang:craftorithm:station.anvil>'
                Workstation: {id: minecraft:anvil, icon: minecraft:anvil}
                Layout: ['    A    ', '         ', '  F G H  ', '         ', '         ', 'C  DB   E']
                Icons:
                  A: {Usage: button, Button: workstation}
                  B: {Usage: button, Button: information}
                  C: {Usage: button, Button: previous}
                  D: {Usage: button, Button: back}
                  E: {Usage: button, Button: next}
                  F: {Usage: ingredient, Display: {Material: minecraft:chipped_anvil}}
                  G: {Usage: ingredient, Display: {Material: minecraft:iron_block}}
                  H: {Usage: result, Display: {Material: minecraft:anvil}}
                Recipes:
                  craftorithm:original: {Description: ['2 levels']}
                  craftorithm:explicit: {Options: {Page: chest}}
                  craftorithm:other_title: {Title: 'Custom anvil'}
                  craftorithm:moved:
                    Layout: ['    A    ', '         ', ' F  G H  ', '         ', '         ', 'C  DB   E']
                """);
        var recipes = new CustomRecipeLoader(dataFolder, Set.of("craftorithm"), ignored -> true).load();
        assertEquals(4, recipes.size());
        for (var recipe : recipes) {
            if (recipe.id().equals("craftorithm:original")) {
                assertNull(recipe.layout().page());
                assertEquals(List.of(20, 22), recipe.ingredients().stream().map(RecipeIngredient::slot).toList());
                assertEquals(24, recipe.results().getFirst().slot());
                assertEquals(List.of("2 levels"), recipe.description());
            } else {
                assertNull(recipe.layout().page(), recipe.id());
                assertEquals(49, recipe.layout().informationSlot());
            }
        }
    }

    @Test
    void optionsPageSelectsAnExistingNativeVanillaWindow() throws Exception {
        this.write("native/workbench.yml", """
                Options:
                  Page: crafting
                Layout:
                  - '         '
                Workstation:
                  id: minecraft:crafting
                  name: '原版·工作台'
                  icon:
                    Material: minecraft:crafting_table
                Recipes:
                  sample:wooden_sword:
                    Layout:
                      - ' a       '
                    Icons:
                      a:
                        Usage: ingredient
                        Display:
                          Material: minecraft:oak_planks
                      r:
                        Usage: result
                        Display:
                          Material: minecraft:wooden_sword
                """);

        DisplayRecipe recipe = this.loader().load().getFirst();

        assertEquals("crafting", recipe.layout().page());
        assertTrue(recipe.layout().nativeUi());
    }

    @Test
    void recipeLevelResultsRemainAvailableWhenAResultIconIsMissing() throws Exception {
        this.write("farmersdelight/broken_icon.yml", """
                Title: 'Keg'
                Layout:
                  - ' a       '
                Workstation:
                  id: farmersdelight:addon/brewinandchewin_keg
                  icon: minecraft:cauldron
                Recipes:
                  farmersdelight:addon/group/keg/bloody_mary:
                    Icons:
                      a:
                        Usage: ingredient
                        Amount: 1
                        Display:
                          Material: minecraft:carrot
                    Results:
                      - Slot: 8
                        Amount: 2
                        Display:
                          Material: minecraft:potion
                """);

        DisplayRecipe recipe = this.loader().load().getFirst();

        assertEquals(1, recipe.results().size());
        assertEquals("minecraft:potion", recipe.results().getFirst().item().id());
        assertEquals(8, recipe.results().getFirst().slot());
        assertEquals(2, recipe.results().getFirst().amount());
    }

    @Test
    void rejectsIconsWithoutUsage() throws Exception {
        this.write("farmersdelight/reserved_result.yml", """
                Title: 'Keg'
                Layout:
                  - 'I   P    '
                Workstation:
                  id: farmersdelight:addon/brewinandchewin_keg
                  icon: minecraft:cauldron
                Recipes:
                  farmersdelight:addon/group/keg/bloody_mary:
                    Icons:
                      I:
                        Display:
                          Material: minecraft:carrot
                        Ingredient:
                          Amount: 1
                      P:
                        Display:
                          Material: brewinandchewin:bloody_mary
                        Result:
                          Amount: 1
                """);

        var failure = assertThrows(IOException.class, () -> this.loader().load());
        assertTrue(failure.getMessage().contains(".icons.I.usage"), failure.getMessage());
    }

    @Test
    void roleSchemaTreatsC_P_AndHashOnlyAsLayoutIdentifiers() throws Exception {
        this.write("farmersdelight/role_identifiers.yml", """
                Title: 'Identifiers'
                Layout:
                  - 'CP#      '
                Workstation:
                  id: farmersdelight:addon/example
                  icon: minecraft:cauldron
                Recipes:
                  farmersdelight:addon/example/recipe:
                    Icons:
                      C:
                        Usage: ingredient
                        Amount: 1
                        Display:
                          Material: minecraft:carrot
                      P:
                        Usage: result
                        Amount: 1
                        Display:
                          Material: farmersdelight:stew
                      '#':
                        Usage: decoration
                        Amount: 1
                        Choices:
                          - Display:
                              Material: minecraft:brown_mushroom
                          - Display:
                              Material: minecraft:red_mushroom
                """);

        DisplayRecipe recipe = this.loader().load().getFirst();

        assertEquals(0, recipe.ingredients().getFirst().slot());
        assertEquals(1, recipe.results().getFirst().slot());
        assertEquals(2, recipe.ingredients().getLast().slot());
        assertEquals(RecipeIngredient.Role.INFO, recipe.ingredients().getLast().role());
        assertEquals(2, recipe.ingredients().getLast().choices().size());
        assertEquals(-1, recipe.layout().previousSlot());
    }

    @Test
    void kaleidoscopeRecipesKeepUnspecifiedCoordinatesAndNotes() throws Exception {
        this.write("kaleidoscope/layout.yml", """
                Title: 'KC'
                Layout:
                  - '         '
                  - '         '
                  - '         '
                  - '         '
                  - '         '
                  - '         '
                Workstation:
                  id: kc:pot
                  icon: minecraft:cauldron
                Recipes:
                  kc:flex/pot/example:
                    Icons:
                      A:
                        Usage: ingredient
                        Display:
                          Material: minecraft:carrot
                      B:
                        Usage: ingredient
                        Display:
                          Material: minecraft:potato
                      C:
                        Usage: result
                        Display:
                          Material: minecraft:baked_potato
                """);

        DisplayRecipe recipe = this.loader().load().getFirst();

        assertEquals(List.of(-1, -1), recipe.ingredients().stream().map(RecipeIngredient::slot).toList());
        assertEquals(-1, recipe.results().getFirst().slot());
        assertTrue(recipe.description().isEmpty());
    }

    @Test
    void farmersDelightSpecialStationUsesConfiguredIcon() throws Exception {
        this.write("farmersdelight/special_icon.yml", """
                Title: 'Special'
                Layout:
                  - 'A       B'
                Workstation:
                  id: farmersdelight:special
                  name: 'Special Recipes'
                  icon: minecraft:apple
                Recipes:
                  farmersdelight:special/example:
                    Icons:
                      A:
                        Usage: decoration
                        Display:
                          Material: minecraft:paper
                      B:
                        Usage: result
                        Display:
                          Material: farmersdelight:tomato
                """);

        DisplayRecipe recipe = this.loader().load().getFirst();

        assertEquals("minecraft:apple", recipe.workstation().icon().id());
        assertEquals("Special Recipes", recipe.workstation().name());
    }

    @Test
    void wildPlantDescriptionKeepsConfiguredIconAndSlots() throws Exception {
        this.write("farmersdelight/wild_description.yml", """
                Title: 'Special'
                Layout:
                  - '    A    '
                  - '         '
                  - '         '
                Workstation:
                  id: farmersdelight:special
                  icon: farmersdelight:rich_soil
                Recipes:
                  farmersdelight:special/default/wild_cabbages:
                    Description:
                      - 说明条目；不代表可执行的合成配方
                    Icons:
                      A:
                        Usage: decoration
                        Display:
                          Material: minecraft:paper
                          Name: 野生卷心菜通常可以在海滩沿岸找到。
                      B:
                        Usage: result
                        Display:
                          Material: farmersdelight:wild_cabbages
                """);

        DisplayRecipe recipe = this.loader().load().getFirst();

        assertEquals(4, recipe.ingredients().getFirst().slot());
        assertEquals("minecraft:paper", recipe.ingredients().getFirst().choices().getFirst().id());
        assertEquals(-1, recipe.results().getFirst().slot());
    }

    @Test
    void kegKeepsOnlyConfiguredDecorations() throws Exception {
        this.write("farmersdelight/old_keg.yml", """
                Title: 'Keg'
                Layout:
                  - 'A   B   C'
                  - '        D'
                  - '         '
                  - '         '
                  - '         '
                  - '         '
                Workstation:
                  id: farmersdelight:addon/brewinandchewin_keg
                  icon: brewinandchewin:keg
                Recipes:
                  farmersdelight:addon/group/keg/example:
                    Icons:
                      A:
                        Usage: ingredient
                        Display:
                          Material: minecraft:carrot
                      B:
                        Usage: decoration
                        Display:
                          Material: minecraft:hopper
                          Name: 填入材料
                      C:
                        Usage: decoration
                        Display:
                          Material: brewinandchewin:gui_bubble
                      D:
                        Usage: result
                        Display:
                          Material: brewinandchewin:beer
                """);

        DisplayRecipe recipe = this.loader().load().getFirst();

        assertEquals(List.of("minecraft:carrot", "minecraft:hopper", "brewinandchewin:gui_bubble"),
                recipe.ingredients().stream().map(ingredient -> ingredient.choices().getFirst().id()).toList());
    }

    @Test
    void skilletFlamePreservesDeferredCookingArgumentsAndLocalizedText() throws Exception {
        this.write("farmersdelight/skillet_lore.yml", """
                Title: 'Skillet'
                Layout:
                  - 'A       B'
                Workstation:
                  id: farmersdelight:skillet
                  icon: farmersdelight:skillet
                Recipes:
                  farmersdelight:skillet/example:
                    Description:
                      - '<cer-lang:farmersdelight:skillet.note:eyJ0aWNrcyI6IjQzMiIsImV4cGVyaWVuY2UiOiIwLjM1In0>'
                    Icons:
                      A:
                        Usage: ingredient
                        Display:
                          Material: minecraft:beef
                      B:
                        Usage: decoration
                        Display:
                          Material: internal:cooking_info
                          Name: '<cer-lang:farmersdelight:flame.name>'
                          Lore:
                            - '<cer-lang:farmersdelight:flame.time:eyJ0aWNrcyI6IjQzMiJ9>'
                            - '<cer-lang:farmersdelight:flame.experience:eyJleHBlcmllbmNlIjoiMC4zNSJ9>'
                      C:
                        Usage: result
                        Display:
                          Material: minecraft:cooked_beef
                """);

        DisplayRecipe recipe = this.loader().load().getFirst();
        RecipeItem flame = recipe.ingredients().stream()
                .filter(ingredient -> ingredient.choices().stream()
                        .anyMatch(item -> item.id().equals("internal:cooking_info")))
                .findFirst().orElseThrow().choices().getFirst();

        assertEquals("<cer-lang:farmersdelight:flame.name>", flame.name());
        assertEquals(List.of(
                "<cer-lang:farmersdelight:flame.time:eyJ0aWNrcyI6IjQzMiJ9>",
                "<cer-lang:farmersdelight:flame.experience:eyJleHBlcmllbmNlIjoiMC4zNSJ9>"), flame.lore());
    }

    @Test
    void exportedSpecialDescriptionSlotUsesAirMaterial() throws Exception {
        RecipeLayout layout = new RecipeLayout(3, "<white>Special", -1, -1, -1, -1, -1,
                List.of("    A    ", "         ", "         "), true);
        DisplayRecipe source = new DisplayRecipe("farmersdelight:special/default/wild_cabbages",
                new RecipeWorkstation("farmersdelight:special",
                        RecipeItem.of("farmersdelight:rich_soil"), "Special"),
                layout,
                List.of(new RecipeIngredient(List.of(new RecipeItem("minecraft", "minecraft:paper", null,
                        "Wild Cabbage", List.of("Beach"))), 1, 4, RecipeIngredient.Role.INFO)),
                List.of(new RecipeResult(RecipeItem.of("farmersdelight:wild_cabbages"), 1, 16, "Description")),
                List.of("说明条目；不代表可执行的合成配方"), null, null);

        RecipeFileExporter.export(this.dataFolder.resolve("recipes"), "farmersdelight", List.of(source));

        String yaml = Files.readString(this.dataFolder.resolve(
                "recipes/farmersdelight/special.yml"));
        assertTrue(yaml.contains("Material: cer-item:minecraft/minecraft:air"));
        assertFalse(yaml.contains("Material: cer-item:minecraft/minecraft:paper"));
        assertFalse(yaml.contains("Item-Model:"));
    }

    @Test
    void ignoresDefaultItemModelsWrittenByOlderExports() throws Exception {
        this.write("farmersdelight/item_model.yml", """
                Title: 'Test'
                Layout:
                  - 'A       B'
                Workstation:
                  id: farmersdelight:test
                  icon: minecraft:cauldron
                Recipes:
                  farmersdelight:test/example:
                    Icons:
                      A:
                        Usage: ingredient
                        Display:
                          Material: farmersdelight:tomato
                          Item-Model: minecraft:apple
                      B:
                        Usage: result
                        Display:
                          Material: farmersdelight:stew
                          Item-Model: minecraft:cooked_beef
                """);

        DisplayRecipe recipe = this.loader().load().getFirst();

        assertNull(recipe.ingredients().getFirst().choices().getFirst().icon());
        assertNull(recipe.results().getFirst().item().icon());
    }

    @Test
    void exportedJsonTitlesRoundTripThroughTitleData() throws Exception {
        String rawTitle = RecipeLayout.jsonTitle(net.kyori.adventure.text.Component.text("shifted title"));
        RecipeLayout layout = new RecipeLayout(1, rawTitle, -1, -1, -1, -1, -1, List.of(), true);
        DisplayRecipe source = new DisplayRecipe("farmersdelight:addon/example/recipe",
                new RecipeWorkstation("farmersdelight:addon/example",
                        RecipeItem.of("minecraft:cauldron"), "Example"),
                layout,
                List.of(new RecipeIngredient(List.of(RecipeItem.of("minecraft:carrot")), 1, 0,
                        RecipeIngredient.Role.INGREDIENT)),
                List.of(new RecipeResult(RecipeItem.of("minecraft:baked_potato"), 1, 1, null)),
                List.of(), null, null);

        RecipeFileExporter.export(this.dataFolder.resolve("recipes"), "farmersdelight", List.of(source));

        assertTrue(Files.readString(this.dataFolder.resolve("recipes/farmersdelight/addon_example.yml"))
                .contains("Title-Data:"));
        assertEquals(rawTitle, this.loader().load().getFirst().layout().title());
    }

    @Test
    void fakeFarmersDelightButtonExportsAsAirWithOnlyItsItemModel() throws Exception {
        RecipeLayout layout = RecipeLayout.nativeUi(null);
        DisplayRecipe source = new DisplayRecipe("farmersdelight:test/fake_button",
                new RecipeWorkstation("test:station", RecipeItem.of("minecraft:crafting_table"), "Station"),
                layout,
                List.of(new RecipeIngredient(List.of(
                        new RecipeItem("cer_fd_gui", "minecraft:air", null, null, null)),
                        1, 18, RecipeIngredient.Role.INFO)),
                List.of(new RecipeResult(RecipeItem.of("minecraft:stone"), 1, 26, null)),
                List.of(), null, null);

        RecipeFileExporter.export(this.dataFolder.resolve("recipes"), "farmersdelight", List.of(source));

        String yaml = Files.readString(this.dataFolder.resolve(
                "recipes/farmersdelight/station.yml"));
        assertTrue(yaml.contains("Material: cer-item:cer_fd_gui/minecraft:air"));
        assertTrue(yaml.contains("Item-Model: cer_fd_gui:fake_button"));
        assertTrue(yaml.contains("Hide-Tooltip: true"));
        assertFalse(yaml.contains("Name:"));
        assertFalse(yaml.contains("Lore:"));
    }

    @Test
    void kaleidoscopeInformationMarkersSurviveFileExportAndReload() throws Exception {
        RecipeLayout layout = RecipeLayout.patterned(List.of(
                "     AAAA",
                "     AAAA",
                "     AAAA",
                "         ",
                "     BBBB",
                "     BBBB"), null);
        RecipeItem marker = RecipeItem.of(KaleidoscopePresentation.INFORMATION_PROVIDER, "minecraft:paper");
        DisplayRecipe source = new DisplayRecipe("kc:flex/pot/test/information",
                new RecipeWorkstation("kc:pot", RecipeItem.of("kaleidoscopecookery:pot"), "森罗物语·炒锅"),
                layout,
                List.of(
                        new RecipeIngredient(List.of(RecipeItem.of("minecraft:beef")), 1, 5,
                                RecipeIngredient.Role.INGREDIENT),
                        new RecipeIngredient(List.of(marker), 1, KaleidoscopePresentation.INFORMATION_SLOT_LEFT,
                                RecipeIngredient.Role.INFO),
                        new RecipeIngredient(List.of(marker), 1, KaleidoscopePresentation.INFORMATION_SLOT_RIGHT,
                                RecipeIngredient.Role.INFO)),
                List.of(new RecipeResult(RecipeItem.of("test:dish"), 1, 41, null)),
                List.of("通用配方备注"), null, null);

        RecipeFileExporter.export(this.dataFolder.resolve("recipes"), "kaleidoscope", List.of(source));
        DisplayRecipe loaded = this.loader().load().getFirst();

        assertEquals(List.of(33, 34), loaded.ingredients().stream()
                .filter(ingredient -> KaleidoscopePresentation.isInformationIngredient(loaded.id(), ingredient))
                .map(RecipeIngredient::slot).toList());
        assertTrue(loaded.description().contains("通用配方备注"));
    }

    @Test
    void generatorCommentsDoNotAlterStockpotContents() throws Exception {
        String recipe = """
                Title: Stockpot
                Layout:
                  - '     A   '
                  - '         '
                  - '         '
                  - '         '
                  - '     B   '
                  - '         '
                Workstation:
                  id: kc:stockpot
                  icon: minecraft:cauldron
                Recipes:
                  kc:fd-stockpot/test/cider:
                    Description: ['Cook for 10 s']
                    Icons:
                      A: {Usage: ingredient, Display: {Material: 'minecraft:apple'}}
                      B: {Usage: result, Display: {Material: 'minecraft:honey_bottle'}}
                """;
        String oldHeader = "# Generated once from farmersdelight. After generation CER reads this file directly.\n";
        this.write("farmersdelight/stockpot.yml", oldHeader + recipe);
        var withHeader = this.loader().load().getFirst();
        assertEquals(1, withHeader.ingredients().size());
        assertEquals(List.of("Cook for 10 s"), withHeader.description());

        this.write("farmersdelight/stockpot.yml", recipe);
        assertEquals(withHeader, this.loader().load().getFirst());
        String occupied = recipe.replace("- '         '\n  - '     B", "- '      C  '\n  - '     B")
                + "      C: {Usage: decoration, Display: {Material: 'minecraft:diamond'}}\n";
        this.write("farmersdelight/stockpot.yml", oldHeader + occupied);
        var edited = this.loader().load().getFirst();
        assertEquals(List.of("minecraft:apple", "minecraft:diamond"), edited.ingredients().stream()
                .map(i -> i.choices().getFirst().id()).toList());
    }

    @Test
    void exportedWorkstationDocumentsRoundTripThroughTheLoader() throws Exception {
        RecipeLayout layout = new RecipeLayout(3, "<gold>锅", 22, 21, -1, 18, -1,
                List.of("#########", "#A#####B#", "R##IT####"), false);
        DisplayRecipe source = new DisplayRecipe("farmersdelight:cooking_pot/soup",
                new RecipeWorkstation("farmersdelight:cooking_pot",
                        RecipeItem.of("minecraft:cauldron"), "烹饪锅"),
                layout,
                List.of(new RecipeIngredient(List.of(RecipeItem.of("minecraft:carrot")), 2, 10,
                                RecipeIngredient.Role.INGREDIENT),
                        new RecipeIngredient(List.of(RecipeItem.of("minecraft:hopper")), 1, 11,
                                RecipeIngredient.Role.INFO),
                        new RecipeIngredient(List.of(RecipeItem.of("minecraft:stick")), 1, 12,
                                RecipeIngredient.Role.TOOL)),
                List.of(new RecipeResult(RecipeItem.of("farmersdelight:stew"), 3, 16, "<gray>热食")),
                List.of("烹饪时间：10 秒"), "recipes.view", null);
        DisplayRecipe second = new DisplayRecipe("farmersdelight:cooking_pot/porridge", source.workstation(), layout,
                List.of(new RecipeIngredient(List.of(RecipeItem.of("minecraft:wheat")), 1, 10,
                        RecipeIngredient.Role.INGREDIENT)),
                List.of(new RecipeResult(RecipeItem.of("farmersdelight:porridge"), 1, 16, null)),
                List.of(), null, null);

        RecipeFileExporter.Result result = RecipeFileExporter.export(
                this.dataFolder.resolve("recipes"), "farmersdelight", List.of(source, second));

        assertTrue(result.installed());
        assertEquals(1, result.files());
        assertEquals(2, result.recipes());
        Path exported = this.dataFolder.resolve("recipes/farmersdelight/cooking_pot.yml");
        assertTrue(Files.exists(exported));
        String exportedText = Files.readString(exported);
        assertFalse(exportedText.contains("gray_stained_glass_pane"));
        assertTrue(exportedText.contains("Usage: decoration"));
        assertTrue(exportedText.contains("Usage: ingredient"));
        assertTrue(exportedText.contains("Usage: result"));
        assertTrue(exportedText.contains("Usage: button"));
        assertTrue(exportedText.contains("Button: back"));
        assertFalse(exportedText.contains("Ingredient:"));
        assertFalse(exportedText.contains("Result:"));
        assertFalse(exportedText.contains("Item-Model:"));
        List<DisplayRecipe> documents = this.loader().load();
        assertEquals(2, documents.size());
        DisplayRecipe loaded = documents.stream().filter(recipe -> recipe.id().equals(source.id())).findFirst().orElseThrow();
        assertEquals(source.id(), loaded.id());
        assertEquals(10, loaded.ingredients().getFirst().slot());
        assertEquals(16, loaded.results().getFirst().slot());
        assertEquals(22, loaded.layout().workstationSlot());
        assertEquals(21, loaded.layout().informationSlot());
        assertEquals(18, loaded.layout().backSlot());
        assertTrue(loaded.ingredients().stream().anyMatch(ingredient ->
                ingredient.role() == RecipeIngredient.Role.INFO && ingredient.slot() == 11));
        assertTrue(loaded.ingredients().stream().anyMatch(ingredient ->
                ingredient.role() == RecipeIngredient.Role.TOOL && ingredient.slot() == 12));
        assertEquals("recipes.view", loaded.permission());
    }

    @Test
    void preservesUnspecifiedMetadataAndExplicitEmptyOverrides() throws Exception {
        this.write("metadata.yml", minimal("garden:stew").replace("- id: minecraft:carrot", """
                - choices:
                          - id: minecraft:carrot
                          - id: garden:cabbage
                            lore: ['source override']
                        name: ''
                        lore: []"""));
        DisplayRecipe recipe = this.loader().load().getFirst();
        assertNull(recipe.results().getFirst().item().name());
        assertNull(recipe.results().getFirst().item().lore());
        assertEquals("", recipe.ingredients().getFirst().choices().getFirst().name());
        assertEquals(List.of(), recipe.ingredients().getFirst().choices().getLast().lore());
    }

    @Test
    void ignoresExamplesAndDisabledDefinitionsEvenWithUnfinishedRecipeBodies() throws Exception {
        this.write("recipes-example.yml", "invalid: [ yaml");
        this.write("example.yml", "invalid: [ yaml");
        this.write("examples/broken.yaml", "invalid: [ yaml");
        this.write("off.yml", "enabled: false\nrecipes: not_finished\n");
        this.write("entries.yml", "recipes:\n  garden:later:\n    enabled: false\n");
        assertEquals(List.of(), this.loader().load());
    }

    @Test
    void rejectsDuplicateIdsAcrossFilesWithoutReturningAPartialSet() throws Exception {
        this.write("a.yml", minimal("garden:stew"));
        Path second = this.write("nested/b.yml", minimal("garden:stew"));
        IOException error = assertThrows(IOException.class, () -> this.loader().load());
        assertTrue(error.getMessage().contains(second.toString()));
        assertTrue(error.getMessage().contains("recipes.garden:stew"));
        assertTrue(error.getMessage().contains("duplicate recipe id"));
    }

    @Test
    void reportsFileAndPreciseQuantityPath() throws Exception {
        Path file = this.write("nested/bad.yml", minimal("garden:stew").replace("amount: 2", "amount: 0"));
        IOException error = assertThrows(IOException.class, () -> this.loader().load());
        assertTrue(error.getMessage().contains(file.toString()));
        assertTrue(error.getMessage().contains("recipes.garden:stew.ingredients[0].amount"));
    }

    @Test
    void rejectsFractionalCountsOutOfBoundsAndReservedSlots() throws Exception {
        Path file = this.write("bad.yml", minimal("garden:stew").replace("amount: 2", "amount: 1.5"));
        assertTrue(assertThrows(IOException.class, () -> this.loader().load()).getMessage().contains("expected an integer"));
        Files.writeString(file, minimal("garden:stew").replace("slot: 10", "slot: 27"));
        assertTrue(assertThrows(IOException.class, () -> this.loader().load()).getMessage().contains("ingredients[0].slot"));
        Files.writeString(file, minimal("garden:stew").replace("slot: 10", "slot: 21"));
        assertTrue(assertThrows(IOException.class, () -> this.loader().load()).getMessage().contains("overlaps"));
    }

    @Test
    void rejectsUnknownTemplatesTypesFieldsAndDuplicateYamlKeys() throws Exception {
        Path file = this.write("bad.yml", minimal("garden:stew").replace("layout: {rows: 3}", "layout: nonexistent"));
        assertTrue(assertThrows(IOException.class, () -> this.loader().load()).getMessage().contains("layout.template"));
        Files.writeString(file, minimal("garden:stew").replace("layout: {rows: 3}", "layout: {type: furnace}"));
        assertTrue(assertThrows(IOException.class, () -> this.loader().load()).getMessage().contains("layout.type"));
        Files.writeString(file, minimal("garden:stew").replace("amount: 2", "ammount: 2"));
        assertTrue(assertThrows(IOException.class, () -> this.loader().load()).getMessage().contains("ingredients[0].ammount"));
        Files.writeString(file, "recipes: {}\nrecipes: {}\n");
        assertTrue(assertThrows(IOException.class, () -> this.loader().load()).getMessage().contains("invalid YAML"));
    }

    @Test
    void reportsSyntaxErrorsAndRequiresAnOutput() throws Exception {
        Path file = this.write("bad.yml", "recipes: [broken");
        assertTrue(assertThrows(IOException.class, () -> this.loader().load()).getMessage().contains(file.toString()));
        Files.writeString(file, minimal("garden:stew").replace("results:\n      - id: garden:stew\n        slot: 16", "results: []"));
        assertTrue(assertThrows(IOException.class, () -> this.loader().load()).getMessage().contains("results: at least one result"));
    }

    @Test
    void bundledExampleIsDisabledAndValidWhenRenamed() throws Exception {
        try (var input = getClass().getResourceAsStream("/example/recipes/recipes-example.yml")) {
            assertNotNull(input);
            this.write("renamed.yml", new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
        assertEquals(List.of(), this.loader().load());
        Path file = this.dataFolder.resolve("recipes/renamed.yml");
        Files.writeString(file, Files.readString(file).replace("enabled: false", "enabled: true"));
        assertEquals(1, this.loader().load().size());
    }

    @Test
    void disabledIntegrationDirectoriesAreNotIndexed() throws Exception {
        this.write("farmersdelight/cooking.yml", minimal("farmersdelight:cooking"));
        this.write("kaleidoscope/cooking.yml", minimal("kaleidoscope:cooking"));
        this.write("customcrops/crops.yml", minimal("customcrops:pot"));

        List<DisplayRecipe> loaded = new CustomRecipeLoader(this.dataFolder,
                () -> true, source -> source.equals("customcrops")).load();

        assertEquals(List.of("customcrops:pot"),
                loaded.stream().map(DisplayRecipe::id).toList());
    }

    @Test
    void dynamicallyManagedThirdPartyDirectoriesAlsoRespectDisabledState() throws Exception {
        this.write("private-output/recipes.yml", minimal("private:recipe"));
        this.write("manual/recipes.yml", minimal("manual:recipe"));

        List<DisplayRecipe> loaded = new CustomRecipeLoader(this.dataFolder,
                Set.of("private-output"), source -> false).load();

        assertEquals(List.of("manual:recipe"),
                loaded.stream().map(DisplayRecipe::id).toList());
    }

    @Test
    void preparedDocumentsCanBeBuiltAfterAStandaloneYamlPass() throws Exception {
        this.write("first.yml", minimal("garden:first"));
        this.write("nested/second.yml", minimal("garden:second"));
        CustomRecipeLoader loader = this.loader();

        CustomRecipeLoader.PreparedDocuments prepared = loader.readDocuments();
        List<DisplayRecipe> loaded = loader.build(prepared);

        assertEquals(2, prepared.documents().size());
        assertEquals(List.of("garden:first", "garden:second"),
                loaded.stream().map(DisplayRecipe::id).toList());
    }

    @Test
    void incrementalReadReusesUnchangedDocumentsAndReplacesChangedOnes() throws Exception {
        this.write("first.yml", minimal("garden:first"));
        this.write("second.yml", minimal("garden:second"));
        CustomRecipeLoader loader = this.loader();
        CustomRecipeLoader.PreparedDocuments previous = loader.readDocuments();

        this.write("second.yml", minimal("garden:changed"));
        CustomRecipeLoader.PreparedDocuments current =
                loader.readDocuments(Set.of("second.yml"), previous);

        assertSame(previous.documents().getFirst(), current.documents().getFirst());
        assertNotSame(previous.documents().get(1), current.documents().get(1));
        assertEquals(List.of("garden:first", "garden:changed"),
                loader.build(current).stream().map(DisplayRecipe::id).toList());
    }

    @Test
    void wildcardItemAliasesUseExactThenMostSpecificRules() throws Exception {
        RecipeItem ordinary = RecipeItem.of("legacy", "legacy:ordinary");
        RecipeItem rare = RecipeItem.of("legacy", "legacy:rare_catch");
        RecipeItem exact = RecipeItem.of("legacy", "legacy:exact_catch");
        var page = new DisplayRecipe("legacy:page", new RecipeWorkstation("legacy:station",
                RecipeItem.of("minecraft:crafting_table"), null), RecipeLayout.defaults(), List.of(),
                List.of(new dev.che1s.craftenginerecipe.api.RecipeResult(ordinary, 1, 16, null),
                        new dev.che1s.craftenginerecipe.api.RecipeResult(rare, 1, 25, null),
                        new dev.che1s.craftenginerecipe.api.RecipeResult(exact, 1, 34, null)),
                List.of(), null, null);
        RecipeFileExporter.export(this.dataFolder.resolve("recipes"), "legacy", List.of(page));
        this.write("aliases.yml", """
                item-aliases:
                  'cer-item:legacy/legacy:*': 'cer-item:minecraft/minecraft:*'
                  'cer-item:legacy/legacy:rare_*': 'cer-item:minecraft/minecraft:diamond'
                  'cer-item:legacy/legacy:exact_catch': 'cer-item:minecraft/minecraft:emerald'
                """);

        var cursor = this.loader().beginBuild(this.loader().readDocuments());
        while (!cursor.complete()) cursor.advance(32, Long.MAX_VALUE);

        var loaded = cursor.recipes().getFirst();
        assertEquals(List.of("minecraft:ordinary", "minecraft:diamond", "minecraft:emerald"),
                loaded.results().stream().map(result -> result.item().id()).toList());
        assertEquals(RecipeItem.of("minecraft:diamond"), cursor.itemAliasMappings()
                .resolve(RecipeItem.of("legacy", "legacy:rare_catch")));
    }

    @Test
    void rejectsRetiredItemAddressInAliasDocument() throws Exception {
        this.write("aliases.yml", "item-aliases:\n  'cer:custom/item': 'cer-item:minecraft/minecraft:diamond'\n");
        var error = assertThrows(IOException.class, () -> this.loader().readDocuments());
        assertTrue(error.getMessage().contains("item-aliases.cer:custom/item"), error.getMessage());
    }

    @Test
    void wildcardItemAliasesRejectEqualPriorityOverlapAndCycles() throws Exception {
        this.write("conflicts.yml", """
                item-aliases:
                  'cer-item:legacy/legacy:*_a': 'cer-item:minecraft/minecraft:diamond'
                  'cer-item:legacy/legacy:x_*': 'cer-item:minecraft/minecraft:emerald'
                """);
        IOException conflict = assertThrows(IOException.class, () -> this.loader().readDocuments());
        assertTrue(conflict.getMessage().contains("equal priority"));

        Files.delete(this.dataFolder.resolve("recipes/conflicts.yml"));
        this.write("cycles.yml", """
                item-aliases:
                  'cer-item:legacy/legacy:*': 'cer-item:other/other:*'
                  'cer-item:other/other:*': 'cer-item:legacy/legacy:*'
                """);
        IOException cycle = assertThrows(IOException.class, () -> this.loader().readDocuments());
        assertTrue(cycle.getMessage().contains("cycle"));
    }

    @Test
    void patternsRespectProviderBoundaryAndRejectDifferentCapturesForOneTarget() {
        var mappings = ItemAliasMappings.builder()
                .add("cer-item:*/loot:*", "cer-item:minecraft/minecraft:diamond").build();
        assertEquals("cer-item:minecraft/minecraft:diamond", mappings.resolveAddress("cer-item:thirdparty/loot:fish"));
        assertEquals("cer-item:thirdparty/folder/loot:fish",
                mappings.resolveAddress("cer-item:thirdparty/folder/loot:fish"));

        var rules = ItemAliasMappings.builder().add("cer-item:legacy/legacy:x*", "cer-item:new/new:*");
        assertThrows(IllegalArgumentException.class, () -> rules.add("cer-item:legacy/legacy:*x", "cer-item:new/new:*"));
        var sameFixedTarget = ItemAliasMappings.builder()
                .add("cer-item:legacy/legacy:x*", "cer-item:new/new:common")
                .add("cer-item:legacy/legacy:*x", "cer-item:new/new:common").build();
        assertEquals("cer-item:new/new:common", sameFixedTarget.resolveAddress("cer-item:legacy/legacy:xax"));
    }

    @Test
    void indexesApiAndYamlRecipesUnderBothSlimefunAndCraftEngineInventoryAliases() throws Exception {
        this.write("aliases.yml", """
                item-aliases:
                  'cer-item:slimefun/slimefun:legacy_*': 'cer-item:minecraft/minecraft:*'
                  'cer-item:craftengine/garden:stew': 'cer-item:minecraft/minecraft:diamond'
                """);
        this.write("source.yml", minimal("kitchen:recipe"));
        var loader = this.loader();
        var cursor = loader.beginBuild(loader.readDocuments());
        while (!cursor.complete()) cursor.advance(32, Long.MAX_VALUE);
        var aliases = cursor.itemAliasMappings();

        RecipeItem sf = new RecipeItem("slimefun", "slimefun:legacy_diamond", null, "Legacy catch",
                List.of("old lore"), Map.of("zh_CN", "旧鱼获"), List.of());
        var recipeOnly = new QueryPolicy(true, false);
        RecipeItem ce = RecipeItem.of("garden:stew");
        var input = new RecipeIngredient(List.of(sf, ce), 3, 10, RecipeIngredient.Role.TOOL, recipeOnly);
        var result = new RecipeResult(sf, 2, 16, "note", player -> List.of(), QueryPolicy.NONE);
        var station = new RecipeWorkstation("garden:press", ce, "Press", null, sf, recipeOnly);
        var original = new DisplayRecipe("cer_api:kitchen/press", station, RecipeLayout.defaults(),
                List.of(input), List.of(result), List.of("recipe note"), "kitchen.read", player -> true);

        DisplayRecipe mapped = aliases.resolveRecipe(original);
        var canonical = RecipeItem.of("minecraft:diamond");
        var canonicalKey = ExternalRecipeSnapshot.key(canonical);
        for (var choice : mapped.ingredients().getFirst().choices())
            assertEquals(canonicalKey, ExternalRecipeSnapshot.key(choice));
        assertEquals(canonicalKey, ExternalRecipeSnapshot.key(mapped.workstation().icon()));
        assertEquals("旧鱼获", mapped.workstation().displayIcon().localizedName("zh_CN"));
        assertEquals(station.query(), mapped.workstation().query());
        var mappedInput = mapped.ingredients().getFirst();
        assertEquals(input.query(), mappedInput.query());
        assertEquals(input.role(), mappedInput.role());
        assertEquals(input.slot(), mappedInput.slot());
        assertEquals(input.amount(), mappedInput.amount());
        var mappedOutput = mapped.results().getFirst();
        assertEquals(result.query(), mappedOutput.query());
        assertSame(result.viewerLore(), mappedOutput.viewerLore());
        assertEquals(result.note(), mappedOutput.note());
        assertEquals(result.amount(), mappedOutput.amount());
        assertEquals(result.slot(), mappedOutput.slot());
        assertEquals("Legacy catch", mappedOutput.item().name());
        assertEquals(List.of("old lore"), mappedOutput.item().lore());
        assertEquals(original.description(), mapped.description());
        assertEquals(original.permission(), mapped.permission());
        assertSame(original.visibility(), mapped.visibility());
        assertSame(original.layout(), mapped.layout());
        assertSame(original, ItemAliasMappings.empty().resolveRecipe(original));
        assertSame(mapped, aliases.resolveRecipe(mapped));

        var apiEntry = new RecipeEntry("api:kitchen", null, mapped, () -> true);
        var yamlEntry = new RecipeEntry("kitchen", null, cursor.recipes().getFirst(), () -> true);
        var snapshot = ExternalRecipeSnapshot.compile(List.of(yamlEntry, apiEntry));
        for (var held : List.of(sf, ce)) {
            var key = aliases.resolveKey(ExternalRecipeSnapshot.key(held));
            assertEquals(List.of(yamlEntry, apiEntry), snapshot.results().get(key));
            assertEquals(List.of(apiEntry), snapshot.usages().get(key));
        }
    }

    @Test
    void sharedLayoutsRequireExactReference() throws Exception {
        List<List<String>> pairs = List.of(
                List.of("cer-layout:test/layout/1", "test/layout/1"),
                List.of("test/layout/1", "cer-layout:test/layout/1"),
                List.of("cer-layout:test/layout/1", "cer-layout:test/layout/1"),
                List.of("handwritten", "handwritten"));
        for (int index = 0; index < pairs.size(); index++) {
            Path root = this.dataFolder.resolve("layout-case-" + index);
            Path recipes = root.resolve("recipes");
            Files.createDirectories(recipes);
            Files.writeString(recipes.resolve("layouts.yml"), """
                    recipe-layouts:
                      '%s':
                        layout: ['A       R', '         ', '         ']
                        icons:
                          A: {usage: ingredient}
                          R: {usage: result}
                    """.formatted(pairs.get(index).getFirst()));
            Files.writeString(recipes.resolve("data.yml"), """
                    layout-ref: '%s'
                    workstation: {id: test:table, icon: minecraft:crafting_table}
                    recipes:
                      test:recipe:
                        icons:
                          A: {display: cer-item:minecraft/minecraft:coal}
                          R: {display: cer-item:minecraft/minecraft:diamond}
                    """.formatted(pairs.get(index).get(1)));

            var loader = new CustomRecipeLoader(root);
            if (index < 2) {
                var error = assertThrows(IOException.class, loader::load);
                assertTrue(error.getMessage().contains("unknown recipe layout"));
            } else {
                assertEquals(3, loader.load().getFirst().layout().rows());
            }
        }

        Path conflictRoot = this.dataFolder.resolve("layout-conflict");
        Path conflictRecipes = conflictRoot.resolve("recipes");
        Files.createDirectories(conflictRecipes);
        Files.writeString(conflictRecipes.resolve("layouts.yml"), """
                recipe-layouts:
                  'cer-layout:test/layout/1': {layout: ['         ', '         ', '         ', '         '], icons: {}}
                """);
        Files.copy(conflictRecipes.resolve("layouts.yml"), conflictRecipes.resolve("duplicate.yml"));
        IOException conflict = assertThrows(IOException.class,
                () -> new CustomRecipeLoader(conflictRoot).readDocuments());
        assertTrue(conflict.getMessage().contains("duplicate shared recipe layout"));
    }

    @Test
    void worldgenSourcesShareOneDirectoryAndKeepIndependentRecipeAddresses() throws Exception {
        String shared = "minecraft_worldgen:natural_generation";
        String sharedAddress = "cer-station:minecraft_worldgen/" + shared;
        String customAddress = "cer-station:thirdparty/" + shared;
        this.write("worldgen/test.yml", minimal("cer-recipe:craftengine_worldgen/test:ce")
                .replace("garden:pot", sharedAddress)
                .replace("icon: minecraft:cauldron", "icon: minecraft:grass_block\n      name: '<cer-lang:craftengine_worldgen:station.vanilla_feature>'"));
        this.write("worldgen/vanilla.yml", minimal("cer-recipe:minecraft_worldgen/test:vanilla")
                .replace("garden:pot", sharedAddress).replace("minecraft:cauldron", "minecraft:grass_block"));
        this.write("worldgen/custom.yml", minimal("cer-recipe:thirdparty/test:unrelated")
                .replace("garden:pot", customAddress));
        var loader = this.loader();
        var cursor = loader.beginBuild(loader.readDocuments());
        var entries = new java.util.ArrayList<RecipeEntry>();
        while (!cursor.complete()) {
            for (var loaded : cursor.advanceEntries(1, Long.MAX_VALUE)) {
                entries.add(new RecipeEntry(loaded.owner(), null, loaded.display(), () -> true, loaded.stationOwner()));
            }
        }
        var snapshot = ExternalRecipeSnapshot.compile(entries);
        assertEquals(Set.of(shared, customAddress), snapshot.stations().keySet());
        assertEquals(shared, snapshot.stationKey(sharedAddress));
        var builtin = snapshot.stations().get(shared);
        assertEquals(Set.of("cer-recipe:craftengine_worldgen/test:ce", "cer-recipe:minecraft_worldgen/test:vanilla"),
                builtin.stream().map(RecipeEntry::recipeAddress).collect(java.util.stream.Collectors.toSet()));
        assertTrue(builtin.stream().allMatch(entry -> entry.stationAddress().equals(sharedAddress)
                && entry.display().workstation().icon().id().equals("minecraft:grass_block")));
        assertEquals("<cer-lang:craftengine_worldgen:station.vanilla_feature>", builtin.stream()
                .filter(row -> row.source().equals("craftengine_worldgen")).findFirst().orElseThrow().display().workstation().name());
        assertEquals("minecraft:cauldron", snapshot.workstations().get(customAddress).icon().id());
    }

    @Test
    void registeredDirectoriesAndExplicitAddressesIdentifyRecipesAcrossFormats() throws Exception {
        String localId = "test:iron";
        this.write("named-v3/old.yml", minimal(localId));
        this.write("手写/other.yml", minimal("cer-recipe:second/" + localId)
                .replace("id: garden:pot", "id: cer-station:kilns/machines:pot"));
        this.write("手写/ordinary.yml", minimal("ordinary:ingot"));

        var loader = new CustomRecipeLoader(this.dataFolder, Map.of("named-v3", "thirdparty"), ignored -> true);
        var cursor = loader.beginBuild(loader.readDocuments());
        var entries = new java.util.ArrayList<CustomRecipeLoader.LoadedRecipe>();
        while (!cursor.complete()) entries.addAll(cursor.advanceEntries(1, Long.MAX_VALUE));
        assertEquals(Set.of("thirdparty", "second", "recipes"), entries.stream()
                .map(CustomRecipeLoader.LoadedRecipe::owner).collect(java.util.stream.Collectors.toSet()));
        assertEquals(2, entries.stream().filter(entry -> entry.display().id().equals(localId)).count());
        var explicit = entries.stream().filter(entry -> entry.owner().equals("second")).findFirst().orElseThrow();
        assertEquals("machines:pot", explicit.display().workstation().id());
        assertEquals("kilns", explicit.stationOwner());

        this.write("named-v3/wrong.yml", minimal("cer-recipe:unrelated/test:other"));
        IOException mismatch = assertThrows(IOException.class, loader::load);
        assertTrue(mismatch.getMessage().contains("directory owner thirdparty"), mismatch.getMessage());
    }

    @Test
    void structuredLocalTemplatesAcceptShortAndQualifiedNames() throws Exception {
        for (boolean shortDefinition : List.of(false, true)) {
            String shortId = "press";
            String address = "cer-layout:my_pack/press";
            write("structured.yml", "layouts:\n  '" + (shortDefinition ? shortId : address)
                    + "': {rows: 3}\n" + minimal("cer-recipe:my_pack/test:iron")
                    .replace("layout: {rows: 3}", "layout: '" + (shortDefinition ? address : shortId) + "'"));
            assertEquals(3, loader().load().getFirst().layout().rows());
        }
    }

    private CustomRecipeLoader loader() { return new CustomRecipeLoader(this.dataFolder); }

    private Path write(String name, String contents) throws IOException {
        Path file = this.dataFolder.resolve("recipes").resolve(name);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, contents);
    }

    private static String minimal(String id) {
        return """
                recipes:
                  %s:
                    layout: {rows: 3}
                    workstation:
                      id: garden:pot
                      icon: minecraft:cauldron
                    results:
                      - id: garden:stew
                        slot: 16
                    ingredients:
                      - id: minecraft:carrot
                        amount: 2
                        slot: 10
                """.formatted(id);
    }
}
