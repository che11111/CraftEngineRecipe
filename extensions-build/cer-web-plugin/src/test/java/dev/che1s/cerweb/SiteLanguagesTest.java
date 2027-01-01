package dev.che1s.cerweb;

import com.google.gson.JsonObject;
import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class SiteLanguagesTest {
    @TempDir Path root;

    @Test void allBundledLocalesHaveTheSameTranslationKeysAndPlaceholders() throws IOException {
        var locales = LanguageManager.supportedLocales();
        SiteLanguages.install(root, locales);
        var expected = translations(SiteLanguages.interfaceText(root, "en_US"));
        for (String locale : locales) {
            assertTrue(Files.isRegularFile(root.resolve(locale).resolve("ui.json")), locale);
            var ui = SiteLanguages.interfaceText(root, locale);
            assertEquals(expected, translations(ui), locale);
            assertFalse(ui.get("copyright").getAsString().contains("CER-Web"), locale);
        }
        assertEquals(SiteLanguages.interfaceText(root, "en_US"), SiteLanguages.interfaceText(root, "nl_NL"));
    }

    @Test void oldInstalledCopyrightUsesTheCurrentDefaultAndKeepsOtherEdits() throws IOException {
        Path file = Files.createDirectories(root.resolve("zh_CN")).resolve("ui.json");
        JsonObject edits = new JsonObject();
        edits.addProperty("copyright", "部分物品图标来自第三方插件，版权归各自权利人所有。部分页面贴图由 CraftEngineRecipe（CER）提供，版权归原作者所有。请在相应许可范围内使用或转载 CER 资源，其他用途请先取得权利人授权。");
        JsonObject navigation = new JsonObject();
        navigation.addProperty("browse", "我的配方页");
        edits.add("navigation", navigation);
        Files.writeString(file, edits.toString());

        JsonObject merged = SiteLanguages.interfaceText(root, "zh_CN");
        assertEquals("部分物品图标来自第三方插件，部分页面贴图由 CraftEngineRecipe（CER）提供，版权归各自原作者所有。",
                merged.get("copyright").getAsString());
        assertEquals("我的配方页", merged.getAsJsonObject("navigation").get("browse").getAsString());
        edits.addProperty("copyright", "自定义页脚");
        Files.writeString(file, edits.toString());
        assertEquals("自定义页脚", SiteLanguages.interfaceText(root, "zh_CN").get("copyright").getAsString());
    }

    @Test void installedDeploymentNoticeIsReplacedOnlyForAnExactMatch() throws IOException {
        String current = SiteLanguages.interfaceText(root, "en_US").get("copyright").getAsString();
        Path file = Files.createDirectories(root.resolve("en_US")).resolve("ui.json");
        JsonObject edits = new JsonObject();
        edits.addProperty("copyright", current + " You must obtain permission to deploy CER-Web and use CER assets within the scope of the applicable license.");
        Files.writeString(file, edits.toString());
        assertEquals(current, SiteLanguages.interfaceText(root, "en_US").get("copyright").getAsString());

        String custom = current + " CER-Web · Example Server";
        edits.addProperty("copyright", custom);
        Files.writeString(file, edits.toString());
        assertEquals(custom, SiteLanguages.interfaceText(root, "en_US").get("copyright").getAsString());
    }

    private Map<String, Set<String>> translations(JsonObject object) {
        var keys = new HashMap<String, Set<String>>();
        for (var entry : object.entrySet()) {
            if (entry.getValue().isJsonObject()) {
                translations(entry.getValue().getAsJsonObject())
                        .forEach((key, holes) -> keys.put(entry.getKey() + "." + key, holes));
            } else {
                assertTrue(entry.getValue().getAsJsonPrimitive().isString(), entry.getKey());
                String value = entry.getValue().getAsString();
                assertFalse(value.isBlank(), entry.getKey());
                var parameters = Pattern.compile("\\{\\w+}").matcher(value).results()
                        .map(match -> match.group()).collect(java.util.stream.Collectors.toSet());
                keys.put(entry.getKey(), parameters);
            }
        }
        return keys;
    }

    @Test void partialLocalDictionarySurvivesReinstallAndUsesBuiltInSiblingKeys() throws IOException {
        var locales = java.util.List.of("zh_CN");
        SiteLanguages.install(root, locales);
        Path file = root.resolve("zh_CN/ui.json");
        String edit = """
                {"settings":{"themeOptions":{"dark":"自定义深色"}}}
                """;
        var original = SiteLanguages.interfaceText(root, "zh_CN");
        Files.writeString(file, edit);
        SiteLanguages.install(root, locales);
        assertEquals(edit, Files.readString(file));
        var merged = SiteLanguages.interfaceText(root, "zh_CN");
        var options = merged.getAsJsonObject("settings").getAsJsonObject("themeOptions");
        assertEquals("自定义深色", options.get("dark").getAsString());
        assertEquals(original.getAsJsonObject("settings").getAsJsonObject("themeOptions").get("light"), options.get("light"));
        assertEquals(original.get("exhibition"), merged.get("exhibition"));
        Files.writeString(file, "{\"settings\":false}");
        assertTrue(assertThrows(IOException.class, () -> SiteLanguages.interfaceText(root, "zh_CN"))
                .getMessage().contains("ui.json.settings"));
    }
}
