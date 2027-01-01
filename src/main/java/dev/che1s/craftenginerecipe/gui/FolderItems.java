package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.config.CerConfig;
import dev.che1s.craftenginerecipe.config.NavigationFolders;
import dev.che1s.craftenginerecipe.platform.menu.item.Item;
import dev.che1s.craftenginerecipe.util.ItemBridge;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.function.Consumer;

final class FolderItems {
    private FolderItems() {}

    static String name(CraftEngineRecipePlugin plugin, Player player, String folder, boolean workstations) {
        return plugin.folders().label(workstations ? NavigationFolders.Kind.WORKSTATION : NavigationFolders.Kind.CATEGORY,
                folder, plugin.lang(player));
    }

    static Item button(BrowserService browser, CerConfig config, String name,
                       boolean back, boolean active, Consumer<Player> open) {
        return button(browser, config, name, back, active, new ItemStack(back ? Material.ARROW : Material.BUNDLE), open);
    }

    static ItemStack folderIcon(CraftEngineRecipePlugin plugin, Player player, NavigationFolders.Kind kind, String path) {
        String configured = plugin.folders().icon(kind, path);
        if (!configured.isBlank()) return ItemBridge.firstAvailableIcon(List.of(configured), player, Material.BUNDLE);
        var icons = kind == NavigationFolders.Kind.WORKSTATION
                ? plugin.folders().workstationFolderIcons(path) : plugin.folders().categoryFolderIcons(path);
        return ItemBridge.firstAvailableIcon(icons, player, Material.BUNDLE);
    }

    static List<Component> folderLore(CraftEngineRecipePlugin plugin, Player player,
                                      NavigationFolders.Kind kind, String path, CerConfig config) {
        return plugin.folders().lore(kind, path, plugin.lang(player)).stream().map(config::mm).toList();
    }

    static ItemStack namespaceIcon(CraftEngineRecipePlugin plugin, Player player, String id, Material fallback) {
        if ("minecraft".equals(id)) return new ItemStack(Material.GRASS_BLOCK);
        return ItemBridge.firstAvailableIcon(plugin.extensions().categoryIcons(id::equals), player, fallback);
    }

    static Item button(BrowserService browser, CerConfig config, String name,
                       boolean back, boolean active, ItemStack base, Consumer<Player> open) {
        return button(browser, config, name, back, active, base, List.of(), open);
    }

    static Item button(BrowserService browser, CerConfig config, String name,
                       boolean back, boolean active, ItemStack base, List<Component> lore,
                       Consumer<Player> open) {
        var icon = ItemBridge.decorate(base, config.styledName(config.categoryBarNamePrefix(), name), lore);
        var meta = icon.getItemMeta();
        if (meta != null && active) {
            meta.setEnchantmentGlintOverride(true);
            icon.setItemMeta(meta);
        }
        return Item.builder().setItemProvider(icon).addClickHandler(click -> browser.handleClick(click.player(), () -> {
            Sounds.play(click.player(), back ? config.sounds().back() : config.sounds().changeCategory());
            open.accept(click.player());
        })).build();
    }
}
