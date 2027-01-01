package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.recipe.presentation.RecipePresentation;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.QueryPolicy;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.extension.CraftEngineIngredients;
import dev.che1s.craftenginerecipe.config.CerConfig;
import dev.che1s.craftenginerecipe.data.CraftEngineData;
import dev.che1s.craftenginerecipe.recipe.ExternalRecipeSnapshot;
import dev.che1s.craftenginerecipe.recipe.RecipeIndex;
import dev.che1s.craftenginerecipe.recipe.WorkstationRecipes;
import dev.che1s.craftenginerecipe.recipe.RecipeEntry;
import dev.che1s.craftenginerecipe.recipe.access.RecipeAccessPolicy;
import dev.che1s.craftenginerecipe.debug.Diagnostics;
import dev.che1s.craftenginerecipe.util.ItemBridge;
import dev.che1s.craftenginerecipe.util.CompatibilityWarnings;
import net.kyori.adventure.text.Component;
import net.momirealms.craftengine.core.item.recipe.CustomSmithingTrimRecipe;
import net.momirealms.craftengine.core.item.recipe.FixedResultRecipe;
import net.momirealms.craftengine.core.item.recipe.Ingredient;
import net.momirealms.craftengine.core.item.recipe.Recipe;
import net.momirealms.craftengine.core.item.recipe.result.CustomRecipeResult;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import dev.che1s.craftenginerecipe.platform.menu.ClickEvent;
import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;
import dev.che1s.craftenginerecipe.platform.menu.gui.SlotElement;
import dev.che1s.craftenginerecipe.platform.menu.item.Item;
import dev.che1s.craftenginerecipe.platform.menu.window.Window;
import dev.che1s.craftenginerecipe.platform.Platform;

import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntConsumer;

public final class RecipeGuiService {

    private final CraftEngineRecipePlugin plugin;
    private final CerConfig config;
    private final CraftEngineData data;
    private final RecipeIndex recipeIndex;
    private final BrowserService browser;
    private final ChestRecipeRenderer chestRenderer;

    private final Map<UUID, ScheduledTask> rotateTasks = new ConcurrentHashMap<>();

    public RecipeGuiService(CraftEngineRecipePlugin plugin, CerConfig config, CraftEngineData data, RecipeIndex recipeIndex, BrowserService browser) {
        this.plugin = plugin;
        this.config = config;
        this.data = data;
        this.recipeIndex = recipeIndex;
        this.browser = browser;
        this.chestRenderer = new ChestRecipeRenderer(plugin, browser, config);
    }

    public boolean open(Player player, Key itemId, boolean usageMode, int index) {
        return this.open(player, itemId, usageMode, index, this.browser.visibility(player));
    }

    /** 仅在当前同步动作内共享，绝不跨后续点击复用。 */
    boolean open(Player player, Key itemId, boolean usageMode, int index, RecipeAccessPolicy visibility) {
        try (var timing = this.plugin.diagnostics().measure(Diagnostics.Operation.RECIPE_OPEN)) {
            if (!this.browser.claim(player)) return false;
            if (!visibility.canQuery(itemId)) return false;
            List<RecipeEntry> recipes = this.recipeIndex.entries(itemId, usageMode, visibility);
            if (recipes.isEmpty()) {
                return false;
            }
            return this.showRecipe(player, itemId, usageMode, index, recipes,
                    next -> this.open(player, itemId, usageMode, next));
        }
    }

    /** 合成器选择只轮播该可见产物在所选类型中的配方。 */
    public boolean openWorkstation(Player player, RecipeEntry.Output output, int index, long generation) {
        try (var timing = this.plugin.diagnostics().measure(Diagnostics.Operation.RECIPE_OPEN)) {
            if (!this.browser.claim(player) || this.recipeIndex.generation() != generation || output.recipes().isEmpty()) return false;
            var visibility = this.browser.visibility(player);
            if (!visibility.canQuery(output.result())) return false;
            List<RecipeEntry> allowed = output.recipes().stream().filter(visibility::canView).toList();
            if (allowed.isEmpty()) return false;
            boolean opened = this.showRecipe(player, output.result(), false, index, allowed,
                    next -> {
                        if (!this.openWorkstation(player, output, next, generation)) this.browser.returnToBrowser(player);
                    });
            if (opened) GuiSession.of(player).entrySelection(output, generation);
            return opened;
        }
    }

