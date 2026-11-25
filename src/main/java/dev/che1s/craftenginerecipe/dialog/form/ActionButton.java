package dev.che1s.craftenginerecipe.dialog.form;

import net.kyori.adventure.text.Component;
import java.util.Objects;

/** 可由原生对话框或旧版菜单呈现的操作按钮。 */
public record ActionButton(Component label, Component tooltip, int width, DialogAction action) {
    public ActionButton { Objects.requireNonNull(label); Objects.requireNonNull(action); }
    public static ActionButton create(Component label, Component tooltip, int width, DialogAction action) {
        return new ActionButton(label, tooltip, width, action);
    }
}
