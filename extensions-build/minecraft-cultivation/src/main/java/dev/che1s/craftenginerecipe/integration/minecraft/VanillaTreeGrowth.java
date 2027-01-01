package dev.che1s.craftenginerecipe.integration.minecraft;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import dev.che1s.craftenginerecipe.api.extension.TreeGrowthRecipe;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.inventory.ItemType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** Vanilla sapling grower variants, with substrates resolved from the running server. */
final class VanillaTreeGrowth {
    private static final String STANDARD = "supports_vegetation";
    private static final String AZALEA = "supports_azalea";
    private static final String MANGROVE = "supports_mangrove_propagule";

    private VanillaTreeGrowth() {
    }

    record Tree(String id, String sapling, int count, String soil, List<String> products, String note) {
        String soilTag() {
            return soil == null ? STANDARD : soil;
        }
    }

    static List<DisplayRecipe> capture(JsonArray data, SourceContext context) {
        List<World> worlds = Bukkit.getWorlds();
        List<Tree> trees = availableTrees(data, id -> {
            ItemType item = Registry.ITEM.get(NamespacedKey.fromString(id));
            return item != null && worlds.stream().anyMatch(item::isEnabledByFeature);
        });
        Map<String, List<String>> soils = soils(VanillaTreeGrowth::blockTag);
        List<DisplayRecipe> recipes = new ArrayList<>();
        for (Tree tree : trees) {
            List<String> substrates = soils.get(tree.soilTag());
            if (substrates.isEmpty()) continue;
            List<String> notes = tree.note() == null ? List.of()
                    : List.of("<cer-lang:minecraft_cultivation:tree.note." + tree.note() + ">");
            recipes.add(TreeGrowthRecipe.create(context, "minecraft_cultivation:tree/" + tree.id(),
                    RecipeItem.of(tree.sapling()), tree.count(), substrates.stream().map(RecipeItem::of).toList(),
                    tree.products().stream().map(RecipeItem::of).toList(), notes));
        }
        return List.copyOf(recipes);
    }

    static List<Tree> availableTrees(JsonArray data, Predicate<String> enabled) {
        return Stream.of(new Gson().fromJson(data, Tree[].class))
                .filter(tree -> enabled.test(tree.sapling()))
                .toList();
    }

    static Map<String, List<String>> soils(Function<String, List<String>> blockTag) {
        List<String> standard = blockTag.apply(STANDARD);
        if (standard == null) {
            // Older SaplingBlock uses #dirt or farmland. Azalea and mangrove also allow clay.
            standard = including(blockTag.apply("dirt"), "minecraft:farmland");
        }
        List<String> azalea = blockTag.apply(AZALEA);
        List<String> mangrove = blockTag.apply(MANGROVE);
        return Map.of(STANDARD, standard,
                AZALEA, azalea == null ? including(standard, "minecraft:clay") : azalea,
                MANGROVE, mangrove == null ? including(standard, "minecraft:clay") : mangrove);
    }

    private static List<String> including(List<String> tag, String extra) {
        return Stream.concat(tag.stream(), Stream.of(extra)).distinct().toList();
    }

    private static List<String> blockTag(String name) {
        Tag<Material> tag = Bukkit.getTag(Tag.REGISTRY_BLOCKS, NamespacedKey.minecraft(name), Material.class);
        if (tag == null) return null;
        return tag.getValues().stream().filter(Material::isItem)
                .map(material -> material.getKey().toString())
                .sorted().toList();
    }
}
