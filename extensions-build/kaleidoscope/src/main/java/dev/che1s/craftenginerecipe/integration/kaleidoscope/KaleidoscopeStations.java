package dev.che1s.craftenginerecipe.integration.kaleidoscope;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.SourceText;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static dev.che1s.craftenginerecipe.integration.kaleidoscope.KaleidoscopeRecipeSource.*;

/** 读取附属模块已解析标签、应用成品覆盖的运行时配方。 */
final class KaleidoscopeStations {
    private final String namespace;
    private final SourceText text;
    private final String permission;
    private final List<DisplayRecipe> out;

    private KaleidoscopeStations(String namespace, SourceText text, boolean requirePermission, List<DisplayRecipe> out) {
        this.namespace = namespace;
        this.text = text;
        this.permission = requirePermission ? namespace + ".recipe.browse" : null;
        this.out = out;
    }

    static void append(Object module, SourceText text, boolean requirePermission, List<DisplayRecipe> out) {
        String namespace = key(call(module, "namespace"));
        var stations = new KaleidoscopeStations(namespace, text, requirePermission, out);
        switch (namespace) {
            case "kaleidoscope_grilling" -> {
                stations.workstations(module);
                stations.threading(module);
            }
            case "kaleidoscope_tavern" -> {
                stations.workstations(module);
                stations.cellar(module);
            }
            case "kaleidoscope_world_liquor" -> stations.freezer(module);
            case "kaleidoscope_nether" -> stations.starDust(module);
        }
    }

    private void workstations(Object module) {
        for (Object recipe : collection(call(call(module, "recipes"), "all"))) {
            String type = key(call(recipe, "station"));
            String name = switch (type) {
                case "grill" -> "烧烤架";
                case "oil_press" -> "榨油器";
                case "shaker" -> "雪克杯";
                default -> null;
            };
            if (name == null) continue;
            List<RecipeIngredient> inputs = groups(recipe);
            String carrier = key(call(recipe, "carrier"));
            if (type.equals("shaker") && carrier.isBlank()) carrier = "kaleidoscope_tavern:empty_glassware";
            if (!carrier.isBlank() && !carrier.equals("minecraft:air")) addCarrier(inputs, List.of(carrier));
            List<RecipeResult> outputs = new ArrayList<>();
            outputs.add(result(recipe));
            if (type.equals("oil_press")) {
                // 每批压榨四块油饼，count 为出油桶数，油渣数量独立计算。
                String remainder = key(call(recipe, "remainder"));
                if (!remainder.isBlank()) outputs.add(new RecipeResult(item(remainder), 4, -1, ""));
            }
            // ticks 不是统一的加工时长。雪克杯的松手区间右端不含在内。
            String instruction = switch (type) {
                case "shaker" -> {
                    Object shaker = call(call(module, "brewingSettings"), "shaker");
                    yield text.deferred("station.shaker", "摇晃雪克杯，在第 {start} 至 {end} 刻松手。",
                            "start", number(call(shaker, "recipeStart")), "end", number(call(shaker, "recipeEnd")) - 1);
                }
                case "oil_press" -> text.deferred("station.oil_press", "用铁砧压榨，油会流入附近的容器。");
                default -> text.deferred("station.grill", "点火、刷油，将烤串翻面四次后调味。");
            };
            add(type, name, call(recipe, "id"), inputs, outputs, instruction);
        }
    }

    private void threading(Object module) {
        for (Object recipe : collection(call(call(module, "skewers"), "recipes"))) {
            List<RecipeIngredient> inputs = groups(recipe);
            inputs.add(ingredient("minecraft:stick", 1, RecipeIngredient.Role.INGREDIENT));
            add("threading", "穿串", call(recipe, "raw"), inputs,
                    List.of(new RecipeResult(item(call(recipe, "result")), 1, -1, "")),
                    text.deferred("station.threading", "副手拿木棍，主手按顺序穿入食材。"));
        }
    }

    private void cellar(Object module) {
        Object fluids = call(module, "barrelFluids");
        Map<String, Integer> batches = new HashMap<>();
        for (Object recipe : collection(call(call(module, "pressingRecipes"), "all"))) {
            String fluid = key(call(recipe, "fluid"));
            Object bucket = call(fluids, "empty", "minecraft:bucket", fluid, 1000);
            // 压汁桶在找不到整桶映射时不允许踩压，液体 ID 本身也不是物品。
            if (bucket == null || number(call(bucket, "amount")) != 1000) continue;
            int amount = number(call(recipe, "amount"));
            var fruit = choices(call(recipe, "ingredients"), RecipeIngredient.Role.INGREDIENT);
            int portions = Math.ceilDiv(1000, amount);
            var inputs = List.of(new RecipeIngredient(fruit.choices(), portions, -1, fruit.role()),
                    ingredient("minecraft:bucket", 1, RecipeIngredient.Role.CONTAINER));
            // PressingRecipes 不公开配置键，同一种果汁可以有多种榨法。
            int index = batches.merge(fluid, 1, Integer::sum);
            add("pressing_tub", "压汁桶", fluid + "/" + index, inputs,
                    List.of(new RecipeResult(item(call(bucket, "filled")), 1, -1, "")),
                    text.deferred("station.pressing_tub", "每份原料可踩出 {amount} mB 果汁，满 1000 mB 后用空桶取出。",
                            "amount", amount));
        }
        int capacity = number(call(call(call(module, "brewingSettings"), "barrel"), "capacityMb"));
        for (Object recipe : collection(call(call(module, "barrelRecipes"), "all"))) {
            if (!Boolean.TRUE.equals(call(module, "allowsBrewing", recipe))) continue;
            List<RecipeIngredient> inputs = groups(recipe);
            int servings = inputs.isEmpty() ? 16 : 1;
            inputs.addFirst(liquid(fluids, key(call(recipe, "fluid")), capacity));
            addCarrier(inputs, collection(call(recipe, "carriers")));
            add("barrel", "发酵桶", call(recipe, "id"), inputs,
                    List.of(new RecipeResult(item(call(recipe, "result")), servings, -1, "")),
                    text.deferred("station.barrel", "加入 {amount} mB 液体和配料，合盖发酵后用龙头取酒。出酒量取决于配料数量。",
                            "amount", capacity));
        }
    }

