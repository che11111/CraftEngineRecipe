package dev.che1s.craftenginerecipe.integration.customfishing;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;

final class ReflectedCustomFishingDataSource implements CustomFishingDataSource {
    private static final String API = "net.momirealms.customfishing.api.BukkitCustomFishingPlugin";
    private static final String CONTEXT = "net.momirealms.customfishing.api.mechanic.context.Context";
    private static final String CRAFTENGINE_ITEMS =
            "net.momirealms.craftengine.bukkit.api.CraftEngineItems";

    private final Plugin source;
    private final CustomFishingReflection reflection;
    private final Logger logger;
    private final Set<String> warned = new LinkedHashSet<>();
    private Object api;
    private Object itemManager;
    private Object lootManager;

    ReflectedCustomFishingDataSource(Plugin source, Logger logger) {
        this.source = source;
        this.reflection = new CustomFishingReflection(source.getClass().getClassLoader());
        this.logger = logger == null
                ? Logger.getLogger(ReflectedCustomFishingDataSource.class.getName()) : logger;
    }

    @Override
    public boolean ready() {
        return this.source != null && this.source.isEnabled()
                && this.api() != null && this.itemManager() != null && this.lootManager() != null;
    }

    @Override
    public List<LootView> loots() {
        if (!ready()) return List.of();
        Object registered = call(this.lootManager, "getRegisteredLoots");
        if (!(registered instanceof Collection<?> collection)) return List.of();
        List<LootView> result = new ArrayList<>();
        for (Object loot : collection) {
            LootView view = view(loot);
            if (view != null && !view.id().isBlank()) result.add(view);
        }
        result.sort(Comparator.comparing(LootView::id));
        return List.copyOf(result);
    }

    @Override
    public ItemStack lootIcon(LootView loot) {
        if (loot == null || !ready()) return null;
        if ("ITEM".equalsIgnoreCase(loot.type())) {
            ItemStack built = buildInternal(loot.id());
            return usable(built) ? built : null;
        }
        Material fallback = switch (loot.type().toUpperCase(Locale.ROOT)) {
            case "ENTITY" -> loot.id().toLowerCase(Locale.ROOT).contains("skeleton")
                    ? Material.SKELETON_SKULL : Material.NAME_TAG;
            case "BLOCK" -> Material.BARREL;
            default -> Material.COD;
        };
        return new ItemStack(fallback);
    }

    @Override
    public ItemStack itemIcon(String itemId) {
        if (!ready() || itemId == null || itemId.isBlank()) return null;
        // 同名 CraftEngine 展示物品可能拥有独立的说明和耐久规则。
        ItemStack nativeRod = buildInternal(itemId);
        if (usable(nativeRod)) return nativeRod;
        ItemStack craftEngine = buildCraftEngineItem(conventionalCraftEngineId(itemId));
        return usable(craftEngine) ? craftEngine : null;
    }

    @Override
    public String craftEngineItemId(ItemStack icon) {
        if (!usable(icon)) return null;
        Class<?> items = this.reflection.type(CRAFTENGINE_ITEMS);
        if (items == null) return null;
        try {
            Object key = this.reflection.call(items, "getCustomItemId", icon);
            if (key == null) return null;
            Object value = this.reflection.call(key, "asString");
            String id = value == null ? key.toString() : String.valueOf(value);
            return id.matches("[a-z0-9_.-]+:[a-z0-9/._-]+") ? id : null;
        } catch (RuntimeException | LinkageError error) {
            warnOnce("craftengine-item-id", error);
            return null;
        }
    }

    @Override
    public long runtimeFingerprint() {
        long hash = 1125899906842597L;
        for (LootView loot : loots()) {
            hash = hash * 31 + loot.id().hashCode();
            hash = hash * 31 + loot.nick().hashCode();
            hash = hash * 31 + loot.type().hashCode();
            hash = hash * 31 + loot.groups().hashCode();
            hash = hash * 31 + (loot.instantGame() ? 1 : 0);
            hash = hash * 31 + (loot.disableGame() ? 1 : 0);
        }
        Object ids = call(this.itemManager, "getItemIDs");
        if (ids instanceof Collection<?> collection) hash = hash * 31 + collection.hashCode();
        return hash;
    }

