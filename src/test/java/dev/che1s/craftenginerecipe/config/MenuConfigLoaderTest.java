package dev.che1s.craftenginerecipe.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class MenuConfigLoaderTest {
    @TempDir Path resources;

    @Test
    void aReloadSharesParsedFilesAcrossPagesAndKeepsItsOwnSnapshot() throws Exception {
        Path menu = this.resources.resolve("cer_menu_test/menu/browse.yml");
        Path language = this.resources.resolve("cer_menu_test/lang/en_US.yml");
        Files.createDirectories(menu.getParent());
        Files.createDirectories(language.getParent());
        Files.writeString(menu, "pages: [namespaces, workstations]\nbrowser:\n  title: Before\n");
        Files.writeString(language, "display-name: Original\n");
        MenuConfigLoader first = this.loader();
        first.prepare(List.of("cer_menu_test"), List.of("en_US"));
        var layout = first.layout("cer_menu_test", MenuView.NAMESPACES);
        assertSame(layout, first.layout("cer_menu_test", MenuView.WORKSTATIONS));

        Files.writeString(menu, "pages: [namespaces, workstations]\nbrowser:\n  title: After\n");
        Files.writeString(language, "display-name: Updated\n");
        assertEquals("Before", first.layout("cer_menu_test", MenuView.NAMESPACES).getString("browser.title"));
        assertEquals("Original", first.language("cer_menu_test", "en_US").getString("display-name"));
        MenuConfigLoader next = this.loader();
        assertEquals("After", next.layout("cer_menu_test", MenuView.NAMESPACES).getString("browser.title"));
        assertEquals("Updated", next.language("cer_menu_test", "en_US").getString("display-name"));
    }

    @Test
    void invalidReloadDoesNotMutateThePreviousDocuments() throws Exception {
        Path menu = this.resources.resolve("cer_menu_test/menu/browse.yml");
        Files.createDirectories(menu.getParent());
        Files.writeString(menu, "pages: [namespaces]\nbrowser:\n  title: Working\n");
        var previous = this.loader().layout("cer_menu_test", MenuView.NAMESPACES);
        Files.writeString(menu, "pages: [broken\n");
        assertThrows(IllegalStateException.class,
                () -> this.loader().layout("cer_menu_test", MenuView.NAMESPACES));
        assertEquals("Working", previous.getString("browser.title"));
    }

    private MenuConfigLoader loader() {
        return new MenuConfigLoader(this.resources, ignored -> null, Logger.getAnonymousLogger());
    }
}
