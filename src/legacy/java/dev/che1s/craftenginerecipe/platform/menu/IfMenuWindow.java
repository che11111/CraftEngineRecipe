package dev.che1s.craftenginerecipe.platform.menu;

import dev.che1s.craftenginerecipe.platform.menu.window.Window;
import org.bukkit.entity.Player;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.function.IntFunction;

/** 原生库存驱动，测试可替换该驱动而不加载服务端内部容器。 */
interface IfMenuWindow {
    /** 空气只有三种枚举值，直接比较即可避免渲染时查询物品注册表。 */
    static boolean hasIcon(ItemStack icon) {
        if (icon == null) return false;
        Material type = icon.getType();
        return type != Material.AIR && type != Material.CAVE_AIR && type != Material.VOID_AIR;
    }

    @FunctionalInterface
    interface Factory {
        IfMenuWindow create(Plugin plugin, Window model, IfMenuLayout layout, IntFunction<ItemStack> icons);
    }

    Inventory inventory();
    void show(Player player);
    boolean owns(Inventory candidate);
    void bindActualInventory(Inventory inventory);
    void setItem(int slot, ItemStack icon);
    void clear();
}
