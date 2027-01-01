package dev.che1s.craftenginerecipe.integration.quickshop;

import dev.che1s.craftenginerecipe.api.LocalizedText;
import dev.che1s.craftenginerecipe.api.QueryPolicy;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

record ShopStations(RecipeWorkstation officialSelling, RecipeWorkstation officialBuying,
                    RecipeWorkstation playerSelling, RecipeWorkstation playerBuying) {
    private static final String PREFIX = QuickShopProvider.ID + ":";
    private static final RecipeWorkstation SELLING = station(PREFIX + "selling", "Chest Shops · Selling", "箱子商店·出售");
    private static final RecipeWorkstation BUYING = station(PREFIX + "buying", "Chest Shops · Buying", "箱子商店·收购");

    static ShopStations load(SourceContext context) {
        return new ShopStations(read(context, "official-selling", SELLING), read(context, "official-buying", BUYING),
                read(context, "player-selling", SELLING), read(context, "player-buying", BUYING));
    }

    RecipeWorkstation forShop(boolean official, boolean buying) {
        if (official) return buying ? officialBuying : officialSelling;
        return buying ? playerBuying : playerSelling;
    }

    private static RecipeWorkstation read(SourceContext context, String key, RecipeWorkstation fallback) {
        String path = "workstations." + key;
        String value = context.sourceOption(QuickShopProvider.ID, path, fallback.localizedName("zh_CN")).strip();
        if (value.isEmpty()) return fallback;
        for (var preset : new RecipeWorkstation[]{SELLING, BUYING}) {
            if (value.equals(preset.id()) || value.equals(preset.localizedName("zh_CN"))) return preset;
        }
        // Explicit CER IDs can target an existing station. Literal names share a stable, legal ID.
        if (value.contains(":")) {
            if (!value.matches("[a-z0-9_.-]+:[a-z0-9/._-]+")) {
                throw new IllegalArgumentException("Invalid workstation ID at " + path + ": " + value);
            }
            return station(value, value, value);
        }
        String id = PREFIX + "named/" + UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8));
        return station(id, value, value);
    }

    private static RecipeWorkstation station(String id, String en, String zh) {
        var names = LocalizedText.of(Map.of("en_US", en, "zh_CN", zh));
        return new RecipeWorkstation(id, RecipeItem.of("minecraft:chest"), en, names).withQuery(QueryPolicy.NONE);
    }
}