    private boolean showRecipe(Player player, Key itemId, boolean usageMode, int index, List<RecipeEntry> recipes,
                               IntConsumer openIndex) {
        this.cancelRotation(player);
        int safeIndex = Math.max(0, Math.min(index, recipes.size() - 1));
        RecipeEntry entry = recipes.get(safeIndex);
        GuiSession.of(player).recipeContext(itemId, safeIndex, usageMode);
        Key usageItem = usageMode ? itemId : null;
        if (entry.nativeRecipe() != null) {
            this.openRecipe(player, entry.nativeRecipe(), usageMode);
        } else {
            String page = RecipePresentation.nativePage(entry.display());
            if (page != null) {
                this.openCerRecipePage(player, entry.display(), page, usageItem);
            } else {
                // 来源配方会被读入 CER 的不可变快照，并由 CER 渲染。
                this.chestRenderer.open(player, entry, safeIndex, recipes.size(), usageItem,
                        openIndex, this::clickable, this::workstationClickable);
            }
        }
        this.scheduleRotation(player, safeIndex, recipes, openIndex);
        return true;
    }

    private void openCerRecipePage(Player player, DisplayRecipe recipe, String page, Key usageItem) {
        VanillaStationPage station = VanillaStationPage.from(page);
        if (station == null || recipe.results().isEmpty()) {
            this.openNoRecipe(player, null, false);
            return;
        }
        Gui gui = workstationGrid(station);
        for (var placement : station.slots(recipe)) {
            Item icon;
            if (placement.result()) {
                var result = recipe.results().get(placement.index());
                ItemStack stack = ItemBridge.build(result.item(), player, result.amount());
                if (station == VanillaStationPage.ANVIL) {
                    var lore = this.chestRenderer.resultLore(recipe, result, player, true).stream()
                            .map(ChestRecipeRenderer::prepareLoreLine).toList();
                    if (!lore.isEmpty()) stack = ItemBridge.appendLore(stack, lore);
                }
                icon = this.clickable(result.item(), stack, result.query());
            } else {
                icon = this.ingredientSlot(player, recipe.ingredients().get(placement.index()), usageItem);
            }
            gui.setSlotElement(placement.slot(), new SlotElement.Item(icon));
        }
        this.openStation(player, station, gui);
    }

    private static Gui workstationGrid(VanillaStationPage station) {
        Gui grid = Gui.builder().setStructure("#########", "#########", "#########",
                "#########", "#########", "#########").addIngredient('#', Item.EMPTY).build();
        if (station.fuelSlot() >= 0) {
            Material fuel = station == VanillaStationPage.BREWING ? Material.BLAZE_POWDER : Material.COAL;
            grid.setSlotElement(station.fuelSlot(), new SlotElement.Item(Item.simple(new ItemStack(fuel))));
        }
        return grid;
    }

    private void openStation(Player player, VanillaStationPage station, Gui gui) {
        Component title = this.config.mm(RecipePresentation.title(station.image(), ""))
                .append(this.config.recipeTitleComponentFor(station.titleKey()));
        this.browser.openWindow(Window.builder().setViewer(player).setUpperGui(gui).setTitle(title)
                .addOutsideClickHandler(this::onOutsideClick)
                .addCloseHandler(reason -> this.cancelRotation(player)).build());
    }

    private Item ingredientSlot(Player player, RecipeIngredient ingredient, Key usageItem) {
        if (ingredient.choices().isEmpty()) return Item.EMPTY;
        int index = ChestRecipeRenderer.choiceIndex(ingredient.choices(), 0, usageItem);
        RecipeItem choice = ingredient.choices().get(index);
        return this.clickable(choice, ItemBridge.build(choice, player, ingredient.amount()), ingredient.query());
    }

    private void scheduleRotation(Player player, int index, List<RecipeEntry> recipes, IntConsumer openIndex) {
        if (recipes.size() <= 1) {
            return;
        }
        // 多配方轮播：每个间隔后重开下一份配方。通过窗口身份比较判断
        // 玩家是否还停留在同一页面，否则停止轮播而不是跳转。
        Window window = Platform.current().menus().getOpenWindow(player);
        if (window == null) {
            return;
        }
        int next = (index + 1) % recipes.size();
        long interval = this.config.recipeRotateInterval();
        ScheduledTask task = this.plugin.tasks().playerLater(player, () -> {
            if (Platform.current().menus().getOpenWindow(player) != window) {
                this.cancelRotation(player);
                return;
            }
            openIndex.accept(next);
        }, interval);
        if (task != null) this.rotateTasks.put(player.getUniqueId(), task);
    }

