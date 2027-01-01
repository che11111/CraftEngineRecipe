package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.category.CategoryNamespaces;
import dev.che1s.craftenginerecipe.config.WorkstationConfig;
import dev.che1s.craftenginerecipe.config.NavigationFolders;
import dev.che1s.craftenginerecipe.config.MenuView;
import dev.che1s.craftenginerecipe.debug.Diagnostics;
import dev.che1s.craftenginerecipe.config.CerConfig;
import dev.che1s.craftenginerecipe.data.CraftEngineData;
import dev.che1s.craftenginerecipe.recipe.presentation.StationNames;
import dev.che1s.craftenginerecipe.recipe.RecipeIndex;
import dev.che1s.craftenginerecipe.recipe.RecipeEntry;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.util.ItemBridge;
import dev.che1s.craftenginerecipe.util.DisplayNames;
import net.kyori.adventure.text.Component;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;
import dev.che1s.craftenginerecipe.platform.menu.gui.PagedGui;
import dev.che1s.craftenginerecipe.platform.menu.gui.SlotElement;
import dev.che1s.craftenginerecipe.platform.menu.item.BoundItem;
import dev.che1s.craftenginerecipe.platform.menu.item.Item;
import dev.che1s.craftenginerecipe.platform.menu.item.ItemWrapper;
import dev.che1s.craftenginerecipe.platform.menu.window.Window;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 基于同一 CE 快照和玩家级分类可见性规则的第二浏览视图。 */
final class WorkstationBrowserService {
    private final CraftEngineRecipePlugin plugin;
    private final BrowserService browser;
    private final CerConfig config;
    private final CraftEngineData data;
    private final RecipeIndex recipes;
    private final RecipeGuiService recipeGui;

    WorkstationBrowserService(CraftEngineRecipePlugin plugin, BrowserService browser, CerConfig config,
                              CraftEngineData data, RecipeIndex recipes, RecipeGuiService recipeGui) {
        this.plugin = plugin;
        this.browser = browser;
        this.config = config;
        this.data = data;
        this.recipes = recipes;
        this.recipeGui = recipeGui;
    }

    void open(Player player) {
        GuiSession.of(player).workstationCategoryOffset(0);
        List<WorkstationBarEntry> root = this.children("", this.barEntries(player));
        for (WorkstationBarEntry entry : root) {
            if (entry instanceof FolderEntry folder) {
                this.open(player, null, folder.path(), 0, null);
                return;
            }
            if (entry instanceof StationBarEntry station) {
                this.openById(player, station.station().id());
                return;
            }
        }
        this.open(player, null, "", 0, null);
    }

    void reopen(Player player) {
        GuiSession session = GuiSession.of(player);
        if (!session.inWorkstations()) {
            this.open(player);
            return;
        }
        this.open(player, session.workstationId(), session.workstationFolder(), session.workstationPage(), session.workstationKeyword());
    }

    void openById(Player player, String type) {
        this.open(player, plugin.externalRecipes().snapshot().stationKey(type), null, 0, null);
    }

