package dev.che1s.craftenginerecipe.integration.customfishing;

import org.bukkit.inventory.ItemStack;

import java.util.List;

interface CustomFishingDataSource {
    boolean ready();

    List<LootView> loots();

    ItemStack lootIcon(LootView loot);

    ItemStack itemIcon(String itemId);

    default String craftEngineItemId(ItemStack icon) {
        return null;
    }

    long runtimeFingerprint();

    record LootView(String id, String nick, String type, List<String> groups,
                    boolean instantGame, boolean disableGame, boolean disableStats,
                    boolean showInFinder, boolean preventGrabbing) {
        public LootView {
            id = id == null ? "" : id;
            nick = nick == null ? "" : nick;
            type = type == null || type.isBlank() ? "ITEM" : type;
            groups = groups == null ? List.of() : List.copyOf(groups);
        }
    }
}
