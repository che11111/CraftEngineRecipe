package dev.che1s.craftenginerecipe.api.extension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 描述玩家破坏方块时的掉落物，此战利品上下文不涉及爆炸。 */
public final class HarvestRules {
    public record Harvest(List<String> correctTools, Integer breakPower, List<Drop> drops, boolean partial) {}
    public record Drop(String item, int min, int max, String method, String chance, boolean fortune) {}

    // 从低位到高位依次表示普通采集、剪刀、精准采集、带精准采集的剪刀。
    private static final Pattern ITEM_ID = Pattern.compile("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+");
    private record Branch(String path, String item, Amount amount, Rates chances) {}
    private final Map<Branch, Integer> branches = new LinkedHashMap<>();
    private boolean partial;

    public static Harvest parse(Map<?, ?> loot, Map<?, ?> settings, String blockItemId) {
        HarvestRules rules = new HarvestRules();
        var tools = new LinkedHashSet<String>();
        for (Object tool : list(field(settings, "correct_tools", "correct-tools"))) {
            try {
                String value = String.valueOf(tool);
                tools.add(value.startsWith("#") ? "#" + itemId(value.substring(1)) : itemId(value));
            } catch (UnsupportedRule ignored) {
                rules.partial = true;
            }
        }
        Integer power = null;
        Object rawPower = field(settings, "required_break_power", "required-break-power");
        if (rawPower != null) {
            try {
                power = integer(rawPower);
            } catch (UnsupportedRule ignored) {
                rules.partial = true;
            }
        }
        if (tools.isEmpty() && Boolean.parseBoolean(String.valueOf(field(settings, "require_correct_tools", "require-correct-tools")))) {
            rules.partial = true;
        }
        if (loot != null && !loot.isEmpty()) {
            if (!loot.containsKey("pools")) rules.partial = true;
            int index = 0;
            for (Object pool : list(loot.get("pools"))) {
                String path = Integer.toString(index++);
                try {
                    rules.pool(path, section(pool), list(loot.get("functions")));
                } catch (UnsupportedRule | ArithmeticException ignored) {
                    // 遇到无法识别的条件或函数时跳过该掉落，以免误报为必定掉落。
                    rules.partial = true;
                }
            }
        }
        var drops = new ArrayList<Drop>();
        rules.branches.forEach((branch, methods) -> addDrop(drops, branch, methods));
        return new Harvest(List.copyOf(tools), power, List.copyOf(drops), rules.partial);
    }

    private void pool(String path, Map<?, ?> pool, List<?> tableFunctions) {
        var entries = list(pool.get("entries"));
        if (entries.isEmpty()) return;
        // 多个条目的选择取决于权重和玩家幸运值，只有单一候选项的选中概率固定。
        require(entries.size() == 1 && integer(or(pool.get("rolls"), 1)) == 1
                && integer(or(field(pool, "bonus_rolls", "bonus-rolls"), 0)) == 0);
        var functions = new ArrayList<Object>(list(pool.get("functions")));
        functions.addAll(tableFunctions);
        for (int method = 1; method <= 8; method <<= 1) {
            try {
                Rates active = conditions(pool, method);
                if (!active.impossible()) entry(path, section(entries.getFirst()), method, active, functions);
            } catch (UnsupportedRule | ArithmeticException ignored) {
                partial = true;
            }
        }
    }

    /** 在已到达当前条目的前提下，计算它被展开的条件概率。 */
    private Rates entry(String path, Map<?, ?> entry, int method, Rates reach, List<?> outerFunctions) {
        Rates enabled = conditions(entry, method);
        Rates selected = reach.times(enabled);
        if (selected.impossible()) return Rates.NEVER;
        switch (type(entry)) {
            case "alternatives" -> {
                Rates remaining = Rates.ALWAYS;
                int index = 0;
                for (Object child : list(entry.get("children"))) {
                    Rates accepted = entry(path + "/" + index++, section(child), method, selected.times(remaining), outerFunctions);
                    remaining = remaining.times(accepted.inverted());
                    if (remaining.impossible()) break;
                }
                return enabled.times(remaining.inverted());
            }
            case "empty" -> { return enabled; }
            case "item" -> {
                require(integer(or(entry.get("quality"), 0)) == 0);
                if (integer(or(entry.get("weight"), 1)) <= 0) return enabled;
                String item = itemId(field(entry, "item", "id"));
                Amount amount = new Amount(1, 1, false);
                for (Object function : list(entry.get("functions"))) amount = amount.apply(section(function), method);
                for (Object function : outerFunctions) amount = amount.apply(section(function), method);
                require(amount.min > 0 && amount.max >= amount.min);
                branches.merge(new Branch(path, item, amount, selected), method, (previous, next) -> previous | next);
                return enabled;
            }
            default -> throw new UnsupportedRule();
        }
    }

