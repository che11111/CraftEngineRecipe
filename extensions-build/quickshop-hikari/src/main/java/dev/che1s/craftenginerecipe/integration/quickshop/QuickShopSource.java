package dev.che1s.craftenginerecipe.integration.quickshop;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import org.bukkit.Location;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class QuickShopSource implements RecipeSource {
    private final SourceContext context;

    QuickShopSource(SourceContext context) { this.context = context; }
    @Override public String id() { return QuickShopProvider.ID; }
    @Override public long revision() { return context.translationRevision(); }
    @Override public boolean ready() { return context.sourcePlugin().isEnabled(); }

    @Override
    public List<DisplayRecipe> capture() {
        boolean selling = context.sourceOption(id(), "collect-selling", true);
        boolean buying = context.sourceOption(id(), "collect-buying", false);
        boolean official = context.sourceOption(id(), "collect-official-shops", true);
        boolean players = context.sourceOption(id(), "collect-player-shops", false);
        if ((!selling && !buying) || (!official && !players)) return List.of();

        var stations = ShopStations.load(context);
        var icons = ShopIcons.load(context);

        // Resolve Hikari's public interfaces in its plugin class loader, independently of CER's.
        var plugin = context.sourcePlugin();
        var loader = plugin.getClass().getClassLoader();
        try {
            var api = plugin.getClass().getMethod("getQuickShop").invoke(plugin);
            var apiType = loader.loadClass("com.ghostchu.quickshop.api.QuickShopAPI");
            var manager = apiType.getMethod("getShopManager").invoke(api);
            var managerType = loader.loadClass("com.ghostchu.quickshop.api.shop.ShopManager");
            var shopType = loader.loadClass("com.ghostchu.quickshop.api.shop.Shop");
            Method format = managerType.getMethod("format", double.class, shopType);
            Method unlimited = shopType.getMethod("isUnlimited");
            Method isBuying = shopType.getMethod("isBuying");
            Method frozen = shopType.getMethod("isFrozen");
            Method location = shopType.getMethod("bukkitLocation");
            Method item = shopType.getMethod("getItem");
            Method amount = shopType.getMethod("getShopStackingAmount");
            Method price = shopType.getMethod("getPrice");
            Method shopId = shopType.getMethod("getShopId");
            List<?> shops = (List<?>) managerType.getMethod("getAllShops").invoke(manager);
            List<DisplayRecipe> pages = new ArrayList<>();
            for (Object shop : shops) {
                boolean isOfficial = (boolean) unlimited.invoke(shop);
                boolean buys = (boolean) isBuying.invoke(shop);
                if (!(isOfficial ? official : players) || !(buys ? buying : selling)
                        || (boolean) frozen.invoke(shop)) continue;
                Location pos = (Location) location.invoke(shop);
                if (pos == null || !pos.isWorldLoaded()) continue;
                ItemStack goods = (ItemStack) item.invoke(shop);
                if (goods == null || goods.getType().isAir()) continue;
                String formatted = (String) format.invoke(manager, price.invoke(shop), shop);
                String coordinates = pos.getWorld().getName() + " · " + pos.getBlockX()
                        + ", " + pos.getBlockY() + ", " + pos.getBlockZ();
                pages.add(ShopPage.create((long) shopId.invoke(shop), stations.forShop(isOfficial, buys), isOfficial, buys,
                        ShopPage.goods(goods), (int) amount.invoke(shop), formatted,
                        coordinates, context.text(id()), icons));
            }
            pages.sort(Comparator.comparing(DisplayRecipe::id));
            return pages;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot read QuickShop-Hikari listings", e);
        }
    }
}
