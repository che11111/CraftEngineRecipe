package dev.che1s.craftenginerecipe.integration.pylon;

import dev.che1s.craftenginerecipe.api.RecipeItem;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;

import java.util.function.Function;

final class PylonStations {
    private PylonStations() {}

    static RecipeItem icon(String typeKey, ClassLoader loader, Function<ItemStack, RecipeItem> item) {
        if (typeKey.startsWith("minecraft:")) {
            String material = switch (typeKey) {
                case "minecraft:blasting" -> "blast_furnace";
                case "minecraft:brewing" -> "brewing_stand";
                case "minecraft:campfire_cooking" -> "campfire";
                case "minecraft:smelting" -> "furnace";
                case "minecraft:smoking" -> "smoker";
                case "minecraft:smithing", "minecraft:smithing_transform", "minecraft:smithing_trim" -> "smithing_table";
                case "minecraft:stonecutting" -> "stonecutter";
                default -> "crafting_table";
            };
            return RecipeItem.of("minecraft:" + material);
        }

        // Most Pylon recipe types share their machine's key. These use a process
        // name or represent multiple machines, for which the guide needs one icon.
        String machine = switch (typeKey) {
            case "pylon:assembling" -> "pylon:assembly_table";
            case "pylon:bloomery_display" -> "pylon:bloomery";
            case "pylon:boiler_display" -> "pylon:small_boiler";
            case "pylon:casting" -> "pylon:casting_unit";
            case "pylon:drilling_display" -> "pylon:manual_core_drill";
            case "pylon:forging_display" -> "pylon:bronze_anvil";
            case "pylon:forming" -> "pylon:forming_table";
            case "pylon:hammer" -> "pylon:stone_hammer";
            case "pylon:hydraulic_fracture" -> "pylon:hydraulic_fracturing_drill";
            case "pylon:hydraulic_purification" -> "pylon:manual_hydraulic_purifier";
            case "pylon:melting" -> "pylon:smeltery_hopper";
            case "pylon:molding" -> "pylon:brick_mold";
            case "pylon:oil" -> "pylon:hydraulic_pumpjack";
            case "pylon:pipe_bending" -> "pylon:hydraulic_pipe_bender";
            case "pylon:smeltery" -> "pylon:smeltery_controller";
            case "pylon:table_saw" -> "pylon:hydraulic_table_saw";
            default -> typeKey;
        };

        try {
            Class<?> registry = loader.loadClass("io.github.pylonmc.rebar.registry.RebarRegistry");
            Object items = registry.getField("ITEMS").get(null);
            Object schema = registry.getMethod("get", NamespacedKey.class).invoke(items, NamespacedKey.fromString(machine));
            if (schema != null) {
                ItemStack stack = (ItemStack) schema.getClass().getMethod("createNewItemStack").invoke(schema);
                return item.apply(stack);
            }
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not read Pylon workstation item " + machine, failure);
        }
        return RecipeItem.of("minecraft:crafting_table");
    }
}
