package dev.che1s.craftenginerecipe.integration.mekanized;

import net.momirealms.craftengine.bukkit.api.CraftEngineItems;
import org.bukkit.Bukkit;
import org.bukkit.Registry;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Level;

final class MekanizedSmelting {
    private static final String TYPE = "mekanized:smelting";
    private static final List<Map<String, Object>> COST = List.of(Map.of("type", "machineengine:energy", "amount", 50));

    private MekanizedSmelting() {}

    static List<MekanizedProvider.RecipeDocument> read(Map<String, String> activeTypes) {
        if (!activeTypes.containsValue(TYPE)) return List.of();
        List<MekanizedProvider.RecipeDocument> documents = new ArrayList<>();
        Choices choices = new Choices();
        var iterator = Bukkit.recipeIterator();
        while (iterator.hasNext()) {
            if (!(iterator.next() instanceof FurnaceRecipe furnace)) continue;
            var key = furnace.getKey();
            String id = TYPE + "/" + key.getNamespace() + "/" + key.getKey();
            if (!TYPE.equals(activeTypes.get(id))) continue;
            try {
                ItemStack output = furnace.getResult();
                Set<String> ids = choices.resolve(furnace.getInputChoice());
                if (ids.isEmpty() || output.isEmpty()) continue;
                Map<String, Object> input = ids.size() == 1
                        ? Map.of("item", ids.iterator().next())
                        : Map.of("any-of", ids.stream().map(item -> Map.of("item", item)).toList());
                documents.add(new MekanizedProvider.RecipeDocument(id, TYPE, List.of(input),
                        List.of(Map.of("item", itemId(output), "amount", output.getAmount(), "stack", output)),
                        List.of(), COST, Math.max(1, furnace.getCookingTime())));
            } catch (RuntimeException error) {
                Bukkit.getLogger().log(Level.WARNING, "[CER Mekanized] Could not read smelting recipe " + id, error);
            }
        }
        return documents;
    }

    private static String itemId(ItemStack stack) {
        var custom = CraftEngineItems.getCustomItemId(stack);
        return custom == null ? stack.getType().getKey().toString() : custom.toString();
    }

    /** Material and exact choices are matched by ID in Mekanized. Other Paper choices test the stack. */
    private static final class Choices {
        private final Map<String, List<String>> customByMaterial = new HashMap<>();
        private List<ItemStack> predicateCandidates;

        private Choices() {
            CraftEngineItems.loadedItems().forEach((id, definition) ->
                    customByMaterial.computeIfAbsent(definition.material().toString(), ignored -> new ArrayList<>())
                            .add(id.toString()));
        }

        private Set<String> resolve(RecipeChoice choice) {
            Set<String> result = new TreeSet<>();
            if (choice instanceof RecipeChoice.MaterialChoice materials) {
                for (var material : materials.getChoices()) result.add(material.getKey().toString());
            } else if (choice instanceof RecipeChoice.ExactChoice exact) {
                for (ItemStack stack : exact.getChoices()) result.add(itemId(stack));
            } else if (choice instanceof RecipeChoice.ItemTypeChoice types) {
                for (var key : types.itemTypes().values()) {
                    String material = key.key().asString();
                    result.add(material);
                    result.addAll(customByMaterial.getOrDefault(material, List.of()));
                }
            } else if (choice != null) {
                if (predicateCandidates == null) predicateCandidates = predicateCandidates();
                for (ItemStack stack : predicateCandidates) {
                    if (choice.test(stack)) result.add(itemId(stack));
                }
                // Predicates can require a specific stack's components.
                ItemStack example = choice.getItemStack();
                if (example != null && !example.isEmpty() && choice.test(example)) result.add(itemId(example));
            }
            return result;
        }

        private static List<ItemStack> predicateCandidates() {
            List<ItemStack> candidates = new ArrayList<>();
            for (var item : Registry.ITEM) {
                if (item.asMaterial() != null && !item.asMaterial().isAir()) candidates.add(item.createItemStack());
            }
            for (var id : CraftEngineItems.loadedItems().keySet()) {
                try {
                    var definition = CraftEngineItems.byId(id);
                    if (definition == null) continue;
                    ItemStack stack = definition.buildBukkitItem();
                    if (stack != null && !stack.isEmpty()) candidates.add(stack);
                } catch (RuntimeException ignored) {
                    // Some custom items need a player context to build an example.
                }
            }
            return candidates;
        }
    }
}
