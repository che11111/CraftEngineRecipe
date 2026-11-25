package dev.che1s.craftenginerecipe.recipe.query;

import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.recipe.ExternalRecipeSnapshot;
import dev.che1s.craftenginerecipe.recipe.RecipeEntry;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.concurrent.CancellationException;
import java.util.function.Function;
import java.util.function.Predicate;

/** 根据玩家当前背包计算至少有一条完整配方可满足的产物。 */
public final class CraftableRecipeService {
    private CraftableRecipeService() {
    }

    public static List<Key> find(Player player, ExternalRecipeSnapshot snapshot,
                                 Predicate<RecipeEntry> visible,
                                 Function<ItemStack, Key> inventoryKey) {
        return find(snapshot, captureInventoryCounts(player, inventoryKey), visible);
    }

    static List<Key> find(ExternalRecipeSnapshot snapshot, Map<Key, Integer> available,
                          Predicate<RecipeEntry> visible) {
        return find(snapshot.entries().stream().filter(visible).toList(), available);
    }

    /** 纯数据求解器；异步调用前须先在玩家所属调度器上采集可见性和背包快照。 */
    public static List<Key> find(List<RecipeEntry> visibleEntries, Map<Key, Integer> available) {
        return find(visibleEntries, available, () -> false);
    }

    /** 已取消的请求直接停止，避免被误认为计算完成且无法合成。 */
    public static List<Key> find(List<RecipeEntry> visibleEntries, Map<Key, Integer> available,
                                 BooleanSupplier cancelled) {
        Set<Key> results = new LinkedHashSet<>();
        for (RecipeEntry entry : visibleEntries) {
            checkCancellation(cancelled);
            if (entry.display() == null) continue;
            if (!canCraft(entry.display().ingredients(), available, cancelled)) continue;
            for (var result : entry.display().results()) {
                results.add(ExternalRecipeSnapshot.key(result.item()));
            }
        }
        return List.copyOf(results);
    }

