package dev.che1s.craftenginerecipe.platform.menu.window;

import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;

import java.util.Map;

/** 切石工作站模型，输入与结果按钮保持各自的页面上下文。 */
public final class StonecutterWindow extends Window {
    private StonecutterWindow(Builder builder) {
        super(builder, Type.STONECUTTER, Map.of(Section.UPPER, builder.gui, Section.BUTTONS, builder.buttons));
    }
    public static Builder builder() { return new Builder(); }
    public static final class Builder extends Window.Builder<Builder> {
        private Gui buttons;
        public Builder setButtonsGui(Gui buttons) { this.buttons = buttons; return this; }
        @Override public StonecutterWindow build() { return new StonecutterWindow(this); }
    }
}
