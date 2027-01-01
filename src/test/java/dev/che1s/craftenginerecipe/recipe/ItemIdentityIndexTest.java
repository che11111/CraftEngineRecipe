package dev.che1s.craftenginerecipe.recipe;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ItemIdentityIndexTest {
    @Test
    void lookupComparesOnlyMatchingMaterialsWithoutCloningTheCatalogOrChangingTheInput() {
        Counters diamond = new Counters();
        Counters paper = new Counters();
        RecipeItem otherMaterial = item("diamond", Material.DIAMOND, "other", diamond);
        RecipeItem desired = item("paper", Material.PAPER, "target", paper);
        ExternalRecipeSnapshot snapshot = ExternalRecipeSnapshot.compile(List.of(recipe("first", otherMaterial),
                recipe("second", desired)));
        int diamondClones = diamond.clones;
        int paperClones = paper.clones;
        Counters queryCounters = new Counters();
        FakeStack query = new FakeStack(Material.PAPER, "target", queryCounters);
        query.amount = 64;

        assertEquals(ExternalRecipeSnapshot.key(desired), snapshot.identities().find(query));
        assertEquals(0, diamond.comparisons);
        assertEquals(1, paper.comparisons);
        assertEquals(diamondClones, diamond.clones);
        assertEquals(paperClones, paper.clones);
        assertEquals(0, queryCounters.clones);
        assertEquals(0, queryCounters.mutations);
        assertEquals(64, query.getAmount());
        assertNull(snapshot.identities().find(new FakeStack(Material.STONE, "target", new Counters())));
    }

    @Test
    void plainMaterialsDoNotAcquireTheIdentityOfAnExternalDisplayIcon() {
        var display = item("magma_cube_event", Material.NAME_TAG, "", new Counters());
        var snapshot = ExternalRecipeSnapshot.compile(List.of(recipe("event", display)));
        assertNull(snapshot.identities().find(new FakeStack(Material.NAME_TAG, "", new Counters())));
    }

    @Test
    void firstCatalogIdWinsEvenWhenItsIconArrivesAfterAnIdenticalLaterIdsIcon() {
        RecipeItem firstWithoutIcon = RecipeItem.of("private", "first");
        RecipeItem second = item("second", Material.PAPER, "shared", new Counters());
        RecipeItem firstWithIcon = item("first", Material.PAPER, "shared", new Counters());
        ExternalRecipeSnapshot snapshot = ExternalRecipeSnapshot.compile(List.of(
                recipe("reference", firstWithoutIcon), recipe("second", second), recipe("first", firstWithIcon)));

        assertEquals(ExternalRecipeSnapshot.key(firstWithoutIcon), snapshot.identities().find(
                new FakeStack(Material.PAPER, "shared", new Counters())));
    }

    @Test
    void repeatedReferencesCaptureTheIconOnceAndWorkerPreparationNeverTouchesBukkitStacks() {
        Counters counters = new Counters();
        RecipeItem icon = item("repeated", Material.PAPER, "shared", counters);
        counters.clones = 0;
        ExternalRecipeSnapshot.Builder builder = new ExternalRecipeSnapshot.Builder();
        RecipeEntry repeated = recipe("repeat", icon, icon, icon);
        builder.add(repeated);
        builder.add(recipe("again", icon));
        // 读取器和目录各复制一份防御性副本，复制次数与引用次数无关。
        assertEquals(2, counters.clones);
        counters.forbidCapture = true;
        ExternalRecipeSnapshot snapshot = builder.prepare().compile();
        assertEquals(2, counters.clones);
        counters.forbidCapture = false;
        assertEquals(ExternalRecipeSnapshot.key(icon), snapshot.identities().find(
                new FakeStack(Material.PAPER, "shared", new Counters())));
        assertEquals(2, counters.clones);
    }

    private static RecipeItem item(String id, Material material, String variant, Counters counters) {
        return RecipeItem.stack("private", id, new FakeStack(material, variant, counters));
    }

    private static RecipeEntry recipe(String id, RecipeItem... outputs) {
        DisplayRecipe recipe = new DisplayRecipe("test:" + id,
                new RecipeWorkstation("test:station", RecipeItem.of("minecraft:crafting_table"), "Station"),
                new RecipeLayout(6, null, -1, -1, -1, -1, -1), List.of(),
                java.util.Arrays.stream(outputs).map(item -> new RecipeResult(item, 1, -1, null)).toList(),
                List.of(), null, null);
        return new RecipeEntry("test", null, recipe, () -> true);
    }

    private static final class Counters {
        int clones;
        int comparisons;
        int mutations;
        boolean forbidCapture;
    }

    private static final class FakeStack extends ItemStack {
        private final Material material;
        private final String variant;
        private final Counters counters;
        private int amount = 1;

        private FakeStack(Material material, String variant, Counters counters) {
            this.material = material;
            this.variant = variant;
            this.counters = counters;
        }

        @Override public boolean hasItemMeta() { return !this.variant.isEmpty(); }
        @Override public org.bukkit.inventory.meta.ItemMeta getItemMeta() { return null; }
        @Override public Material getType() {
            if (this.counters.forbidCapture) throw new AssertionError("Bukkit stack read during worker preparation");
            return this.material;
        }

        @Override public FakeStack clone() {
            if (this.counters.forbidCapture) throw new AssertionError("Bukkit stack clone during worker preparation");
            ++this.counters.clones;
            FakeStack copy = new FakeStack(this.material, this.variant, this.counters);
            copy.amount = this.amount;
            return copy;
        }

        @Override public boolean isSimilar(ItemStack other) {
            ++this.counters.comparisons;
            return other instanceof FakeStack stack && this.material == stack.material && this.variant.equals(stack.variant);
        }

        @Override public int getAmount() { return this.amount; }
        @Override public void setAmount(int amount) { ++this.counters.mutations; this.amount = amount; }
    }
}