    public void cancelRotation(Player player) {
        // 替代窗口打开期间会执行原生关闭处理器。若在此取消箱子视图，
        // 会删除刚打开的来源页面并破坏其外部点击处理器；
        // 箱子窗口应使用自己的关闭处理器完成清理。
        ScheduledTask task = this.rotateTasks.remove(player.getUniqueId());
        if (task != null) {
            task.cancel();
        }
    }

    public void shutdown() {
        this.chestRenderer.shutdown();
        this.rotateTasks.values().forEach(ScheduledTask::cancel);
        this.rotateTasks.clear();
    }

    private Item ingredientItem(Player player, Ingredient ing, int count) {
        return this.clickable(ItemBridge.firstIngredientKey(ing).orElse(null), ItemBridge.buildIngredient(ing, player, count));
    }

    public boolean hasContent(Key itemId, boolean usageMode) {
        if (!this.data.isReady()) return false;
        var snapshot = this.plugin.externalRecipes().snapshot();
        return !(usageMode ? snapshot.usages() : snapshot.results()).getOrDefault(itemId, List.of()).isEmpty();
    }

    /** 物品具有产出配方，或作为材料参与任意配方。 */
    boolean hasAnyContent(Key itemId, RecipeAccessPolicy visibility) {
        return this.hasContent(itemId, false, visibility) || this.hasContent(itemId, true, visibility);
    }

    public boolean hasContent(Player player, Key itemId, boolean usageMode) {
        return this.hasContent(itemId, usageMode, this.browser.visibility(player));
    }

    boolean hasContent(Key itemId, boolean usageMode, RecipeAccessPolicy visibility) {
        if (!this.data.isReady()) return false;
        return visibility.canQuery(itemId) && !this.recipeIndex.entries(itemId, usageMode, visibility).isEmpty();
    }

    /** 查询失败只给出当前语言的明确反馈，保留玩家正在查看的页面与返回历史。 */
    public void showQueryFailure(Player player, boolean usageMode) {
        Component feedback = this.plugin.lang(player).component(
                usageMode ? "ui.common.no-usage" : "ui.common.no-recipe");
        player.sendActionBar(feedback);
        player.sendMessage(feedback);
        Sounds.play(player, this.config.sounds().queryFailure());
    }

    private Item clickable(Key target, ItemStack icon) {
        return target == null ? Item.simple(icon) : this.clickable(this.browser.catalogItem(target), icon, QueryPolicy.BOTH);
    }

    private Item clickable(RecipeItem source, ItemStack icon, QueryPolicy query) {
        Key target = ExternalRecipeSnapshot.key(source);
        List<Component> lore = new ArrayList<>();
        for (String line : this.config.itemLore()) {
            lore.add(this.config.mm(line));
        }
        ItemStack decorated = icon == null || !query.recipe() && !query.usage() ? icon : ItemBridge.appendLore(icon, lore);
        return Item.builder().setItemProvider(decorated).addClickHandler(click -> this.browser.handleClick(click.player(), () -> {
            Player p = click.player();
            if (this.browser.pickItem(p, click.clickType(), source)) return;
            if (!click.clickType().isLeftClick() && !click.clickType().isRightClick()) return;
            boolean usage = click.clickType().isRightClick();
            if (usage ? !query.usage() : !query.recipe()) return;
            GuiSession session = GuiSession.of(p);
            GuiSession.RecipePage previous = session.recipePage();
            RecipeEntry.Output selection = session.entrySelection();
            if (!usage && selection != null && target.equals(selection.result())) {
                if (this.openWorkstation(p, selection, 0, session.recipeGeneration())) {
                    session.pushRecipePage(previous);
                    Sounds.play(p, this.config.sounds().click());
                } else {
                    this.showQueryFailure(p, false);
                }
                return;
            }
            if (this.open(p, target, usage, 0)) {
                session.pushRecipePage(previous);
                Sounds.play(p, this.config.sounds().click());
            } else {
                this.showQueryFailure(p, usage);
            }
        })).build();
    }

    private Item workstationClickable(dev.che1s.craftenginerecipe.api.RecipeWorkstation workstation,
                                      ItemStack icon) {
        return this.clickable(workstation.icon(), icon, workstation.query());
    }

