package dev.che1s.craftenginerecipe.platform.menu.window;

import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;

import java.util.Map;

/** 熔炉模型保留进度信息，由支持该能力的后端显示。 */
public final class FurnaceWindow extends Window {
    private final double cookProgress;
    private final double burnProgress;
    private FurnaceWindow(Builder builder) {
        super(builder, Type.FURNACE, Map.of(Section.INPUT, builder.input, Section.RESULT, builder.result));
        this.cookProgress = builder.cookProgress;
        this.burnProgress = builder.burnProgress;
    }
    public double cookProgress() { return this.cookProgress; }
    public double burnProgress() { return this.burnProgress; }
    public static Builder builder() { return new Builder(); }
    public static final class Builder extends Window.Builder<Builder> {
        private Gui input;
        private Gui result;
        private double cookProgress;
        private double burnProgress;
        public Builder setInputGui(Gui input) { this.input = input; return this; }
        public Builder setResultGui(Gui result) { this.result = result; return this; }
        public Builder setCookProgress(double value) { this.cookProgress = value; return this; }
        public Builder setBurnProgress(double value) { this.burnProgress = value; return this; }
        @Override public FurnaceWindow build() { return new FurnaceWindow(this); }
    }
}
