package dev.che1s.craftenginerecipe.integration.extension;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class WebPluginInstallerTest {
    @TempDir Path plugins;
    Path extensions;
    Path updates;
    static final String MAIN = "dev.che1s.cerweb.WebPlugin";

    @BeforeEach void setup() throws IOException {
        extensions = Files.createDirectories(plugins.resolve("CraftEngineRecipe/extensions"));
        updates = plugins.resolve("custom-update-folder");
    }

    @Test void movesRealWebJarEvenWhenRenamedAndKeepsOrdinaryProviders() throws IOException {
        Path web = web(extensions, "renamed.JAR", "1.2.0.0");
        Path provider = jar(extensions, "cer-ext-web.jar", "OtherPlugin", MAIN, "1", true);
        Path impostor = jar(extensions, "looks-like.jar", "CERWeb", MAIN, "1.2.0.0", false);
        assertEquals(List.of(provider, impostor), scan(provider, web, impostor));
        assertTrue(Files.isRegularFile(plugins.resolve("renamed.jar")));
        assertFalse(Files.exists(web));
    }

    @Test void stagesOnlyANewerReleaseAndDoesNotReplaceTheLivePlugin() throws IOException {
        Path installed = web(plugins, "existing-name.jar", "1.2.0.9");
        var original = Files.readAllBytes(installed);
        Path web = web(extensions, "renamed.jar", "1.2.0.10");
        var next = Files.readAllBytes(web);
        scan(web);
        assertArrayEquals(original, Files.readAllBytes(installed));
        assertArrayEquals(next, Files.readAllBytes(updates.resolve("existing-name.jar")));
        assertFalse(Files.exists(web));

        Path older = web(extensions, "downgrade.jar", "1.2.0.8");
        scan(older);
        assertTrue(Files.exists(older));
        assertArrayEquals(next, Files.readAllBytes(updates.resolve("existing-name.jar")));
    }

    @Test void removesOnlyByteIdenticalDuplicatesAndKeepsConflictingBuilds() throws IOException {
        Path installed = web(plugins, "current.jar", "2.0");
        Path duplicate = Files.copy(installed, extensions.resolve("duplicate.jar"));
        scan(duplicate);
        assertFalse(Files.exists(duplicate));
        Path conflict = web(extensions, "different.jar", "2.0");
        Files.write(conflict, new byte[] {1}, java.nio.file.StandardOpenOption.APPEND);
        scan(conflict);
        assertTrue(Files.exists(conflict));
        assertFalse(Files.exists(updates));
    }

    @Test void preservesUnrelatedDestinationAndConflictingPluginName() throws IOException {
        Path web = web(extensions, "incoming.jar", "2");
        Path collision = jar(plugins, "incoming.jar", "Other", "example.Main", "1", true);
        var original = Files.readAllBytes(collision);
        scan(web);
        assertTrue(Files.exists(web));
        assertArrayEquals(original, Files.readAllBytes(collision));
        Files.delete(collision);
        jar(plugins, "also-named-cerweb.jar", "CERWeb", "example.Main", "1", true);
        scan(web);
        assertTrue(Files.exists(web));
        assertFalse(Files.exists(plugins.resolve("incoming.jar")));
    }

    @Test void picksNewestMisplacedAndRespectsAnExistingPendingUpdate() throws IOException {
        Path installed = web(plugins, "current.jar", "1");
        Path newest = web(extensions, "new.jar", "3");
        byte[] next = Files.readAllBytes(newest);
        Path old = web(extensions, "old.jar", "1.3");
        Files.createDirectories(updates);
        Path pending = web(updates, "scheduled.jar", "2");
        scan(old, newest);
        assertTrue(Files.exists(installed));
        assertTrue(Files.exists(old));
        assertArrayEquals(next, Files.readAllBytes(pending));
        assertFalse(Files.exists(newest));
    }

    @Test void protectsAnotherPluginFromPapersPendingFilenameRename() throws IOException {
        web(plugins, "live.jar", "1");
        Path other = jar(plugins, "another.jar", "Other", "example.Main", "1", true);
        Files.createDirectories(updates);
        Path pending = web(updates, "another.jar", "2");
        byte[] scheduled = Files.readAllBytes(pending);
        byte[] unrelated = Files.readAllBytes(other);
        Path newVersion = web(extensions, "incoming.jar", "3");
        scan(newVersion);
        assertTrue(Files.exists(newVersion));
        assertArrayEquals(scheduled, Files.readAllBytes(pending));
        assertArrayEquals(unrelated, Files.readAllBytes(other));
    }

    @Test void treatsConflictingOrDisabledUpdateFoldersAsManualUpgrades() throws IOException {
        Path installed = web(plugins, "live.jar", "1");
        Path web = web(extensions, "new.jar", "2");
        byte[] original = Files.readAllBytes(installed);
        for (Path location : Arrays.asList(null, plugins, extensions)) {
            WebPluginInstaller.separate(List.of(web), plugins, location, Logger.getAnonymousLogger());
            assertTrue(Files.exists(web));
            assertArrayEquals(original, Files.readAllBytes(installed));
        }
    }

    private List<Path> scan(Path... jars) {
        return WebPluginInstaller.separate(List.of(jars), plugins, updates, Logger.getAnonymousLogger());
    }

    private Path web(Path folder, String name, String version) throws IOException {
        return jar(folder, name, "CERWeb", MAIN, version, true);
    }

    private Path jar(Path folder, String filename, String name, String main, String version, boolean includeMain)
            throws IOException {
        Path path = folder.resolve(filename);
        try (var jar = new JarOutputStream(Files.newOutputStream(path))) {
            jar.putNextEntry(new JarEntry("plugin.yml"));
            jar.write(("name: " + name + "\nversion: '" + version + "'\nmain: " + main + "\n")
                    .getBytes(StandardCharsets.UTF_8));
            jar.closeEntry();
            if (includeMain) {
                jar.putNextEntry(new JarEntry(main.replace('.', '/') + ".class"));
                jar.write(1);
                jar.closeEntry();
            }
        }
        return path;
    }
}
