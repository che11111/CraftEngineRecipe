package dev.che1s.craftenginerecipe.dialog.form;

import net.kyori.adventure.text.Component;
import java.util.List;
import java.util.Objects;

/** 原生与旧版后端共享的表单内容快照。 */
public record DialogBase(Component title, boolean canCloseWithEscape, boolean pause,
                         List<DialogBody> body, List<DialogInput> inputs) {
    public DialogBase {
        Objects.requireNonNull(title);
        body = List.copyOf(body);
        inputs = List.copyOf(inputs);
        if (inputs.stream().map(DialogInput::key).distinct().count() != inputs.size()) {
            throw new IllegalArgumentException("duplicate form input key");
        }
    }
    public static Builder builder(Component title) { return new Builder(title); }
    public static final class Builder {
        private final Component title;
        private boolean canCloseWithEscape = true;
        private boolean pause;
        private List<DialogBody> body = List.of();
        private List<DialogInput> inputs = List.of();
        Builder(Component title) { this.title = title; }
        public Builder canCloseWithEscape(boolean value) { this.canCloseWithEscape = value; return this; }
        public Builder pause(boolean value) { this.pause = value; return this; }
        public Builder body(List<DialogBody> body) { this.body = List.copyOf(body); return this; }
        public Builder inputs(List<DialogInput> inputs) { this.inputs = List.copyOf(inputs); return this; }
        public DialogBase build() { return new DialogBase(this.title, this.canCloseWithEscape, this.pause, this.body, this.inputs); }
    }
}
