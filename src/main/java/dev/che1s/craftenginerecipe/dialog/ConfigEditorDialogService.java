package dev.che1s.craftenginerecipe.dialog;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.config.PluginConfigEditor;
import dev.che1s.craftenginerecipe.dialog.form.Dialog;
import dev.che1s.craftenginerecipe.dialog.form.DialogResponseView;
import dev.che1s.craftenginerecipe.dialog.form.ActionButton;
import dev.che1s.craftenginerecipe.dialog.form.DialogBase;
import dev.che1s.craftenginerecipe.dialog.form.DialogAction;
import dev.che1s.craftenginerecipe.dialog.form.DialogBody;
import dev.che1s.craftenginerecipe.dialog.form.DialogInput;
import dev.che1s.craftenginerecipe.dialog.form.SingleOptionDialogInput;
import dev.che1s.craftenginerecipe.dialog.form.TextDialogInput;
import dev.che1s.craftenginerecipe.dialog.form.DialogType;
import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 用于编辑主 config.yml 常用配置项的游戏内编辑器。 */
public final class ConfigEditorDialogService {
    private enum Page {
        HOME,
        GENERAL,
        DATA,
        RECIPE_BOOK
    }

    private static final String LANDING_PAGE = "cer_config_landing_page";
    private static final String PERSONALIZATION = "cer_config_personalization";
    private static final String REMEMBER_PAGE = "cer_config_remember_page";
    private static final String HOTKEY = "cer_config_hotkey";
    private static final String UPDATES = "cer_config_updates";
    private static final String CRAFTENGINE = "cer_config_craftengine";
    private static final String MINECRAFT_CULTIVATION = "cer_config_minecraft_cultivation";
    private static final String CRAFTENGINE_CULTIVATION = "cer_config_craftengine_cultivation";
    private static final String AUTO_RELOAD = "cer_config_auto_reload";
    private static final String POLL_INTERVAL = "cer_config_poll_interval";
    private static final String ROTATE_INTERVAL = "cer_config_rotate_interval";
    private static final String SEARCH_MAX_LENGTH = "cer_config_search_max_length";
    private static final String SEARCH_MAX_RESULTS = "cer_config_search_max_results";
    private static final String BOOK_ENABLED = "cer_config_book_enabled";
    private static final String BOOK_CRAFTING_ENABLED = "cer_config_book_crafting_enabled";
    private static final String BOOK_NAME = "cer_config_book_name";
    private static final String BOOK_LORE = "cer_config_book_lore";
    private static final Map<String, ConfigEditorDraft.NumberRange> NUMBER_RANGES = Map.of(
            POLL_INTERVAL, new ConfigEditorDraft.NumberRange(10, 200),
            ROTATE_INTERVAL, new ConfigEditorDraft.NumberRange(5, 200),
            SEARCH_MAX_LENGTH, new ConfigEditorDraft.NumberRange(1, 64),
            SEARCH_MAX_RESULTS, new ConfigEditorDraft.NumberRange(1, 1000));

    private final CraftEngineRecipePlugin plugin;
    private final ExtensionConfigDialogService extensions;

    public ConfigEditorDialogService(CraftEngineRecipePlugin plugin) {
        this.plugin = plugin;
        this.extensions = new ExtensionConfigDialogService(plugin, this::open);
    }

    public boolean open(Player player) {
        return this.open(player, Page.HOME);
    }

    private boolean open(Player player, Page page) {
        return this.open(player, page, null, List.of());
    }

