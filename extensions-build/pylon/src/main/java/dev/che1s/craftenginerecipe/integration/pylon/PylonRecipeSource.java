package dev.che1s.craftenginerecipe.integration.pylon;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Reads Rebar recipe registries without linking this extension to Pylon's implementation classes. */
final class PylonRecipeSource implements RecipeSource {
    private final SourceContext context;
    private final JavaPlugin pylon;
    private final SourceText text;
    private final ClassLoader loader;
    private PylonLocalization localization;
    private long checkedAt;
    private long revision;
    private long fingerprint = Long.MIN_VALUE;

    PylonRecipeSource(SourceContext context, JavaPlugin pylon) {
        this.context = context;
        this.pylon = pylon;
        this.text = context.text("pylon");
        this.loader = pylon.getClass().getClassLoader();
    }

    @Override public String id() { return "pylon"; }

    @Override
    public boolean ready() {
        var rebar = Bukkit.getPluginManager().getPlugin("Rebar");
        // Rebar registers recipes on a later tick, after the plugin has been enabled.
        return this.pylon.isEnabled() && rebar != null && rebar.isEnabled()
                && !Boolean.TRUE.equals(optionalCall(rebar, "getLoading"));
    }

    @Override
    public synchronized long revision() {
        long now = System.nanoTime();
        if (this.checkedAt != 0 && now - this.checkedAt < 5_000_000_000L) return this.revision;
        this.checkedAt = now;
        long next = ready() ? fingerprint() : 0L;
        if (next != this.fingerprint) {
            this.fingerprint = next;
            this.revision++;
        }
        return this.revision;
    }

    @Override
    public List<DisplayRecipe> capture() {
        if (!ready()) throw new IllegalStateException("Pylon recipes are still loading");
        this.localization = PylonLocalization.load(this.context);
        List<DisplayRecipe> result = new ArrayList<>();
        for (Object type : recipeTypes()) {
            String typeKey = key(call(type, "getKey"));
            if (typeKey == null) continue;
            RecipeItem icon = PylonStations.icon(typeKey, this.loader, this::item);
            for (Object recipe : collection(call(type, "getRecipes"))) {
                try {
                    DisplayRecipe display = mapRecipe(typeKey, recipe, icon);
                    if (display != null) result.add(display);
                } catch (IllegalArgumentException error) {
                    this.context.logger().warning("Invalid Pylon recipe " + typeKey + "/"
                            + key(call(recipe, "getKey")) + " (" + error.getMessage() + ")");
                } catch (RuntimeException | LinkageError error) {
                    // Let CER keep the previous export on API errors instead of publishing partial data.
                    throw new IllegalStateException("Could not import Pylon recipe " + typeKey + "/"
                            + key(call(recipe, "getKey")), error);
                }
            }
        }
        return List.copyOf(result);
    }

