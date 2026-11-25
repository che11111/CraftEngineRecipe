package dev.che1s.craftenginerecipe.dialog.form;

import net.kyori.adventure.text.Component;

/** 文本字段；旧版将多行内容逐条收集后一次提交。 */
public final class TextDialogInput extends DialogInput {
    private final String initial;
    private final int maxLength;
    private final MultilineOptions multiline;
    private TextDialogInput(Builder builder) {
        super(builder.key, builder.label, builder.width, builder.labelVisible);
        this.initial = builder.initial;
        this.maxLength = builder.maxLength;
        this.multiline = builder.multiline;
    }
    public String initial() { return this.initial; }
    public int maxLength() { return this.maxLength; }
    public MultilineOptions multiline() { return this.multiline; }
    public record MultilineOptions(int maxLines, int height) {
        public static MultilineOptions create(int maxLines, int height) {
            return new MultilineOptions(maxLines, height);
        }
    }
    public static final class Builder {
        private final String key;
        private final Component label;
        private int width = 300;
        private boolean labelVisible = true;
        private String initial = "";
        private int maxLength = 256;
        private MultilineOptions multiline;
        Builder(String key, Component label) { this.key = key; this.label = label; }
        public Builder width(int width) { this.width = width; return this; }
        public Builder labelVisible(boolean visible) { this.labelVisible = visible; return this; }
        public Builder initial(String initial) { this.initial = initial == null ? "" : initial; return this; }
        public Builder maxLength(int maxLength) {
            if (maxLength < 1) throw new IllegalArgumentException("maxLength must be positive");
            this.maxLength = maxLength; return this;
        }
        public Builder multiline(MultilineOptions options) { this.multiline = options; return this; }
        public TextDialogInput build() { return new TextDialogInput(this); }
    }
}
