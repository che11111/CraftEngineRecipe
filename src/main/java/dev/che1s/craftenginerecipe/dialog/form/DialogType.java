package dev.che1s.craftenginerecipe.dialog.form;

import java.util.List;

/** 表单操作布局，不暴露服务端版本专属类型。 */
public record DialogType(Kind kind, List<ActionButton> actions, ActionButton exitAction, int columns) {
    public enum Kind { CONFIRMATION, MULTI_ACTION }
    public DialogType { actions = List.copyOf(actions); }
    public static DialogType confirmation(ActionButton confirm, ActionButton cancel) {
        return new DialogType(Kind.CONFIRMATION, List.of(confirm), cancel, 2);
    }
    public static Builder multiAction(List<ActionButton> actions) { return new Builder(actions); }
    public static final class Builder {
        private final List<ActionButton> actions;
        private ActionButton exitAction;
        private int columns = 1;
        Builder(List<ActionButton> actions) { this.actions = List.copyOf(actions); }
        public Builder exitAction(ActionButton exitAction) { this.exitAction = exitAction; return this; }
        public Builder columns(int columns) { this.columns = columns; return this; }
        public DialogType build() { return new DialogType(Kind.MULTI_ACTION, this.actions, this.exitAction, this.columns); }
    }
}