    private boolean open(Player player, Page page, ConfigEditorDraft draft,
                         List<ConfigEditorDraft.ValidationError> errors) {
        if (player == null || !player.isOnline()
                || !player.hasPermission("craftenginerecipe.admin")
                || !this.plugin.data().isReady()) return false;
        var language = this.plugin.lang(player);
        long generation = this.plugin.data().generation();
        List<DialogInput> defaults = switch (page) {
            case HOME -> List.of();
            case GENERAL -> this.generalInputs(player);
            case DATA -> this.dataInputs(player);
            case RECIPE_BOOK -> this.bookInputs(player);
        };
        List<DialogInput> inputs = draft == null ? defaults : draft.restore(defaults);
        ActionButton save = ActionButton.create(
                language.component("ui.config-editor.save"),
                language.component("ui.config-editor.save-tooltip"),
                100,
                DialogAction.customClick((view, audience) -> this.save(player, page, inputs, view, generation),
                        ClickCallback.Options.builder().uses(1)
                                .lifetime(Duration.ofMinutes(10L)).build()));
        boolean home = page == Page.HOME;
        ActionButton exit = ActionButton.create(
                language.component(home ? "ui.folders.back" : "ui.config-editor.cancel"),
                language.component(home ? "ui.folders.manage-tooltip" : "ui.config-editor.cancel-tooltip"),
                100,
                DialogAction.customClick((view, audience) -> this.schedule(
                                player, generation, () -> {
                                    if (home) this.plugin.browser(player).openManagement(player);
                                    else this.plugin.browser(player).reopenManagement(player);
                                }),
                        ClickCallback.Options.builder().uses(1)
                                .lifetime(Duration.ofMinutes(10L)).build()));
        List<ActionButton> actions = new ArrayList<>();
        if (page == Page.HOME) {
            for (Page target : List.of(Page.DATA, Page.GENERAL, Page.RECIPE_BOOK)) {
                actions.add(ActionButton.create(
                        language.component(this.pageButton(target)),
                        language.component("ui.config-editor.open-page-tooltip"),
                        100,
                        DialogAction.customClick((view, audience) -> this.schedule(
                                        player, generation, () -> this.open(player, target)),
                                ClickCallback.Options.builder().uses(1)
                                        .lifetime(Duration.ofMinutes(10L)).build())));
            }
            actions.add(ActionButton.create(language.component("ui.config-editor.open-extension"), null, 100,
                    DialogAction.customClick((view, audience) -> {
                        if (audience instanceof Player sender && sender.getUniqueId().equals(player.getUniqueId()))
                            this.schedule(player, generation, () -> this.extensions.open(player));
                    }, ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(10)).build())));
        } else {
            actions.add(save);
            actions.add(ActionButton.create(
                    language.component("ui.config-editor.back-home"),
                    language.component("ui.config-editor.back-home-tooltip"),
                    100,
                    DialogAction.customClick((view, audience) -> this.schedule(
                                    player, generation, () -> this.open(player, Page.HOME)),
                            ClickCallback.Options.builder().uses(1)
                                    .lifetime(Duration.ofMinutes(10L)).build())));
        }
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(language.component(this.pageDescription(page))));
        if (draft != null) {
            body.add(DialogBody.plainMessage(language.component("messages.config-draft-retained")));
            for (var error : errors) body.add(DialogBody.plainMessage(this.validationMessage(player, inputs, error, false)));
        }
        DialogType dialogType = DialogType.multiAction(actions).exitAction(exit).columns(2).build();
        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(language.component(
                                this.pageTitle(page)))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .body(body)
                        .inputs(inputs)
                        .build())
                .type(dialogType));
        this.plugin.browser(player).leaveForDialog(player);
        dialog.show(this.plugin, player);
        return true;
    }

    private List<DialogInput> generalInputs(Player player) {
        var config = this.plugin.getConfig();
        var language = this.plugin.lang(player);
        return List.of(
                DialogInput.singleOption(LANDING_PAGE,
                                language.component("ui.config-editor.landing-page"),
                                List.of(
                                        option(player, "namespaces", "ui.config-editor.landing-namespaces",
                                                "namespaces".equalsIgnoreCase(config.getString(
                                                        "browser.default-main-page", "namespaces"))),
                                        option(player, "workstations", "ui.config-editor.landing-workstations",
                                                "workstations".equalsIgnoreCase(config.getString(
                                                        "browser.default-main-page", "namespaces")))))
                        .width(300).labelVisible(true).build(),
                this.boolInput(player, PERSONALIZATION, "ui.config-editor.personalization",
                        config.getBoolean("personalization.enabled", true)),
                this.boolInput(player, REMEMBER_PAGE, "ui.config-editor.remember-page",
                        config.getBoolean("browser.remember-last-page", true)),
                this.boolInput(player, HOTKEY, "ui.config-editor.hotkey",
                        config.getBoolean("hotkey.enabled", false)),
                this.boolInput(player, UPDATES, "ui.config-editor.updates",
                        config.getBoolean("check-for-updates", true)));
    }

    private List<DialogInput> dataInputs(Player player) {
        var config = this.plugin.getConfig();
        return List.of(
                this.boolInput(player, CRAFTENGINE, "ui.config-editor.source-craftengine",
                        this.plugin.extensions().sourceEnabled("craftengine")),
                this.boolInput(player, MINECRAFT_CULTIVATION, "ui.config-editor.source-minecraft-cultivation",
                        this.plugin.extensions().sourceEnabled("minecraft_cultivation")),
                this.boolInput(player, CRAFTENGINE_CULTIVATION, "ui.config-editor.source-craftengine-cultivation",
                        this.plugin.extensions().sourceEnabled("craftengine_cultivation")),
                this.boolInput(player, AUTO_RELOAD, "ui.config-editor.auto-reload",
                        config.getBoolean("recipes.auto-reload", true)),
                this.numberInput(player, POLL_INTERVAL, "ui.config-editor.poll-interval",
                        config.getInt("recipes.poll-interval", 20)),
                this.numberInput(player, ROTATE_INTERVAL, "ui.config-editor.rotate-interval",
                        config.getInt("recipe.rotate-interval", 30)),
                this.numberInput(player, SEARCH_MAX_LENGTH, "ui.config-editor.search-max-length",
                        config.getInt("search.max-length", 32)),
                this.numberInput(player, SEARCH_MAX_RESULTS, "ui.config-editor.search-max-results",
                        config.getInt("search.max-results", 200)));
    }

    private List<DialogInput> bookInputs(Player player) {
        var config = this.plugin.getConfig();
        var language = this.plugin.lang(player);
        String lore = String.join("\n", this.plugin.recipeBook().loreTemplates(player));
        return List.of(
                this.boolInput(player, BOOK_ENABLED, "ui.config-editor.recipe-book-enabled",
                        config.getBoolean("recipe-book.enabled", true)),
                this.boolInput(player, BOOK_CRAFTING_ENABLED,
                        "ui.config-editor.recipe-book-crafting-enabled",
                        config.getBoolean("recipe-book.crafting-enabled", true)),
                DialogInput.text(BOOK_NAME, language.component("ui.config-editor.recipe-book-name"))
                        .width(300)
                        .labelVisible(true)
                        .initial(this.plugin.recipeBook().nameTemplate(player))
                        .maxLength(256)
                        .build(),
                DialogInput.text(BOOK_LORE, language.component("ui.config-editor.recipe-book-lore"))
                        .width(320)
                        .labelVisible(true)
                        .initial(lore)
                        .maxLength(4096)
                        .multiline(TextDialogInput.MultilineOptions.create(10, 160))
                        .build());
    }

    private void save(Player player, Page page, List<DialogInput> inputs,
                      DialogResponseView view, long generation) {
        // 立即复制响应，延后处理时不会依赖已关闭的原生 Dialog 或可继续编辑的旧版表单。
        ConfigEditorDraft draft = ConfigEditorDraft.capture(inputs, view);
        this.schedule(player, generation, () -> this.saveCurrent(player, page, inputs, draft, generation));
    }

    private void saveCurrent(Player player, Page page, List<DialogInput> inputs,
                             ConfigEditorDraft draft, long generation) {
        List<ConfigEditorDraft.ValidationError> errors = draft.errors(inputs, NUMBER_RANGES,
                Set.of(BOOK_NAME), Set.of(BOOK_LORE));
        if (!errors.isEmpty()) {
            for (var error : errors) player.sendMessage(this.validationMessage(player, inputs, error, true));
            this.schedule(player, generation, () -> this.open(player, page, draft, errors));
            return;
        }
        PluginConfigEditor.RuntimeSnapshot before =
                PluginConfigEditor.runtimeSnapshot(this.plugin.getConfig(), this.plugin.extensions()::sourceEnabled);
        boolean generalSaved = page != Page.GENERAL || this.saveGeneral(draft);
        boolean dataSaved = page != Page.DATA || this.saveData(draft);
        boolean bookSaved = page != Page.RECIPE_BOOK || this.saveBook(player, draft);
        if (!generalSaved || !dataSaved || !bookSaved) {
            player.sendMessage(this.plugin.lang(player).message("messages.config-save-failed"));
            this.schedule(player, generation, () -> this.open(player, page, draft, List.of()));
            return;
        }
        this.plugin.saveConfig();
        PluginConfigEditor.ReloadScope scope = PluginConfigEditor.reloadScope(
                before, PluginConfigEditor.runtimeSnapshot(this.plugin.getConfig(), this.plugin.extensions()::sourceEnabled));
        String startedMessage = scope.reloadsRecipeIndex()
                ? "messages.config-recipe-save-started"
                : "messages.config-plugin-save-started";
        String completedMessage = scope.reloadsRecipeIndex()
                ? "messages.config-recipe-saved"
                : "messages.config-plugin-saved";
        player.sendMessage(this.plugin.lang(player).message(startedMessage));
        this.plugin.reloadConfigChanges(scope.reloadsRecipeIndex(), ok -> this.plugin.tasks().player(player, () -> {
            if (!player.isOnline() || !player.hasPermission("craftenginerecipe.admin")) return;
            player.sendMessage(this.plugin.lang(player).message(
                    ok ? completedMessage : "messages.config-save-failed"));
            if (ok) this.plugin.browser(player).reopenManagement(player);
        }));
    }

    private Component validationMessage(Player player, List<DialogInput> inputs,
                                         ConfigEditorDraft.ValidationError error, boolean prefix) {
        String field = inputs.stream().filter(input -> input.key().equals(error.field()))
                .findFirst().map(DialogInput::label)
                .map(PlainTextComponentSerializer.plainText()::serialize)
                .orElse(this.plugin.lang(player).text("ui.common.unknown"));
        String key = error.min() == null ? "messages.config-required-field" : "messages.config-invalid-number";
        String[] arguments = error.min() == null ? new String[]{"field", field}
                : new String[]{"field", field, "min", error.min().toString(), "max", error.max().toString()};
        return prefix ? this.plugin.lang(player).message(key, arguments)
                : this.plugin.lang(player).component(key, arguments);
    }

    private boolean saveGeneral(DialogResponseView view) {
        Boolean personalization = view.getBoolean(PERSONALIZATION);
        Boolean remember = view.getBoolean(REMEMBER_PAGE);
        Boolean hotkey = view.getBoolean(HOTKEY);
        Boolean updates = view.getBoolean(UPDATES);
        if (personalization == null || remember == null || hotkey == null
                || updates == null) return false;
        return PluginConfigEditor.apply(this.plugin.getConfig(),
                new PluginConfigEditor.GeneralSettings(
                        view.getText(LANDING_PAGE), personalization, remember,
                        hotkey, updates));
    }

    private boolean saveData(DialogResponseView view) {
        Boolean craftEngine = view.getBoolean(CRAFTENGINE);
        Boolean minecraftCultivation = view.getBoolean(MINECRAFT_CULTIVATION);
        Boolean craftEngineCultivation = view.getBoolean(CRAFTENGINE_CULTIVATION);
        Boolean autoReload = view.getBoolean(AUTO_RELOAD);
        Integer poll = parsedNumber(view, POLL_INTERVAL);
        Integer rotate = parsedNumber(view, ROTATE_INTERVAL);
        Integer length = parsedNumber(view, SEARCH_MAX_LENGTH);
        Integer results = parsedNumber(view, SEARCH_MAX_RESULTS);
        if (craftEngine == null || minecraftCultivation == null
                || craftEngineCultivation == null || autoReload == null
                || poll == null || rotate == null || length == null || results == null) {
            return false;
        }
        PluginConfigEditor.DataSettings settings = new PluginConfigEditor.DataSettings(
                craftEngine, minecraftCultivation, craftEngineCultivation,
                autoReload, poll, rotate, length, results);
        return this.plugin.integrations().setCoreSources(settings)
                && PluginConfigEditor.apply(this.plugin.getConfig(), settings);
    }

    private static Integer parsedNumber(DialogResponseView view, String key) {
        ConfigEditorDraft.NumberRange range = NUMBER_RANGES.get(key);
        return PluginConfigEditor.parseWithinRange(view.getText(key), range.min(), range.max());
    }

    private boolean saveBook(Player player, DialogResponseView view) {
        Boolean enabled = view.getBoolean(BOOK_ENABLED);
        Boolean craftingEnabled = view.getBoolean(BOOK_CRAFTING_ENABLED);
        String name = view.getText(BOOK_NAME);
        String rawLore = view.getText(BOOK_LORE);
        if (enabled == null || craftingEnabled == null || name == null
                || name.isBlank() || rawLore == null) return false;
        List<String> lore = loreLines(rawLore);
        if (lore.isEmpty()) return false;
        return PluginConfigEditor.apply(this.plugin.getConfig(),
                new PluginConfigEditor.BookSettings(enabled,
                        craftingEnabled, this.plugin.lang(player).locale(), name, lore));
    }

    private DialogInput boolInput(Player player, String key, String label, boolean initial) {
        var language = this.plugin.lang(player);
        return DialogInput.bool(key, language.component(label))
                .initial(initial)
                .onTrue(booleanText(language, true))
                .onFalse(booleanText(language, false))
                .build();
    }

    /** 自定义语言缺少开关文本时保留可读状态，避免表单显示原始语言键。 */
    static String booleanText(LanguageManager.Localized language, boolean value) {
        boolean chinese = language.locale().toLowerCase(java.util.Locale.ROOT).startsWith("zh");
        return language.textOr(
                value ? "ui.personalization.on" : "ui.personalization.off",
                value ? (chinese ? "开启" : "Enabled") : (chinese ? "关闭" : "Disabled"));
    }

    private DialogInput numberInput(Player player, String key, String label, int initial) {
        return DialogInput.text(key, this.plugin.lang(player).component(label))
                .width(120)
                .labelVisible(true)
                .initial(String.valueOf(initial))
                .maxLength(4)
                .build();
    }

    private SingleOptionDialogInput.OptionEntry option(
            Player player, String id, String label, boolean selected) {
        return SingleOptionDialogInput.OptionEntry.create(
                id, this.plugin.lang(player).component(label), selected);
    }

    private String pageTitle(Page page) {
        return switch (page) {
            case HOME -> "ui.config-editor.home-title";
            case GENERAL -> "ui.config-editor.general-title";
            case DATA -> "ui.config-editor.data-title";
            case RECIPE_BOOK -> "ui.config-editor.recipe-book-title";
        };
    }

    private String pageDescription(Page page) {
        return switch (page) {
            case HOME -> "ui.config-editor.home-description";
            case GENERAL -> "ui.config-editor.description-plugin";
            case DATA, RECIPE_BOOK -> "ui.config-editor.description-recipe";
        };
    }

    private String pageButton(Page page) {
        return switch (page) {
            case HOME -> "ui.config-editor.home-title";
            case GENERAL -> "ui.config-editor.open-general";
            case DATA -> "ui.config-editor.open-data";
            case RECIPE_BOOK -> "ui.config-editor.open-recipe-book";
        };
    }

    static List<String> loreLines(String value) {
        if (value == null) return List.of();
        return value.replace("\r\n", "\n").replace('\r', '\n').lines()
                .map(String::stripTrailing)
                .toList();
    }

    private void schedule(Player player, long generation, Runnable action) {
        this.plugin.tasks().player(player, () -> {
            if (player.isOnline() && player.hasPermission("craftenginerecipe.admin")
                    && this.plugin.data().isReady()
                    && this.plugin.data().generation() == generation) action.run();
        });
    }
}
