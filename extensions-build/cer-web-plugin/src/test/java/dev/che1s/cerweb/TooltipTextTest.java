package dev.che1s.cerweb;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

class TooltipTextTest {
    @Test
    void preservesLocalizedStyledArgumentsAndSiblingColours() {
        var tooltip = new TooltipText(java.util.Locale.CHINA, key -> key.equals("test.count") ? "%2$s × %1$s (100%%)" : null);
        var component = Component.translatable("test.count", Component.text(2), Component.text("晶体",
                TextColor.color(0xabcdef), TextDecoration.BOLD)).append(Component.text("!", NamedTextColor.RED));
        assertEquals("§#abcdef§l晶体§r × 2 (100%)§c!", tooltip.write(component));
        assertEquals("未命名", tooltip.write(Component.translatable("test.missing", "未命名")));
    }
}
