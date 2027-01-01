package dev.che1s.craftenginerecipe.integration.pylon;

import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import static dev.che1s.craftenginerecipe.integration.pylon.PylonRecipeSource.optionalCall;

/** Parameters displayed by the native guide alongside the recipe ingredients. */
final class PylonProcessDetails {
    private PylonProcessDetails() {}

    static List<String> describe(String path, Object recipe, SourceText text, boolean hasFluid) {
        List<String> notes = new ArrayList<>();
        switch (path) {
            case "assembling" -> assemblySteps(notes, recipe, text);
            case "condensation_separator" -> {
                notes.add(text.deferred("process.condensation",
                        "Supply steam and coolant separately. The coolant affects separation speed."));
                ConfigurationSection settings = settings(recipe, "condensation_separator");
                if (settings != null) {
                    addValue(notes, text, "steam", "Base steam consumption: {value} mB/s",
                            settings.get("steam-usage"));
                    addValue(notes, text, "coolant", "Base coolant consumption: {value} mB/s",
                            settings.get("coolant-usage"));
                }
            }
            case "hydraulic_fracture" -> {
                ConfigurationSection settings = settings(recipe, "hydraulic_fracturing_drill");
                if (settings != null) duration(notes, text, settings.get("ticks-to-create-fracture"));
            }
            case "oil" -> notes.add(text.deferred("process.oil",
                    "The oil output shown is the maximum per second. Yield falls as oil is extracted."));
            case "gas_turbine" -> {
                Object input = optionalCall(recipe, "input");
                if (input != null && optionalCall(input, "getAmount") instanceof Number volume
                        && volume.doubleValue() > 0 && optionalCall(recipe, "powerProduction") instanceof Number joules) {
                    addValue(notes, text, "energy", "Energy produced per mB of input: {value} J",
                            joules.doubleValue() / volume.doubleValue());
                }
            }
            case "kiln" -> {
                duration(notes, text, optionalCall(recipe, "timeTicks"));
                temperature(notes, text, optionalCall(recipe, "temperature"));
            }
            case "smeltery" -> temperature(notes, text, optionalCall(recipe, "getTemperature"));
            case "melting" -> temperature(notes, text, meltingPoint(recipe));
            case "press" -> duration(notes, text, pressTicks(recipe));
            case "crude_alloy_furnace", "pipe_bending", "table_saw" ->
                    duration(notes, text, optionalCall(recipe, "timeTicks"));
            case "shimmer_altar" ->
                    addValue(notes, text, "duration", "Processing time: {value} s", optionalCall(recipe, "timeSeconds"));
            case "grindstone" -> {
                duration(notes, text, optionalCall(recipe, "timeTicks"));
                addValue(notes, text, "rotations", "Grindstone rotations: {value}", optionalCall(recipe, "cycles"));
            }
            case "hammer" -> {
                addValue(notes, text, "strikes", "Hammer uses: {value}", optionalCall(recipe, "uses"));
                if (optionalCall(recipe, "level") instanceof Enum<?> level) {
                    String key = level.name().toLowerCase(java.util.Locale.ROOT);
                    String name = text.deferred("process.tier." + key, key);
                    notes.add(text.deferred("process.minimum-tier", "Minimum hammer tier: {tier}", "tier", name));
                }
            }
            case "molding" ->
                    addValue(notes, text, "molding", "Molding cycles: {value}", optionalCall(recipe, "moldingCycles"));
            case "mixing_pot" -> {
                if (Boolean.TRUE.equals(optionalCall(recipe, "requiresEnrichedFire")))
                    notes.add(text.deferred("process.enriched-fire", "Requires enriched soul fire beneath the mixing pot."));
            }
            case "smelting", "blasting", "smoking", "campfire_cooking" -> {
                duration(notes, text, optionalCall(recipe, "getCookingTime"));
                addValue(notes, text, "experience", "Experience: {value}", optionalCall(recipe, "getExperience"));
            }
        }
        if (hasFluid) notes.add(text.deferred("note.fluid-units", "Fluid quantities are shown in millibuckets (mB)."));
        return notes;
    }

    // SingleRecipe registers a single sand block but the Pylon guide calculates the full batch.
    static int fractureSandAmount(Object recipe) {
        return fractureSandAmount(settings(recipe, "hydraulic_fracturing_drill"));
    }

    static int fractureSandAmount(ConfigurationSection settings) {
        if (settings == null) return 1;
        int ticks = settings.getInt("ticks-to-create-fracture");
        int interval = settings.getInt("tick-interval");
        int perSand = settings.getInt("machine-ticks-per-sand");
        if (interval <= 0 || perSand <= 0) return 1;
        return Math.max(1, ticks / perSand / interval);
    }

    private static ConfigurationSection settings(Object recipe, String machine) {
        if (recipe == null) return null;
        ClassLoader loader = recipe.getClass().getClassLoader();
        if (loader == null) return null;
        try {
            Class<?> config = loader.loadClass("io.github.pylonmc.rebar.config.ConfigSection");
            Object section = config.getMethod("fromSettings", NamespacedKey.class)
                    .invoke(null, NamespacedKey.fromString("pylon:" + machine));
            if (section != null && config.getMethod("getInternalSection").invoke(section) instanceof ConfigurationSection data)
                return data;
            return null;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    private static void assemblySteps(List<String> notes, Object recipe, SourceText text) {
        if (!(optionalCall(recipe, "steps") instanceof List<?> steps)) return;
        for (int i = 0; i < steps.size(); i++) {
            Object step = steps.get(i);
            if (step == null || !(optionalCall(step, "tool") instanceof String tool)
                    || !(optionalCall(step, "clicks") instanceof Number clicks)) continue;
            String name = text.deferred("process.tool." + tool, tool.replace('_', ' '));
            notes.add(text.deferred("process.step", "Step {number}: {tool} × {clicks}",
                    "number", i + 1, "tool", name, "clicks", clicks));
        }
    }

    private static void duration(List<String> notes, SourceText text, Object ticks) {
        if (ticks instanceof Number n)
            addValue(notes, text, "duration", "Processing time: {value} s", n.doubleValue() / 20);
    }

    private static void temperature(List<String> notes, SourceText text, Object celsius) {
        addValue(notes, text, "temperature", "Required temperature: {value} °C", celsius);
    }

    private static void addValue(List<String> notes, SourceText text, String key, String fallback, Object value) {
        if (value instanceof Number n && Double.isFinite(n.doubleValue())) {
            var formatted = BigDecimal.valueOf(n.doubleValue()).setScale(6, RoundingMode.HALF_UP)
                    .stripTrailingZeros().toPlainString();
            notes.add(text.deferred("process." + key, fallback, "value", formatted));
        }
    }

    private static Object meltingPoint(Object recipe) {
        Object fluid = optionalCall(recipe, "result");
        if (fluid == null) return null;
        try {
            Class<?> property = recipe.getClass().getClassLoader().loadClass("io.github.pylonmc.pylon.api.MeltingPointProperty");
            if (!Boolean.TRUE.equals(fluid.getClass().getMethod("hasProperty", Class.class).invoke(fluid, property))) return null;
            Object point = fluid.getClass().getMethod("getProperty", Class.class).invoke(fluid, property);
            return optionalCall(point, "temperature");
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static Object pressTicks(Object recipe) {
        try {
            Class<?> press = recipe.getClass().getClassLoader().loadClass("io.github.pylonmc.pylon.content.machines.simple.Press");
            return press.getField("TIME_PER_ITEM_TICKS").get(null);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }
}
