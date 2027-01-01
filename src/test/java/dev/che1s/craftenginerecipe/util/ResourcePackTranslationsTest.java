package dev.che1s.craftenginerecipe.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ResourcePackTranslationsTest {
    @Test
    void firstBootCanPrecedePackGeneration(@TempDir Path folder) throws IOException {
        var languages = List.of("zh_cn");
        Path pack = folder.resolve("generated/resource_pack.zip");
        var result = ResourcePackTranslations.read(pack, languages);
        assertEquals(0, result.files());
        assertTrue(result.translations().isEmpty());
        assertTrue(result.problems().isEmpty());
        assertThrows(IOException.class, () -> ResourcePackTranslations.read(folder.resolve("custom.zip"), languages));
        Files.createDirectories(pack.getParent());
        Files.writeString(pack, "invalid archive");
        assertThrows(IOException.class, () -> ResourcePackTranslations.read(pack, languages));
    }
}
