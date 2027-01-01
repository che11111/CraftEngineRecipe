package dev.che1s.craftenginerecipe.integration.minecraft;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinecraftCultivationResourceTest {
    @Test
    void vanillaCultivationContainsOnlyMinecraftNamespaces() throws Exception {
        Path file = Path.of("src/main/resources/cultivation/vanilla.json");
        assertTrue(Files.isRegularFile(file), file.toString());
        JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        assertEquals("bundled", root.get("source").getAsString(), file.toString());

        JsonArray crops = root.getAsJsonArray("crops");
        assertTrue(crops != null && !crops.isEmpty(), file.toString());
        for (JsonElement element : crops) {
            JsonObject crop = element.getAsJsonObject();
            assertMinecraftId(crop.get("id").getAsString(), file);
            for (String field : List.of("seeds", "products", "substrates")) {
                JsonArray values = crop.getAsJsonArray(field);
                if (values == null) continue;
                for (JsonElement value : values) {
                    assertMinecraftId(value.getAsString(), file);
                }
            }
        }
    }

    @Test
    void saplingVariantsMatchTheVanillaGrowers() throws Exception {
        JsonArray data = JsonParser.parseString(Files.readString(Path.of("src/main/resources/cultivation/vanilla.json")))
                .getAsJsonObject().getAsJsonArray("trees");
        var trees = VanillaTreeGrowth.availableTrees(data, id -> true);
        var byId = trees.stream().collect(Collectors.toMap(VanillaTreeGrowth.Tree::id, Function.identity()));
        assertEquals(16, byId.size());
        assertEquals(12, trees.stream().map(VanillaTreeGrowth.Tree::sapling).distinct().count());
        for (String wood : List.of("spruce", "jungle", "dark_oak", "pale_oak")) {
            var large = byId.get(wood + "_2x2");
            assertEquals("minecraft:" + wood + "_sapling", large.sapling());
            assertEquals(4, large.count());
            assertEquals("square", large.note());
        }
        assertEquals(1, byId.get("spruce").count());
        assertEquals(1, byId.get("jungle").count());
        assertFalse(byId.containsKey("dark_oak"));
        assertFalse(byId.containsKey("pale_oak"));
        for (String shrub : List.of("azalea", "flowering_azalea")) {
            assertEquals("minecraft:" + shrub, byId.get(shrub).sapling());
            assertEquals("supports_azalea", byId.get(shrub).soilTag());
            assertEquals(List.of("minecraft:oak_log", "minecraft:azalea_leaves", "minecraft:flowering_azalea_leaves",
                    "minecraft:rooted_dirt"),
                    byId.get(shrub).products());
            assertEquals("azalea", byId.get(shrub).note());
        }
        assertEquals(List.of("minecraft:mangrove_log", "minecraft:mangrove_leaves", "minecraft:mangrove_roots",
                "minecraft:muddy_mangrove_roots"), byId.get("mangrove").products());
        assertEquals("minecraft:mangrove_propagule", byId.get("mangrove").sapling());
        assertEquals("supports_mangrove_propagule", byId.get("mangrove").soilTag());
        for (String color : List.of("red", "orange", "yellow")) {
            var poplar = byId.get(color + "_poplar");
            assertEquals("minecraft:poplar_sapling", poplar.sapling());
            assertEquals(List.of("minecraft:poplar_log", "minecraft:" + color + "_poplar_leaves"), poplar.products());
        }
        var older = VanillaTreeGrowth.availableTrees(data, id -> !id.contains("pale_oak") && !id.contains("poplar"));
        assertEquals(12, older.size());
        assertFalse(older.stream().anyMatch(tree -> tree.id().contains("poplar") || tree.id().contains("pale_oak")));
    }

    @Test
    void usesServerSoilTagsAndOlderDirtAndClayRules() {
        var older = VanillaTreeGrowth.soils(Map.of("dirt", List.of("minecraft:grass_block", "minecraft:dirt"))::get);
        assertEquals(List.of("minecraft:grass_block", "minecraft:dirt", "minecraft:farmland"),
                older.get("supports_vegetation"));
        assertTrue(older.get("supports_azalea").contains("minecraft:clay"));
        assertTrue(older.get("supports_mangrove_propagule").contains("minecraft:clay"));

        Map<String, List<String>> modern = Map.of(
                "supports_vegetation", List.of("minecraft:moss_block"),
                "supports_azalea", List.of(), "supports_mangrove_propagule", List.of("minecraft:clay"));
        assertEquals(modern, VanillaTreeGrowth.soils(modern::get));
    }

    private static void assertMinecraftId(String id, Path file) {
        assertTrue(id.startsWith("minecraft:"), file + " contains non-vanilla ID " + id);
    }
}
