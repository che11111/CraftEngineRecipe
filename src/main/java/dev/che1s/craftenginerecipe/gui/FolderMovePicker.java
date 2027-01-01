package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.config.NavigationFolders;
import dev.che1s.craftenginerecipe.dialog.form.ActionButton;
import dev.che1s.craftenginerecipe.dialog.form.Dialog;
import dev.che1s.craftenginerecipe.dialog.form.DialogAction;
import dev.che1s.craftenginerecipe.dialog.form.DialogBase;
import dev.che1s.craftenginerecipe.dialog.form.DialogBody;
import dev.che1s.craftenginerecipe.dialog.form.DialogInput;
import dev.che1s.craftenginerecipe.dialog.form.DialogType;
import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import dev.che1s.craftenginerecipe.platform.menu.gui.Markers;
import dev.che1s.craftenginerecipe.platform.menu.gui.PagedGui;
import dev.che1s.craftenginerecipe.platform.menu.item.BoundItem;
import dev.che1s.craftenginerecipe.platform.menu.item.Item;
import dev.che1s.craftenginerecipe.platform.menu.item.ItemWrapper;
import dev.che1s.craftenginerecipe.platform.menu.window.Window;
import dev.che1s.craftenginerecipe.util.ItemBridge;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** 管理员确认界面所示的目标目录后才提交移动操作。 */
final class FolderMovePicker {
    private final CraftEngineRecipePlugin plugin;
    private final BrowserService browser;
    private final Player player;
    private final NavigationFolders.Kind kind;
    private final String source;
    private final boolean subtree;
    private final Set<String> paths = new LinkedHashSet<>();
    private final Runnable cancel;
    private final Consumer<String> confirm;
    private final LanguageManager.Localized language;
    private final long generation;

    FolderMovePicker(CraftEngineRecipePlugin plugin, BrowserService browser, Player player,
                     NavigationFolders.Kind kind, String source, boolean subtree, List<String> paths,
                     Runnable cancel, Consumer<String> confirm) {
        this.plugin = plugin;
        this.browser = browser;
        this.player = player;
        this.kind = kind;
        this.source = source;
        this.subtree = subtree;
        this.cancel = cancel;
        this.confirm = confirm;
        this.language = plugin.lang(player);
        this.generation = plugin.data().generation();
        for (String path : paths) {
            while (!path.isEmpty() && this.paths.add(path)) path = NavigationFolders.parent(path);
        }
    }

    void open(String parent) {
        if (!this.canEdit()) return;
        List<String> children = this.paths.stream()
                .filter(path -> NavigationFolders.parent(path).equals(parent) && this.canEnter(path)).toList();
        var builder = PagedGui.itemsBuilder()
                .setStructure("XXXXXXXXX", "XXXXXXXXX", "XXXXXXXXX", "XXXXXXXXX", "XXXXXXXXX", "ULR#MC##B")
                .setContent(new LazyItems<>(children, path -> this.folder(path)))
                .addIngredient('X', Markers.CONTENT_LIST_SLOT_HORIZONTAL)
                .addIngredient('L', this.pageButton(-1))
                .addIngredient('R', this.pageButton(1))
                .addIngredient('B', this.button(Material.BARRIER, "ui.button-editor.cancel", List.of(), this.cancel))
                .addIngredient('C', this.button(Material.NAME_TAG, "ui.folders.create", List.of(), () -> this.newFolder(parent)));
        if (!parent.isEmpty()) {
            builder.addIngredient('U', this.button(Material.ARROW, "ui.folders.up", List.of(),
                    () -> this.open(NavigationFolders.parent(parent))));
        }
        String target = join(parent, this.source.substring(this.source.lastIndexOf('/') + 1));
        List<Component> details = List.of(Component.text(this.source), Component.text("→ /" + parent));
        if (this.subtree && this.paths.contains(target) && !target.equals(this.source)) {
            builder.addIngredient('M', Item.simple(ItemBridge.decorate(new ItemStack(Material.BARRIER),
                    this.language.component("ui.folders.collision"), details)));
        } else {
            builder.addIngredient('M', this.button(Material.LIME_DYE, "ui.folders.confirm", details,
                    () -> this.confirm.accept(parent)));
        }
        this.browser.openWindow(Window.builder().setViewer(this.player).setUpperGui(builder.build())
                .setTitle(this.language.component("ui.folders.edit").append(Component.text(" · /" + parent))).build());
    }

