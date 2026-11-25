package dev.che1s.craftenginerecipe.platform.menu;

import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;
import dev.che1s.craftenginerecipe.platform.menu.gui.SlotElement;
import org.bukkit.inventory.ItemStack;

import java.util.function.IntConsumer;

/** 将 CER 槽位模型适配到菜单库，动态查询只发生在当前可见槽位。 */
final class ModernGuiBinding implements AutoCloseable {
    private final Gui model;
    private final xyz.xenondevs.invui.gui.Gui gui;
    private final IntConsumer refresh;

    ModernGuiBinding(Gui model) {
        this.model = model;
        this.gui = xyz.xenondevs.invui.gui.Gui.empty(model.getWidth(), model.getHeight());
        for (int slot = 0; slot < model.getSize(); slot++) {
            final int index = slot;
            this.gui.setItem(slot, xyz.xenondevs.invui.item.Item.builder()
                    .setItemProvider(player -> {
                        SlotElement element = model.getSlotElement(index);
                        ItemStack icon = element instanceof SlotElement.Item item
                                ? item.item().render(player, model.context(index))
                                : model.background() == null ? null : model.background().get();
                        return icon == null ? xyz.xenondevs.invui.item.ItemProvider.EMPTY
                                : new xyz.xenondevs.invui.item.ItemWrapper(icon);
                    })
                    .addClickHandler(click -> {
                        SlotElement element = model.getSlotElement(index);
                        if (element instanceof SlotElement.Item item) {
                            item.item().handleClick(click.clickType(), click.player(),
                                    new ClickEvent(click.player(), click.clickType(), null, model.context(index)));
                        }
                    }).build());
        }
        this.refresh = slot -> {
            if (slot < 0) this.gui.notifyWindows();
            else this.gui.notifyWindows(slot);
        };
        this.model.onSlotChange(this.refresh);
    }

    xyz.xenondevs.invui.gui.Gui gui() { return this.gui; }
    @Override public void close() { this.model.removeSlotChangeHandler(this.refresh); }
}
