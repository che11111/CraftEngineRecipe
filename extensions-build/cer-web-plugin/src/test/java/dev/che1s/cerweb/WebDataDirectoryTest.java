package dev.che1s.cerweb;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class WebDataDirectoryTest {
    @TempDir Path extdata;

    @Test void opensOnlyTheConfiguredDirectory() throws IOException {
        Path other = Files.createDirectory(extdata.resolve("web"));
        Files.writeString(other.resolve("config.yml"), "unrelated");
        Path current = WebDataDirectory.open(extdata);
        assertEquals(extdata.resolve("cer_web_plugin"), current);
        assertTrue(Files.isDirectory(current));
        assertFalse(Files.exists(current.resolve("config.yml")));
        assertEquals("unrelated", Files.readString(other.resolve("config.yml")));
        assertEquals(current, WebDataDirectory.open(extdata));
    }

    @Test void resolvesRelativeAndAbsoluteAssetLocationsLiterally() throws IOException {
        Path current = WebDataDirectory.open(extdata);
        assertEquals(current.resolve("pack.zip"), WebDataDirectory.resolveAsset(current, "pack.zip"));
        Path external = extdata.resolve("web/cache/client.jar");
        assertEquals(external, WebDataDirectory.resolveAsset(current, external.toString()));
        assertEquals(external, WebDataDirectory.resolveAsset(current, "../web/cache/client.jar"));
    }
}
