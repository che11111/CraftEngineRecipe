package dev.che1s.craftenginerecipe.command;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.gui.GuiSession;
import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import dev.che1s.craftenginerecipe.api.CerItemId;
import dev.che1s.craftenginerecipe.recipe.ExternalRecipeSnapshot;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class CerCommand implements CommandExecutor, TabCompleter {

    private final CraftEngineRecipePlugin plugin;

    public CerCommand(CraftEngineRecipePlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        PluginCommand cmd = this.plugin.getCommand("cer");
        if (cmd != null) {
            cmd.setDescription(this.plugin.lang().text("command.description"));
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player player && !Bukkit.isOwnedByCurrentRegion(player)) {
            String[] copy = args.clone();
            this.plugin.tasks().player(player, () -> this.onCommand(player, command, label, copy));
            return true;
        }
        if (args.length > 0 && (args[0].equalsIgnoreCase("itemid") || args[0].equalsIgnoreCase("openrecipe"))) {
            this.itemCommand(sender, args);
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("debug")) {
            this.plugin.debug().execute(sender, Arrays.copyOfRange(args, 1, args.length));
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("craftenginerecipe.admin")) {
                sender.sendMessage(this.lang(sender).message("messages.no-permission"));
                return true;
            }
            if (args.length != 2) {
                sender.sendMessage(this.lang(sender).message("messages.reload-usage"));
                return true;
            }
            String scope = args[1].toLowerCase(Locale.ROOT);
            if (!scope.equals("all") && !scope.equals("config") && !scope.equals("recipe")) {
                sender.sendMessage(this.lang(sender).message("messages.reload-usage"));
                return true;
            }
            sender.sendMessage(this.lang(sender).message("messages.reload-start"));
            java.util.function.Consumer<Boolean> completion = ok -> {
                Runnable reply = () -> sender.sendMessage(this.lang(sender).message(
                        ok ? "messages.reload-success" : "messages.reload-failed"));
                if (sender instanceof Player player) this.plugin.tasks().player(player, reply);
                else reply.run();
            };
            switch (scope) {
                case "all" -> this.plugin.reloadSelf(completion);
                case "config" -> this.plugin.reloadConfig(completion);
                case "recipe" -> this.plugin.reloadRecipes(completion);
                default -> throw new IllegalStateException("validated reload scope");
            }
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("export")) {
            if (!sender.hasPermission("craftenginerecipe.admin")) {
                sender.sendMessage(this.lang(sender).message("messages.no-permission"));
                return true;
            }
            if (args.length < 2) {
                sender.sendMessage(this.lang(sender).message("messages.recipe-export-usage"));
                return true;
            }
            List<String> requested;
            if (args[1].equalsIgnoreCase("all")) {
                requested = this.plugin.extensions().ids();
            } else if (this.plugin.extensions().ids().contains(args[1].toLowerCase(Locale.ROOT))) {
                requested = List.of(args[1].toLowerCase(Locale.ROOT));
            } else {
                sender.sendMessage(this.lang(sender).message("messages.recipe-export-usage"));
                return true;
            }
            sender.sendMessage(this.lang(sender).message("messages.recipe-export-started"));
            this.plugin.externalRecipes().reexport(requested, report -> {
                String failures = report.failures().isEmpty() ? "-" : report.failures().toString();
                sender.sendMessage(this.lang(sender).message(
                        report.sources() == 0 ? "messages.recipe-export-failed" : "messages.recipe-export-complete",
                        "sources", String.valueOf(report.sources()),
                        "files", String.valueOf(report.files()),
                        "recipes", String.valueOf(report.recipes()),
                        "failures", failures));
            });
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("getbook")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(this.lang(sender).message("messages.player-only"));
                return true;
            }
            if (!this.plugin.recipeBook().enabled()) {
                sender.sendMessage(this.lang(sender).message("messages.recipe-book-disabled"));
                return true;
            }
            sender.sendMessage(this.lang(sender).message(this.plugin.recipeBook().give(player)
                    ? "messages.recipe-book-given" : "messages.recipe-book-not-ready"));
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("givebook")) {
            if (!sender.hasPermission("craftenginerecipe.admin")) {
                sender.sendMessage(this.lang(sender).message("messages.no-permission"));
                return true;
            }
            if (!this.plugin.recipeBook().enabled()) {
                sender.sendMessage(this.lang(sender).message("messages.recipe-book-disabled"));
                return true;
            }
            if (args.length < 2) {
                sender.sendMessage(this.lang(sender).message("messages.recipe-book-give-usage"));
                return true;
            }
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(this.lang(sender).message(
                        "messages.recipe-book-player-not-found", "player", args[1]));
                return true;
            }
            if (!this.plugin.recipeBook().give(target)) {
                sender.sendMessage(this.lang(sender).message("messages.recipe-book-not-ready"));
                return true;
            }
            target.sendMessage(this.plugin.lang(target).message("messages.recipe-book-given"));
            if (!(sender instanceof Player player)
                    || !player.getUniqueId().equals(target.getUniqueId())) {
                sender.sendMessage(this.lang(sender).message(
                        "messages.recipe-book-given-other", "player", target.getName()));
            }
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("manage")) {
            if (!sender.hasPermission("craftenginerecipe.admin")) {
                sender.sendMessage(this.lang(sender).message("messages.no-permission"));
                return true;
            }
            String scope = args.length < 2 ? "" : args[1].toLowerCase(Locale.ROOT);
            if (scope.isEmpty()) {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(this.lang(sender).message("messages.player-only"));
                    return true;
                }
                this.plugin.browser(player).openManagement(player);
                return true;
            }
            if (isMenuPacksScope(scope) && args.length > 2) {
                this.handleMenuPackCommand(sender, args, 2);
                return true;
            }
            if (args.length != 2) {
                sender.sendMessage(this.lang(sender).message("messages.manage-usage"));
                return true;
            }
            if (scope.equals("integrations")) {
                if (sender instanceof Player player) {
                    this.plugin.browser(player).openManagementIntegrations(player);
                } else {
                    this.plugin.integrationPrompts().openPrompt();
                }
                return true;
            }
            if (!(sender instanceof Player player)) {
                sender.sendMessage(this.lang(sender).message("messages.player-only"));
                return true;
            }
            switch (scope) {
                case "applied" -> this.plugin.browser(player).openManagementApplied(player);
                case "unapplied" -> this.plugin.browser(player).openManagementUnapplied(player);
                case "work-station", "workstation", "workstations" ->
                        this.plugin.browser(player).openManagementWorkstations(player);
                case "menu-packs", "menupacks" ->
                        this.plugin.browser(player).openManagementMenuPacks(player);
                default -> sender.sendMessage(this.lang(sender).message("messages.manage-usage"));
            }
            return true;
        }
        if (!(sender instanceof Player)) {
            sender.sendMessage(this.lang(sender).message("messages.player-only"));
            return true;
        }
        Player player = (Player) sender;
        if (args.length >= 2 && args[0].equalsIgnoreCase("open")) {
            if (!this.plugin.data().isReady()) {
                this.plugin.diagnostics().increment(
                        dev.che1s.craftenginerecipe.debug.Diagnostics.Counter.DATA_NOT_READY);
                player.sendMessage(this.lang(sender).message("messages.data-not-ready",
                        "reason", this.lang(sender).text("messages.not-ready-reason")));
                return true;
            }
            String id = normalizeMenuPack(args[1]);
            var selected = this.plugin.browser(id, this.plugin.lang(player).locale());
            if (!this.plugin.menuPacks().enabled().contains(id) || selected == null) {
                this.plugin.diagnostics().increment(
                        dev.che1s.craftenginerecipe.debug.Diagnostics.Counter.MENU_OPEN_FAILED);
                player.sendMessage(this.lang(sender).message(
                        "messages.menu-unavailable", "menu", args[1]));
                return true;
            }
            for (var browser : this.plugin.browsers().values()) {
                browser.forgetPlayer(player);
                browser.recipes().cancelRotation(player);
            }
            GuiSession.clear(player);
            player.closeInventory();
            this.plugin.tasks().playerLater(player, () -> selected.openDefault(player), 1);
            return true;
        }
        // 直接查询会自行播放失败音效，包括数据尚未就绪的情况。
        if (args.length > 0 && args[0].equalsIgnoreCase("hand")) {
            this.plugin.browser(player).openHeldRecipe(player);
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("target")) {
            this.plugin.browser(player).openTargetBlockRecipe(player);
            return true;
        }
        if (!this.plugin.data().isReady()) {
            this.plugin.diagnostics().increment(
                    dev.che1s.craftenginerecipe.debug.Diagnostics.Counter.DATA_NOT_READY);
            player.sendMessage(this.lang(sender).message("messages.data-not-ready",
                    "reason", this.lang(sender).text("messages.not-ready-reason")));
            return true;
        }
        if (args.length > 0 && (args[0].equalsIgnoreCase("craft")
                || args[0].equalsIgnoreCase("table"))) {
            this.plugin.browser(player).openWorkstationBrowser(player);
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("items")) {
            this.plugin.browser(player).openNamespaceBrowser(player);
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("search")) {
            this.plugin.dialogs().search().open(player);
            return true;
        }
        if (args.length != 0) return false;
        this.plugin.browser(player).openApplied(player);
        return true;
    }

    private void itemCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("craftenginerecipe.admin")) {
            sender.sendMessage(this.lang(sender).message("messages.no-permission"));
            return;
        }
        if (args[0].equalsIgnoreCase("itemid")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(this.lang(sender).message("messages.player-only"));
                return;
            }
            var key = this.plugin.browser(player).inventoryItemKey(player.getInventory().getItemInMainHand());
            if (key == null) {
                player.sendMessage(this.lang(sender).message("messages.hand-empty"));
                return;
            }
            var catalogItem = this.plugin.externalRecipes().snapshot().items().get(key);
            String id = CerItemId.format(catalogItem == null ? ExternalRecipeSnapshot.identity(key) : catalogItem);
            player.sendMessage(itemIdMessage(this.lang(player), player.getName(), id));
            return;
        }
        if (args.length != 3) {
            sender.sendMessage("/cer openrecipe <player> cer-item:<provider>/<item-id>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage(this.lang(sender).message("messages.recipe-book-player-not-found", "player", args[1]));
            return;
        }
        net.momirealms.craftengine.core.util.Key key;
        try {
            key = this.plugin.externalRecipes().resolveItemAddress(args[2]);
        } catch (IllegalArgumentException error) {
            sender.sendMessage("/cer openrecipe <player> cer-item:<provider>/<item-id>");
            return;
        }
        this.plugin.tasks().player(target, () -> {
            boolean opened = this.plugin.browser(target).openRecipeById(target, key);
            Runnable reply = () -> sender.sendMessage(this.lang(sender).message(
                    opened ? "item-command.opened" : "item-command.failed", "player", args[1], "id", args[2]));
            if (sender instanceof Player player) this.plugin.tasks().player(player, reply);
            else reply.run();
        });
    }

    static Component itemIdMessage(LanguageManager.Localized lang, String playerName, String id) {
        String command = "/cer openrecipe " + playerName + " " + id;
        return lang.message("item-command.id", "id", id)
                .appendNewline()
                .append(lang.component("item-command.copy-id").hoverEvent(lang.component("item-command.copy-id-hover"))
                        .clickEvent(ClickEvent.copyToClipboard(id)))
                .appendSpace()
                .append(lang.component("item-command.copy-open").hoverEvent(lang.component("item-command.copy-open-hover", "command", command))
                        .clickEvent(ClickEvent.copyToClipboard(command)))
                .appendSpace()
                .append(lang.component("item-command.open").hoverEvent(lang.component("item-command.open-hover"))
                        .clickEvent(ClickEvent.runCommand(command)));
    }

    private void handleMenuPackCommand(CommandSender sender, String[] args, int offset) {
        String action = args[offset].toLowerCase(Locale.ROOT);
        if (action.equals("default")) {
            if (args.length != offset + 2) {
                sender.sendMessage(this.lang(sender).message("messages.menu-default-usage"));
                return;
            }
            String menu = args[offset + 1];
            sender.sendMessage(this.lang(sender).message(this.plugin.menuPacks().setDefault(menu)
                    ? "messages.menu-default-set" : "messages.menu-unknown", "menu", menu));
            return;
        }
        if (action.equals("enable")) {
            if (args.length != offset + 2) {
                sender.sendMessage(this.lang(sender).message("messages.menu-enable-usage"));
                return;
            }
            String menu = args[offset + 1];
            boolean changed = menu.equalsIgnoreCase("all")
                    ? this.plugin.menuPacks().enableAll()
                    : this.plugin.menuPacks().enable(menu);
            sender.sendMessage(this.lang(sender).message(changed
                    ? "messages.menu-enabled-updated" : "messages.menu-enable-failed"));
            return;
        }
        if (action.equals("disable")) {
            if (args.length != offset + 2) {
                sender.sendMessage(this.lang(sender).message("messages.menu-disable-usage"));
                return;
            }
            String menu = args[offset + 1];
            sender.sendMessage(this.plugin.menuPacks().disable(menu)
                    ? this.lang(sender).message("messages.menu-disabled", "menu", menu)
                    : this.lang(sender).message("messages.menu-disable-failed"));
            return;
        }
        sender.sendMessage(this.lang(sender).message("messages.menu-packs-usage"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            if (sender.hasPermission("craftenginerecipe.admin")) {
                for (String option : List.of("itemid", "openrecipe")) if (option.startsWith(prefix)) out.add(option);
            }
            if ("search".startsWith(prefix)) {
                out.add("search");
            }
            if ("open".startsWith(prefix)) {
                out.add("open");
            }
            if ("hand".startsWith(prefix)) {
                out.add("hand");
            }
            if ("target".startsWith(prefix)) {
                out.add("target");
            }
            if ("craft".startsWith(prefix)) {
                out.add("craft");
            }
            if ("table".startsWith(prefix)) {
                out.add("table");
            }
            if ("items".startsWith(prefix)) {
                out.add("items");
            }
            if (this.plugin.recipeBook().enabled() && "getbook".startsWith(prefix)) {
                out.add("getbook");
            }
            if (sender.hasPermission("craftenginerecipe.admin")
                    && this.plugin.recipeBook().enabled() && "givebook".startsWith(prefix)) {
                out.add("givebook");
            }
            if (sender.hasPermission("craftenginerecipe.admin") && "reload".startsWith(prefix)) {
                out.add("reload");
            }
            if (sender.hasPermission("craftenginerecipe.admin") && "export".startsWith(prefix)) {
                out.add("export");
            }
            if (sender.hasPermission("craftenginerecipe.admin") && "manage".startsWith(prefix)) {
                out.add("manage");
            }
            if (sender.hasPermission("craftenginerecipe.admin") && "debug".startsWith(prefix)) out.add("debug");
            return out;
        }
        if (sender.hasPermission("craftenginerecipe.admin")
                && args.length == 2 && args[0].equalsIgnoreCase("reload")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return List.of("all", "config", "recipe").stream()
                    .filter(option -> option.startsWith(prefix)).toList();
        }
        if (sender.hasPermission("craftenginerecipe.admin")
                && args.length == 2 && args[0].equalsIgnoreCase("manage")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return List.of("applied", "unapplied", "work-station", "integrations", "menu-packs").stream()
                    .filter(option -> option.startsWith(prefix)).toList();
        }
        if (sender.hasPermission("craftenginerecipe.admin")
                && args.length >= 3 && args[0].equalsIgnoreCase("manage")
                && isMenuPacksScope(args[1])) {
            List<String> options;
            if (args.length == 3) {
                options = List.of("enable", "disable", "default");
            } else if (args.length != 4) {
                options = List.of();
            } else if (args[2].equalsIgnoreCase("enable")) {
                options = java.util.stream.Stream.concat(java.util.stream.Stream.of("all"),
                        this.plugin.menuPacks().available().stream()).toList();
            } else if (args[2].equalsIgnoreCase("disable") || args[2].equalsIgnoreCase("default")) {
                options = this.plugin.menuPacks().available();
            } else {
                options = List.of();
            }
            String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
            return options.stream().filter(option -> option.startsWith(prefix)).toList();
        }
        if (sender.hasPermission("craftenginerecipe.admin")
                && args.length >= 2 && args[0].equalsIgnoreCase("export")) {
            String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
            return java.util.stream.Stream.concat(this.plugin.extensions().ids().stream(),
                            java.util.stream.Stream.of("all"))
                    .filter(option -> option.startsWith(prefix)).toList();
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("open")) {
            String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
            return this.plugin.menuPacks().enabled().stream()
                    .filter(option -> option.startsWith(prefix)).toList();
        }
        if (sender.hasPermission("craftenginerecipe.admin")
                && args.length == 2 && (args[0].equalsIgnoreCase("givebook") || args[0].equalsIgnoreCase("openrecipe"))) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .sorted(String.CASE_INSENSITIVE_ORDER).toList();
        }
        if (sender.hasPermission("craftenginerecipe.admin")
                && args.length >= 2 && args[0].equalsIgnoreCase("debug")) {
            List<String> options = args.length == 2
                    ? List.of("status", "sources", "integrity", "performance", "report", "recipes")
                    : args.length == 3 && args[1].equalsIgnoreCase("performance") ? List.of("reset") : List.of();
            String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
            return options.stream().filter(option -> option.startsWith(prefix)).toList();
        }
        return List.of();
    }

    private static String normalizeMenuPack(String requested) {
        String id = requested == null ? "" : requested.trim().toLowerCase(Locale.ROOT);
        return id.startsWith("cer_menu_") ? id : "cer_menu_" + id;
    }

    private static boolean isMenuPacksScope(String scope) {
        return scope.equalsIgnoreCase("menu-packs") || scope.equalsIgnoreCase("menupacks");
    }

    private LanguageManager.Localized lang(CommandSender sender) {
        if (sender instanceof Player player) return this.plugin.lang(player);
        return this.plugin.lang().view(this.plugin.lang().locale());
    }
}
