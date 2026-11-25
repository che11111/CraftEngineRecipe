package dev.che1s.craftenginerecipe.platform.menu.item;

import org.bukkit.inventory.ItemStack;

/** 菜单图标提供器，不公开内部持有的物品副本。 */
public final class ItemWrapper {
    private final ItemStack stack;
    public ItemWrapper(ItemStack stack) { this.stack = stack == null ? null : stack.clone(); }
    public ItemStack get() { return this.stack == null ? null : this.stack.clone(); }
}
