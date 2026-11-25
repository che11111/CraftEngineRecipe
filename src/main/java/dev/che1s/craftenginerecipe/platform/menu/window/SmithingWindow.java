package dev.che1s.craftenginerecipe.platform.menu.window;

import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;

import java.util.Map;

/** 锻造工作站的四槽模型，不包含原生容器实现。 */
public final class SmithingWindow extends Window {
    private SmithingWindow(Builder builder) {
        super(builder, Type.SMITHING, Map.of(Section.UPPER, builder.gui));
    }
    public static Builder builder() { return new Builder(); }
    public static final class Builder extends Window.Builder<Builder> {
        @Override public SmithingWindow build() { return new SmithingWindow(this); }
    }
}
