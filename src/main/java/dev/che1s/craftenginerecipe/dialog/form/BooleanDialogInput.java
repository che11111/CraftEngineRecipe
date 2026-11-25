package dev.che1s.craftenginerecipe.dialog.form;

import net.kyori.adventure.text.Component;

/** 布尔字段保留本地化的开启、关闭文案。 */
public final class BooleanDialogInput extends DialogInput {
    private final boolean initial;
    private final String onTrue;
    private final String onFalse;
    private BooleanDialogInput(Builder builder) {
        super(builder.key, builder.label, 300, true);
        this.initial = builder.initial;
        this.onTrue = builder.onTrue;
        this.onFalse = builder.onFalse;
    }
    public boolean initial() { return this.initial; }
    public String onTrue() { return this.onTrue; }
    public String onFalse() { return this.onFalse; }
    public static final class Builder {
        private final String key;
        private final Component label;
        private boolean initial;
        private String onTrue = "true";
        private String onFalse = "false";
        Builder(String key, Component label) { this.key = key; this.label = label; }
        public Builder initial(boolean initial) { this.initial = initial; return this; }
        public Builder onTrue(String text) { this.onTrue = text; return this; }
        public Builder onFalse(String text) { this.onFalse = text; return this; }
        public BooleanDialogInput build() { return new BooleanDialogInput(this); }
    }
}