    private void open(Player player, String type, String folder, int page, String keyword) {
        try (var timing = this.plugin.diagnostics().measure(Diagnostics.Operation.WORKSTATION_OPEN)) {
            if (!this.browser.claim(player)) return;
            GuiSession session = GuiSession.of(player);
            List<WorkstationBarEntry> leaves = this.barEntries(player);
            if (folder != null && !folder.isEmpty() && this.children(folder, leaves).isEmpty()) {
                this.open(player);
                return;
            }
            String directory = folder == null ? this.folder(type) : NavigationFolders.parent(folder);
            String previousDirectory = session.workstationFolder() != null ? NavigationFolders.parent(session.workstationFolder())
                    : this.folder(session.workstationId());
            if (session.inWorkstations() && !directory.equals(previousDirectory)) session.workstationCategoryOffset(0);
            List<WorkstationBarEntry> bar = this.children(directory, leaves);
            if (!directory.isEmpty()) bar.addFirst(new UpEntry(directory));
            List<Item> content = folder == null ? this.outputs(player, type, keyword)
                    : this.children(folder, leaves).stream().map(entry -> this.entryItem(player, entry, type, folder)).toList();
            if (content.isEmpty()) {
                content = List.of(Item.simple(ItemBridge.button(this.config.empty().material(),
                        this.config.mm(this.config.empty().name()),
                        this.config.empty().lore().stream().map(this.config::mm).toList())));
            }
            session.workstation(type, page, keyword);
            session.workstationFolder(folder);
            String[] structure = BrowserLayout.workstations(this.config);
            List<Integer> categorySlots = BrowserLayout.slotsOf(structure, this.config.categoryIconChar());
            PagedGui.Builder<Item> builder = this.browser.contentBuilder(content, structure,
                    this.backItem(), this.browser.searchItem(MenuView.WORKSTATIONS,
                            viewer -> this.plugin.dialogs().search().open(viewer, this.browser)), MenuView.WORKSTATIONS);
            builder.addIngredient(this.config.categoryIconChar(), Item.EMPTY);
            this.browser.bind(builder, this.config, this.config.prevCategory(),
                    this.categoryNavItem(false, type, folder, categorySlots, bar));
            this.browser.bind(builder, this.config, this.config.nextCategory(),
                    this.categoryNavItem(true, type, folder, categorySlots, bar));
            builder.addPageChangeHandler((previous, current) -> session.workstationPage(current));
            builder.addModifier(gui -> this.fillCategoryBar(gui, player, type, folder, categorySlots, bar));
            PagedGui<Item> gui = builder.build();
            gui.setPage(page);
            session.workstationPage(gui.getPage());
            var presentation = this.plugin.extensions().workstationTitleStyle(
                    type == null ? "" : type, this.plugin.lang(player).locale());
            String workstationName = folder == null ? presentation.apply(this.name(type, player))
                    : folder.isEmpty() ? this.plugin.lang(player).text("ui.management.workstations-name")
                    : FolderItems.name(this.plugin, player, folder, true);
            this.browser.openWindow(Window.builder().setViewer(player)
                    .setTitle(this.config.titleWithName(this.config.workstationTitle(),
                            this.config.styledName(this.config.workstationTitleNamePrefix(),
                                    workstationName, presentation.bold())))
                    .setUpperGui(gui)
                    .addOutsideClickHandler(click -> {
                        click.setCancelled(true);
                        RecipeNavigation navigation = RecipeNavigation.from(click.getClickType());
                        if (navigation == null) return;
                        Player viewer = click.getPlayer();
                        this.browser.handleClick(viewer, () -> {
                            Sounds.play(viewer, this.config.sounds().back());
                            if (navigation == RecipeNavigation.HOME) {
                                GuiSession.of(viewer).leaveWorkstations();
                                this.browser.openDefault(viewer);
                            } else {
                                this.browser.returnToCategories(viewer);
                            }
                        });
                    })
                    .build());
        }
    }

    private List<Item> outputs(Player player, String type, String keyword) {
        long generation = this.recipes.generation();
        List<RecipeEntry.Output> outputs = this.recipes.outputs(type, player);
        if (keyword != null && !keyword.isBlank()) {
            // 仅搜索当前合成器的可见产物，避免其他合成器占用结果上限。
            Map<Key, RecipeEntry.Output> byResult = new LinkedHashMap<>();
            outputs.forEach(output -> byResult.put(output.result(), output));
            outputs = this.browser.searchItems(keyword, this.config.searchMaxResults(), byResult::containsKey)
                    .stream().map(byResult::get).toList();
        }
        return new LazyItems<>(outputs, output -> BrowserService.lazyItem(() -> {
            ItemStack icon = ItemBridge.build(output.result(), player);
            List<Component> lore = this.config.itemLore().stream().map(this.config::mm).toList();
            return Item.builder().setItemProvider(ItemBridge.appendLore(icon, lore)).addClickHandler(click -> this.browser.handleClick(click.player(), () -> {
                Player viewer = click.player();
                if (this.browser.pickItem(viewer, click.clickType(), this.browser.catalogItem(output.result()))) return;
                boolean usage = click.clickType() == ClickType.RIGHT || click.clickType() == ClickType.SHIFT_RIGHT;
                boolean opened = usage
                        ? this.data.isReady() && this.recipes.generation() == generation
                            && this.browser.visibleItemIds(viewer).contains(output.result())
                            && this.recipeGui.open(viewer, output.result(), true, 0)
                        : this.recipeGui.openWorkstation(viewer, output, 0, generation);
                if (opened) Sounds.play(viewer, this.config.sounds().click());
                else this.recipeGui.showQueryFailure(viewer, usage);
            })).build();
        }));
    }

