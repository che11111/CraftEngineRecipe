package dev.che1s.craftenginerecipe.integration.slimefun;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlimefunRecipeSourceTest {
    private static final String ROOT = "io.github.thebusybiscuit.slimefun4.";

    @Test
    void importsRecipesByTypeAndPreservesSlotsAmountsAndItemIdentities() {
        CraftType type = new CraftType("slimefun:enhanced_crafting_table", "Enhanced Crafting Table");
        Group group = new Group("Resources");
        Item recipe = new Item("IRON_DUST", group, type,
                new ItemStack[]{
                        new Stack("IRON_ORE", Material.IRON_ORE, 1),
                        null,
                        new Stack(null, Material.COAL, 2)
                },
                new Stack("IRON_DUST", Material.GUNPOWDER, 3));
        SlimefunRecipeSource source = source(List.of(recipe));

        DisplayRecipe captured = source.capture().getFirst();

        assertEquals("slimefun:enhanced_crafting_table/iron_dust", captured.id());
        assertEquals("slimefun:enhanced_crafting_table", captured.workstation().id());
        assertNull(captured.workstation().displayIcon());
        assertEquals("<white>粘液科技·Enhanced Crafting Table</white>",
                captured.layout().title());
        assertEquals("minecraft:crafting_table", captured.workstation().icon().id());
        assertEquals("slimefun.command.guide", captured.permission());
        assertEquals(9, captured.layout().workstationSlot());
        assertEquals(-1, captured.layout().informationSlot());
        assertEquals(-1, captured.layout().previousSlot());
        assertEquals(-1, captured.layout().backSlot());
        assertEquals(-1, captured.layout().nextSlot());
        assertEquals(2, captured.ingredients().size());
        assertEquals(List.of(12, 14), captured.ingredients().stream()
                .map(RecipeIngredient::slot).toList());
        assertEquals("slimefun:iron_ore", captured.ingredients().getFirst().choices().getFirst().id());
        assertEquals("slimefun", captured.ingredients().getFirst().choices().getFirst().provider());
        assertEquals("minecraft:coal", captured.ingredients().getLast().choices().getFirst().id());
        assertEquals("minecraft", captured.ingredients().getLast().choices().getFirst().provider());
        assertEquals(2, captured.ingredients().getLast().amount());
        assertEquals(25, captured.results().getFirst().slot());
        assertEquals("slimefun:iron_dust", captured.results().getFirst().item().id());
        assertEquals(3, captured.results().getFirst().amount());
        assertTrue(captured.description().stream().anyMatch(
                line -> line.contains("Enhanced Crafting Table")), captured.description().toString());
        assertTrue(captured.description().stream().anyMatch(
                line -> line.contains("Resources")), captured.description().toString());
    }

    @Test
    void skipsNullRecipeTypesAndEmptyRecipes() {
        CraftType recipeType = new CraftType("minecraft:crafting", "Crafting");
        Item nullType = new Item("NULL_RECIPE", null, new CraftType("slimefun:null", "No Recipe"),
                new ItemStack[]{new Stack(null, Material.DIRT, 1)},
                new Stack(null, Material.STONE, 1));
        Item empty = new Item("EMPTY", null, recipeType, new ItemStack[0],
                new Stack("EMPTY", Material.STONE, 1));

        assertTrue(source(List.of(nullType, empty)).capture().isEmpty());
    }

    @Test
    void groupsAddonRecipeTypesWithoutLeakingTheirNamespace() {
        CraftType type = new CraftType("addon:advanced_machine", "Advanced Machine");
        Item recipe = new Item("WIDGET", null, type,
                new ItemStack[]{new Stack(null, Material.IRON_INGOT, 1)},
                new Stack("WIDGET", Material.IRON_BLOCK, 1));

        DisplayRecipe captured = source(List.of(recipe)).capture().getFirst();

        assertEquals("slimefun:addon/advanced_machine", captured.workstation().id());
        assertTrue(captured.id().startsWith("slimefun:addon/advanced_machine/"));
    }

    @Test
    void specialRecipeTypesUseGuiFriendlyWorkstationIcons() {
        SlimefunRecipeSource.StationIcon interact = SlimefunRecipeSource.stationIcon("slimefun:interact");
        assertNotNull(interact);
        assertEquals(Material.EXPERIENCE_BOTTLE, interact.material());

        SlimefunRecipeSource.StationIcon barter = SlimefunRecipeSource.stationIcon("slimefun:barter_drop");
        assertNotNull(barter);
        assertEquals(Material.EMERALD, barter.material());
        assertNull(SlimefunRecipeSource.stationIcon("slimefun:enhanced_crafting_table"));
    }

    @Test
    void cultivationMobHasNoSpecialDisplayOverride() {
        SlimefunRecipeSource.StationIcon icon =
                SlimefunRecipeSource.stationDisplayIcon("slimefun:cultivation/mob");
        assertNull(icon);
    }

    @Test
    void importsInfinityForgeIntoItsSixBySixInputGrid() {
        CraftType type = new CraftType("infinityexpansion:infinity_forge", "Infinity Workbench");
        ItemStack[] grid = new ItemStack[36];
        for (int index = 0; index < grid.length; index++) {
            grid[index] = new Stack(null,
                    index % 2 == 0 ? Material.IRON_INGOT : Material.DIAMOND, 1);
        }
        Item recipe = new Item("INFINITY_CORE", null, type, grid,
                new Stack("INFINITY_CORE", Material.NETHER_STAR, 1));

        DisplayRecipe captured = source(List.of(recipe)).capture().getFirst();

        assertEquals("slimefun:infinityexpansion/infinity_forge", captured.workstation().id());
        assertEquals(7, captured.layout().workstationSlot());
        assertEquals(-1, captured.layout().informationSlot());
        assertEquals(List.of(
                        0, 1, 2, 3, 4, 5,
                        9, 10, 11, 12, 13, 14,
                        18, 19, 20, 21, 22, 23,
                        27, 28, 29, 30, 31, 32,
                        36, 37, 38, 39, 40, 41,
                        45, 46, 47, 48, 49, 50),
                captured.ingredients().stream().map(RecipeIngredient::slot).toList());
        assertEquals(52, captured.results().getFirst().slot());
    }

    @Test
    void automaticallyUsesSixBySixLayoutForOtherExpandedRecipeTypes() {
        CraftType type = new CraftType("logitech:bug_crafter", "BUG Crafter");
        ItemStack[] grid = new ItemStack[36];
        for (int index = 0; index < grid.length; index++) {
            grid[index] = new Stack(null, Material.IRON_INGOT, 1);
        }
        Item recipe = new Item("BUG_CHIP", null, type, grid,
                new Stack("BUG_CHIP", Material.DIAMOND, 1));

        DisplayRecipe captured = source(List.of(recipe)).capture().getFirst();

        assertEquals("slimefun:logitech/bug_crafter", captured.workstation().id());
        assertEquals(7, captured.layout().workstationSlot());
        assertEquals(-1, captured.layout().informationSlot());
        assertEquals(52, captured.results().getFirst().slot());
        assertEquals(36, captured.ingredients().size());
    }

    @Test
    void compactsSingularityConstructorStackDemandIntoTheStandardLayout() {
        CraftType type = new CraftType("infinityexpansion:singularity_constructor",
                "Singularity Constructor");
        ItemStack[] input = new ItemStack[47];
        for (int index = 0; index < input.length; index++) {
            input[index] = new Stack(null, Material.IRON_INGOT, 64);
        }
        Item recipe = new Item("ALUMINUM_SINGULARITY", null, type, input,
                new Stack("ALUMINUM_SINGULARITY", Material.END_CRYSTAL, 1));

        DisplayRecipe captured = source(List.of(recipe)).capture().getFirst();

        assertEquals("slimefun:infinityexpansion/singularity_constructor",
                captured.workstation().id());
        assertEquals(9, captured.layout().workstationSlot());
        assertEquals(-1, captured.layout().informationSlot());
        assertEquals(1, captured.ingredients().size());
        assertEquals(3008, captured.ingredients().getFirst().amount());
        assertEquals(22, captured.ingredients().getFirst().slot());
        assertEquals(25, captured.results().getFirst().slot());
        assertTrue(captured.description().stream().anyMatch(line -> line.contains("3008")),
                captured.description().toString());
    }

    @Test
    void revisionDetectsRecipeAndOutputChanges() throws Exception {
        CraftType type = new CraftType("slimefun:enhanced_crafting_table", "Enhanced Crafting Table");
        Stack output = new Stack("DUST", Material.GUNPOWDER, 1);
        Item recipe = new Item("DUST", null, type,
                new ItemStack[]{new Stack(null, Material.COAL, 1)}, output);
        SlimefunRecipeSource source = source(List.of(recipe));
        long revision = poll(source);

        output.amount = 4;
        assertEquals(revision + 1, poll(source));
        recipe.recipe = new ItemStack[]{new Stack(null, Material.CHARCOAL, 2)};
        assertEquals(revision + 2, poll(source));
    }

    @Test
    void recipeIdsNormalizeCaseWithoutProducingInvalidResourceIds() {
        String id = SlimefunRecipeSource.recipeId("slimefun:enhanced_crafting_table", "UPPER_ID");

        assertEquals("slimefun:enhanced_crafting_table/upper_id", id);
        assertTrue(id.matches("[a-z0-9_.-]+:[a-z0-9/._-]+"));
        assertEquals("slimefun:addon/advanced_machine/widget",
                SlimefunRecipeSource.recipeId("addon:advanced_machine", "WIDGET"));
    }

    @Test
    void chineseChickenIdsKeepDistinctStableRecipeAndItemModelIdentities(@TempDir Path directory) throws Exception {
        String feathers = "GCE_羽毛_CHICKEN_ICON";
        String water = "GCE_水_CHICKEN_ICON";
        String type = "geneticchickengineering:gce_from_chicken";
        String first = SlimefunRecipeSource.recipeId(type, feathers);
        String second = SlimefunRecipeSource.recipeId(type, water);
        assertNotEquals(first, second);
        assertEquals(first, SlimefunRecipeSource.recipeId(type, feathers));
        assertTrue(first.matches("[a-z0-9_.-]+:[a-z0-9/._-]+"));

        Path models = directory.resolve("item-models.yml");
        Files.writeString(models, feathers + ": 2300601\n" + water + ": 2300602\n");
        SlimefunRecipeSource source = source(List.of(), models);
        assertEquals(2300601, source.modelData(feathers));
        assertEquals(2300602, source.modelData(water));
    }

    @Test
    void readsCurrentSlimefunItemModelDataAtRuntime(@TempDir Path directory) throws Exception {
        Path itemModels = directory.resolve("item-models.yml");
        Files.writeString(itemModels, """
                SLIMEFUN_GUIDE: 2200001
                GRANDMAS_WALKING_STICK: 2200011
                UNTEXTURED_ITEM: 0
                """);
        SlimefunRecipeSource source = source(List.of(), itemModels);

        assertEquals(3, source.modelCount());
        assertEquals(2200001, source.modelData("SLIMEFUN_GUIDE"));
        assertEquals(2200011, source.modelData("grandmas_walking_stick"));
        assertEquals(0, source.modelData("UNTEXTURED_ITEM"));
        assertEquals(0, source.modelData("UNKNOWN_ITEM"));
    }

    private static SlimefunRecipeSource source(List<?> items) {
        return source(items, null);
    }

    private static SlimefunRecipeSource source(List<?> items, Path itemModels) {
        Registry registry = new Registry(new ArrayList<>(items));
        SlimefunReflection reflection = new SlimefunReflection(
                SlimefunRecipeSourceTest.class.getClassLoader(), Map.of(
                ROOT + "implementation.Slimefun", SlimefunStatic.class,
                ROOT + "api.items.SlimefunItem", SlimefunItems.class));
        SlimefunStatic.registry = registry;
        return new SlimefunRecipeSource(new Object(), reflection, () -> true,
                SourceText.fallbacks(), null, itemModels, null);
    }

    private static long poll(SlimefunRecipeSource source) throws Exception {
        var checkedAt = SlimefunRecipeSource.class.getDeclaredField("checkedAt");
        checkedAt.setAccessible(true);
        checkedAt.setLong(source, 0L);
        return source.revision();
    }

    public static final class SlimefunStatic {
        static Object registry;

        public static Object instance() {
            return new Object();
        }

        public static Object getRegistry() {
            return registry;
        }
    }

    public static final class SlimefunItems {
        public static java.util.Optional<Object> getOptionalByItem(ItemStack stack) {
            return java.util.Optional.empty();
        }
    }

    public record Registry(List<?> items) {
        public List<?> getEnabledSlimefunItems() {
            return this.items;
        }
    }

    public record CraftType(KeyFixture getKey, String name) {
        CraftType(String key, String name) {
            this(new KeyFixture(key), name);
        }

        public ItemStack toItem() {
            return new Stack(null, Material.CRAFTING_TABLE, 1);
        }
    }

    public record KeyFixture(String value) {
        @Override
        public String toString() {
            return this.value;
        }
    }

    public static final class Group {
        private final String name;

        Group(String name) {
            this.name = name;
        }

        public String getUnlocalizedName() {
            return this.name;
        }

        public ItemStack getItem(Player player) {
            return new Stack(null, Material.CHEST, 1);
        }
    }

    public static final class Item {
        private final String id;
        private final Group group;
        private final CraftType type;
        private ItemStack[] recipe;
        private final ItemStack output;

        Item(String id, Group group, CraftType type, ItemStack[] recipe, ItemStack output) {
            this.id = id;
            this.group = group;
            this.type = type;
            this.recipe = recipe;
            this.output = output;
        }

        public String getId() {
            return this.id;
        }

        public Group getItemGroup() {
            return this.group;
        }

        public CraftType getRecipeType() {
            return this.type;
        }

        public ItemStack[] getRecipe() {
            return this.recipe;
        }

        public ItemStack getRecipeOutput() {
            return this.output;
        }

        public ItemStack getItem() {
            return this.output;
        }

        public boolean hasResearch() {
            return false;
        }
    }

    static final class Stack extends ItemStack {
        final String slimefunId;
        final Material material;
        int amount;

        Stack(String slimefunId, Material material, int amount) {
            this.slimefunId = slimefunId;
            this.material = material;
            this.amount = amount;
        }

        public String getItemId() {
            return this.slimefunId;
        }

        @Override
        public Material getType() {
            return this.material;
        }

        @Override
        public int getAmount() {
            return this.amount;
        }

        @Override
        public boolean hasItemMeta() {
            return false;
        }

        @Override
        public ItemMeta getItemMeta() {
            return null;
        }

        @Override
        public ItemStack clone() {
            return new Stack(this.slimefunId, this.material, this.amount);
        }

        @Override
        public byte[] serializeAsBytes() {
            return (String.valueOf(this.slimefunId) + ":" + this.material + ":" + this.amount)
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        }
    }
}
