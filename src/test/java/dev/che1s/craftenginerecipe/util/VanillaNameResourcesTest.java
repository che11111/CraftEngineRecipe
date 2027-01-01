package dev.che1s.craftenginerecipe.util;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class VanillaNameResourcesTest {
    @Test
    void packagedNamesContainAllSupportedLanguagesForTheExactVersion() throws Exception {
        Map<String, Map<String, String>> names = VanillaNameResources.read(
                getClass().getClassLoader(), "26.3");

        assertEquals(9, names.size());
        assertEquals("Wheat", names.get("en_US").get("item.minecraft.wheat"));
        assertEquals("小麦", names.get("zh_CN").get("item.minecraft.wheat"));
        assertEquals("リンゴ", names.get("ja_JP").get("item.minecraft.apple"));
        assertEquals("耕地", names.get("zh_CN").get("block.minecraft.farmland"));
        assertEquals("迅捷", names.get("zh_CN").get("effect.minecraft.speed"));
        assertEquals("%s（%s）", names.get("zh_CN").get("potion.withDuration"));
        assertTrue(names.values().stream().allMatch(strings -> strings.containsKey("potion.withAmplifier")));
        assertTrue(names.get("ru_RU").containsKey("item.minecraft.wheat"));
    }

    @Test
    void winterBlocksUseThe2641NamesOnlyOnTheNewServer() throws Exception {
        var loader = getClass().getClassLoader();
        var names = VanillaNameResources.read(loader, "26.4.1-R0.1-SNAPSHOT");
        assertEquals(9, names.size());
        String key = "block.minecraft.snow_bricks";
        assertTrue(names.values().stream().allMatch(locale -> locale.containsKey(key)));
        assertEquals("雪砖", names.get("zh_CN").get(key));
        assertFalse(VanillaNameResources.read(loader, "26.3").get("zh_CN").containsKey(key));
    }

    @Test
    void olderVersionsHaveTheirOwnNineLanguageSnapshots() throws Exception {
        for (String version : java.util.List.of("1.21", "1.21.1", "1.21.2", "1.21.3", "1.21.4", "1.21.5", "1.21.6")) {
            Map<String, Map<String, String>> names = VanillaNameResources.read(getClass().getClassLoader(), version);
            assertEquals(9, names.size(), version);
            assertEquals("Wheat", names.get("en_US").get("item.minecraft.wheat"), version);
            assertEquals("小麦", names.get("zh_CN").get("item.minecraft.wheat"), version);
        }
        var old = VanillaNameResources.read(getClass().getClassLoader(), "1.21.1");
        assertFalse(old.get("en_US").containsKey("block.minecraft.pale_oak_log"));
        var later = VanillaNameResources.read(getClass().getClassLoader(), "1.21.4");
        assertTrue(later.get("en_US").containsKey("block.minecraft.pale_oak_log"));
    }

    @Test
    void patchVersionAndServerSuffixResolveWithoutCrossingMinecraftFamilies() throws Exception {
        assertEquals(VanillaNameResources.read(getClass().getClassLoader(), "26.1"),
                VanillaNameResources.read(getClass().getClassLoader(), "26.1.2"));
        assertEquals(VanillaNameResources.read(getClass().getClassLoader(), "1.21.1"),
                VanillaNameResources.read(getClass().getClassLoader(), "1.21.1-R0.1-SNAPSHOT"));
        assertTrue(VanillaNameResources.read(getClass().getClassLoader(), "1.20.1").isEmpty());
    }

}