    private DisplayRecipe mapRecipe(String typeKey, Object recipe, RecipeItem stationIcon) {
        Object hidden = optionalCall(recipe, "isHidden");
        if (Boolean.TRUE.equals(hidden)) return null;
        String recipeKey = key(call(recipe, "getKey"));
        if (recipeKey == null || (!typeKey.startsWith("pylon:") && !recipeKey.startsWith("pylon:"))) return null;
        String path = typeKey.substring(typeKey.indexOf(':') + 1);
        String nameKey = path.toLowerCase(Locale.ROOT);
        String stationId = vanillaStationId(typeKey);
        String nativePage = nativePage(typeKey);
        String stationName;
        if (stationId != null) {
            stationName = this.text.deferred("station." + stationId.substring("minecraft:".length()),
                    vanillaStationFallback(stationId));
        } else {
            stationName = this.text.deferred("station.prefix", "Pylon · ")
                    + this.text.deferred("station." + nameKey, humanize(path));
            stationId = "pylon:" + path;
        }
        // These display recipes carry the exact machine variant (for example, a large fluid boiler).
        Object machine = switch (path) {
            case "boiler_display" -> optionalCall(recipe, "boiler");
            case "drilling_display" -> optionalCall(recipe, "drill");
            default -> null;
        };
        RecipeWorkstation station = new RecipeWorkstation(stationId,
                machine instanceof ItemStack stack ? item(stack) : stationIcon, stationName);

        List<RecipeIngredient> ingredients = new ArrayList<>();
        boolean hasFluid = false;
        int index = 0;
        Object shape = optionalCall(recipe, "getShape");
        Collection<?> inputs = shape == null ? collection(call(recipe, "getInputs")) : collection(call(shape, "getIngredients"));
        if (path.equals("shimmer_altar") && optionalCall(recipe, "inputs") instanceof List<?> ring) {
            List<Object> slots = new ArrayList<>(ring);
            slots.add(call(recipe, "catalyst"));
            inputs = slots;
        }
        Collection<?> outputs = collection(call(recipe, "getResults"));
        int batch = fluidBatch(inputs, outputs);
        List<ItemStack> tools = tools(path, recipe);
        List<RecipeItem> silos = path.equals("silo_converter") ? siloInputs(recipe) : List.of();
        int inputCount = inputs.size() + (tools.isEmpty() ? 0 : 1) + (silos.isEmpty() ? 0 : 1);
        PylonPage page = nativePage == null ? PylonPage.select(path, inputCount, outputs.size()) : null;
        if (!silos.isEmpty()) {
            ingredients.add(new RecipeIngredient(silos, 1, page.inputSlot(index++), RecipeIngredient.Role.INGREDIENT));
        }
        int nativeInputIndex = 0;
        int width = shape == null ? 3 : number(call(shape, "getWidth")).intValue();
        for (Object input : inputs) {
            int gridIndex = shape == null ? index : index / width * 3 + index % width;
            index++;
            if (input == null) continue;
            List<RecipeItem> choices = new ArrayList<>();
            int amount = 1;
            if (input.getClass().getSimpleName().equals("ItemChoice")) {
                amount = Math.max(1, number(call(input, "getAmount")).intValue());
                for (Object stack : exampleItems(input)) {
                    if (stack instanceof ItemStack item && !item.getType().isAir()) choices.add(item(item));
                }
                if (path.equals("hydraulic_fracture") && amount == 1 && choices.size() == 1
                        && choices.getFirst().id().equals("minecraft:sand")) {
                    amount = PylonProcessDetails.fractureSandAmount(recipe);
                }
            } else if (input.getClass().getSimpleName().equals("FluidChoice")) {
                hasFluid = true;
                amount = fluidAmount(call(input, "getAmount"), batch);
                for (Object fluid : collection(call(input, "getFluids"))) {
                    Object stack = call(fluid, "getItem");
                    if (stack instanceof ItemStack item && !item.getType().isAir()) choices.add(fluidIcon(fluid, item));
                }
            }
            if (choices.isEmpty()) continue;
            int slot = nativePage == null ? page.inputSlot(gridIndex)
                    : nativeInputSlot(stationId, gridIndex, nativeInputIndex);
            RecipeIngredient.Role role = RecipeIngredient.Role.INGREDIENT;
            if (stationId != null && stationId.equals("minecraft:brewing")) {
                role = nativeInputIndex == 0 ? RecipeIngredient.Role.CONTAINER : RecipeIngredient.Role.INGREDIENT;
            }
            nativeInputIndex++;
            ingredients.add(new RecipeIngredient(List.copyOf(new LinkedHashSet<>(choices)), amount, slot,
                    role));
        }
        if (!tools.isEmpty()) {
            ingredients.add(new RecipeIngredient(tools.stream().map(this::item).distinct().toList(), 1,
                    nativePage == null ? page.inputSlot(index) : -1, RecipeIngredient.Role.TOOL));
        }
        if (ingredients.isEmpty() && !path.equals("drilling_display")) return null;

        List<RecipeResult> results = new ArrayList<>();
        Map<Object, String> chances = path.equals("grindstone")
                ? outputChances(collection(call(recipe, "results"))) : Map.of();
        index = 0;
        for (Object output : outputs) {
            Object stack;
            Object fluid = null;
            int amount;
            if (output.getClass().getSimpleName().equals("Item")) {
                stack = call(output, "item");
                amount = stack instanceof ItemStack item ? Math.max(1, item.getAmount()) : 1;
            } else if (output.getClass().getSimpleName().equals("FluidWithAmount")) {
                hasFluid = true;
                fluid = call(output, "fluid");
                stack = call(fluid, "getItem");
                amount = fluidAmount(call(output, "amount"), batch);
            } else {
                continue;
            }
            if (!(stack instanceof ItemStack item) || item.getType().isAir()) continue;
            int slot = nativePage == null ? page.outputSlot(index) : nativeOutputSlot(stationId, index);
            String chance = chances.get(item);
            String note = chance == null ? null
                    : this.text.deferred("process.chance", "Output chance: {value}%", "value", chance);
            results.add(new RecipeResult(fluid == null ? item(item) : fluidIcon(fluid, item), amount, slot, note));
            index++;
        }
        if (results.isEmpty()) return null;

        List<String> description = PylonProcessDetails.describe(path, recipe, this.text, hasFluid && batch == 1);
        if (batch > 1) {
            description.add(this.text.deferred("process.fluid-batch",
                    "Fluid quantities are scaled by {value} and shown in mB.", "value", batch));
        }
        RecipeLayout layout = nativePage == null
                ? page.layout("<white>" + stationName + "</white>", !description.isEmpty())
                : RecipeLayout.page("<white>" + stationName + "</white>", nativePage);
        String id = "pylon:" + path + "/" + recipeKey.replace(':', '/');
        return new DisplayRecipe(id, station, layout, ingredients, results, description, null, null);
    }