    private boolean canEnter(String path) {
        return !this.subtree || !(path.equals(this.source) || path.startsWith(this.source + "/"));
    }

    private Item folder(String path) {
        ItemStack icon = FolderItems.folderIcon(this.plugin, this.player, this.kind, path);
        String name = FolderItems.name(this.plugin, this.player, path, this.kind == NavigationFolders.Kind.WORKSTATION);
        List<Component> lore = new java.util.ArrayList<>(FolderItems.folderLore(
                this.plugin, this.player, this.kind, path, this.plugin.config()));
        lore.add(Component.text("/" + path));
        return this.action(ItemBridge.decorate(icon, this.plugin.config().mm(name), lore),
                () -> this.open(path));
    }

    private Item button(Material material, String label, List<Component> lore, Runnable action) {
        return this.action(ItemBridge.decorate(new ItemStack(material), this.language.component(label), lore), action);
    }

    private Item action(ItemStack stack, Runnable action) {
        return Item.builder().setItemProvider(stack).addClickHandler(click ->
                this.browser.handleClick(this.player, () -> {
                    if (this.canEdit()) action.run();
                })).build();
    }

    private Item pageButton(int step) {
        var config = this.browser.managementUi();
        var def = step > 0 ? config.nextPage() : config.prevPage();
        return BoundItem.pagedBuilder().setItemProvider((player, gui) -> {
            int target = gui.getPage() + step;
            ItemStack stack = target >= 0 && target < gui.getPageCount()
                    ? ItemBridge.decorate(new ItemStack(Material.ARROW), config.mm(def.name()), List.of())
                    : ItemBridge.emptySlot();
            return new ItemWrapper(stack);
        }).addClickHandler((item, gui, click) -> {
            if (this.canEdit()) gui.setPage(gui.getPage() + step);
        }).build();
    }

    private void newFolder(String parent) {
        var callbacks = ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(5)).build();
        var save = ActionButton.create(this.language.component("ui.folders.create"), null, 100,
                DialogAction.customClick((response, audience) -> {
                    String value = response.getText("name");
                    this.plugin.tasks().player(this.player, () -> {
                        if (!this.canEdit()) return;
                        String child = value == null ? "" : value.strip();
                        String path = join(parent, child);
                        if (!validName(child) || !this.canEnter(path) || path.length() > 256) {
                            this.player.sendMessage(this.language.message("ui.folders.invalid"));
                            this.newFolder(parent);
                            return;
                        }
                        this.paths.add(path);
                        this.open(path);
                    });
                }, callbacks));
        var back = ActionButton.create(this.language.component("ui.button-editor.cancel"), null, 100,
                DialogAction.customClick((response, audience) ->
                        this.plugin.tasks().player(this.player, () -> this.open(parent)), callbacks));
        var dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(this.language.component("ui.folders.create"))
                        .canCloseWithEscape(true).pause(false)
                        .body(List.of(DialogBody.plainMessage(Component.text("/" + parent))))
                        .inputs(List.of(DialogInput.text("name", this.language.component("ui.folders.name"))
                                .maxLength(64).width(200).build())).build())
                .type(DialogType.confirmation(save, back)));
        this.browser.leaveForDialog(this.player);
        dialog.show(this.plugin, this.player);
    }

    private boolean canEdit() {
        return this.player.isOnline() && this.player.hasPermission("craftenginerecipe.admin")
                && this.plugin.data().isReady() && this.plugin.data().generation() == this.generation;
    }

    static boolean validName(String name) {
        return !name.isBlank() && !name.equals(".") && !name.equals("..") && !name.contains("/")
                && name.chars().noneMatch(Character::isISOControl);
    }

    private static String join(String parent, String name) {
        return parent.isEmpty() ? name : parent + "/" + name;
    }
}