    private static void addDrop(List<Drop> drops, Branch branch, int methods) {
        String chance = branch.chances.values.stream().map(value -> BigDecimal.valueOf(value * 100)
                .round(new java.math.MathContext(6)).stripTrailingZeros().toPlainString() + "%")
                .collect(Collectors.joining(" / "));
        for (Method method : Method.describe(methods)) {
            drops.add(new Drop(branch.item, branch.amount.min, branch.amount.max, method.id(), chance, branch.amount.fortune));
        }
    }

    /** 各页面对应互斥的采集条件，无条件掉落池出现在所有适用页面中。 */
    public static Map<String, List<Drop>> pages(List<Drop> drops) {
        if (drops.isEmpty()) return Map.of("all", List.of());
        var groups = new LinkedHashMap<Map<Drop, Long>, Integer>();
        var contents = new LinkedHashMap<Map<Drop, Long>, List<Drop>>();
        for (int bit = 1; bit <= 8; bit <<= 1) {
            var visible = new ArrayList<Drop>();
            for (Drop drop : drops) {
                Method method = Method.valueOf(drop.method.toUpperCase(Locale.ROOT));
                if ((method.mask & bit) != 0) visible.add(drop);
            }
            if (visible.isEmpty()) continue;
            // 不同采集方式可能经由不同候选条目得到相同掉落，比较时忽略顺序。
            var signature = visible.stream().map(drop -> new Drop(drop.item, drop.min, drop.max, "all", drop.chance, drop.fortune))
                    .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
            groups.merge(signature, bit, (left, right) -> left | right);
            contents.putIfAbsent(signature, List.copyOf(visible));
        }
        var result = new LinkedHashMap<String, List<Drop>>();
        groups.forEach((signature, bits) -> {
            for (Method method : Method.describe(bits)) result.put(method.id(), contents.get(signature));
        });
        return Collections.unmodifiableMap(result);
    }

    private enum Method {
        ALL(15), SHEARS(10), NO_SHEARS(5), SILK(12), NO_SILK(3), SHEARS_OR_SILK(14),
        ORDINARY(1), SHEARS_WITHOUT_SILK(2), SILK_WITHOUT_SHEARS(4), SHEARS_AND_SILK(8);

        final int mask;
        Method(int mask) { this.mask = mask; }
        String id() { return name().toLowerCase(Locale.ROOT); }
        static List<Method> describe(int mask) {
            for (Method method : values()) if (method.mask == mask) return List.of(method);
            var methods = new ArrayList<Method>();
            for (Method method : List.of(ORDINARY, SHEARS_WITHOUT_SILK, SILK_WITHOUT_SHEARS, SHEARS_AND_SILK)) {
                if ((mask & method.mask) != 0) methods.add(method);
            }
            return methods;
        }
    }

    /** 下标 0 表示没有时运，超过表中最高等级时沿用最后一项，与 CE 的处理一致。 */
    private record Rates(List<Double> values) {
        static final Rates ALWAYS = fixed(1);
        static final Rates NEVER = fixed(0);
        static Rates fixed(double value) { return new Rates(List.of(value)); }
        static Rates test(boolean matched) { return matched ? ALWAYS : NEVER; }
        boolean impossible() { return values.stream().allMatch(chance -> chance == 0); }
        boolean certain() { return values.stream().allMatch(chance -> chance == 1); }
        double at(int level) { return values.get(Math.min(level, values.size() - 1)); }

        Rates times(Rates other) {
            if (certain()) return other;
            if (other.certain()) return this;
            var result = new ArrayList<Double>();
            for (int level = 0; level < Math.max(values.size(), other.values.size()); level++) {
                result.add(at(level) * other.at(level));
            }
            return new Rates(List.copyOf(result));
        }

        Rates inverted() {
            return new Rates(values.stream().map(chance -> 1 - chance).toList());
        }
    }

    private static Rates conditions(Map<?, ?> owner, int method) {
        return conjunction(field(owner, "conditions", "condition"), method);
    }

    private static Rates conjunction(Object terms, int method) {
        Rates result = Rates.ALWAYS;
        for (Object term : list(terms)) {
            result = result.times(condition(section(term), method));
            if (result.impossible()) break;
        }
        return result;
    }

