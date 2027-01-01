package dev.che1s.craftenginerecipe.dialog;

import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.platform.Platform;
import dev.che1s.craftenginerecipe.config.ExtensionConfigDocument;
import dev.che1s.craftenginerecipe.config.ExtensionConfigFiles;
import dev.che1s.craftenginerecipe.dialog.form.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** 管理员选择扩展和配置文件后，可以连同双语注释一起编辑 YAML 原文。 */
final class ExtensionConfigDialogService {
    private static final String TEXT = "cer_extension_yaml";
    private static final String KEY = "ui.extension-editor.";
    private static final String WEB = "cer_web_plugin";
    private final CraftEngineRecipePlugin plugin;
    private final ExtensionConfigFiles files;
    private final Consumer<Player> home;

    ExtensionConfigDialogService(CraftEngineRecipePlugin plugin, Consumer<Player> home) {
        this.plugin = plugin;
        this.home = home;
        this.files = new ExtensionConfigFiles(plugin.getDataFolder().toPath().resolve("extdata"));
    }

    void open(Player player) {
        if (allowed(player)) new Session(player).extensions(0);
    }

    private boolean allowed(Player player) {
        return player.isOnline() && player.hasPermission("craftenginerecipe.admin") && plugin.data().isReady();
    }

    private final class Session {
        private final Player player;
        private final long generation;
        private final boolean chat = Platform.current().forms().textInChat();

        Session(Player player) {
            this.player = player;
            this.generation = plugin.data().generation();
        }

        private Component text(String key, String... arguments) {
            return plugin.lang(player).component(key, arguments);
        }

        private void extensions(int page) {
            List<String> ids = new ArrayList<>(plugin.extensions().ids());
            if (plugin.getServer().getPluginManager().isPluginEnabled("CERWeb")) ids.add(WEB);
            choices(text(KEY + "title"), ids, page,
                    id -> Component.text(WEB.equals(id) ? "CERWeb" : plugin.extensions().displayName(id, plugin.lang(player).locale())),
                    id -> fileList(id, 0), this::extensions, () -> home.accept(player));
        }

        private void fileList(String id, int page) {
            List<String> names;
            try { names = files.list(id); }
            catch (IOException e) { names = List.of(); }
            choices(Component.text("extdata/" + id + "/"), names, page, Component::text,
                    name -> openFile(id, name), next -> fileList(id, next), () -> extensions(0));
        }

        private void choices(Component title, List<String> entries, int requested,
                             java.util.function.Function<String,Component> label, Consumer<String> select,
                             java.util.function.IntConsumer navigate, Runnable back) {
            // 旧版箱子表单最多可用六个操作槽，保留两个翻页按钮和返回键。
            int size = chat ? 3 : 12;
            int last = Math.max(0, (entries.size() - 1) / size);
            int page = Math.min(requested, last);
            List<ActionButton> actions = new ArrayList<>();
            for (String entry : entries.subList(page * size, Math.min(entries.size(), (page + 1) * size))) {
                actions.add(button(label.apply(entry), Component.text(entry), ignored -> select.accept(entry)));
            }
            if (page > 0) actions.add(button(text("ui.legacy-form.previous-page"), null, ignored -> navigate.accept(page - 1)));
            if (page < last) actions.add(button(text("ui.legacy-form.next-page"), null, ignored -> navigate.accept(page + 1)));
            show(title, entries.isEmpty() ? text(KEY + "empty") : pageNumber(page, last + 1),
                    List.of(), actions, back);
        }

        private Component pageNumber(int page, int count) {
            return text(KEY + "page", "page", String.valueOf(page + 1), "total", String.valueOf(count));
        }

        private void openFile(String id, String name) {
            try {
                editor(id, name, files.open(id, name, chat), 0, null);
            } catch (IOException e) {
                player.sendMessage(error(e));
                fileList(id, 0);
            }
        }

