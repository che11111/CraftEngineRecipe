package dev.che1s.craftenginerecipe.resource;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeGuiPackTest {
    @Test
    void recipeGuiPacksUseTheSharedFontCanvasAndPreserveSourcePixels() throws Exception {
        String cultivation = "cer_cultivation_gui";
        assertEquals(cultivation, this.yaml("resources/" + cultivation + "/pack.yml").getString("namespace"));
        assertGuiImage(cultivation, this.yaml("resources/" + cultivation + "/configuration/gui.yml"),
                "cultivation_gui", new Rectangle(6, 17, 164, 108));

        String api = "cer_api_gui";
        assertEquals(api, this.yaml("resources/" + api + "/pack.yml").getString("namespace"));
        YamlConfiguration gui = this.yaml("resources/" + api + "/configuration/default_layouts.yml");
        List<String> shapes = List.of("3x3_1x1", "1x1_3x3", "2x2_2x2", "3x3_3x3",
                "4x4_4x2", "6x6_1x1", "6x6_2x4");
        assertEquals(shapes.size(), gui.getConfigurationSection("images").getKeys(false).size());
        for (String shape : shapes) {
            assertGuiImage(api, gui, "recipe_default_" + shape, new Rectangle(0, 0, 176, 138));
        }
    }

    private void assertGuiImage(String pack, YamlConfiguration gui, String image, Rectangle visibleBounds)
            throws Exception {
        String id = "images." + pack + ":" + image;
        assertEquals(256, gui.getInt(id + ".height"));
        assertEquals(13, gui.getInt(id + ".ascent"));
        assertEquals("minecraft:gui", gui.getString(id + ".font"));
        assertEquals(pack + ":gui/" + image + ".png", gui.getString(id + ".file"));
        String texture = "resources/" + pack + "/resourcepack/assets/" + pack + "/textures/gui/" + image + ".png";
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(texture)) {
            assertNotNull(input, texture);
            BufferedImage png = ImageIO.read(input);
            assertEquals(256, png.getWidth());
            assertEquals(256, png.getHeight());
            assertEquals(visibleBounds, this.alphaBounds(png), texture);
        }
    }

    @Test
    void managementGuiIsRequiredAndUsesTheDedicatedImage() throws Exception {
        YamlConfiguration metadata = this.yaml("resources/cer_manage_gui/pack.yml");
        YamlConfiguration gui = this.yaml("resources/cer_manage_gui/configuration/gui.yml");

        assertEquals("cer_manage", metadata.getString("namespace"));
        assertEquals("cer_manage:font/gui/cer_manage.png",
                gui.getString("images.cer_manage:main.file"));
        assertEquals(110, gui.getInt("images.cer_manage:main.height"));
        assertEquals(-3, gui.getInt("images.cer_manage:main.ascent"));
        assertTrue(ResourcePackInstaller.REQUIRED_GUI_PACKS.contains("cer_manage_gui"));
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(
                "resources/cer_manage_gui/resourcepack/assets/cer_manage/textures/font/gui/cer_manage.png")) {
            assertNotNull(input);
            BufferedImage image = ImageIO.read(input);
            assertEquals(164, image.getWidth());
            assertEquals(110, image.getHeight());
        }
    }

    @Test
    void recipeBookIsAnIndependentRequiredItemPack() throws Exception {
        YamlConfiguration metadata = this.yaml("resources/cer_recipe_book/pack.yml");
        YamlConfiguration items = this.yaml("resources/cer_recipe_book/configuration/items.yml");
        YamlConfiguration recipes = this.yaml(
                "resources/cer_recipe_book/configuration/recipes.yml");
        YamlConfiguration translations = this.yaml(
                "resources/cer_recipe_book/configuration/translations.yml");

        assertEquals("cer_recipe_book", metadata.getString("namespace"));
        assertEquals("paper", items.getString("items.cer_recipe_book:recipe_book.material"));
        assertEquals("<!i><#D4AF37><lang:item.cer_recipe_book.recipe_book></#D4AF37>",
                items.getString("items.cer_recipe_book:recipe_book.data.item_name"));
        assertEquals("cer_recipe_book:item/recipe_book",
                items.getString("items.cer_recipe_book:recipe_book.model.path"));
        assertEquals("cer_recipe_book:item/recipe_book",
                items.getString("items.cer_recipe_book:recipe_book.model.generation.textures.layer0"));
        String recipe = "recipes.cer_recipe_book:crafting/recipe_book";
        assertEquals("shaped", recipes.getString(recipe + ".type"));
        assertEquals(java.util.List.of("GTG", "PBP", "GCG"),
                recipes.getStringList(recipe + ".pattern"));
        assertEquals("minecraft:gold_nugget", recipes.getString(recipe + ".ingredients.G"));
        assertEquals("minecraft:crafting_table", recipes.getString(recipe + ".ingredients.T"));
        assertEquals("minecraft:paper", recipes.getString(recipe + ".ingredients.P"));
        assertEquals("minecraft:book", recipes.getString(recipe + ".ingredients.B"));
        assertEquals("minecraft:compass", recipes.getString(recipe + ".ingredients.C"));
        assertEquals("cer_recipe_book:recipe_book", recipes.getString(recipe + ".result.id"));
        assertEquals(1, recipes.getInt(recipe + ".result.count"));
        assertEquals(java.util.Map.of(
                        "en", "CER·Recipe Book",
                        "zh_cn", "CER·配方书",
                        "zh_tw", "CER·配方書",
                        "ja_jp", "CER·レシピブック",
                        "ko_kr", "CER·레시피 북",
                        "de_de", "CER·Rezeptbuch",
                        "fr_fr", "CER·Livre de recettes",
                        "es_es", "CER·Libro de recetas",
                        "ru_ru", "CER·Книга рецептов"),
                java.util.Map.ofEntries(translations.getConfigurationSection("translations")
                        .getKeys(false).stream()
                        .map(locale -> java.util.Map.entry(locale,
                                translations.getString("translations." + locale
                                        + ".item.cer_recipe_book.recipe_book")))
                        .toArray(java.util.Map.Entry[]::new)));
        assertTrue(ResourcePackInstaller.REQUIRED_CORE_PACKS.contains("cer_recipe_book"));
        assertTrue(!ResourcePackInstaller.REQUIRED_GUI_PACKS.contains("cer_recipe_book"));

        try (InputStream input = getClass().getClassLoader().getResourceAsStream(
                "resources/cer_recipe_book/resourcepack/assets/cer_recipe_book/textures/item/recipe_book.png")) {
            assertNotNull(input);
            BufferedImage image = ImageIO.read(input);
            assertEquals(16, image.getWidth());
            assertEquals(16, image.getHeight());
        }
    }

    @Test
    void defaultRecipeInfoCarrierUsesATransparentSixteenPixelItemModel() throws Exception {
        YamlConfiguration items = this.yaml("resources/cer_api_gui/configuration/items.yml");
        String item = "items.cer_api_gui:recipe_info";
        assertEquals("paper", items.getString(item + ".material"));
        assertEquals("cer_api_gui:item/recipe_info", items.getString(item + ".model.path"));
        assertEquals("cer_api_gui:item/recipe_info",
                items.getString(item + ".model.generation.textures.layer0"));

        try (InputStream input = getClass().getClassLoader().getResourceAsStream(
                "resources/cer_api_gui/resourcepack/assets/cer_api_gui/textures/item/recipe_info.png")) {
            assertNotNull(input);
            BufferedImage image = ImageIO.read(input);
            assertEquals(16, image.getWidth());
            assertEquals(16, image.getHeight());
            assertEquals(new Rectangle(), this.alphaBounds(image));
        }
    }

    private Rectangle alphaBounds(BufferedImage image) {
        int minX = image.getWidth();
        int minY = image.getHeight();
        int maxX = -1;
        int maxY = -1;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getRGB(x, y) >>> 24) == 0) continue;
                minX = Math.min(minX, x);
                minY = Math.min(minY, y);
                maxX = Math.max(maxX, x);
                maxY = Math.max(maxY, y);
            }
        }
        return maxX < 0 ? new Rectangle() : new Rectangle(minX, minY, maxX - minX + 1, maxY - minY + 1);
    }

    private YamlConfiguration yaml(String resource) throws Exception {
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(input, resource);
            return YamlConfiguration.loadConfiguration(
                    new InputStreamReader(input, StandardCharsets.UTF_8));
        }
    }

}
