package dev.che1s.craftenginerecipe.integration.redstone;

import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MachineDefinitionTest {
    private MachineNames languages() throws Exception {
        return MachineNames.load(Path.of("src/main/resources/lang"), directory.resolve("lang"));
    }

    @TempDir Path directory;

    @Test
    void defaultFileIsInstalledOnceAndEditsChangeTheRecipe() throws Exception {
        Path file = RedstoneMachinesProvider.configuration(directory);
        var defaults = MachineDefinition.load(file, languages());
        assertEquals(15, defaults.size());
        for (var machine : defaults) {
            assertEquals("minecraft:white_stained_glass", machine.icon());
            assertNotNull(getClass().getResource("/resourcepack/cer_redstone_machines_gui/resourcepack/assets/"
                    + "cer_redstone_machines_gui/textures/gui/" + machine.ui().split(":")[1] + ".png"));
        }
        Files.writeString(file, """
                machines:
                  old_machine:
                    enabled: false
                  my_farm:
                    name: 生电机器·自定义
                    icon: demo:machine
                    ui: sample:custom_gui
                    outputs: [minecraft:stone, minecraft:cobblestone, demo:dust, minecraft:sand]
                """);
        assertEquals(file, RedstoneMachinesProvider.configuration(directory));
        var enabled = MachineDefinition.load(file, languages());
        assertEquals(1, enabled.size());
        var machine = enabled.getFirst();
        assertEquals("demo:machine", machine.icon());
        var recipe = machine.recipe(RecipeItem.of("redstone_machines", "redstone_machines:my_farm"));
        assertEquals("redstone_machines:my_farm", recipe.workstation().id());
        assertEquals("生电机器·自定义", recipe.workstation().name());
        assertTrue(recipe.layout().title().contains("<image:sample:custom_gui>"));
        assertTrue(recipe.ingredients().isEmpty());
        assertEquals(List.of(6, 7, 15, 16), recipe.results().stream().map(RecipeResult::slot).toList());
        assertEquals("demo:dust", recipe.results().get(2).item().id());
        assertEquals(-1, recipe.layout().workstationSlot());
        Files.writeString(file, "machines: {my_farm: {enabled: false}}");
        assertTrue(MachineDefinition.load(file, languages()).isEmpty());
    }

    @Test
    void oldPresetsTranslateAndOwnersCanOverrideOneLanguageOrUseAnEntirelyCustomName() throws Exception {
        Path file = RedstoneMachinesProvider.configuration(directory);
        var overrides = Files.createDirectories(directory.resolve("lang"));
        Files.writeString(overrides.resolve("zh_CN.yml"), "station.iron_farm: 自定义汉化");
        var languages = languages();
        var machines = MachineDefinition.load(file, languages);
        assertEquals(15, machines.size());
        for (var machine : machines) {
            var names = machine.names();
            assertEquals(9, names.translations().size());
            var workstationIcon = RecipeItem.of("redstone_machines", "redstone_machines:" + machine.slug());
            var recipe = machine.recipe(workstationIcon);
            names.translations().forEach((locale, name) -> {
                assertEquals(name, recipe.workstation().localizedName(locale));
                assertTrue(recipe.layout().localizedTitle(locale).endsWith(name + "</bold>"));
            });
        }
        assertEquals("自定义汉化", languages.resolve("iron_farm", "生电机器·刷铁机").resolve("zh_CN"));
        assertEquals("My farm", languages.resolve("iron_farm", "My farm").resolve("fr_FR"));
        var renamed = languages.resolve("iron_farm", Map.of("fr-FR", "Ferme municipale"));
        assertEquals("Ferme municipale", renamed.resolve("fr_FR"));
        assertEquals("Redstone · Iron Farm", renamed.resolve("en_US"));
        var custom = languages.resolve("test", Map.of("en_US", "My new machine", "zh_CN", "我的新机器"));
        assertEquals("我的新机器", custom.resolve("zh_CN"));
        assertEquals("My new machine", custom.resolve("de_DE"));
    }

    @Test
    void invalidOutputCountCannotReplaceThePreviousExportWithAnIncompleteRecipe() throws Exception {
        Path file = directory.resolve("config.yml");
        Files.writeString(file, """
                machines:
                  overflow:
                    name: Overflow
                    ui: demo:gui
                    outputs: [minecraft:stone, minecraft:sand, minecraft:dirt, minecraft:coal, minecraft:quartz]
                """);
        var error = assertThrows(IllegalArgumentException.class, () -> MachineDefinition.load(file, languages()));
        assertTrue(error.getMessage().contains("machines.overflow"));
    }
}
