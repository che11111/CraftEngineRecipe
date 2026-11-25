package dev.che1s.craftenginerecipe.dialog.form;

import net.kyori.adventure.text.Component;
import java.util.List;
import java.util.Objects;

/** 所有平台共享的表单字段定义。 */
public abstract class DialogInput {
    private final String key;
    private final Component label;
    private final int width;
    private final boolean labelVisible;

    protected DialogInput(String key, Component label, int width, boolean labelVisible) {
        this.key = Objects.requireNonNull(key);
        this.label = Objects.requireNonNull(label);
        this.width = width;
        this.labelVisible = labelVisible;
    }
    public String key() { return this.key; }
    public Component label() { return this.label; }
    public int width() { return this.width; }
    public boolean labelVisible() { return this.labelVisible; }

    public static TextDialogInput.Builder text(String key, Component label) {
        return new TextDialogInput.Builder(key, label);
    }
    public static SingleOptionDialogInput.Builder singleOption(String key, Component label,
                                                               List<SingleOptionDialogInput.OptionEntry> entries) {
        return new SingleOptionDialogInput.Builder(key, label, entries);
    }
    public static BooleanDialogInput.Builder bool(String key, Component label) {
        return new BooleanDialogInput.Builder(key, label);
    }
}
