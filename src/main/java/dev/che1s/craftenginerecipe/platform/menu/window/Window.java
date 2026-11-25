package dev.che1s.craftenginerecipe.platform.menu.window;

import dev.che1s.craftenginerecipe.platform.Platform;
import dev.che1s.craftenginerecipe.platform.menu.ClickEvent;
import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryCloseEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 描述窗口的布局与业务回调，实际窗口对象仅由平台后端持有。 */
public class Window {
    public enum Type { CHEST, CRAFTING, FURNACE, SMITHING, STONECUTTER, BREWING }
    public enum Section { UPPER, CRAFTING, RESULT, INPUT, FUEL, BUTTONS }

    private final Player viewer;
    private final Component title;
    private final Type type;
    private final Map<Section, Gui> sections;
    private final List<Runnable> openHandlers;
    private final List<Consumer<InventoryCloseEvent.Reason>> closeHandlers;
    private final List<Consumer<ClickEvent>> outsideHandlers;
    private boolean closed;

    protected Window(Builder<?> builder) {
        this(builder, Type.CHEST, Map.of(Section.UPPER, Objects.requireNonNull(builder.gui, "菜单页面不能为空")));
    }

    protected Window(Builder<?> builder, Type type, Map<Section, Gui> sections) {
        this.viewer = Objects.requireNonNull(builder.viewer, "菜单查看者不能为空");
        this.title = Objects.requireNonNull(builder.title, "菜单标题不能为空");
        this.type = type;
        this.sections = Map.copyOf(sections);
        this.openHandlers = new ArrayList<>(builder.opens);
        this.closeHandlers = new ArrayList<>(builder.closes);
        this.outsideHandlers = List.copyOf(builder.outside);
    }

    public static Builder<?> builder() { return new Builder<>(); }
    public Player getViewer() { return this.viewer; }
    public Component getTitle() { return this.title; }
    public Type type() { return this.type; }
    public Gui gui(Section section) { return this.sections.get(section); }
    public Gui getUpperGui() { return this.gui(Section.UPPER); }
    public void addOpenHandler(Runnable handler) { this.openHandlers.add(handler); }
    public void addCloseHandler(Consumer<InventoryCloseEvent.Reason> handler) { this.closeHandlers.add(handler); }
    public void open() { Platform.current().menus().open(this); }
    public void close() { Platform.current().menus().close(this); }

    /** 后端在一次打开尝试开始时重置关闭通知，支持同一模型重新打开。 */
    public void beginOpen() { this.closed = false; }
    public void notifyOpened() { List.copyOf(this.openHandlers).forEach(Runnable::run); }

    /** 一个关闭回调失败时仍完成其余清理，重复关闭只通知一次。 */
    public void notifyClosed(InventoryCloseEvent.Reason reason, Logger logger) {
        if (this.closed) return;
        this.closed = true;
        for (var handler : List.copyOf(this.closeHandlers)) {
            try {
                handler.accept(reason);
            } catch (RuntimeException | LinkageError error) {
                logger.log(Level.WARNING, "菜单关闭回调执行失败", error);
            }
        }
    }

    public void notifyOutsideClick(ClickEvent event) {
        for (var handler : this.outsideHandlers) handler.accept(event);
    }

    public static class Builder<B extends Builder<B>> {
        protected Player viewer;
        protected Gui gui;
        protected Component title = Component.empty();
        protected final List<Runnable> opens = new ArrayList<>();
        protected final List<Consumer<InventoryCloseEvent.Reason>> closes = new ArrayList<>();
        protected final List<Consumer<ClickEvent>> outside = new ArrayList<>();
        @SuppressWarnings("unchecked") protected B self() { return (B) this; }
        public B setViewer(Player viewer) { this.viewer = viewer; return this.self(); }
        public B setUpperGui(Gui gui) { this.gui = gui; return this.self(); }
        public B setTitle(Component title) { this.title = title; return this.self(); }
        public B addOpenHandler(Runnable handler) { this.opens.add(handler); return this.self(); }
        public B addCloseHandler(Consumer<InventoryCloseEvent.Reason> handler) { this.closes.add(handler); return this.self(); }
        public B addOutsideClickHandler(Consumer<ClickEvent> handler) { this.outside.add(handler); return this.self(); }
        public Window build() { return new Window(this); }
    }
}
