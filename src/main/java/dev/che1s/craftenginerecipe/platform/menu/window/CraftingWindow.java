package dev.che1s.craftenginerecipe.platform.menu.window;

import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;

import java.util.Map;

/** 合成工作站模型，后端决定使用原生界面或只读箱子布局。 */
public final class CraftingWindow extends Window {
    private CraftingWindow(Builder builder) {
        super(builder, Type.CRAFTING, Map.of(Section.CRAFTING, builder.crafting, Section.RESULT, builder.result));
    }
    public static Builder builder() { return new Builder(); }
    public static final class Builder extends Window.Builder<Builder> {
        private Gui crafting;
        private Gui result;
        public Builder setCraftingGui(Gui crafting) { this.crafting = crafting; return this; }
        public Builder setResultGui(Gui result) { this.result = result; return this; }
        @Override public CraftingWindow build() { return new CraftingWindow(this); }
    }
}
