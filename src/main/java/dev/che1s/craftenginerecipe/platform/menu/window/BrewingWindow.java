package dev.che1s.craftenginerecipe.platform.menu.window;

import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;

import java.util.Map;

/** 酿造工作站模型，保留输入、燃料、产物与进度。 */
public final class BrewingWindow extends Window {
    private final double brewProgress;
    private final double fuelProgress;
    private BrewingWindow(Builder builder) {
        super(builder, Type.BREWING, Map.of(Section.INPUT, builder.input, Section.FUEL, builder.fuel, Section.RESULT, builder.result));
        this.brewProgress = builder.brewProgress;
        this.fuelProgress = builder.fuelProgress;
    }
    public double brewProgress() { return this.brewProgress; }
    public double fuelProgress() { return this.fuelProgress; }
    public static Builder builder() { return new Builder(); }
    public static final class Builder extends Window.Builder<Builder> {
        private Gui input;
        private Gui fuel;
        private Gui result;
        private double brewProgress;
        private double fuelProgress;
        public Builder setInputGui(Gui input) { this.input = input; return this; }
        public Builder setFuelGui(Gui fuel) { this.fuel = fuel; return this; }
        public Builder setResultGui(Gui result) { this.result = result; return this; }
        public Builder setBrewProgress(double value) { this.brewProgress = value; return this; }
        public Builder setFuelProgress(double value) { this.fuelProgress = value; return this; }
        @Override public BrewingWindow build() { return new BrewingWindow(this); }
    }
}