    private String folder(String station) {
        return station == null ? "" : this.plugin.folders().folder(NavigationFolders.Kind.WORKSTATION, station);
    }

    private List<WorkstationBarEntry> children(String directory, List<WorkstationBarEntry> leaves) {
        return NavigationFolders.children(directory, leaves, entry -> entry instanceof StationBarEntry station
                ? this.folder(station.station().id()) : entry instanceof ButtonBarEntry button
                ? this.plugin.folders().folder(NavigationFolders.Kind.WORKSTATION, button.button().placement()) : "", FolderEntry::new);
    }

    private Item entryItem(Player player, WorkstationBarEntry entry, String type, String activeFolder) {
        if (entry instanceof StationBarEntry station) return this.stationItem(station.station(), type, player);
        if (entry instanceof ButtonBarEntry button) {
            return this.data.namespaces().canViewButton(player, button.button())
                    ? this.browser.buttonEntryItem(player, button.button(), this.config.workstationBarNamePrefix()) : Item.EMPTY;
        }
        boolean up = entry instanceof UpEntry;
        String target = up ? ((UpEntry) entry).path() : ((FolderEntry) entry).path();
        String name = up ? this.plugin.lang(player).text("ui.folders.up") : FolderItems.name(this.plugin, player, target, true);
        ItemStack icon = up ? new ItemStack(Material.ARROW) : FolderItems.folderIcon(this.plugin, player, NavigationFolders.Kind.WORKSTATION, target);
        return FolderItems.button(this.browser, this.config, name, up, !up && target.equals(activeFolder), icon,
                up ? List.of() : FolderItems.folderLore(this.plugin, player, NavigationFolders.Kind.WORKSTATION, target, this.config),
                viewer -> this.open(viewer, null, target, 0, null));
    }

    private void fillCategoryBar(Gui gui, Player player, String type, String folder, List<Integer> slots,
                                 List<WorkstationBarEntry> entries) {
        GuiSession session = GuiSession.of(player);
        int offset = BrowserLayout.categoryOffset(session.workstationCategoryOffset(), entries.size(), slots.size());
        session.workstationCategoryOffset(offset);
        for (int index = 0; index < slots.size(); index++) {
            int entryIndex = offset + index;
            gui.setSlotElement(slots.get(index), entryIndex >= entries.size() ? null : new SlotElement.Item(
                    this.entryItem(player, entries.get(entryIndex), type, folder)));
        }
    }

    private List<WorkstationBarEntry> barEntries(Player player) {
        Map<String, RecipeWorkstation> stations = new LinkedHashMap<>();
        for (RecipeWorkstation station : this.recipes.workstations(player)) {
            stations.put(station.id(), station);
        }
        Set<String> consumed = new java.util.LinkedHashSet<>();
        List<WorkstationBarEntry> entries = new java.util.ArrayList<>();
        for (WorkstationConfig.Entry entry : this.plugin.workstationConfig().entries()) {
            if (entry instanceof WorkstationConfig.StationEntry station) {
                RecipeWorkstation definition = stations.get(station.id());
                if (definition == null || !consumed.add(station.id())) continue;
                entries.add(new StationBarEntry(definition));
            } else if (entry instanceof WorkstationConfig.ButtonEntry button) {
                CategoryNamespaces.ButtonEntry definition = button.button();
                if (definition.hideInaccessible()
                        && !this.data.namespaces().canViewButton(player, definition)) continue;
                entries.add(new ButtonBarEntry(definition));
            }
        }
        stations.forEach((id, station) -> {
            if (consumed.add(id)) entries.add(new StationBarEntry(station));
        });
        return List.copyOf(entries);
    }