    /** Maps Pylon's vanilla recipe types onto CER's built-in workstation IDs. */
    static String vanillaStationId(String typeKey) {
        return switch (typeKey) {
            case "minecraft:crafting_shaped", "minecraft:crafting_shapeless", "minecraft:crafting" -> "minecraft:crafting";
            case "minecraft:smelting" -> "minecraft:smelting";
            case "minecraft:blasting" -> "minecraft:blasting";
            case "minecraft:smoking" -> "minecraft:smoking";
            case "minecraft:campfire_cooking" -> "minecraft:campfire_cooking";
            case "minecraft:stonecutting" -> "minecraft:stonecutting";
            case "minecraft:smithing", "minecraft:smithing_transform", "minecraft:smithing_trim" -> "minecraft:smithing";
            case "minecraft:brewing" -> "minecraft:brewing";
            default -> null;
        };
    }

    static String nativePage(String typeKey) {
        String station = vanillaStationId(typeKey);
        if (station == null) return null;
        return station.equals("minecraft:campfire_cooking")
                ? "campfire" : station.substring("minecraft:".length());
    }

    static int nativeInputSlot(String stationId, int gridIndex, int inputIndex) {
        return switch (stationId) {
            case "minecraft:crafting" -> 10 + (gridIndex / 3) * 9 + gridIndex % 3;
            case "minecraft:smelting", "minecraft:blasting", "minecraft:smoking" -> 14;
            case "minecraft:campfire_cooking", "minecraft:stonecutting" -> 22;
            case "minecraft:smithing" -> 19 + gridIndex;
            case "minecraft:brewing" -> inputIndex == 0 ? 32 : 15;
            default -> -1;
        };
    }

    static int nativeOutputSlot(String stationId, int outputIndex) {
        return switch (stationId) {
            case "minecraft:campfire_cooking" -> List.of(24, 25, 33, 34).get(outputIndex);
            case "minecraft:smithing", "minecraft:stonecutting" -> 24;
            case "minecraft:brewing" -> 34;
            default -> 25;
        };
    }

    private String vanillaStationFallback(String stationId) {
        return switch (stationId) {
            case "minecraft:crafting" -> "Crafting Table";
            case "minecraft:smelting" -> "Furnace";
            case "minecraft:blasting" -> "Blast Furnace";
            case "minecraft:smoking" -> "Smoker";
            case "minecraft:campfire_cooking" -> "Campfire";
            case "minecraft:stonecutting" -> "Stonecutter";
            case "minecraft:smithing" -> "Smithing Table";
            case "minecraft:brewing" -> "Brewing Stand";
            default -> stationId;
        };
    }

    private long fingerprint() {
        long hash = 0xcbf29ce484222325L;
        for (Object type : recipeTypes()) {
            String typeKey = key(call(type, "getKey"));
            hash = mix(hash, typeKey);
            for (Object recipe : collection(call(type, "getRecipes"))) hash = mix(hash, key(call(recipe, "getKey")));
        }
        return hash;
    }

