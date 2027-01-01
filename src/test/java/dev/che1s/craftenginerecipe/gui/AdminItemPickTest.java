package dev.che1s.craftenginerecipe.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class AdminItemPickTest {
    @Test
    void onlyAdminPickAndOffhandClicksCanReadTheItemSource() {
        for (ClickType click : ClickType.values()) {
            assertEquals(AdminItemPick.Result.IGNORED, AdminItemPick.give(player(false, null), click,
                    () -> fail("Unprivileged click reached item source")));
            if (click != ClickType.MIDDLE && click != ClickType.SWAP_OFFHAND) {
                assertEquals(AdminItemPick.Result.IGNORED, AdminItemPick.give(player(true, null), click,
                        () -> fail("Unrelated click reached item source")));
            }
        }
    }

    @Test
    void givesOneCopyOrReportsFullStorageWithoutTouchingCursorOrDroppingItems() {
        for (ClickType click : List.of(ClickType.MIDDLE, ClickType.SWAP_OFFHAND)) {
            for (boolean full : List.of(false, true)) {
                var inserted = new AtomicInteger();
                ItemStack copy = new ItemStack() {
                    @Override public boolean isEmpty() { return false; }
                    @Override public void setAmount(int amount) { assertEquals(1, amount); }
                };
                var inventory = (PlayerInventory) Proxy.newProxyInstance(PlayerInventory.class.getClassLoader(),
                        new Class<?>[]{PlayerInventory.class}, (ignored, method, args) -> {
                            assertEquals("addItem", method.getName());
                            assertArrayEquals(new ItemStack[]{copy}, (ItemStack[]) args[0]);
                            inserted.incrementAndGet();
                            var remaining = new HashMap<Integer, ItemStack>();
                            if (full) remaining.put(0, copy);
                            return remaining;
                        });
                assertEquals(full ? AdminItemPick.Result.FULL : AdminItemPick.Result.SUCCESS,
                        AdminItemPick.give(player(true, inventory), click, () -> copy));
                assertEquals(1, inserted.get());
            }
        }
        assertEquals(AdminItemPick.Result.UNAVAILABLE, AdminItemPick.give(player(true, null), ClickType.MIDDLE, () -> null));
    }

    private static Player player(boolean allowed, PlayerInventory inventory) {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (ignored, method, args) -> switch (method.getName()) {
                    case "hasPermission" -> {
                        assertEquals("craftenginerecipe.admin", args[0]);
                        yield allowed;
                    }
                    case "getInventory" -> {
                        assertNotNull(inventory);
                        yield inventory;
                    }
                    default -> throw new AssertionError(method.getName());
                });
    }
}
