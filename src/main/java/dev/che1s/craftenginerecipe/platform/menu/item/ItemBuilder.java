package dev.che1s.craftenginerecipe.platform.menu.item;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/** 仅构建 Bukkit 元数据，兼容 Java 21 与 Paper 1.21。 */
public final class ItemBuilder {
    private final ItemStack stack;
    public ItemBuilder(Material material) { this.stack = new ItemStack(material); }
    public ItemBuilder(ItemStack stack) { this.stack = stack.clone(); }
    public ItemBuilder setName(Component name) {
        ItemMeta meta = this.stack.getItemMeta();
        if (meta != null) { meta.displayName(name); this.stack.setItemMeta(meta); }
        return this;
    }
    public ItemBuilder setLore(List<Component> lore) {
        ItemMeta meta = this.stack.getItemMeta();
        if (meta != null) { meta.lore(lore); this.stack.setItemMeta(meta); }
        return this;
    }
    public ItemBuilder setGlint(Boolean glint) {
        ItemMeta meta = this.stack.getItemMeta();
        if (meta != null) { meta.setEnchantmentGlintOverride(glint); this.stack.setItemMeta(meta); }
        return this;
    }
    public ItemStack build() { return this.stack.clone(); }
}
