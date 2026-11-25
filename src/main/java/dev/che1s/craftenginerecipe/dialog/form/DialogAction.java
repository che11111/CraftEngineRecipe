package dev.che1s.craftenginerecipe.dialog.form;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.event.ClickCallback;
import java.util.Objects;
import java.util.function.BiConsumer;

/** 保存业务回调及有效期，呈现后端负责在玩家所属线程提交。 */
public record DialogAction(BiConsumer<DialogResponseView, Audience> callback, ClickCallback.Options options) {
    public DialogAction {
        Objects.requireNonNull(callback);
        Objects.requireNonNull(options);
    }
    public static DialogAction customClick(BiConsumer<DialogResponseView, Audience> callback,
                                          ClickCallback.Options options) {
        return new DialogAction(callback, options);
    }
}