    private void freezer(Object module) {
        Object fluids = call(call(module, "tavern"), "barrelFluids");
        for (Object recipe : collection(call(call(module, "freezerRecipes"), "all"))) {
            List<RecipeIngredient> inputs = groups(recipe);
            String fluid = key(call(recipe, "fluid"));
            int amount = number(call(recipe, "amount"));
            inputs.addFirst(liquid(fluids, fluid, amount));
            addCarrier(inputs, collection(call(recipe, "carriers")));
            add("freezer", "冰柜", call(recipe, "id"), inputs, List.of(result(recipe)),
                    text.deferred("station.freezer", "注入 {amount} mB 的 {fluid}，冷冻 {ticks} 刻。",
                            "fluid", fluid, "amount", amount, "ticks", number(call(recipe, "ticks"))));
        }
    }

    private static RecipeIngredient liquid(Object fluids, String fluid, int amount) {
        // 冰柜可用一整桶注入不足一桶的配方。实际消耗的 mB 数仍在工艺说明中显示。
        Object bucket = call(fluids, "empty", "minecraft:bucket", fluid, 1000);
        if (bucket != null) {
            int volume = number(call(bucket, "amount"));
            return ingredient(call(bucket, "filled"), Math.ceilDiv(amount, volume), RecipeIngredient.Role.INGREDIENT);
        }
        if (fluid.equals("minecraft:milk")) {
            return ingredient("minecraft:milk_bucket", 1, RecipeIngredient.Role.INGREDIENT);
        }
        // 自定义液体可能只能用专用容器装取，避免将未知流体误加入配方查询索引。
        RecipeItem note = item("minecraft:bucket").withName(fluid + " (" + amount + " mB)");
        return new RecipeIngredient(List.of(note), 1, -1, RecipeIngredient.Role.INFO);
    }

    private void starDust(Object module) {
        if (!(call(call(module, "stars"), "recipes") instanceof Map<?, ?> recipes)) {
            throw new IllegalStateException("KC star dust recipes is not a map");
        }
        recipes.forEach((id, recipe) -> add("star_dust", "下界之星粉末", id, List.of(
                        choices(call(recipe, "inputs"), RecipeIngredient.Role.INGREDIENT),
                        ingredient(namespace + ":star_dust", 1, RecipeIngredient.Role.INGREDIENT)),
                List.of(result(recipe)), text.deferred("station.star_dust", "在背包中拿起下界之星粉末，右键点击要升级的物品。")));
    }

    private static List<RecipeIngredient> groups(Object recipe) {
        var inputs = new ArrayList<RecipeIngredient>();
        for (Object group : collection(call(recipe, "ingredients"))) {
            inputs.add(choices(group, RecipeIngredient.Role.INGREDIENT));
        }
        return inputs;
    }

    private static RecipeIngredient choices(Object group, RecipeIngredient.Role role) {
        List<RecipeItem> choices = collection(group).stream().map(KaleidoscopeRecipeSource::key)
                .sorted().map(KaleidoscopeRecipeSource::item).toList();
        return new RecipeIngredient(choices, 1, -1, role);
    }

    private static void addCarrier(List<RecipeIngredient> inputs, Collection<?> carriers) {
        if (!carriers.isEmpty()) inputs.add(choices(carriers, RecipeIngredient.Role.CONTAINER));
    }

    private static RecipeResult result(Object recipe) {
        return new RecipeResult(item(call(recipe, "result")), number(call(recipe, "count")), -1, "");
    }

    private void add(String type, String name, Object recipeId, List<RecipeIngredient> inputs,
                     List<RecipeResult> outputs, String instruction) {
        if (inputs.stream().anyMatch(i -> i.choices().isEmpty())) return;
        String icon = type.equals("threading") ? "minecraft:stick" : namespace + ":" + type;
        var station = new RecipeWorkstation("kc:" + type, item(icon),
                text.deferred("station.prefix", "森罗物语·") + text.deferred("appliance." + type, name));
        String id = "kaleidoscope:" + type + "/" + key(recipeId).replace(':', '/');
        out.add(new DisplayRecipe(id, station, RecipeLayout.defaults(), inputs, outputs,
                List.of(instruction), permission, null));
    }
}
