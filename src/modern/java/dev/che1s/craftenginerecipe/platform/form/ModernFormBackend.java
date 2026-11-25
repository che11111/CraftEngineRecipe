package dev.che1s.craftenginerecipe.platform.form;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.dialog.form.ActionButton;
import dev.che1s.craftenginerecipe.dialog.form.BooleanDialogInput;
import dev.che1s.craftenginerecipe.dialog.form.Dialog;
import dev.che1s.craftenginerecipe.dialog.form.DialogBase;
import dev.che1s.craftenginerecipe.dialog.form.DialogInput;
import dev.che1s.craftenginerecipe.dialog.form.DialogResponseView;
import dev.che1s.craftenginerecipe.dialog.form.DialogType;
import dev.che1s.craftenginerecipe.dialog.form.SingleOptionDialogInput;
import dev.che1s.craftenginerecipe.dialog.form.TextDialogInput;
import org.bukkit.entity.Player;

/** 将统一表单转换为支持原生对话框的 Paper 接口。 */
public final class ModernFormBackend implements FormBackend {
    @Override
    public void close(Player player) { if (player != null) player.closeDialog(); }

    @Override
    public void show(CraftEngineRecipePlugin plugin, Player player, Dialog form) {
        DialogBase content = form.base();
        var base = io.papermc.paper.registry.data.dialog.DialogBase.builder(content.title())
                .canCloseWithEscape(content.canCloseWithEscape()).pause(content.pause())
                .body(content.body().stream().map(body ->
                        io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(body.text())).toList())
                .inputs(content.inputs().stream().map(ModernFormBackend::input).toList())
                .build();
        DialogType layout = form.type();
        io.papermc.paper.registry.data.dialog.type.DialogType type;
        if (layout.kind() == DialogType.Kind.CONFIRMATION) {
            type = io.papermc.paper.registry.data.dialog.type.DialogType.confirmation(
                    button(layout.actions().getFirst()), button(layout.exitAction()));
        } else {
            var builder = io.papermc.paper.registry.data.dialog.type.DialogType.multiAction(
                    layout.actions().stream().map(ModernFormBackend::button).toList()).columns(layout.columns());
            if (layout.exitAction() != null) builder.exitAction(button(layout.exitAction()));
            type = builder.build();
        }
        var dialog = io.papermc.paper.dialog.Dialog.create(factory -> factory.empty().base(base).type(type));
        player.showDialog(dialog);
    }

    private static io.papermc.paper.registry.data.dialog.ActionButton button(ActionButton button) {
        var action = button.action();
        return io.papermc.paper.registry.data.dialog.ActionButton.create(button.label(), button.tooltip(),
                button.width(), io.papermc.paper.registry.data.dialog.action.DialogAction.customClick(
                        (response, audience) -> action.callback().accept(new DialogResponseView() {
                            @Override public String getText(String key) { return response.getText(key); }
                            @Override public Boolean getBoolean(String key) { return response.getBoolean(key); }
                        }, audience), action.options()));
    }

    private static io.papermc.paper.registry.data.dialog.input.DialogInput input(DialogInput input) {
        if (input instanceof TextDialogInput text) {
            var builder = io.papermc.paper.registry.data.dialog.input.DialogInput.text(text.key(), text.label())
                    .width(text.width()).labelVisible(text.labelVisible()).initial(text.initial())
                    .maxLength(text.maxLength());
            if (text.multiline() != null) builder.multiline(
                    io.papermc.paper.registry.data.dialog.input.TextDialogInput.MultilineOptions.create(
                            text.multiline().maxLines(), text.multiline().height()));
            return builder.build();
        }
        if (input instanceof BooleanDialogInput bool) {
            return io.papermc.paper.registry.data.dialog.input.DialogInput.bool(bool.key(), bool.label())
                    .initial(bool.initial()).onTrue(bool.onTrue()).onFalse(bool.onFalse()).build();
        }
        SingleOptionDialogInput option = (SingleOptionDialogInput) input;
        return io.papermc.paper.registry.data.dialog.input.DialogInput.singleOption(option.key(), option.label(),
                        option.entries().stream().map(entry ->
                                io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput.OptionEntry.create(
                                        entry.value(), entry.label(), entry.initial())).toList())
                .width(option.width()).labelVisible(option.labelVisible()).build();
    }
}
