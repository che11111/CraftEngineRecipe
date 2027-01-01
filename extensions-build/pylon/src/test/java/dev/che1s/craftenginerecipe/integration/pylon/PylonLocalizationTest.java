package dev.che1s.craftenginerecipe.integration.pylon;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class PylonLocalizationTest {
    private static final PylonLocalization LOCALIZATION = new PylonLocalization();

    @BeforeAll
    static void load() throws IOException {
        var resource = PylonLocalizationTest.class.getResourceAsStream("/pylon-translations/zh_CN.yml");
        assertNotNull(resource);
        try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            LOCALIZATION.loadDictionary(reader);
        }
    }

    @Test
    void translatesAddedItemsAndCoolantProperties() {
        assertEquals("冷凝分离器", translated("item.condensation_separator.name"));
        assertEquals("硫粉", translated("item.sulfur_powder.name"));
        assertEquals("液态经验瓶 III", translated("item.liquid_xp_bottle_3.name"));
        assertEquals("钢放大镜", translated("item.steel_loupe.name"));
        assertTrue(translated("item.bronze_glass_breaker.lore").contains("玻璃板"));
        assertTrue(translated("fluid.sticky_residue").contains("黏稠残渣"));
        assertTrue(translated("fluid.property.coolant", "multiplier").contains("效率 42 倍"));
    }

    @Test
    void matchesPetrochemicalDescriptionsToTheLiveRebarArguments() {
        String fermenter = translated("item.fermenter.lore", "ethanol-per-sugar", "electricity-usage",
                "sugar-capacity", "max-ethanol-output-rate");
        assertTrue(fermenter.contains("糖") && fermenter.contains("电力"));
        assertFalse(fermenter.contains("%"));
        String refinery = translated("item.biorefinery.lore", "diesel-per-second",
                "ethanol-per-mb-of-diesel", "plant-oil-per-mb-of-diesel");
        assertFalse(refinery.contains("生物柴油") || refinery.contains("%"));
        assertTrue(translated("item.hydraulic_fracturing_drill.lore", "oil-fracture-usage-range").contains("42 格"));
    }

    @Test
    void keepsPreviousItemAndFluidKeysAndMachineDescriptions() {
        assertEquals("硫", translated("item.sulfur.name"));
        assertEquals("生物柴油", translated("fluid.biodiesel"));
        assertEquals("甘蔗", translated("fluid.sugarcane"));
        String fermenter = translated("item.fermenter.lore", "ethanol-per-sugarcane",
                "sugarcane-capacity", "max-ethanol-output-rate");
        assertTrue(fermenter.contains("甘蔗"));
        assertFalse(fermenter.contains("%"));
        String refinery = translated("item.biorefinery.lore", "biodiesel-per-second",
                "ethanol-per-mb-of-biodiesel", "plant-oil-per-mb-of-biodiesel");
        assertTrue(refinery.contains("生物柴油"));
        assertFalse(refinery.contains("%"));
        assertFalse(translated("item.hydraulic_fracturing_drill.lore").contains("oil-fracture-usage-range"));
    }

    private static String translated(String key, String... parameters) {
        var arguments = Arrays.stream(parameters).map(name -> Component.text("rebar:" + name)
                .append(Component.text("42"))).toList();
        var input = Component.translatable("pylon." + key).arguments(arguments);
        return PlainTextComponentSerializer.plainText().serialize(LOCALIZATION.chinese(input));
    }
}
