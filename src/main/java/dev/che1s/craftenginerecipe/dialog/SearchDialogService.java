package dev.che1s.craftenginerecipe.dialog;

import dev.che1s.craftenginerecipe.dialog.form.Dialog;
import dev.che1s.craftenginerecipe.dialog.form.DialogResponseView;
import dev.che1s.craftenginerecipe.dialog.form.ActionButton;
import dev.che1s.craftenginerecipe.dialog.form.DialogBase;
import dev.che1s.craftenginerecipe.dialog.form.DialogAction;
import dev.che1s.craftenginerecipe.dialog.form.DialogInput;
import dev.che1s.craftenginerecipe.dialog.form.TextDialogInput;
import dev.che1s.craftenginerecipe.dialog.form.DialogType;
import dev.che1s.craftenginerecipe.dialog.form.DialogBody;
import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.config.CerConfig;
import dev.che1s.craftenginerecipe.gui.Sounds;
import dev.che1s.craftenginerecipe.gui.GuiSession;
import dev.che1s.craftenginerecipe.gui.BrowserService;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.logging.Level;

public final class SearchDialogService {

    private static final String INPUT_KEY = "cer_search_keyword";

    private final CraftEngineRecipePlugin plugin;
    private final AtomicBoolean inputFailureLogged = new AtomicBoolean();

    public SearchDialogService(CraftEngineRecipePlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        this.open(player, this.activeBrowser(player));
    }

    public void open(Player player, BrowserService browser) {
        Runnable origin = browser.captureSearchReturn(player);
        this.open(player, browser, keyword -> browser.openItemList(player, null, keyword, 0, keyword), origin);
    }

    /** 目标页面由调用方负责，包括合成器类型与返回页面上下文。 */
    public void open(Player player, Consumer<String> results, Runnable cancel) {
        this.open(player, this.activeBrowser(player), results, cancel);
    }

    private BrowserService activeBrowser(Player player) {
        return this.plugin.browsers().values().stream().filter(browser -> browser.ownsWindow(player))
                .findFirst().orElseGet(() -> this.plugin.browser(player));
    }

    private void open(Player player, BrowserService browser, Consumer<String> results, Runnable cancel) {
        if (!browser.claim(player)) return;
        long generation = this.plugin.data().generation();
        CerConfig c = browser.configFor(player);
        var language = this.plugin.lang(player);
        int maxLength = c.searchMaxLength();
        TextDialogInput input = DialogInput.text(INPUT_KEY, c.mm(c.searchDialogLabel()))
                .width(300)
                .labelVisible(true)
                .initial(initialKeyword(GuiSession.of(player).searchDraft(), maxLength))
                .maxLength(maxLength)
                .build();
        ActionButton confirm = ActionButton.create(
                language.component("ui.search.confirm"),
                language.component("ui.search.confirm-tooltip"),
                100,
                DialogAction.customClick(
                        (view, audience) -> this.handleResult(player, view, generation, maxLength, results, cancel),
                        ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(5L)).build()
                )
        );
        ActionButton cancelButton = ActionButton.create(
                language.component("ui.search.cancel"),
                language.component("ui.search.cancel-tooltip"),
                100,
                DialogAction.customClick(
                        (view, audience) -> this.cancel(player, view, generation, maxLength, cancel),
                        ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(5L)).build()
                )
        );
        var body = new ArrayList<DialogBody>();
        body.add(DialogBody.plainMessage(language.component("ui.search.scope-global")));
        if (!c.searchDialogHint().isBlank()) body.add(DialogBody.plainMessage(c.mm(c.searchDialogHint())));
        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(c.mm(c.searchDialogTitle()))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .body(body)
                        .inputs(List.of(input))
                        .build())
                .type(DialogType.confirmation(confirm, cancelButton)));
        browser.leaveForDialog(player);
        dialog.show(this.plugin, player);
        Sounds.play(player, c.sounds().search());
    }

    private void handleResult(Player player, DialogResponseView view, long generation, int maxLength,
                              Consumer<String> results, Runnable cancel) {
        String keyword = this.readKeyword(view);
        String kw = validatedKeyword(keyword, maxLength);
        this.schedule(player, generation, () -> {
            rememberKeyword(player, keyword, maxLength);
            if (kw.isEmpty()) cancel.run();
            else results.accept(kw);
        });
    }

    private void cancel(Player player, DialogResponseView view, long generation, int maxLength, Runnable cancel) {
        String keyword = this.readKeyword(view);
        this.schedule(player, generation, () -> {
            rememberKeyword(player, keyword, maxLength);
            cancel.run();
        });
    }

    private String readKeyword(DialogResponseView view) {
        try {
            return view.getText(INPUT_KEY);
        } catch (RuntimeException | LinkageError error) {
            if (this.inputFailureLogged.compareAndSet(false, true)) {
                this.plugin.getLogger().log(Level.WARNING, this.plugin.lang().text("logs.search-input-failed"), error);
            }
            return null;
        }
    }

    private static void rememberKeyword(Player player, String keyword, int maxLength) {
        // 取消也保留合法草稿，但伪造响应和读取失败不能覆盖已有关键词。
        if (keyword != null && keyword.length() <= maxLength) GuiSession.of(player).searchDraft(keyword);
    }

    static String initialKeyword(String keyword, int maxLength) {
        return keyword == null || keyword.length() > maxLength ? "" : keyword;
    }

    /** 拒绝伪造的超长响应，避免静默使用被截断的关键字进行搜索。 */
    static String validatedKeyword(String keyword, int maxLength) {
        return keyword == null || keyword.length() > maxLength ? "" : keyword.trim();
    }

    private void schedule(Player player, long generation, Runnable task) {
        this.plugin.tasks().player(player, () -> {
            if (this.plugin.isEnabled() && player.isOnline() && this.plugin.data().isReady()
                    && this.plugin.data().generation() == generation) task.run();
        });
    }
}
