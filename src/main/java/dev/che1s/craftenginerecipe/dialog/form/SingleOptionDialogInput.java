package dev.che1s.craftenginerecipe.dialog.form;

import net.kyori.adventure.text.Component;
import java.util.List;

/** 单选字段；旧版点击后循环切换选项，右键反向切换。 */
public final class SingleOptionDialogInput extends DialogInput {
    private final List<OptionEntry> entries;
    private SingleOptionDialogInput(Builder builder) {
        super(builder.key, builder.label, builder.width, builder.labelVisible);
        this.entries = List.copyOf(builder.entries);
        if (this.entries.isEmpty()) throw new IllegalArgumentException("options must not be empty");
    }
    public List<OptionEntry> entries() { return this.entries; }
    public record OptionEntry(String value, Component label, boolean initial) {
        public static OptionEntry create(String value, Component label, boolean initial) {
            return new OptionEntry(value, label, initial);
        }
    }
    public static final class Builder {
        private final String key;
        private final Component label;
        private final List<OptionEntry> entries;
        private int width = 300;
        private boolean labelVisible = true;
        Builder(String key, Component label, List<OptionEntry> entries) {
            this.key = key; this.label = label; this.entries = List.copyOf(entries);
        }
        public Builder width(int width) { this.width = width; return this; }
        public Builder labelVisible(boolean visible) { this.labelVisible = visible; return this; }
        public SingleOptionDialogInput build() { return new SingleOptionDialogInput(this); }
    }
}