        private void editor(String id, String name, ExtensionConfigDocument doc, int page, Component error) {
            ActionButton save = button(text("ui.config-editor.save"), null, value -> {
                try {
                    doc.edit(page, decode(value));
                    if (files.save(id, name, doc)) apply(id);
                    else fileList(id, 0);
                } catch (IOException e) {
                    editor(id, name, doc, page, error(e));
                }
            });
            List<ActionButton> actions = new ArrayList<>();
            if (page > 0) actions.add(turn(id, name, doc, page, -1));
            if (page + 1 < doc.pageCount()) actions.add(turn(id, name, doc, page, 1));
            actions.add(save);
            var field = DialogInput.text(TEXT, pageNumber(page, doc.pageCount())).width(380);
            if (chat) field.initial(new JsonPrimitive(doc.page(page)).toString()).maxLength(256);
            else field.initial(doc.page(page)).maxLength(ExtensionConfigDocument.INPUT_LIMIT)
                    .multiline(TextDialogInput.MultilineOptions.create(ExtensionConfigDocument.INPUT_LIMIT, 150));
            DialogInput input = field.build();
            Component help = text(KEY + (chat ? "chat-help" : "help"));
            show(Component.text(id + "/" + name), error == null ? help : error.appendNewline().append(help),
                    List.of(input), actions, () -> fileList(id, 0));
        }

        private ActionButton turn(String id, String name, ExtensionConfigDocument doc, int page, int direction) {
            return button(text(direction < 0 ? "ui.legacy-form.previous-page" : "ui.legacy-form.next-page"),
                    null, value -> {
                        try {
                            doc.edit(page, decode(value));
                            editor(id, name, doc, page + direction, null);
                        } catch (IOException e) {
                            editor(id, name, doc, page, error(e));
                        }
                    });
        }

        private String decode(String value) throws IOException {
            if (!chat) return value;
            // 引号保留消息首尾空格，转义换行和反斜杠，聊天输入框可以原样回填。
            if (value != null && value.isEmpty()) return "";
            if (value == null || value.length() < 2 || value.charAt(0) != '"' || value.charAt(value.length() - 1) != '"')
                throw new ExtensionConfigDocument.InvalidYaml();
            try { return JsonParser.parseString(value).getAsString(); }
            catch (RuntimeException invalid) { throw new ExtensionConfigDocument.InvalidYaml(); }
        }

        private Component error(IOException failure) {
            String key = failure instanceof ExtensionConfigFiles.Conflict ? "conflict"
                    : failure instanceof ExtensionConfigDocument.ProtectedField ? "protected"
                    : failure instanceof ExtensionConfigDocument.InvalidYaml ? "invalid" : "failed";
            return text(KEY + key);
        }

        private void apply(String id) {
            boolean recipes = !WEB.equals(id);
            player.sendMessage(plugin.lang(player).message(recipes ? "messages.config-recipe-save-started" : "messages.config-plugin-save-started"));
            plugin.reloadConfigChanges(recipes, ok -> plugin.tasks().player(player, () -> {
                if (!allowed(player)) return;
                player.sendMessage(plugin.lang(player).message(ok
                        ? (recipes ? "messages.config-recipe-saved" : "messages.config-plugin-saved")
                        : "messages.config-save-failed"));
                if (ok) new Session(player).fileList(id, 0);
            }));
        }

        private ActionButton button(Component label, Component tooltip, Consumer<String> action) {
            return ActionButton.create(label, tooltip, 135, DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player sender) || !player.getUniqueId().equals(sender.getUniqueId())) return;
                String value = view.getText(TEXT);
                plugin.tasks().player(player, () -> {
                    if (allowed(player) && generation == plugin.data().generation()) action.accept(value);
                });
            }, ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(10)).build()));
        }

        private void show(Component title, Component description, List<DialogInput> inputs,
                          List<ActionButton> buttons, Runnable back) {
            ActionButton exit = button(text("ui.folders.back"), null, ignored -> back.run());
            Dialog dialog = Dialog.create(factory -> factory.empty()
                    .base(DialogBase.builder(title).inputs(inputs).body(List.of(DialogBody.plainMessage(description))).build())
                    .type(buttons.isEmpty() ? DialogType.multiAction(List.of(exit)).build()
                            : DialogType.multiAction(buttons).columns(2).exitAction(exit).build()));
            plugin.browser(player).leaveForDialog(player);
            dialog.show(plugin, player);
        }
    }
}
