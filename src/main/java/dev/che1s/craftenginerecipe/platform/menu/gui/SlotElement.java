package dev.che1s.craftenginerecipe.platform.menu.gui;

/** 旧版只读菜单目前只需要物品槽位。 */
public sealed interface SlotElement permits SlotElement.Item {
    record Item(dev.che1s.craftenginerecipe.platform.menu.item.Item item) implements SlotElement { }
}
