package dev.che1s.craftenginerecipe.platform.menu;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;

/** 保留业务回调使用的查看者、点击类型及所属页面。 */
public final class Click extends ClickEvent {
    public Click(Player player, ClickType type, InventoryClickEvent original, Gui gui) {
        super(player, type, original, gui);
    }
}
