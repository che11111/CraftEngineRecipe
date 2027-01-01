package dev.che1s.craftenginerecipe.recipe.presentation;

import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.io.IOException;
import java.util.Map;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StationNamesTest {
    @TempDir Path root;

    @Test
    void resolvesKnownWorkstationsInBothSupportedLanguages() {
        LanguageManager language = new LanguageManager(this.root,
                getClass().getClassLoader()::getResourceAsStream,
                Logger.getAnonymousLogger());
        language.setExtensionLanguageResources(this::resource);
        language.load("zh_CN");
        var chinese = language.view("zh_CN");
        var english = language.view("en_US");

        assertEquals("原版·耕地", StationNames.resolve("minecraft:cultivation", chinese, ""));
        assertEquals("Vanilla·Cultivation", StationNames.resolve("minecraft:cultivation", english, ""));
        assertEquals("森罗物语·石磨", StationNames.resolve("kc:millstone", chinese, ""));
        assertEquals("Kaleidoscope Cookery·Millstone", StationNames.resolve("kc:millstone", english, ""));
        assertEquals("农夫乐事·煎锅", StationNames.resolve("farmersdelight:skillet", chinese, ""));
        assertEquals("Farmer'sDelight·Skillet", StationNames.resolve("farmersdelight:skillet", english, ""));
        assertEquals("Farmer'sDelight·Grill", StationNames.resolve(
                "farmersdelight:addon/barbequesdelight_3agrilling", english, ""));
    }

    private InputStream resource(String source, String locale) {
        String module = Map.of("cultivation", "minecraft-cultivation", "kaleidoscope", "kaleidoscope",
                "farmersdelight", "farmersdelight").get(source);
        if (module == null) return null;
        Path file = Path.of("extensions-build", module, "src/main/resources/lang", locale + ".yml");
        try {
            return java.nio.file.Files.newInputStream(file);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}
