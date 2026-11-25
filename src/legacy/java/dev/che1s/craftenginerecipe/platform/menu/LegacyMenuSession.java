package dev.che1s.craftenginerecipe.platform.menu;

import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;
import dev.che1s.craftenginerecipe.platform.menu.gui.SlotElement;
import dev.che1s.craftenginerecipe.platform.menu.window.BrewingWindow;
import dev.che1s.craftenginerecipe.platform.menu.window.FurnaceWindow;
import dev.che1s.craftenginerecipe.platform.menu.window.Window;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.logging.Logger;

/** 一个 IF 原生库存与业务模型之间的会话，关闭前清空所有展示物品。 */
final class LegacyMenuSession {
    private final PlatformMenuBackend backend;
    private final Window window;
    private final IfMenuLayout layout;
    private final List<Runnable> detach = new ArrayList<>();
    private IfMenuWindow handle;
    private Inventory inventory;
    private boolean disposed;
    private boolean closing;

    LegacyMenuSession(PlatformMenuBackend backend, Window window) {
        this.backend = backend;
        this.window = window;
        this.layout = IfMenuLayout.create(window);
    }

    Window window() { return this.window; }
    IfMenuLayout layout() { return this.layout; }
    Inventory inventory() { return this.inventory; }
    boolean owns(Inventory candidate) {
        return candidate != null && (candidate == this.inventory || this.handle != null && this.handle.owns(candidate));
    }
    boolean visible() { return this.owns(this.window.getViewer().getOpenInventory().getTopInventory()); }
    boolean closing() { return this.closing || this.disposed; }

    void open() {
        this.handle = this.backend.createWindow(this.window, this.layout, this::icon);
        this.inventory = this.handle.inventory();
        // 原生合成库存填入材料后可能重算结果，因此在打开前再按输入、产物顺序刷新。
        this.render();
        this.handle.show(this.window.getViewer());
        Inventory actual = this.window.getViewer().getOpenInventory().getTopInventory();
        if (!this.owns(actual)) {
            this.clearDisplay();
            this.dispose(InventoryCloseEvent.Reason.PLUGIN, this.backend.logger());
            return;
        }
        // IF 的锻造、切石窗口会为 Bukkit 视图创建另一个库存包装器。
        this.handle.bindActualInventory(actual);
        this.inventory = actual;
        for (Gui source : this.layout.sources()) {
            IntConsumer listener = slot -> this.changed(source, slot);
            source.onSlotChange(listener);
            this.detach.add(() -> source.removeSlotChangeHandler(listener));
        }
        this.backend.opened(this);
        this.render();
        this.progress();
        this.window.notifyOpened();
    }

    private void changed(Gui source, int changedSlot) {
        if (this.closing()) return;
        for (int slot = 0; slot < this.layout.size(); slot++) {
            IfMenuLayout.Cell cell = this.layout.cell(slot);
            if (cell != null && cell.gui() == source && (changedSlot < 0 || cell.slot() == changedSlot)) this.renderSlot(slot);
        }
        int result = this.layout.resultSlot();
        if (result >= 0) this.renderSlot(result);
        this.progress();
    }

    private void render() {
        if (this.closing() || this.handle == null) return;
        int result = this.layout.resultSlot();
        for (int slot = 0; slot < this.layout.size(); slot++) if (slot != result) this.renderSlot(slot);
        if (result >= 0) this.renderSlot(result);
    }

    private void renderSlot(int slot) {
        if (!this.closing()) this.handle.setItem(slot, this.icon(slot));
    }

    ItemStack icon(int slot) {
        if (this.closing()) return null;
        IfMenuLayout.Cell cell = this.layout.cell(slot);
        if (cell == null) return null;
        SlotElement element = cell.gui().getSlotElement(cell.slot());
        ItemStack icon = element instanceof SlotElement.Item item
                ? item.item().render(this.window.getViewer(), cell.gui().context(cell.slot()))
                : cell.gui().background() == null ? null : cell.gui().background().get();
        if (IfMenuWindow.hasIcon(icon)) {
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                meta.getPersistentDataContainer().set(this.backend.displayKey(), PersistentDataType.BYTE, (byte) 1);
                icon.setItemMeta(meta);
            }
        }
        return icon;
    }

    void clicked(ClickEvent event, int rawSlot) {
        if (this.closing()) return;
        if (rawSlot < 0) {
            this.window.notifyOutsideClick(event);
        } else {
            IfMenuLayout.Cell cell = this.layout.cell(rawSlot);
            if (cell != null && cell.gui().getSlotElement(cell.slot()) instanceof SlotElement.Item item) {
                item.item().handleClick(event.clickType(), this.window.getViewer(), event);
            }
        }
    }

    Gui context(int rawSlot) {
        IfMenuLayout.Cell cell = this.layout.cell(rawSlot);
        return cell == null ? this.window.getUpperGui() : cell.gui().context(cell.slot());
    }

    @SuppressWarnings({"deprecation", "removal"})
    private void progress() {
        if (!this.visible() || this.closing()) return;
        InventoryView view = this.window.getViewer().getOpenInventory();
        if (this.window instanceof FurnaceWindow furnace) {
            view.setProperty(InventoryView.Property.TICKS_FOR_CURRENT_SMELTING, 200);
            view.setProperty(InventoryView.Property.COOK_TIME, fraction(furnace.cookProgress(), 200));
            view.setProperty(InventoryView.Property.TICKS_FOR_CURRENT_FUEL, 200);
            view.setProperty(InventoryView.Property.BURN_TIME, fraction(furnace.burnProgress(), 200));
        } else if (this.window instanceof BrewingWindow brewing) {
            view.setProperty(InventoryView.Property.BREW_TIME, fraction(1 - brewing.brewProgress(), 400));
            view.setProperty(InventoryView.Property.FUEL_TIME, fraction(brewing.fuelProgress(), 20));
        }
    }
    private static int fraction(double value, int scale) { return (int) Math.round(Math.max(0, Math.min(1, value)) * scale); }

    /** 合成台的原版关闭流程会返还矩阵，必须在该流程之前清空顶层展示库存。 */
    void clearDisplay() {
        this.closing = true;
        if (this.handle != null) this.handle.clear();
        else if (this.inventory != null) this.inventory.clear();
    }

    void closeInventory() {
        this.clearDisplay();
        if (this.visible()) this.window.getViewer().closeInventory();
    }

    void dispose(InventoryCloseEvent.Reason reason, Logger logger) {
        if (this.disposed) return;
        this.disposed = true;
        this.detach.forEach(Runnable::run);
        this.detach.clear();
        this.window.notifyClosed(reason, logger);
    }
}