    public void openNoRecipe(Player player, Key itemId, boolean usageMode) {
        ItemStack icon = itemId == null ? new ItemStack(Material.BARRIER) : ItemBridge.build(itemId, player);
        Component name = this.config.recipeTitleComponentFor("NONE");
        ItemStack decorated = ItemBridge.decorate(icon, name, List.of(
                this.plugin.lang(player).component(
                        usageMode ? "ui.common.no-usage" : "ui.common.no-recipe")));
        Gui gui = Gui.builder()
                .setStructure("#########", "#########", "####x####", "#########", "#########", "#########")
                .addIngredient('#', Item.EMPTY)
                .addIngredient('x', Item.simple(decorated))
                .build();
        this.browser.openWindow(Window.builder().setViewer(player)
                .setTitle(name)
                .setUpperGui(gui)
                .addOutsideClickHandler(this::onOutsideClick)
                .addCloseHandler(reason -> this.cancelRotation(player))
                .build());
    }

    private void openRecipe(Player player, Recipe recipe, boolean usageMode) {
        VanillaStationPage station = VanillaStationPage.from(RecipeIndex.uiKindOf(recipe).name());
        Key result = this.resultKey(recipe);
        if (station == null) {
            this.openNoRecipe(player, result, usageMode);
            return;
        }
        Gui gui = workstationGrid(station);
        List<CraftEngineIngredients.Slot> inputs = CraftEngineIngredients.slots(recipe);
        if (recipe instanceof CustomSmithingTrimRecipe trim) {
            inputs = List.of(new CraftEngineIngredients.Slot(19, trim.template(), RecipeIngredient.Role.INGREDIENT),
                    new CraftEngineIngredients.Slot(20, trim.base(), RecipeIngredient.Role.INGREDIENT),
                    new CraftEngineIngredients.Slot(21, trim.addition(), RecipeIngredient.Role.INGREDIENT));
        }
        for (int i = 0; i < inputs.size(); i++) {
            var binding = inputs.get(i);
            int slot = station.inputSlot(i, binding.slot(), binding.role());
            Ingredient ingredient = binding.ingredient();
            if (slot >= 0 && ingredient != null) {
                gui.setSlotElement(slot, new SlotElement.Item(this.ingredientItem(player, ingredient,
                        Math.max(1, ingredient.count()))));
            }
        }
        ItemStack icon = result == null ? ItemBridge.barrier(this.plugin.lang(player).component("ui.common.dynamic-result"))
                : ItemBridge.build(result, player, this.resultCount(recipe));
        gui.setSlotElement(station.resultSlot(), new SlotElement.Item(this.clickable(result, icon)));
        this.openStation(player, station, gui);
    }

    void navigateBack(Player player, boolean home) {
        Sounds.play(player, this.config.sounds().back());
        this.cancelRotation(player);
        GuiSession session = GuiSession.of(player);
        if (home) {
            session.clearRecipeHistory();
            this.browser.returnToOriginHome(player);
            return;
        }
        GuiSession.RecipePage previous;
        while ((previous = session.popRecipePage()) != null) {
            boolean opened = previous.selection() == null
                    ? this.open(player, previous.item(), previous.usageMode(), previous.index())
                    : this.openWorkstation(player, previous.selection(), previous.index(), previous.generation());
            if (opened) return;
        }
        this.browser.returnToBrowser(player);
    }

    private void onOutsideClick(ClickEvent event) {
        event.setCancelled(true);
        Player player = event.getPlayer();
        RecipeNavigation navigation = RecipeNavigation.from(event.getClickType());
        if (navigation != null) this.browser.handleClick(player,
                () -> this.navigateBack(player, navigation == RecipeNavigation.HOME));
    }

    private Key resultKey(Recipe recipe) {
        if (recipe instanceof FixedResultRecipe fixed) {
            try {
                CustomRecipeResult r = fixed.result();
                if (r != null && r.item() != null) {
                    return r.item().id();
                }
            } catch (RuntimeException | LinkageError error) {
                CompatibilityWarnings.warn("RecipeGui.resultKey", error);
            }
        }
        return null;
    }

    private int resultCount(Recipe recipe) {
        if (recipe instanceof FixedResultRecipe fixed) {
            try {
                CustomRecipeResult r = fixed.result();
                if (r != null) {
                    return Math.max(1, r.count());
                }
            } catch (RuntimeException | LinkageError error) {
                CompatibilityWarnings.warn("RecipeGui.resultCount", error);
            }
        }
        return 1;
    }
}
