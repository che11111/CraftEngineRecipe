package dev.che1s.craftenginerecipe.i18n;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.io.ByteArrayInputStream;
import java.util.Map;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IntegrationLanguageManagerTest {
    @TempDir Path directory;

    @Test
    void integrationExportsFollowConfiguredLanguageAndAllowLocalOverrides() throws Exception {
        Map<String, String> extensionLanguage = Map.of(
                "customcrops/en_US",
                "title:\n  station: \"CustomCrops · {pot}\"\n",
                "cultivation/en_US",
                "station: \"Vanilla · {name}\"\n",
                "cultivation/zh_CN",
                "station: 原版·耕地\n");
        LanguageManager language = this.language(extensionLanguage);
        language.load("en_US");
        assertEquals("CustomCrops · Cabbage Pot",
                language.integrationText("customcrops", "title.station", "pot", "Cabbage Pot"));

        Path override = this.directory.resolve("extdata/customcrops/lang/en_US.yml");
        Files.writeString(override, "title:\n  station: \"Custom · {pot}\"\n");
        language.load("en_US");

        assertEquals("Custom · Cabbage Pot",
                language.integrationText("customcrops", "title.station", "pot", "Cabbage Pot"));
        language.load("zh_CN");
        assertEquals("原版·耕地", language.integrationText("cultivation", "station"));
    }

    @Test
    void thirdPartyLanguageSourcesCanBeRegisteredDynamically() {
        Map<String, String> resources = Map.of(
                "my_source/en_US", "station: Private Station\n");
        LanguageManager language = this.language(resources);
        language.setIntegrationSources(List.of("my_source"));
        language.load("en_US");

        assertEquals("Private Station", language.integrationText("my_source", "station"));
    }

    @Test
    void readsLocalTranslationsAndFallsBackToEnglishWithoutBundledResources() throws Exception {
        Path lang = Files.createDirectories(this.directory.resolve("extdata/my_source/lang"));
        Files.writeString(lang.resolve("en_US.yml"), "station: My Station\ndescription: Use the machine\n");
        Files.writeString(lang.resolve("zh_CN.yml"), "station: 本地工作站\n");
        var language = this.language(Map.of());
        language.setIntegrationSources(List.of("my_source"));
        language.load("zh_CN");
        assertEquals("本地工作站", language.integrationText("my_source", "station"));
        assertEquals("Use the machine", language.integrationText("my_source", "description"));
    }

    private LanguageManager language(Map<String, String> resources) {
        var language = new LanguageManager(this.directory,
                getClass().getClassLoader()::getResourceAsStream, Logger.getAnonymousLogger());
        language.setExtensionLanguageResources((source, locale) -> {
            String text = resources.get(source + "/" + locale);
            return text == null ? null : new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
        });
        return language;
    }

}
