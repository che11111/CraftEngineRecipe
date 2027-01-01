package dev.che1s.craftenginerecipe.integration.slimefun;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlimefunStationModelsTest {
    @TempDir
    Path plugins;

    @Test
    void generatesOversizedTwoByTwoGuiModelsFromSlimefunItemDefinitions() throws Exception {
        writeSourceZip();

        SlimefunStationModels models = SlimefunStationModels.install(this.plugins, null,
                java.util.Set.of(new SlimefunStationModels.StationModelRequest(
                        Material.CRAFTING_TABLE, 2200017)));

        var key = models.itemModel(Material.CRAFTING_TABLE, 2200017);
        assertNotNull(key);
        assertEquals("cer_slimefun_gui:workstation_2x2/crafting_table_2200017", key.toString());
        assertNull(models.itemModel(Material.CRAFTING_TABLE, 999));
        assertTrue(Files.isRegularFile(this.plugins.resolve(
                "CraftEngine/resources/CraftEngineRecipe/subpacks/cer_slimefun_gui/"
                        + "resourcepack/assets/cer_slimefun_gui/items/workstation_2x2/"
                        + "crafting_table_2200017.json")));

        JsonObject item = read("CraftEngineRecipe/resources/cer_slimefun_gui/resourcepack/"
                + "assets/cer_slimefun_gui/items/workstation_2x2/crafting_table_2200017.json");
        assertTrue(item.get("oversized_in_gui").getAsBoolean());
        assertEquals("cer_slimefun_gui:workstation_2x2/slimefun/slimefun/"
                        + "basic_machines/enhanced_crafting_table",
                item.getAsJsonObject("model").get("model").getAsString());

        JsonObject model = read("CraftEngineRecipe/resources/cer_slimefun_gui/resourcepack/"
                + "assets/cer_slimefun_gui/models/workstation_2x2/slimefun/slimefun/"
                + "basic_machines/enhanced_crafting_table.json");
        assertEquals("slimefun:slimefun/basic_machines/enhanced_crafting_table",
                model.get("parent").getAsString());
        assertEquals("front", model.get("gui_light").getAsString());
        JsonObject gui = model.getAsJsonObject("display").getAsJsonObject("gui");
        assertNull(gui.get("rotation"));
        assertEquals(2, gui.getAsJsonArray("scale").get(0).getAsInt());
        assertEquals(8, gui.getAsJsonArray("translation").get(0).getAsInt());
        assertEquals(-8, gui.getAsJsonArray("translation").get(1).getAsInt());
        assertEquals(0, gui.getAsJsonArray("translation").get(2).getAsInt());
    }

    @Test
    void usesSideLightingAndIsometricGuiRotationForBlockModels() throws Exception {
        writeSourceZip();

        SlimefunStationModels models = SlimefunStationModels.install(this.plugins, null,
                java.util.Set.of(new SlimefunStationModels.StationModelRequest(
                        Material.RESPAWN_ANCHOR, 2200679)));

        assertNotNull(models.itemModel(Material.RESPAWN_ANCHOR, 2200679));
        JsonObject model = read("CraftEngineRecipe/resources/cer_slimefun_gui/resourcepack/"
                + "assets/cer_slimefun_gui/models/workstation_2x2/infinityexpansion/"
                + "machines/infinity_workbench.json");
        assertEquals("side", model.get("gui_light").getAsString());
        JsonObject gui = model.getAsJsonObject("display").getAsJsonObject("gui");
        assertEquals(1.2, gui.getAsJsonArray("scale").get(0).getAsDouble());
        assertEquals(30, gui.getAsJsonArray("rotation").get(0).getAsInt());
        assertEquals(225, gui.getAsJsonArray("rotation").get(1).getAsInt());
    }

    @Test
    void skipsUnsafeVanillaHeadModels() throws Exception {
        writeSourceZip();

        SlimefunStationModels models = SlimefunStationModels.install(this.plugins, null,
                java.util.Set.of(new SlimefunStationModels.StationModelRequest(
                        Material.ZOMBIE_HEAD, 0)));

        assertNull(models.itemModel(Material.ZOMBIE_HEAD, 0));
        assertTrue(Files.notExists(this.plugins.resolve(
                "CraftEngineRecipe/resources/cer_slimefun_gui/resourcepack/assets/"
                        + "cer_slimefun_gui/items/workstation_2x2/default_zombie_head.json")));
    }

    @Test
    void preservesAndRealignsPreviouslyGeneratedModelsWhenRequestsChange() throws Exception {
        writeSourceZip();
        SlimefunStationModels.install(this.plugins, null,
                java.util.Set.of(new SlimefunStationModels.StationModelRequest(
                        Material.CRAFTING_TABLE, 2200017)));
        Path model = this.plugins.resolve(
                "CraftEngineRecipe/resources/cer_slimefun_gui/resourcepack/assets/"
                        + "cer_slimefun_gui/models/workstation_2x2/slimefun/slimefun/"
                        + "basic_machines/enhanced_crafting_table.json");
        JsonObject old = JsonParser.parseString(Files.readString(model)).getAsJsonObject();
        old.getAsJsonObject("display").getAsJsonObject("gui")
                .getAsJsonArray("translation").set(0, new com.google.gson.JsonPrimitive(8));
        Files.writeString(model, old.toString());

        SlimefunStationModels.install(this.plugins, null,
                java.util.Set.of(new SlimefunStationModels.StationModelRequest(
                        Material.CRAFTING_TABLE, 2200018)));

        JsonObject preserved = JsonParser.parseString(Files.readString(model)).getAsJsonObject();
        assertEquals(8, preserved.getAsJsonObject("display").getAsJsonObject("gui")
                .getAsJsonArray("translation").get(0).getAsInt());
    }

    private void writeSourceZip() throws IOException {
        Path source = this.plugins.resolve("CraftEngine/merge/Slimefun.zip");
        Files.createDirectories(source.getParent());
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(source))) {
            zip.putNextEntry(new ZipEntry(
                    "assets/sf_rebuild/items/crafting_table_2200017.json"));
            zip.write("""
                    {"model":{"type":"minecraft:model",
                    "model":"slimefun:slimefun/basic_machines/enhanced_crafting_table"}}
                    """.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry(
                    "assets/sf_rebuild/items/respawn_anchor_2200679.json"));
            zip.write("""
                    {"model":{"type":"minecraft:model",
                    "model":"infinityexpansion:machines/infinity_workbench"}}
                    """.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry(
                    "assets/infinityexpansion/models/machines/infinity_workbench.json"));
            zip.write("""
                    {"parent":"block/cube"}
                    """.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
    }

    private JsonObject read(String relative) throws IOException {
        return JsonParser.parseString(Files.readString(this.plugins.resolve(relative)))
                .getAsJsonObject();
    }
}