    private List<Object> recipeTypes() {
        List<Object> types = new ArrayList<>();
        try {
            Class<?> registry = this.loader.loadClass("io.github.pylonmc.rebar.registry.RebarRegistry");
            Iterable<?> all = (Iterable<?>) registry.getField("RECIPE_TYPES").get(null);
            for (Object type : all) {
                String id = key(call(type, "getKey"));
                if (id.startsWith("pylon:") || id.startsWith("minecraft:")) types.add(type);
            }
        } catch (ReflectiveOperationException error) {
            throw failure(error);
        }
        types.sort(Comparator.comparing(type -> key(call(type, "getKey")), Comparator.nullsLast(String::compareTo)));
        return types;
    }

    private RecipeItem item(ItemStack stack) {
        String key = stack.getType().getKey().toString();
        try {
            Class<?> schemaClass = Class.forName("io.github.pylonmc.rebar.item.RebarItemSchema", false, this.loader);
            Object schema = schemaClass.getMethod("fromStack", ItemStack.class).invoke(null, stack);
            if (schema != null) {
                Object itemKey = call(schema, "getKey");
                if (itemKey != null) return localization.apply(RecipeItem.stack("pylon", itemKey.toString(), stack));
            }
        } catch (ReflectiveOperationException error) {
            throw failure(error);
        }
        return RecipeItem.stack("minecraft", key, stack);
    }

    // The converter consumes a silo as well as the material exposed by getInputs().
    private List<RecipeItem> siloInputs(Object recipe) {
        try {
            var registry = this.loader.loadClass("io.github.pylonmc.rebar.registry.RebarRegistry");
            var silo = this.loader.loadClass("io.github.pylonmc.pylon.content.machines.storage.Silo$Item");
            var isType = this.loader.loadClass("io.github.pylonmc.rebar.item.RebarItemSchema")
                    .getMethod("isType", Class.class);
            ItemStack result = (ItemStack) call(recipe, "result");
            List<RecipeItem> choices = new ArrayList<>();
            for (Object schema : (Iterable<?>) registry.getField("ITEMS").get(null)) {
                if (!Boolean.TRUE.equals(isType.invoke(schema, silo))) continue;
                ItemStack stack = (ItemStack) call(schema, "createNewItemStack");
                if (!stack.isSimilar(result)) choices.add(item(stack));
            }
            return choices;
        } catch (ReflectiveOperationException error) {
            throw failure(error);
        }
    }

    static Collection<?> exampleItems(Object choice) {
        Object examples = optionalCall(choice, "getExampleItems");
        return collection(examples != null ? examples : call(choice, "getRepresentativeItems"));
    }

    private static List<ItemStack> tools(String path, Object recipe) {
        Object stacks = switch (path) {
            case "casting" -> exampleItems(call(recipe, "mold"));
            case "crucible" -> call(recipe, "getHeatSources");
            default -> null;
        };
        if (stacks == null) return List.of();
        List<ItemStack> tools = new ArrayList<>();
        for (Object stack : collection(stacks)) {
            if (stack instanceof ItemStack item && !item.getType().isAir()) tools.add(item);
        }
        if (path.equals("crucible")) {
            // A non-item block can yield AIR in Rebar 0.49. Only restore icons for enabled heat sources.
            for (Object block : collection(optionalCall(recipe, "getHeatedBlocks"))) {
                Material fallback = heatIcon(block);
                if (fallback != null && tools.stream().noneMatch(item -> item.getType() == fallback)) {
                    tools.add(ItemStack.of(fallback));
                }
            }
        }
        return tools;
    }

    static Material heatIcon(Object block) {
        // Pylon 0.44 returns keys, 0.47 returns keyed BlockTypeWrappers.
        String id = key(block instanceof Keyed keyed ? keyed.getKey() : block);
        return switch (id) {
            case "minecraft:fire", "minecraft:soul_fire" -> Material.FLINT_AND_STEEL;
            case "minecraft:lava" -> Material.LAVA_BUCKET;
            default -> null;
        };
    }

