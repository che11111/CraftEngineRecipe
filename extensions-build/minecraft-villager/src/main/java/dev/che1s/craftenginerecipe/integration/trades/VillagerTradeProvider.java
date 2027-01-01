package dev.che1s.craftenginerecipe.integration.trades;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.extension.*;

import java.util.Comparator;
import java.util.List;

public final class VillagerTradeProvider implements RecipeSourceProvider {
    static final String ID = "minecraft_villager";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String outputDirectory() {
        return "villager_trades";
    }

    @Override
    public String displayName() {
        return "Minecraft Villager Trades";
    }

    @Override
    public String defaultMode() {
        return "enabled";
    }

    @Override
    public ChestPresentation chestPresentation(DisplayRecipe recipe, SourceContext context) {
        return recipe.workstation().id().equals(TradePage.STATION.id())
                ? new ChestPresentation(recipe, "cer_trade_gui:recipe_villager_trade")
                : null;
    }

    @Override
    public RecipeSource create(SourceContext context) {
        return new RecipeSource() {
            @Override
            public String id() {
                return ID;
            }

            @Override
            public boolean ready() {
                return org.bukkit.Bukkit.getServer() != null;
            }

            @Override
            public long revision() {
                return context.translationRevision();
            }

            @Override
            public List<DisplayRecipe> capture() {
                try {
                    var pages = new TradePage(context.text(ID));
                    if (context.minecraftVersion().startsWith("1.21")) {
                        new LegacyTrades(pages).read();
                    } else {
                        new RegistryTrades(pages).read();
                    }
                    return pages.recipes.stream()
                            .sorted(Comparator.comparing(DisplayRecipe::id))
                            .toList();
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(
                            "Cannot read villager trade definitions on "
                                    + context.minecraftVersion(),
                            e);
                }
            }
        };
    }
}
