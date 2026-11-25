package dev.che1s.craftenginerecipe.dialog.form;

import net.kyori.adventure.text.Component;

/** 与呈现方式无关的表单说明。 */
public record DialogBody(Component text) {
    public static DialogBody plainMessage(Component text) { return new DialogBody(text); }
}