    public static Map<Key, Integer> captureInventoryCounts(Player player, Function<ItemStack, Key> inventoryKey) {
        Map<Key, Integer> counts = new HashMap<>();
        List<ItemStack> stacks = new ArrayList<>();
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack != null) stacks.add(stack);
        }
        ItemStack offhand = player.getInventory().getItemInOffHand();
        if (offhand != null) stacks.add(offhand);
        for (ItemStack stack : stacks) {
            if (stack.getType().isAir() || stack.getAmount() <= 0) continue;
            Key key = inventoryKey.apply(stack);
            if (key != null) counts.merge(key, stack.getAmount(), Integer::sum);
        }
        return Map.copyOf(counts);
    }

    private static boolean canCraft(List<RecipeIngredient> ingredients, Map<Key, Integer> available,
                                    BooleanSupplier cancelled) {
        Map<Key, Integer> indices = new LinkedHashMap<>();
        List<Demand> demands = new ArrayList<>();
        long required = 0;
        for (RecipeIngredient ingredient : ingredients) {
            checkCancellation(cancelled);
            if (ingredient.role() == RecipeIngredient.Role.INFO) continue;
            Set<Integer> choices = new LinkedHashSet<>();
            for (var choice : ingredient.choices()) {
                Key key = ExternalRecipeSnapshot.key(choice);
                if (available.getOrDefault(key, 0) >= ingredient.amount()) {
                    choices.add(indices.computeIfAbsent(key, ignored -> indices.size()));
                }
            }
            if (choices.isEmpty()) return false;
            demands.add(new Demand(ingredient.amount(), choices.stream().mapToInt(Integer::intValue).sorted().toArray()));
            required += ingredient.amount();
        }
        if (demands.isEmpty()) return false;
        int[] counts = new int[indices.size()];
        indices.forEach((key, index) -> counts[index] = available.getOrDefault(key, 0));
        if (Arrays.stream(counts).asLongStream().sum() < required) return false;

        // 唯一可用候选必须先分配；其扣除可能让另一个材料项也变为唯一候选。
        boolean changed;
        do {
            changed = false;
            for (var iterator = demands.iterator(); iterator.hasNext();) {
                Demand demand = iterator.next();
                int only = -1;
                for (int choice : demand.choices()) {
                    if (counts[choice] < demand.amount()) continue;
                    if (only >= 0) { only = -2; break; }
                    only = choice;
                }
                if (only == -1) return false;
                if (only >= 0) {
                    counts[only] -= demand.amount();
                    iterator.remove();
                    changed = true;
                }
            }
        } while (changed);
        if (demands.isEmpty()) return true;

        // 同数量材料可作为不可拆分的单位，用容量匹配精确求解，避免排列同一库存。
        Map<Integer, Integer> frequencies = new LinkedHashMap<>();
        demands.forEach(demand -> frequencies.merge(demand.amount(), 1, Integer::sum));
        int commonAmount = frequencies.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
        List<Demand> common = new ArrayList<>();
        List<Demand> exceptional = new ArrayList<>();
        for (Demand demand : demands) (demand.amount() == commonAmount ? common : exceptional).add(demand);
        if (exceptional.isEmpty()) return matching(common, counts, commonAmount, cancelled);
        exceptional.sort(Comparator.comparingInt((Demand demand) -> demand.choices().length)
                .thenComparing(Comparator.comparingInt(Demand::amount).reversed()));
        return assignExceptional(exceptional, common, counts, commonAmount, cancelled);
    }

    /** 混合数量仍需原子候选分配；迭代回溯防止大量原料耗尽调用栈，失败状态只计算一次。 */
    private static boolean assignExceptional(List<Demand> exceptional, List<Demand> common,
                                             int[] counts, int commonAmount, BooleanSupplier cancelled) {
        int size = exceptional.size();
        int[] next = new int[size + 1];
        int[] selected = new int[size];
        SearchState[] states = new SearchState[size + 1];
        Set<SearchState> failed = new HashSet<>();
        int depth = 0;
        while (depth >= 0) {
            checkCancellation(cancelled);
            boolean exhausted = false;
            if (states[depth] == null) {
                states[depth] = new SearchState(depth, counts.clone());
                exhausted = failed.contains(states[depth]);
                if (!exhausted && depth == size) {
                    if (matching(common, counts, commonAmount, cancelled)) return true;
                    exhausted = true;
                }
                if (!exhausted) {
                    for (int index = depth; index < size; index++) {
                        if (!hasChoice(exceptional.get(index), counts)) { exhausted = true; break; }
                    }
                }
            }
            if (!exhausted) {
                Demand demand = exceptional.get(depth);
                int choice = -1;
                while (next[depth] < demand.choices().length) {
                    int candidate = demand.choices()[next[depth]++];
                    if (counts[candidate] >= demand.amount()) { choice = candidate; break; }
                }
                if (choice >= 0) {
                    selected[depth] = choice;
                    counts[choice] -= demand.amount();
                    depth++;
                    states[depth] = null;
                    next[depth] = 0;
                    continue;
                }
            }
            failed.add(states[depth]);
            if (--depth >= 0) counts[selected[depth]] += exceptional.get(depth).amount();
        }
        return false;
    }

    private static boolean hasChoice(Demand demand, int[] counts) {
        for (int choice : demand.choices()) if (counts[choice] >= demand.amount()) return true;
        return false;
    }

    private static boolean matching(List<Demand> demands, int[] counts, int amount, BooleanSupplier cancelled) {
        Map<List<Integer>, Integer> groups = new LinkedHashMap<>();
        for (Demand demand : demands) {
            checkCancellation(cancelled);
            List<Integer> choices = Arrays.stream(demand.choices())
                    .filter(choice -> counts[choice] >= amount).boxed().toList();
            if (choices.isEmpty()) return false;
            groups.merge(choices, 1, Integer::sum);
        }
        long capacity = Arrays.stream(counts).mapToLong(count -> count / amount).sum();
        if (capacity < demands.size()) return false;
        int itemOffset = 1 + groups.size();
        int sink = itemOffset + counts.length;
        Flow flow = new Flow(sink + 1);
        int groupIndex = 1;
        for (var group : groups.entrySet()) {
            flow.add(0, groupIndex, group.getValue());
            for (int choice : group.getKey()) flow.add(groupIndex, itemOffset + choice, group.getValue());
            groupIndex++;
        }
        for (int index = 0; index < counts.length; index++) flow.add(itemOffset + index, sink, counts[index] / amount);
        return flow.maximum(0, sink, demands.size(), cancelled) == demands.size();
    }

    private static void checkCancellation(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new CancellationException();
    }

    private record Demand(int amount, int[] choices) {}

    private record SearchState(int depth, int[] counts) {
        @Override public boolean equals(Object other) {
            return other instanceof SearchState state && this.depth == state.depth && Arrays.equals(this.counts, state.counts);
        }
        @Override public int hashCode() { return 31 * this.depth + Arrays.hashCode(this.counts); }
    }

    /** Dinic；图只保留候选材料和合并后的需求，不依赖玩家或 Bukkit 状态。 */
    private static final class Flow {
        private final List<List<Edge>> edges;
        private final int[] levels;
        private final int[] next;
        private Flow(int size) {
            this.edges = new ArrayList<>(size);
            for (int index = 0; index < size; index++) this.edges.add(new ArrayList<>());
            this.levels = new int[size];
            this.next = new int[size];
        }
        private void add(int from, int to, int capacity) {
            if (capacity <= 0) return;
            Edge forward = new Edge(to, this.edges.get(to).size(), capacity);
            Edge reverse = new Edge(from, this.edges.get(from).size(), 0);
            this.edges.get(from).add(forward);
            this.edges.get(to).add(reverse);
        }
        private int maximum(int source, int sink, int required, BooleanSupplier cancelled) {
            int result = 0;
            while (result < required && this.levels(source, sink)) {
                checkCancellation(cancelled);
                Arrays.fill(this.next, 0);
                int pushed;
                while (result < required && (pushed = this.push(source, sink, required - result)) > 0) result += pushed;
            }
            return result;
        }
        private boolean levels(int source, int sink) {
            Arrays.fill(this.levels, -1);
            int[] queue = new int[this.levels.length];
            int start = 0, end = 0;
            queue[end++] = source;
            this.levels[source] = 0;
            while (start < end) {
                int node = queue[start++];
                for (Edge edge : this.edges.get(node)) {
                    if (edge.capacity <= 0 || this.levels[edge.to] >= 0) continue;
                    this.levels[edge.to] = this.levels[node] + 1;
                    queue[end++] = edge.to;
                }
            }
            return this.levels[sink] >= 0;
        }
        private int push(int node, int sink, int limit) {
            if (node == sink) return limit;
            List<Edge> adjacent = this.edges.get(node);
            for (; this.next[node] < adjacent.size(); this.next[node]++) {
                Edge edge = adjacent.get(this.next[node]);
                if (edge.capacity <= 0 || this.levels[edge.to] != this.levels[node] + 1) continue;
                int pushed = this.push(edge.to, sink, Math.min(limit, edge.capacity));
                if (pushed <= 0) continue;
                edge.capacity -= pushed;
                this.edges.get(edge.to).get(edge.reverse).capacity += pushed;
                return pushed;
            }
            return 0;
        }
        private static final class Edge {
            private final int to;
            private final int reverse;
            private int capacity;
            private Edge(int to, int reverse, int capacity) { this.to = to; this.reverse = reverse; this.capacity = capacity; }
        }
    }
}