    private static Rates condition(Map<?, ?> rule, int method) {
        Object terms = field(rule, "terms", "term");
        return switch (type(rule)) {
            case "survives_explosion", "has_player" -> Rates.ALWAYS;
            case "match_item" -> {
                var items = list(field(rule, "id", "item", "items"));
                require(!items.isEmpty() && !Boolean.parseBoolean(String.valueOf(rule.get("regex")))
                        && items.stream().allMatch(item -> itemId(item).equals("minecraft:shears")));
                yield Rates.test((method & Method.SHEARS.mask) != 0);
            }
            case "enchantment" -> {
                String predicate = String.valueOf(rule.get("predicate"));
                if (predicate.startsWith("minecraft:")) predicate = predicate.substring(10);
                yield switch (predicate) {
                    case "silk_touch>=1", "silk_touch>0" -> Rates.test((method & Method.SILK.mask) != 0);
                    case "silk_touch<=0", "silk_touch<1", "silk_touch=0", "silk_touch==0" -> Rates.test((method & Method.SILK.mask) == 0);
                    default -> throw new UnsupportedRule();
                };
            }
            case "all_of" -> conjunction(terms, method);
            case "any_of" -> {
                Rates none = Rates.ALWAYS;
                for (Object term : list(terms)) {
                    none = none.times(condition(section(term), method).inverted());
                    if (none.impossible()) break;
                }
                yield none.inverted();
            }
            case "inverted" -> conjunction(terms, method).inverted();
            case "random" -> {
                require(!rule.containsKey("id")); // 多个条件可以共用同一次具名随机判定。
                yield Rates.fixed(probability(or(rule.get("value"), 0.5)));
            }
            case "table_bonus" -> {
                require(itemId(rule.get("enchantment")).equals("minecraft:fortune"));
                var chances = list(rule.get("chances")).stream().map(HarvestRules::probability).toList();
                require(!chances.isEmpty());
                yield new Rates(chances);
            }
            default -> throw new UnsupportedRule();
        };
    }

    private record Amount(int min, int max, boolean fortune) {
        Amount apply(Map<?, ?> function, int method) {
            String type = type(function);
            if (type.equals("explosion_decay")) return this;
            Rates enabled = conditions(function, method);
            if (enabled.impossible()) return this;
            require(enabled.certain());
            return switch (type) {
                case "set_count" -> {
                    Amount count = range(field(function, "count", "amount"));
                    yield Boolean.parseBoolean(String.valueOf(function.get("add")))
                            ? new Amount(Math.addExact(min, count.min), Math.addExact(max, count.max), fortune) : count;
                }
                case "apply_bonus" -> {
                    require(itemId(function.get("enchantment")).equals("minecraft:fortune"));
                    var formula = section(function.get("formula"));
                    if (type(formula).equals("uniform_bonus_count")) {
                        int multiplier = integer(formula.get("bonus_multiplier"));
                        require(multiplier >= 0);
                        yield new Amount(min, max, fortune || multiplier > 0);
                    }
                    if (type(formula).equals("ore_drops")) yield new Amount(min, max, true);
                    require(type(formula).equals("binomial_with_bonus_count"));
                    int extra = integer(or(formula.get("extra"), 1));
                    double chance = probability(or(field(formula, "probability", "chance"), 0.5));
                    require(extra >= 0);
                    yield new Amount(Math.addExact(min, chance == 1 ? extra : 0),
                            Math.addExact(max, chance > 0 ? extra : 0), fortune || chance > 0);
                }
                default -> throw new UnsupportedRule();
            };
        }
    }

    private static Amount range(Object raw) {
        if (raw instanceof Map<?, ?> map) {
            return switch (type(map)) {
                case "uniform" -> new Amount(integer(map.get("min")), integer(map.get("max")), false);
                case "fixed", "constant" -> range(map.get("value"));
                default -> throw new UnsupportedRule();
            };
        }
        String value = String.valueOf(raw);
        int separator = value.indexOf('~');
        if (separator >= 0) return new Amount(integer(value.substring(0, separator)), integer(value.substring(separator + 1)), false);
        int count = integer(raw);
        return new Amount(count, count, false);
    }

    private static String itemId(Object raw) {
        require(raw instanceof String);
        String id = (String) raw;
        require(ITEM_ID.matcher(id).matches());
        return id.indexOf(':') >= 0 ? id : "minecraft:" + id;
    }

    private static String type(Map<?, ?> section) {
        String name = String.valueOf(section.get("type"));
        return name.startsWith("craftengine:") ? name.substring(12) : name;
    }

    private static double probability(Object raw) {
        try {
            double value = Double.parseDouble(String.valueOf(raw));
            require(value >= 0 && value <= 1);
            return value;
        } catch (NumberFormatException ignored) {
            throw new UnsupportedRule();
        }
    }

    private static int integer(Object raw) {
        try {
            return new BigDecimal(String.valueOf(raw).trim()).intValueExact();
        } catch (NumberFormatException | ArithmeticException ignored) {
            throw new UnsupportedRule();
        }
    }

    private static Object field(Map<?, ?> map, String... names) {
        if (map == null) return null;
        for (String name : names) if (map.containsKey(name)) return map.get(name);
        return null;
    }

    private static Object or(Object value, Object fallback) { return value != null ? value : fallback; }

    private static Map<?, ?> section(Object value) {
        if (value instanceof Map<?, ?> map) return map;
        throw new UnsupportedRule();
    }

    private static List<?> list(Object value) {
        if (value == null) return List.of();
        if (value instanceof List<?> list) return list;
        if (value instanceof Collection<?> collection) return new ArrayList<>(collection);
        return List.of(value);
    }

    private static void require(boolean valid) { if (!valid) throw new UnsupportedRule(); }

    private static final class UnsupportedRule extends RuntimeException {
        UnsupportedRule() { super(null, null, false, false); }
    }
}
