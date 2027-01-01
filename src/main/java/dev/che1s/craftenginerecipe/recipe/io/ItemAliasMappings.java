package dev.che1s.craftenginerecipe.recipe.io;

import dev.che1s.craftenginerecipe.api.CerItemId;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.recipe.ExternalRecipeSnapshot;
import net.momirealms.craftengine.core.util.Key;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 精确或星号通配符形式的 CER 物品地址别名。 */
public final class ItemAliasMappings {
    private static final int MAX_RESOLUTION_STEPS = 256;
    private static final String ITEM_PREFIX = "cer-item:";
    private static final ItemAliasMappings EMPTY = new ItemAliasMappings(Map.of(), List.of());

    private final Map<String, RecipeItem> exact;
    private final List<Rule> patterns;

    private ItemAliasMappings(Map<String, RecipeItem> exact, List<Rule> patterns) {
        this.exact = Map.copyOf(exact);
        this.patterns = List.copyOf(patterns);
    }

    public static ItemAliasMappings empty() {
        return EMPTY;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** 保留原物品的本地化、图标与 Lore，只转换其身份。 */
    public RecipeItem resolve(RecipeItem item) {
        if (this == EMPTY) return item;
        String original = CerItemId.format(item);
        String resolved = follow(original, null);
        if (original.equals(resolved)) return item;
        RecipeItem identity = CerItemId.parse(resolved);
        return new RecipeItem(identity.provider(), identity.id(), item.icon(), item.name(), item.lore(),
                item.localizedNames(), item.localizedLore());
    }

    /** 将 API 配方的物品映射到与 YAML 配方相同的索引身份。 */
    public DisplayRecipe resolveRecipe(DisplayRecipe recipe) {
        if (this == EMPTY) return recipe;
        RecipeWorkstation station = recipe.workstation();
        RecipeItem icon = resolve(station.icon());
        RecipeItem displayIcon = station.displayIcon() == null ? null : resolve(station.displayIcon());
        if (icon != station.icon() || displayIcon != station.displayIcon()) {
            station = new RecipeWorkstation(station.id(), icon, station.name(), station.localizedText(), displayIcon, station.query());
        }
        List<RecipeIngredient> ingredients = mapChanged(recipe.ingredients(), ingredient -> {
            List<RecipeItem> choices = mapChanged(ingredient.choices(), this::resolve);
            return choices == ingredient.choices() ? ingredient : new RecipeIngredient(choices, ingredient.amount(),
                    ingredient.slot(), ingredient.role(), ingredient.query());
        });
        List<RecipeResult> results = mapChanged(recipe.results(), result -> {
            RecipeItem item = resolve(result.item());
            return item == result.item() ? result : new RecipeResult(item, result.amount(), result.slot(),
                    result.note(), result.viewerLore(), result.query());
        });
        if (station == recipe.workstation() && ingredients == recipe.ingredients() && results == recipe.results()) return recipe;
        return new DisplayRecipe(recipe.id(), station, recipe.layout(), ingredients, results, recipe.description(),
                recipe.permission(), recipe.visibility());
    }

    private static <T> List<T> mapChanged(List<T> original, UnaryOperator<T> mapper) {
        List<T> updated = null;
        for (int index = 0; index < original.size(); index++) {
            T old = original.get(index);
            T mapped = mapper.apply(old);
            if (old != mapped) {
                if (updated == null) updated = new ArrayList<>(original);
                updated.set(index, mapped);
            }
        }
        return updated == null ? original : updated;
    }

    public Key resolveKey(Key key) {
        if (this == EMPTY) return key;
        RecipeItem original = ExternalRecipeSnapshot.identity(key);
        RecipeItem mapped = resolve(original);
        return original == mapped ? key : ExternalRecipeSnapshot.key(mapped);
    }

    public String resolveAddress(String address) {
        return follow(CerItemId.format(CerItemId.parse(address)), null);
    }

    public Map<String, RecipeItem> exactAliases() {
        return this.exact;
    }

    /** validated 在加载时复用已校验的后继链，实际查询时为 null。 */
    private String follow(String address, Set<String> validated) {
        String current = address;
        Set<String> visited = null;
        int wildcardSteps = 0;
        while (validated == null || !validated.contains(current)) {
            RecipeItem target = this.exact.get(current);
            String next;
            if (target != null) {
                next = CerItemId.format(target);
            } else {
                next = wildcardTarget(current);
                if (next == null) break;
                if (++wildcardSteps > MAX_RESOLUTION_STEPS)
                    throw new IllegalArgumentException("item alias chain exceeds " + MAX_RESOLUTION_STEPS + " wildcard mappings");
            }
            if (visited == null) visited = new LinkedHashSet<>();
            if (!visited.add(current))
                throw new IllegalArgumentException("item alias cycle: " + String.join(" -> ", visited) + " -> " + current);
            current = next;
        }
        if (validated != null && visited != null) validated.addAll(visited);
        return current;
    }

    private String wildcardTarget(String address) {
        for (Rule rule : this.patterns) {
            Matcher matcher = rule.matcher().matcher(address);
            if (matcher.matches()) return rule.apply(matcher);
        }
        return null;
    }

    private static String normalizeAddress(String address) {
        if (!CerItemId.isAddress(address)) {
            throw new IllegalArgumentException("expected cer-item:<provider>/<item-id>");
        }
        if (address.indexOf('*') < 0) return CerItemId.format(CerItemId.parse(address));
        int slash = address.indexOf('/', ITEM_PREFIX.length());
        if (slash <= ITEM_PREFIX.length() || slash == address.length() - 1) {
            throw new IllegalArgumentException("expected cer-item:<provider>/<item-id>");
        }
        if (address.chars().anyMatch(Character::isWhitespace) || address.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("item address patterns cannot contain whitespace or control characters");
        }
        String provider = address.substring(ITEM_PREFIX.length(), slash);
        String itemId = address.substring(slash + 1);
        String sample = ITEM_PREFIX + provider.replace("*", "aliasprobe") + "/" + itemId.replace("*", "aliasprobe");
        CerItemId.parse(sample);
        if (provider.equals("craftengine") && itemId.startsWith("minecraft:")) provider = "minecraft";
        return ITEM_PREFIX + provider + "/" + itemId;
    }

    public static final class Builder {
        private final Map<String, RecipeItem> exact = new LinkedHashMap<>();
        private final Map<String, Rule> patterns = new LinkedHashMap<>();

        public Builder add(String source, String target) {
            String from = normalizeAddress(source);
            String to = normalizeAddress(target);
            if (from.indexOf('*') < 0) {
                if (to.indexOf('*') >= 0) throw new IllegalArgumentException("exact item alias target contains a wildcard: " + to);
                RecipeItem identity = CerItemId.parse(to);
                RecipeItem previous = exact.putIfAbsent(from, identity);
                if (previous != null && !previous.equals(identity))
                    throw new IllegalArgumentException("conflicting targets for item alias " + from);
                return this;
            }
            Rule previous = patterns.get(from);
            if (previous != null) {
                if (!previous.target().equals(to))
                    throw new IllegalArgumentException("conflicting targets for item alias " + from);
                return this;
            }
            Rule added = Rule.create(from, to);
            for (Rule rule : patterns.values()) {
                if (rule.literalCount() != added.literalCount()) continue;
                if (rule.target().equals(to) && to.indexOf('*') < 0) continue;
                if (patternsOverlap(rule.provider(), added.provider()) && patternsOverlap(rule.item(), added.item()))
                    throw new IllegalArgumentException("overlapping item alias patterns have equal priority: "
                            + rule.source() + " and " + from);
            }
            patterns.put(from, added);
            return this;
        }

        public ItemAliasMappings build() {
            if (exact.isEmpty() && patterns.isEmpty()) return EMPTY;
            List<Rule> ordered = patterns.values().stream()
                    .sorted(Comparator.comparingInt(Rule::literalCount).reversed()).toList();
            var mappings = new ItemAliasMappings(exact, ordered);
            mappings.checkCycles();
            return mappings;
        }
    }

    private void checkCycles() {
        Set<String> validated = new HashSet<>();
        for (String address : exact.keySet()) follow(address, validated);
        for (Rule rule : patterns) follow(rule.sample(), validated);
    }

    private static boolean patternsOverlap(String left, String right) {
        ArrayDeque<State> pending = new ArrayDeque<>();
        Set<State> visited = new LinkedHashSet<>();
        pending.add(new State(0, 0));
        while (!pending.isEmpty()) {
            State state = pending.removeFirst();
            if (!visited.add(state)) continue;
            int i = state.left();
            int j = state.right();
            if (i == left.length() && j == right.length()) return true;
            boolean leftStar = i < left.length() && left.charAt(i) == '*';
            boolean rightStar = j < right.length() && right.charAt(j) == '*';
            if (leftStar) pending.add(new State(i + 1, j));
            if (rightStar) pending.add(new State(i, j + 1));
            if (leftStar && j < right.length() && !rightStar) pending.add(new State(i, j + 1));
            if (rightStar && i < left.length() && !leftStar) pending.add(new State(i + 1, j));
            if (i < left.length() && j < right.length() && !leftStar && !rightStar
                    && left.charAt(i) == right.charAt(j)) pending.add(new State(i + 1, j + 1));
        }
        return false;
    }

    private record State(int left, int right) {}

    private record Rule(String source, String target, String provider, String item, Pattern matcher, int literalCount) {
        static Rule create(String source, String target) {
            int count = (int) source.chars().filter(character -> character == '*').count();
            int targetCount = (int) target.chars().filter(character -> character == '*').count();
            if (targetCount > count)
                throw new IllegalArgumentException("item alias target has more wildcards than its source: " + source);
            int slash = source.indexOf('/');
            String provider = source.substring(0, slash);
            String item = source.substring(slash + 1);
            String regex = glob(provider, "([^/]*?)") + "/" + glob(item, "(.*?)");
            return new Rule(source, target, provider, item, Pattern.compile(regex), source.length() - count);
        }

        private static String glob(String pattern, String capture) {
            return java.util.Arrays.stream(pattern.split("\\*", -1)).map(Pattern::quote)
                    .collect(java.util.stream.Collectors.joining(capture));
        }

        String apply(Matcher matcher) {
            StringBuilder result = new StringBuilder();
            int capture = 1;
            for (char character : this.target.toCharArray()) {
                if (character == '*') result.append(matcher.group(capture++));
                else result.append(character);
            }
            return CerItemId.format(CerItemId.parse(result.toString()));
        }

        String sample() {
            StringBuilder result = new StringBuilder();
            int capture = 0;
            for (char character : this.source.toCharArray()) {
                if (character == '*') result.append("aliasprobe").append(capture++);
                else result.append(character);
            }
            return result.toString();
        }
    }
}
