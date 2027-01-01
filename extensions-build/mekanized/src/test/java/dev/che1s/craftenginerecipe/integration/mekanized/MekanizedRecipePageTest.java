package dev.che1s.craftenginerecipe.integration.mekanized;

import dev.che1s.craftenginerecipe.api.DefaultRecipePage;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.QueryPolicy;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class MekanizedRecipePageTest {
    private static final String PACK = "/resourcepack/cer_mekanized/";
    private static final RecipeItem IRON = RecipeItem.of("minecraft:iron_ingot");
    private static final RecipeWorkstation CRUSHER = new RecipeWorkstation("mekanized:crusher", IRON, "Crusher");

    @Test
    void eachRecipeShapeLoadsItsOwnGlyphAndMovesEveryEntryToTheMatchingSlot() throws Exception {
        var glyphs = new YamlConfiguration();
        try (var in = getClass().getResourceAsStream(PACK + "configuration/gui.yml")) {
            assertNotNull(in);
            glyphs.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        List<List<Integer>> inputSlots = List.of(List.of(), List.of(29), List.of(20, 38), List.of(20, 29, 38));
        List<List<Integer>> outputSlots = List.of(List.of(), List.of(33), List.of(24, 42));
        for (int inputs = 1; inputs <= 3; inputs++) {
            for (int outputs = 1; outputs <= 2; outputs++) {
                var original = recipe(inputs, outputs);
                var theme = new MekanizedProvider().chestPresentation(original, null);
                assertNotNull(theme);
                String name = "recipe_machine_" + inputs + "x" + outputs;
                assertEquals("cer_mekanized:" + name, theme.background());
                String texture = glyphs.getString("images." + theme.background() + ".file");
                assertEquals("cer_mekanized:gui/" + name + ".png", texture);
                try (var png = getClass().getResourceAsStream(PACK + "resourcepack/assets/cer_mekanized/textures/gui/" + name + ".png")) {
                    assertNotNull(png);
                    var image = ImageIO.read(png);
                    assertEquals(256, image.getWidth());
                    assertEquals(256, image.getHeight());
                    assertEquals(0, image.getRGB(12, 150) >>> 24);
                }
                var view = theme.recipe();
                assertEquals(inputSlots.get(inputs), view.ingredients().stream().map(RecipeIngredient::slot).toList());
                assertEquals(outputSlots.get(outputs), view.results().stream().map(RecipeResult::slot).toList());
                assertEquals(List.of(IRON), view.ingredients().getFirst().choices());
                assertEquals(QueryPolicy.NONE, view.ingredients().getFirst().query());
                assertEquals("Extra", view.results().getLast().note());
                assertSame(original.results().getLast().viewerLore(), view.results().getLast().viewerLore());
                assertEquals(original.layout().title(), view.layout().title());
                assertEquals(original.description(), view.description());
                assertEquals(original.permission(), view.permission());
                assertEquals(4, view.layout().workstationSlot());
                assertEquals(31, view.layout().informationSlot());
                assertEquals(-1, view.layout().backSlot());
                assertEquals(-1, view.layout().previousSlot());
                assertEquals(-1, view.layout().nextSlot());
                assertEquals(DefaultRecipePage.GRID_3X3_3X3, DefaultRecipePage.fromLayout(view.layout()));
            }
        }
    }

    @Test
    void recipeWithoutNotesLeavesTheArrowEmpty() {
        var source = recipe(1, 2);
        var noNotes = new DisplayRecipe(source.id(), source.workstation(), source.layout(), source.ingredients(),
                source.results(), List.of(), source.permission(), source.visibility());
        var view = MekanizedRecipePage.presentation(noNotes).recipe();
        assertEquals(-1, view.layout().informationSlot());
        assertEquals(DefaultRecipePage.GRID_3X3_3X3, DefaultRecipePage.fromLayout(view.layout()));
    }

    @Test
    void leavesAdministratorPositionAndImageTitleAlone() {
        var source = recipe(1, 1);
        var movedInput = new RecipeIngredient(List.of(IRON), 1, 11, RecipeIngredient.Role.TOOL);
        var moved = new DisplayRecipe(source.id(), CRUSHER, source.layout(), List.of(movedInput),
                source.results(), List.of(), null, null);
        assertNull(MekanizedRecipePage.presentation(moved));
        var graphical = new RecipeLayout(6, "<image:other:custom_ui>", 4, -1, -1, -1, -1);
        var custom = new DisplayRecipe(source.id(), CRUSHER, graphical, source.ingredients(), source.results(), List.of(), null, null);
        assertNull(MekanizedRecipePage.presentation(custom));
    }

    @Test
    void oversizedDefinitionsKeepAllInputsAndOutputsWhenSelectingTheCorePage() {
        var ingredient = Map.<String, Object>of("item", "minecraft:iron_ingot");
        var document = new MekanizedProvider.RecipeDocument("mekanized:crushing/test", "mekanized:crushing",
                Collections.nCopies(10, ingredient), Collections.nCopies(8, ingredient), List.of(ingredient), List.of(), 1);
        var tags = new MekanizedProvider.ItemTagSource() {
            @Override public Set<String> universe() { return Set.of(); }
            @Override public Set<String> members(String tag) { return Set.of(); }
        };
        var source = MekanizedProvider.convert(List.of(document), SourceText.fallbacks(), tags).getFirst();
        var view = MekanizedRecipePage.presentation(source);
        assertNotNull(view);
        assertEquals(DefaultRecipePage.select(10, 9).background(), view.background());
        assertEquals(10, view.recipe().ingredients().size());
        assertEquals(9, view.recipe().results().size());
        assertEquals("Additional output.", view.recipe().results().getLast().note());
    }

    private static DisplayRecipe recipe(int inputs, int outputs) {
        var ingredients = IntStream.range(0, inputs).mapToObj(i -> new RecipeIngredient(List.of(IRON), i + 1,
                MekanizedRecipePage.sourceInputSlot(i), RecipeIngredient.Role.TOOL, QueryPolicy.NONE)).toList();
        var results = IntStream.range(0, outputs).mapToObj(i -> new RecipeResult(IRON, i + 2,
                MekanizedRecipePage.sourceOutputSlot(i), "Extra", player -> List.of(), QueryPolicy.BOTH)).toList();
        var layout = new RecipeLayout(6, "Crusher", 4, -1, -1, -1, -1);
        return new DisplayRecipe("mekanized:crushing/test", CRUSHER, layout, ingredients, results,
                List.of("Duration"), "recipe.test", null);
    }
}
