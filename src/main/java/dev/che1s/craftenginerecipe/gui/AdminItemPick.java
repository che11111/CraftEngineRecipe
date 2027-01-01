package dev.che1s.craftenginerecipe.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.function.Supplier;

/** 物品堆栈取自服务端配方或注册表，避免依赖客户端槽位和光标中的内容。 */
final class AdminItemPick {
    private AdminItemPick() {}

    enum Result { IGNORED, SUCCESS, FULL, UNAVAILABLE }

    static Result give(Player player, ClickType click, Supplier<ItemStack> source) {
        if ((click != ClickType.MIDDLE && click != ClickType.SWAP_OFFHAND)
                || !player.hasPermission("craftenginerecipe.admin")) return Result.IGNORED;
        ItemStack stack = source.get();
        if (stack == null || stack.isEmpty()) return Result.UNAVAILABLE;
        stack.setAmount(1);
        return player.getInventory().addItem(stack).isEmpty() ? Result.SUCCESS : Result.FULL;
    }
}