    private Item stationItem(RecipeWorkstation station, String active, Player player) {
        List<Component> lore = this.plugin.lang(player).list("ui.workstations.category-lore")
                .stream().map(this.config::mm).toList();
        ItemStack icon = ItemBridge.build(station.icon(), player, 1);
        String rawName = this.localizedStationName(station, player);
        String name = DisplayNames.expandTranslations(rawName,
                this.data.resourcePackTranslations(player));
        icon = ItemBridge.decorate(icon,
                BrowserService.directoryName(this.config.mm(name), this.config,
                        this.config.workstationBarNamePrefix()),
                BrowserService.directoryLore(lore));
        var meta = icon.getItemMeta();
        if (meta != null) {
            meta.setEnchantmentGlintOverride(station.id().equals(active) ? Boolean.TRUE : null);
            icon.setItemMeta(meta);
        }
        return Item.builder().setItemProvider(icon).addClickHandler(click -> this.browser.handleClick(click.player(), () -> {
            if (this.browser.pickItem(click.player(), click.clickType(), station.icon())) return;
            Sounds.play(click.player(), this.config.sounds().click());
            this.openById(click.player(), station.id());
        })).build();
    }

    private String localizedStationName(RecipeWorkstation station, Player player) {
        return StationNames.resolve(station, this.plugin.lang(player));
    }

    private Item categoryNavItem(boolean next, String active, String folder, List<Integer> slots, List<WorkstationBarEntry> entries) {
        CerConfig.ButtonDef def = next ? this.config.nextCategory() : this.config.prevCategory();
        ItemStack icon = ItemBridge.icon(def.itemModel(), def.material(), this.config.mm(def.name()),
                def.lore().stream().map(this.config::mm).toList());
        return BoundItem.pagedBuilder().setItemProvider(icon).addClickHandler((item, gui, click) -> this.browser.handleClick(click.player(), () -> {
            GuiSession session = GuiSession.of(click.player());
            int current = session.workstationCategoryOffset();
            int target = BrowserLayout.categoryOffset(current + (next ? 1 : -1), entries.size(), slots.size());
            if (target == current) {
                Sounds.play(click.player(), this.config.sounds().queryFailure());
                return;
            }
            session.workstationCategoryOffset(target);
            this.fillCategoryBar(gui, click.player(), active, folder, slots, entries);
            Sounds.play(click.player(), this.config.sounds().changeCategory());
        })).build();
    }

    private Item backItem() {
        CerConfig.ButtonDef def = this.config.back();
        if (this.config.disableBackButton()) return Item.simple(ItemBridge.icon(
                def.itemModel(), def.material(), this.config.mm(def.name()), List.of()));
        return Item.builder().setItemProvider(player -> new ItemWrapper(ItemBridge.icon(
                def.itemModel(), def.material(),
                this.config.mm(def.name()),
                this.plugin.lang(player).list("ui.workstations.back-lore").stream()
                        .map(this.config::mm).toList()))).addClickHandler(click ->
                this.browser.handleClick(click.player(), () -> {
            Sounds.play(click.player(), this.config.sounds().back());
            this.browser.returnToCategories(click.player());
        })).build();
    }

    private String name(String id, Player player) {
        return this.recipes.workstations(player).stream().filter(station -> station.id().equals(id))
                .map(station -> DisplayNames.expandTranslations(this.localizedStationName(station, player),
                        this.data.resourcePackTranslations(player)))
                .findFirst().orElse(id);
    }

    private sealed interface WorkstationBarEntry permits StationBarEntry, ButtonBarEntry, FolderEntry, UpEntry {
    }

    private record FolderEntry(String path) implements WorkstationBarEntry {}
    private record UpEntry(String path) implements WorkstationBarEntry {}

    private record StationBarEntry(RecipeWorkstation station) implements WorkstationBarEntry {
    }

    private record ButtonBarEntry(CategoryNamespaces.ButtonEntry button) implements WorkstationBarEntry {
    }
}
