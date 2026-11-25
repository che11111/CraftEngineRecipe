package dev.che1s.craftenginerecipe.platform.menu;

import com.github.stefvanschie.inventoryframework.adventuresupport.ComponentHolder;
import com.github.stefvanschie.inventoryframework.gui.GuiComponent;
import com.github.stefvanschie.inventoryframework.gui.GuiItem;
import com.github.stefvanschie.inventoryframework.gui.type.BrewingStandGui;
import com.github.stefvanschie.inventoryframework.gui.type.ChestGui;
import com.github.stefvanschie.inventoryframework.gui.type.CraftingTableGui;
import com.github.stefvanschie.inventoryframework.gui.type.FurnaceGui;
import com.github.stefvanschie.inventoryframework.gui.type.ModernSmithingTableGui;
import com.github.stefvanschie.inventoryframework.gui.type.StonecutterGui;
import com.github.stefvanschie.inventoryframework.gui.type.util.Gui;
import com.github.stefvanschie.inventoryframework.gui.type.util.InventoryBased;
import com.github.stefvanschie.inventoryframework.pane.StaticPane;
import com.github.stefvanschie.inventoryframework.pane.util.Slot;
import dev.che1s.craftenginerecipe.platform.menu.window.Window;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.function.IntFunction;

/** IF 只负责原生窗口及面板；业务点击统一由 CER 后端分发。 */
final class IfMenuWindowBridge implements IfMenuWindow {
    private record Target(StaticPane pane, int slot) { }

    private final Gui gui;
    private final Inventory originalInventory;
    private final Plugin plugin;
    private final Target[] targets;
    private Inventory inventory;

    IfMenuWindowBridge(Plugin plugin, Window model, IfMenuLayout layout, IntFunction<ItemStack> icons) {
        this.plugin = plugin;
        this.targets = new Target[layout.size()];
        var title = ComponentHolder.of(model.getTitle());
        this.gui = switch (model.type()) {
            case CHEST -> new ChestGui(layout.size() / 9, title, plugin);
            case CRAFTING -> new CraftingTableGui(title, plugin);
            case FURNACE -> new FurnaceGui(title, plugin);
            case SMITHING -> new ModernSmithingTableGui(title, plugin);
            case STONECUTTER -> new StonecutterGui(title, plugin);
            case BREWING -> new BrewingStandGui(title, plugin);
        };
        this.gui.setOnGlobalClick(IfMenuWindowBridge::cancel);
        this.gui.setOnTopClick(IfMenuWindowBridge::cancel);
        this.gui.setOnBottomClick(IfMenuWindowBridge::cancel);
        this.gui.setOnOutsideClick(IfMenuWindowBridge::cancel);
        this.gui.setOnGlobalDrag(IfMenuWindowBridge::cancel);
        this.gui.setOnTopDrag(IfMenuWindowBridge::cancel);
        this.gui.setOnBottomDrag(IfMenuWindowBridge::cancel);
        switch (model.type()) {
            case CHEST -> this.bind(((ChestGui) this.gui).getGuiComponent(), 9, layout.size() / 9, 0);
            case CRAFTING -> {
                CraftingTableGui gui = (CraftingTableGui) this.gui;
                this.bind(gui.getInputComponent(), 3, 3, 1);
                this.bind(gui.getOutputComponent(), 1, 1, 0);
            }
            case FURNACE -> {
                FurnaceGui gui = (FurnaceGui) this.gui;
                this.bind(gui.getIngredientComponent(), 1, 1, 0);
                this.bind(gui.getFuelComponent(), 1, 1, 1);
                this.bind(gui.getOutputComponent(), 1, 1, 2);
            }
            case SMITHING -> {
                ModernSmithingTableGui gui = (ModernSmithingTableGui) this.gui;
                this.bind(gui.getInputComponent(), 3, 1, 0);
                this.bind(gui.getResultComponent(), 1, 1, 3);
            }
            case STONECUTTER -> {
                StonecutterGui gui = (StonecutterGui) this.gui;
                this.bind(gui.getInputComponent(), 1, 1, 0);
                this.bind(gui.getResultComponent(), 1, 1, 1);
            }
            case BREWING -> {
                BrewingStandGui gui = (BrewingStandGui) this.gui;
                this.bind(gui.getFirstBottleComponent(), 1, 1, 0);
                this.bind(gui.getSecondBottleComponent(), 1, 1, 1);
                this.bind(gui.getThirdBottleComponent(), 1, 1, 2);
                this.bind(gui.getPotionIngredientComponent(), 1, 1, 3);
                this.bind(gui.getBlazePowderComponent(), 1, 1, 4);
            }
        }
        for (int slot = 0; slot < this.targets.length; slot++) this.updatePane(slot, icons.apply(slot));
        // 首次更新确定实际库存；后续动画和翻页直接刷新槽位，不重开窗口或碰玩家背包。
        this.gui.update();
        this.inventory = ((InventoryBased) this.gui).getInventory();
        this.originalInventory = this.inventory;
    }

    private static void cancel(InventoryInteractEvent event) { event.setCancelled(true); }
    private void bind(GuiComponent component, int width, int height, int offset) {
        StaticPane pane = new StaticPane(width, height);
        component.addPane(Slot.fromXY(0, 0), pane);
        for (int slot = 0; slot < width * height; slot++) this.targets[offset + slot] = new Target(pane, slot);
    }
    private void updatePane(int slot, ItemStack icon) {
        Target target = this.targets[slot];
        if (!IfMenuWindow.hasIcon(icon)) {
            target.pane().removeItem(Slot.fromIndex(target.slot()));
        } else {
            target.pane().addItem(new GuiItem(icon.clone(), this.plugin), Slot.fromIndex(target.slot()));
        }
    }

    @Override public Inventory inventory() { return this.inventory; }
    @Override public void show(Player player) { this.gui.show(player); }
    @Override public boolean owns(Inventory candidate) {
        return candidate != null && (candidate == this.inventory || candidate == this.originalInventory
                || this.originalInventory.equals(candidate) || candidate.getHolder() == this.gui
                || Gui.getGui(candidate) == this.gui);
    }
    @Override public void bindActualInventory(Inventory inventory) { this.inventory = inventory; }
    @Override public void setItem(int slot, ItemStack icon) {
        this.updatePane(slot, icon);
        this.inventory.setItem(slot, icon);
    }
    @Override public void clear() {
        for (Target target : this.targets) target.pane().removeItem(Slot.fromIndex(target.slot()));
        this.inventory.clear();
    }
}