    private LootView view(Object loot) {
        String id = string(call(loot, "id"));
        if (id.isBlank()) return null;
        Object rawGroups = call(loot, "lootGroup");
        List<String> groups = rawGroups instanceof String[] values
                ? List.of(values) : List.of();
        return new LootView(
                id,
                string(call(loot, "nick")),
                string(call(loot, "type")),
                groups,
                bool(call(loot, "instantGame")),
                bool(call(loot, "disableGame")),
                bool(call(loot, "disableStats")),
                bool(call(loot, "showInFinder")),
                bool(call(loot, "preventGrabbing")));
    }

    private ItemStack buildInternal(String itemId) {
        try {
            Class<?> context = this.reflection.type(CONTEXT);
            if (context == null) return null;
            Object playerContext = this.reflection.call(context, "player", (Object) null);
            Object built = call(this.itemManager, "buildInternal", playerContext, itemId);
            return built instanceof ItemStack stack ? stack.clone() : null;
        } catch (RuntimeException | LinkageError error) {
            warnOnce("item/" + itemId, error);
            return null;
        }
    }

    private ItemStack buildCraftEngineItem(String itemId) {
        if (itemId == null || itemId.isBlank()) return null;
        Class<?> items = this.reflection.type(CRAFTENGINE_ITEMS);
        if (items == null) return null;
        try {
            Object definition = this.reflection.call(items, "byId", itemId);
            if (definition == null) return null;
            Object built = this.reflection.call(definition, "buildBukkitItem", (Object) null);
            return built instanceof ItemStack stack ? stack.clone() : null;
        } catch (RuntimeException | LinkageError error) {
            warnOnce("craftengine-build/" + itemId, error);
            return null;
        }
    }

    private Object api() {
        if (this.api != null) return this.api;
        Class<?> type = this.reflection.type(API);
        if (type == null) return null;
        try {
            this.api = this.reflection.call(type, "getInstance");
            return this.api;
        } catch (RuntimeException | LinkageError error) {
            warnOnce("api", error);
            return null;
        }
    }

    private Object itemManager() {
        if (this.itemManager != null) return this.itemManager;
        Object instance = api();
        if (instance == null) return null;
        try {
            this.itemManager = call(instance, "getItemManager");
            return this.itemManager;
        } catch (RuntimeException | LinkageError error) {
            warnOnce("item-manager", error);
            return null;
        }
    }

    private Object lootManager() {
        if (this.lootManager != null) return this.lootManager;
        Object instance = api();
        if (instance == null) return null;
        try {
            this.lootManager = call(instance, "getLootManager");
            return this.lootManager;
        } catch (RuntimeException | LinkageError error) {
            warnOnce("loot-manager", error);
            return null;
        }
    }

    private Object call(Object receiver, String method, Object... arguments) {
        return this.reflection.call(receiver, method, arguments);
    }

    private void warnOnce(String key, Throwable error) {
        if (this.warned.size() >= 100 || !this.warned.add(key)) return;
        String message = error.getMessage();
        this.logger.warning("CustomFishing recipe import (" + key + "): "
                + (message == null ? error.getClass().getSimpleName() : message));
    }

    private static boolean usable(ItemStack stack) {
        return stack != null && stack.getType() != Material.AIR && stack.getAmount() > 0;
    }

    private static String conventionalCraftEngineId(String itemId) {
        String normalized = itemId == null ? "" : itemId.trim().toLowerCase(Locale.ROOT);
        if (normalized.isBlank()) return "";
        return normalized.contains(":") ? normalized : "customfishing:" + normalized;
    }

    private static boolean bool(Object value) {
        return value instanceof Boolean bool && bool;
    }

    private static String string(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
