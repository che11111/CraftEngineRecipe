package dev.che1s.craftenginerecipe.command;

import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class CerCommandTest {
    @Test
    void itemIdMessageShowsTheAddressAndKeepsTheCommandInsideButtons(@TempDir Path data) {
        var language = new LanguageManager(data, name -> getClass().getResourceAsStream("/" + name),
                Logger.getAnonymousLogger()).view("zh_CN");
        String id = "cer-item:slimefun/slimefun:grandmas_walking_stick";
        String command = "/cer openrecipe Alex " + id;
        var message = CerCommand.itemIdMessage(language, "Alex", id);
        String visible = PlainTextComponentSerializer.plainText().serialize(message);
        assertEquals("[CER] " + id + "\n[复制该物品在CER的ID] [复制打开该配方页的指令] [打开该物品配方页面]", visible);
        var buttons = message.children().stream().filter(c -> c.clickEvent() != null).toList();
        for (var button : buttons) {
            assertNotNull(button.hoverEvent());
            assertEquals(List.of("[", "]"), button.children().stream()
                    .filter(c -> c.hasDecoration(net.kyori.adventure.text.format.TextDecoration.BOLD))
                    .map(c -> PlainTextComponentSerializer.plainText().serialize(c)).toList());
        }
        assertEquals(List.of(ClickEvent.copyToClipboard(id), ClickEvent.copyToClipboard(command),
                        ClickEvent.runCommand(command)),
                message.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList());
    }
}
