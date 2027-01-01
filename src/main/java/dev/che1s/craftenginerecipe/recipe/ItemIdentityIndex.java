package dev.che1s.craftenginerecipe.recipe;

import dev.che1s.craftenginerecipe.api.RecipeItem;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** 由快照持有的外部物品样本，仅与同材质物品比较。 */
public final class ItemIdentityIndex {
    public static final ItemIdentityIndex EMPTY = new ItemIdentityIndex(Map.of());
    private final Map<Material, List<Candidate>> candidates;

    private ItemIdentityIndex(Map<Material, List<Candidate>> candidates) {
        this.candidates = candidates;
    }

    /** 只读比较两个物品堆，不克隆物品，也不修改数量或元数据。 */
    public Key find(ItemStack stack) {
        if (stack == null) return null;
        for (Candidate candidate : this.candidates.getOrDefault(stack.getType(), List.of())) {
            if (candidate.icon().isSimilar(stack)) return candidate.key();
        }
        return null;
    }

    /** 为已在所属线程持有物品目录的调用方保留的兼容构造方式。 */
    static ItemIdentityIndex capture(Map<Key, RecipeItem> items) {
        Builder builder = new Builder();
        items.forEach((key, item) -> {
            builder.encounter(key);
            if ("cer_external".equals(key.namespace()) && item.hasIcon()) builder.capture(key, item.icon());
        });
        return builder.build();
    }

    private record Candidate(Key key, ItemStack icon) {}

    static final class Builder {
        private final Map<Key, Integer> order = new HashMap<>();
        private final Map<Material, TreeMap<Integer, Candidate>> candidates = new EnumMap<>(Material.class);

        void encounter(Key key) {
            if ("cer_external".equals(key.namespace())) this.order.computeIfAbsent(key, ignored -> this.order.size());
        }

        /** 独占持有目录在全局线程中采集的图标副本。 */
        void capture(Key key, ItemStack ownedIcon) {
            // 相同的展示材质可能代表不同的事件或工作站。
            if (!"cer_external".equals(key.namespace()) || ownedIcon == null || !ownedIcon.hasItemMeta()) return;
            this.encounter(key);
            this.candidates.computeIfAbsent(ownedIcon.getType(), ignored -> new TreeMap<>())
                    .putIfAbsent(this.order.get(key), new Candidate(key, ownedIcon));
        }

        /** 仅复制引用；所有 Bukkit 访问均已在 capture() 中完成。 */
        ItemIdentityIndex build() {
            Map<Material, List<Candidate>> immutable = new EnumMap<>(Material.class);
            this.candidates.forEach((material, candidates) -> immutable.put(material, List.copyOf(candidates.values())));
            return new ItemIdentityIndex(Collections.unmodifiableMap(immutable));
        }
    }
}
