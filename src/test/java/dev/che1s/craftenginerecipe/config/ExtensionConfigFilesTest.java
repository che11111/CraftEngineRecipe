package dev.che1s.craftenginerecipe.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import static org.junit.jupiter.api.Assertions.*;

class ExtensionConfigFilesTest {
    @TempDir Path root;

    @Test void onlyRealConfigFilesOfTheSelectedExtensionAreEditable() throws IOException {
        var dir = Files.createDirectories(root.resolve("test/config/sub"));
        Files.writeString(dir.resolve("ui.yaml"), "a: 1");
        var ext = root.resolve("test");
        Files.writeString(ext.resolve("integration.yml"), "a: 2");
        Files.writeString(ext.resolve("models.generated.yml"), "generated: true");
        Files.createDirectories(ext.resolve("lang"));
        Files.writeString(ext.resolve("lang/en_US.yml"), "name: hi");
        var outside = Files.createDirectories(root.resolve("other"));
        Files.writeString(outside.resolve("hidden.yml"), "a: 3");
        Files.createSymbolicLink(ext.resolve("config/link"), outside);
        Files.createSymbolicLink(ext.resolve("redirect.yml"), outside.resolve("hidden.yml"));
        var files = new ExtensionConfigFiles(root);
        assertEquals(List.of("config/sub/ui.yaml", "integration.yml"), files.list("test"));
        for (String name : List.of("../other/hidden.yml","config/link/hidden.yml","redirect.yml","models.generated.yml"))
            assertThrows(IOException.class, () -> files.open("test", name, false));
        assertThrows(IOException.class, () -> files.open("../other", "hidden.yml", false));
        var draft = files.open("test", "config/sub/ui.yaml", false);
        Files.move(dir, outside.resolve("sub"));
        Files.createSymbolicLink(dir, outside.resolve("sub"));
        assertThrows(IOException.class, () -> files.save("test", "config/sub/ui.yaml", draft));
    }

    @Test void pagesRoundTripCommentsWhitespaceLineEndingsAndSensitiveFields() throws IOException {
        Path target = Files.createDirectories(root.resolve("test")).resolve("config.yml");
        String original = ("# 中文 🍜 / English  \r\n").repeat(410) +
                "ftp: { enabled: true, password: 'hidden 🍜' } # 别动\r\n" +
                "secret: |-\r\n  another hidden\r\n  second line\r\n" +
                "password:\r\nprivate-key: ''\r\nlist: [{ token: abc }]\r\nvalue: 2";
        Files.writeString(target, original);
        var files = new ExtensionConfigFiles(root);
        var draft = files.open("test", "config.yml", false);
        assertTrue(draft.pageCount() > 2);
        for (int i = 0; i < draft.pageCount(); i++) {
            String text = draft.page(i);
            for (String hidden : List.of("hidden 🍜","another hidden","second line","abc"))
                assertFalse(text.contains(hidden));
            draft.edit(i, text);
        }
        assertFalse(files.save("test", "config.yml", draft));
        int last = draft.pageCount() - 1;
        draft.edit(last, draft.page(last).replace("value: 2", "value: 3"));
        assertTrue(files.save("test", "config.yml", draft));
        assertEquals(original.replace("value: 2", "value: 3"), Files.readString(target));
    }

    @Test void invalidYamlOrModifiedProtectedFieldNeverOverwritesTheFile() throws IOException {
        Path target = Files.createDirectories(root.resolve("test")).resolve("config.yml");
        String original = "ftp:\n  password: hunter42\nport: 42\n";
        Files.writeString(target, original);
        var files = new ExtensionConfigFiles(root);
        var draft = files.open("test", "config.yml", false);
        String text = draft.page(0);
        String marker = text.lines().toList().get(1).split(": ")[1];
        for (String edited : List.of("ftp: [", text + "port: 12", text.replace(marker,"new-value"),
                text.replace("ftp:", "http:"), text + "copy: " + marker, "port: 45")) {
            draft.edit(0, edited);
            assertThrows(IOException.class, () -> files.save("test", "config.yml", draft));
            assertEquals(original, Files.readString(target));
        }
    }

    @Test void concurrentAdminsCannotOverwriteEachOther() throws Exception {
        Path target = Files.createDirectories(root.resolve("test")).resolve("config.yml");
        Files.writeString(target, "value: old\n");
        var files = new ExtensionConfigFiles(root);
        var first = files.open("test", "config.yml", false);
        var second = files.open("test", "config.yml", false);
        first.edit(0, "value: one\n");
        second.edit(0, "value: two\n");
        try (var executor = Executors.newFixedThreadPool(2)) {
            var calls = List.<Callable<Boolean>>of(() -> attempt(files, first), () -> attempt(files, second));
            var result = executor.invokeAll(calls);
            assertNotEquals(result.get(0).get(), result.get(1).get());
        }
    }

    @Test void aChatPageCanBePrefilledIncludingEscapedCharacters() throws IOException {
        Path target = Files.createDirectories(root.resolve("test")).resolve("config.yml");
        String original = "# " + "\\".repeat(850) + "\nvalue: '🍜'\n";
        Files.writeString(target, original);
        var files = new ExtensionConfigFiles(root);
        var doc = files.open("test", "config.yml", true);
        assertTrue(doc.pageCount() > 2);
        for (int page = 0; page < doc.pageCount(); page++) {
            String encoded = new com.google.gson.JsonPrimitive(doc.page(page)).toString();
            assertTrue(encoded.length() <= 230);
            doc.edit(page, com.google.gson.JsonParser.parseString(encoded).getAsString());
        }
        assertFalse(files.save("test", "config.yml", doc));
    }

    private static boolean attempt(ExtensionConfigFiles files, ExtensionConfigDocument doc) throws IOException {
        try { return files.save("test", "config.yml", doc); }
        catch (ExtensionConfigFiles.Conflict conflict) { return false; }
    }
}
