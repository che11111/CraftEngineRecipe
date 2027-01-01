package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import java.util.ArrayList;
import java.util.List;

/** 原版工作站共用六行箱子坐标。合成配方保留导出时的 3×3 相对位置。 */
public enum VanillaStationPage {
    CRAFTING("crafting_table", List.of(25), -1, 12, 13, 14, 21, 22, 23, 30, 31, 32),
    SMELTING("furnace", List.of(25), 32, 14),
    BLASTING("blast_furnace", List.of(25), 32, 14),
    SMOKING("smoker", List.of(25), 32, 14),
    CAMPFIRE("campfire", List.of(24, 25, 33, 34), -1, 22),
    TREE("tree", List.of(5, 6, 14, 15), -1, 1, 3),
    STONECUTTING("stonecutter", List.of(24), -1, 22),
    ANVIL("anvil", List.of(24), -1, 20, 22),
    SMITHING("smithing_table", List.of(16), -1, 12, 13, 14),
    BREWING("brewing_stand", List.of(34), 13, 15, 32);

    private final String image;
    private final List<Integer> results;
    private final int fuel;
    private final int[] inputs;

    VanillaStationPage(String image, List<Integer> results, int fuel, int... inputs) {
        this.image = "cer_vanilla_gui:recipe_" + image;
        this.results = results;
        this.fuel = fuel;
        this.inputs = inputs;
    }

    public static VanillaStationPage from(String page) {
        if (page == null) return null;
        if (page.equals("campfire_cooking")) return CAMPFIRE;
        for (var station : values()) if (station.name().equalsIgnoreCase(page)) return station;
        return null;
    }

    public String image() { return image; }
    String titleKey() { return this == CAMPFIRE ? "CAMPFIRE_COOKING" : name(); }
    public int fuelSlot() { return fuel; }
    public String defaultFuel() { return this == BREWING ? "minecraft:blaze_powder" : "minecraft:coal"; }
    int resultSlot() { return results.getFirst(); }

    int inputSlot(int index, int savedSlot, RecipeIngredient.Role role) {
        if (role == RecipeIngredient.Role.FUEL) return fuel;
        if (this == BREWING) return switch (role) {
            case INGREDIENT -> inputs[0];
            case CONTAINER -> inputs[1];
            default -> -1;
        };
        if (this == CRAFTING && savedSlot >= 0) {
            int row = savedSlot / 9 - 1, col = savedSlot % 9 - 1;
            if (row < 0 || row > 2 || col < 0 || col > 2) return -1;
            index = row * 3 + col;
        }
        if (this == SMITHING && savedSlot >= 19 && savedSlot <= 21) index = savedSlot - 19;
        return index < inputs.length ? inputs[index] : -1;
    }

    public List<RecipeSlotMap.Slot> slots(DisplayRecipe recipe) {
        var slots = new ArrayList<RecipeSlotMap.Slot>();
        if (this == ANVIL) {
            placeAnvilInputs(recipe.ingredients(), slots);
        } else {
            placeInputs(recipe.ingredients(), slots);
        }
        for (int i = 0; i < Math.min(results.size(), recipe.results().size()); i++) {
            slots.add(new RecipeSlotMap.Slot(true, i, results.get(i)));
        }
        return slots;
    }

    private void placeInputs(List<RecipeIngredient> ingredients, List<RecipeSlotMap.Slot> slots) {
        int inputIndex = 0;
        for (int i = 0; i < ingredients.size(); i++) {
            var item = ingredients.get(i);
            if (!requiresSlot(item)) continue;
            int slot = inputSlot(inputIndex, item.slot(), item.role());
            // 燃料有独立的槽，不能占用普通原料的顺序位置。
            if (item.role() != RecipeIngredient.Role.FUEL) inputIndex++;
            if (slot >= 0) slots.add(new RecipeSlotMap.Slot(false, i, slot));
        }
    }

    /** 铁砧的 20 是底材，22 是附加材料。先保留显式位置，再给其余材料分配空位。 */
    private void placeAnvilInputs(List<RecipeIngredient> ingredients, List<RecipeSlotMap.Slot> slots) {
        List<Integer> free = new ArrayList<>(List.of(inputs[0], inputs[1]));
        List<Integer> automatic = new ArrayList<>();
        for (int i = 0; i < ingredients.size(); i++) {
            var item = ingredients.get(i);
            if (!requiresSlot(item)) continue;
            if (free.remove(Integer.valueOf(item.slot()))) {
                slots.add(new RecipeSlotMap.Slot(false, i, item.slot()));
            } else {
                automatic.add(i);
            }
        }
        for (int i = 0; i < Math.min(free.size(), automatic.size()); i++) {
            slots.add(new RecipeSlotMap.Slot(false, automatic.get(i), free.get(i)));
        }
    }

    private boolean requiresSlot(RecipeIngredient item) {
        if (item.choices().isEmpty()) return false;
        // 铁砧仅显示参与加工的物品；说明和燃料装饰沿用工作站模板。
        return this != ANVIL || item.role() != RecipeIngredient.Role.INFO && item.role() != RecipeIngredient.Role.FUEL;
    }

    /** 只检查配方本身提供的物品，背景的燃料提示不占用配方容量。 */
    public boolean canDisplay(DisplayRecipe recipe) {
        long required = recipe.results().size()
                + recipe.ingredients().stream().filter(this::requiresSlot).count();
        List<RecipeSlotMap.Slot> placements = slots(recipe);
        return placements.size() == required
                && placements.stream().mapToInt(RecipeSlotMap.Slot::slot).distinct().count() == required;
    }
}