    // Rebar exposes normalized amounts for smeltery recipes. CER slots use whole mB,
    // so scale every fluid together, and never change a fluid-to-item ratio.
    static int fluidBatch(Collection<?> inputs, Collection<?> outputs) {
        if (inputs.isEmpty() || outputs.isEmpty()) return 1;
        double[] volumes = new double[inputs.size() + outputs.size()];
        int i = 0;
        for (Object input : inputs) {
            if (input == null || !input.getClass().getSimpleName().equals("FluidChoice")) return 1;
            volumes[i++] = number(call(input, "getAmount")).doubleValue();
        }
        for (Object output : outputs) {
            if (!output.getClass().getSimpleName().equals("FluidWithAmount")) return 1;
            volumes[i++] = number(call(output, "amount")).doubleValue();
        }
        // Limit the search for custom recipes with irrational or very precise ratios.
        batches: for (int batch = 1; batch <= 1000; batch++) {
            for (double volume : volumes) {
                double scaled = volume * batch;
                long whole = Math.round(scaled);
                if (whole < 1 || whole > Integer.MAX_VALUE || Math.abs(scaled - whole) > 1e-7) continue batches;
            }
            return batch;
        }
        return 1;
    }

    static int fluidAmount(Object value, int batch) {
        double amount = number(value).doubleValue() * batch;
        double whole = Math.rint(amount);
        return Math.max(1, (int) (Math.abs(amount - whole) <= 1e-7 ? whole : Math.ceil(amount)));
    }

    // getResults() deduplicates stacks. Add their weights before converting them to percentages.
    static Map<Object, String> outputChances(Collection<?> entries) {
        Map<Object, Double> weights = new HashMap<>();
        double total = 0;
        for (Object entry : entries) {
            double weight = number(call(entry, "weight")).doubleValue();
            weights.merge(call(entry, "element"), weight, Double::sum);
            total += weight;
        }
        if (weights.size() < 2 || !(total > 0)) return Map.of();
        Map<Object, String> chances = new HashMap<>();
        for (var entry : weights.entrySet()) {
            double percent = 100 * entry.getValue() / total;
            chances.put(entry.getKey(), BigDecimal.valueOf(Math.round(percent * 100), 2)
                    .stripTrailingZeros().toPlainString());
        }
        return chances;
    }

    private static Number number(Object value) {
        return value instanceof Number number ? number : 1;
    }

    private static String humanize(String value) {
        String[] words = value.replace('_', ' ').split(" ");
        StringBuilder result = new StringBuilder();
        for (String word : words) {
            if (word.isBlank()) continue;
            if (!result.isEmpty()) result.append(' ');
            result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return result.toString();
    }

    private static String key(Object value) {
        return value instanceof NamespacedKey namespaced ? namespaced.toString()
                : value == null ? null : value.toString();
    }

    private static long mix(long hash, String value) {
        if (value == null) return hash;
        for (int index = 0; index < value.length(); index++) hash = (hash ^ value.charAt(index)) * 0x100000001b3L;
        return hash;
    }

    private static Object call(Object target, String method) {
        try {
            Method accessor = target.getClass().getMethod(method);
            Object receiver = java.lang.reflect.Modifier.isStatic(accessor.getModifiers()) ? null : target;
            if (!accessor.canAccess(receiver)) accessor.trySetAccessible();
            return accessor.invoke(receiver);
        } catch (ReflectiveOperationException error) {
            throw failure(error);
        }
    }

    static Object optionalCall(Object target, String method) {
        try {
            Method accessor = target.getClass().getMethod(method);
            Object receiver = java.lang.reflect.Modifier.isStatic(accessor.getModifiers()) ? null : target;
            if (!accessor.canAccess(receiver)) accessor.trySetAccessible();
            return accessor.invoke(receiver);
        } catch (NoSuchMethodException ignored) {
            return null;
        } catch (ReflectiveOperationException error) {
            throw failure(error);
        }
    }

    private RecipeItem fluidIcon(Object fluid, ItemStack stack) {
        NamespacedKey id = (NamespacedKey) call(fluid, "getKey");
        return localization.apply(RecipeItem.stack("pylon", id.getNamespace() + ":fluid/" + id.getKey(), stack));
    }

    private static RuntimeException failure(ReflectiveOperationException error) {
        Throwable cause = error instanceof InvocationTargetException invocation && invocation.getCause() != null
                ? invocation.getCause() : error;
        return cause instanceof RuntimeException runtime ? runtime : new IllegalStateException(cause);
    }

    private static Collection<?> collection(Object value) {
        return value instanceof Collection<?> collection ? collection : List.of();
    }
}
