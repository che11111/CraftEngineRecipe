package dev.che1s.craftenginerecipe.platform.menu;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;

/** 菜单点击事件，仅暴露 Bukkit 与 CER 自有类型。 */
public class ClickEvent {
    private final Player player;
    private final ClickType type;
    private final InventoryClickEvent original;
    private final Gui gui;
    private boolean cancelled;

    public ClickEvent(Player player, ClickType type, InventoryClickEvent original, Gui gui) {
        this.player = player;
        this.type = type;
        this.original = original;
        this.gui = gui;
    }

    public Player getPlayer() { return this.player; }
    public ClickType getClickType() { return this.type; }
    public Player player() { return this.player; }
    public ClickType clickType() { return this.type; }
    public Gui gui() { return this.gui; }
    public boolean isCancelled() { return this.original == null ? this.cancelled : this.original.isCancelled(); }
    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
        if (this.original != null) this.original.setCancelled(cancelled);
    }
}
