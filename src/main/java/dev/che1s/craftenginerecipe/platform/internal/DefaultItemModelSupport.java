package dev.che1s.craftenginerecipe.platform.internal;

import dev.che1s.craftenginerecipe.platform.ItemModelSupport;
import dev.che1s.craftenginerecipe.platform.ModelResources;

import net.momirealms.craftengine.bukkit.api.CraftEngineItems;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.lang.reflect.Method;
import java.util.Map;

/** 统一处理新版物品模型与旧版 CraftEngine 模型载体。 */
public final class DefaultItemModelSupport implements ItemModelSupport {
    public static final String BLANK_ITEM = "cer_legacy_models:blank";
    private static final NamespacedKey ORIGINAL_MODEL = new NamespacedKey("craftenginerecipe", "gui_model");
    private static final Method SET_MODEL = RuntimeApi.optionalMethod(ItemMeta.class, "setItemModel", NamespacedKey.class);
    private static final Method GET_MODEL = RuntimeApi.optionalMethod(ItemMeta.class, "getItemModel");
    private volatile Map<String, String> aliases = Map.of();
    private final ModelResources resources;

    public DefaultItemModelSupport() {
        this.resources = SET_MODEL != null && GET_MODEL != null ? new NativeItemModelResources()
                : new LegacyItemModelResources(configured -> this.aliases = Map.copyOf(configured));
    }

    @Override
    public ModelResources resources() {
        return this.resources;
    }

    /**
     * 返回应用模型后的载体；旧版可能换成 CraftEngine 物品，调用方需接收返回值。
     * 显示名称与提示文本应在此方法之后设置，避免覆盖模型载体的来源身份。
     */
    @Override
    public ItemStack apply(ItemStack stack, String model) {
        if (stack == null || model == null || model.isBlank()) return stack;
        String normalized = normalize(model);
        if (normalized == null) return stack;
        if (SET_MODEL != null && GET_MODEL != null) {
            ItemMeta meta = stack.getItemMeta();
            if (meta == null) return stack;
            RuntimeApi.invoke(SET_MODEL, meta, NamespacedKey.fromString(normalized));
            stack.setItemMeta(meta);
            return stack;
        }

        // CustomModelData 由 CE 统一分配；直接使用来源载体可避免与其他资源包编号冲突。
        String itemId = "minecraft:air".equals(normalized) ? BLANK_ITEM
                : aliases.getOrDefault(normalized, normalized);
        try {
            var definition = CraftEngineItems.byId(Key.of(itemId));
            if (definition == null) return vanillaCarrier(stack, normalized);
            ItemStack carrier = definition.buildBukkitItem();
            if (carrier == null || carrier.getType().isAir()) return stack;
            carrier.setAmount(stack.getAmount());
            ItemMeta meta = carrier.getItemMeta();
            if (meta != null) {
                meta.getPersistentDataContainer().set(ORIGINAL_MODEL, PersistentDataType.STRING, normalized);
                carrier.setItemMeta(meta);
            }
            return carrier;
        } catch (RuntimeException | LinkageError unavailable) {
            // 无法解析的模型保留可见回退图标，不将未知内容伪装为透明按钮。
            return vanillaCarrier(stack, normalized);
        }
    }

    @Override
    public boolean has(ItemMeta meta) {
        return get(meta) != null;
    }

    @Override
    public String get(ItemMeta meta) {
        if (meta == null) return null;
        if (GET_MODEL != null) {
            Object model = RuntimeApi.invoke(GET_MODEL, meta);
            if (model != null) return model.toString();
        }
        var data = meta.getPersistentDataContainer();
        return data == null ? null : data.get(ORIGINAL_MODEL, PersistentDataType.STRING);
    }

    static String normalize(String model) {
        if (model == null || model.isBlank()) return null;
        String value = model.trim();
        if (!value.contains(":")) value = "minecraft:" + value;
        return value.matches("[a-z0-9_.-]+:[a-z0-9/._-]+") ? value : null;
    }

    private static ItemStack vanillaCarrier(ItemStack fallback, String model) {
        if (!model.startsWith("minecraft:") || model.equals("minecraft:air")) return fallback;
        String path = model.substring("minecraft:".length()).replaceFirst("^(?:item|block)/", "");
        Material material = Material.matchMaterial(path);
        if (material == null || !material.isItem() || material.isAir()) return fallback;
        ItemStack stack = new ItemStack(material, fallback.getAmount());
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(ORIGINAL_MODEL, PersistentDataType.STRING, model);
            stack.setItemMeta(meta);
        }
        return stack;
    }

}
