package dev.che1s.craftenginerecipe.platform.menu;

import dev.che1s.craftenginerecipe.platform.menu.window.BrewingWindow;
import dev.che1s.craftenginerecipe.platform.menu.window.FurnaceWindow;
import dev.che1s.craftenginerecipe.platform.menu.window.Window;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

import static dev.che1s.craftenginerecipe.platform.menu.window.Window.Section.*;

/** 现代菜单适配器；具体菜单库的所有类型都止于本源集的平台目录。 */
public final class PlatformMenuBackend implements MenuBackend {
    private final Map<UUID, Session> windows = new ConcurrentHashMap<>();
    private final Function<Session, WindowHandle> factory;
    private Plugin plugin;
    private Plugin libraryOwner;

    public PlatformMenuBackend() { this(Session::buildVendor); }
    PlatformMenuBackend(Function<Session, WindowHandle> factory) { this.factory = factory; }

    @Override public synchronized void initialize(Plugin plugin) {
        Objects.requireNonNull(plugin, "插件不能为空");
        if (this.plugin == plugin) return;
        if (this.libraryOwner != null && this.libraryOwner != plugin) throw new IllegalStateException("菜单库已经绑定其他插件");
        if (this.libraryOwner == null) {
            xyz.xenondevs.invui.InvUI.getInstance().setPlugin(plugin);
            this.libraryOwner = plugin;
        }
        this.plugin = plugin;
    }

    private Logger logger() {
        return this.plugin == null ? Logger.getLogger(PlatformMenuBackend.class.getName()) : this.plugin.getLogger();
    }

    @Override public void open(Window window) {
        if (this.plugin == null) throw new IllegalStateException("菜单后端尚未初始化");
        // 先关闭同一模型的旧实例，避免旧回调通知到新一轮打开。
        this.close(window);
        window.beginOpen();
        Session session = new Session(window, this.logger());
        try {
            session.delegate = this.factory.apply(session);
            session.delegate.addOpenHandler(() -> {
                this.windows.put(window.getViewer().getUniqueId(), session);
                try {
                    window.notifyOpened();
                } catch (RuntimeException | LinkageError error) {
                    // 菜单库会吞掉打开回调异常；返回后统一关闭，避免留下半初始化窗口。
                    session.openFailure = error;
                }
            });
            session.delegate.addCloseHandler(reason -> {
                this.windows.remove(window.getViewer().getUniqueId(), session);
                session.dispose(reason);
            });
            session.delegate.addOutsideClickHandler(window::notifyOutsideClick);
            session.delegate.open();
            if (session.openFailure instanceof RuntimeException failure) throw failure;
            if (session.openFailure instanceof LinkageError failure) throw failure;
            if (!session.delegate.isOpen()) session.dispose(InventoryCloseEvent.Reason.PLUGIN);
        } catch (RuntimeException | LinkageError error) {
            try {
                if (session.delegate != null && session.delegate.isOpen()) session.delegate.close();
            } catch (RuntimeException | LinkageError closeError) {
                error.addSuppressed(closeError);
            } finally {
                this.windows.remove(window.getViewer().getUniqueId(), session);
                session.dispose(InventoryCloseEvent.Reason.PLUGIN);
            }
            throw error;
        }
    }

    @Override public void close(Window window) {
        Session session = this.windows.get(window.getViewer().getUniqueId());
        if (session == null || session.window != window) return;
        try {
            session.delegate.close();
        } finally {
            this.windows.remove(window.getViewer().getUniqueId(), session);
            session.dispose(InventoryCloseEvent.Reason.PLUGIN);
        }
    }

    @Override public Window getOpenWindow(Player player) {
        Session session = this.windows.get(player.getUniqueId());
        if (session == null) return null;
        return session.delegate.isCurrent(player) ? session.window : null;
    }

    @Override public void shutdown() {
        Plugin owner = this.plugin;
        Logger logger = this.logger();
        for (Session session : List.copyOf(this.windows.values())) {
            this.windows.remove(session.window.getViewer().getUniqueId(), session);
            try {
                Player player = session.window.getViewer();
                if (Bukkit.isOwnedByCurrentRegion(player)) {
                    session.delegate.close();
                } else if (owner != null && owner.isEnabled()) {
                    // 在其他玩家区域的窗口必须由该玩家的实体调度器关闭。
                    player.getScheduler().run(owner, task -> {
                        try {
                            if (session.delegate.isOpen()) session.delegate.close();
                        } catch (RuntimeException | LinkageError error) {
                            logger.log(Level.WARNING, "停用时无法关闭现代菜单", error);
                        }
                    }, null);
                }
            } catch (RuntimeException | LinkageError error) {
                logger.log(Level.WARNING, "停用时无法关闭现代菜单", error);
            } finally {
                session.dispose(InventoryCloseEvent.Reason.PLUGIN);
            }
        }
        this.plugin = null;
    }

    /** 内部窗口驱动便于在没有服务端内部类的环境下验证完整失败与重开路径。 */
    interface WindowHandle {
        void open();
        void close();
        boolean isOpen();
        boolean isCurrent(Player player);
        void addOpenHandler(Runnable handler);
        void addCloseHandler(Consumer<InventoryCloseEvent.Reason> handler);
        void addOutsideClickHandler(Consumer<ClickEvent> handler);
    }

    private record InvUiWindowHandle(xyz.xenondevs.invui.window.Window window, Window model) implements WindowHandle {
        @Override public void open() { this.window.open(); }
        @Override public void close() { this.window.close(); }
        @Override public boolean isOpen() { return this.window.isOpen(); }
        @Override public boolean isCurrent(Player player) {
            return xyz.xenondevs.invui.window.WindowManager.getInstance().getOpenWindow(player) == this.window;
        }
        @Override public void addOpenHandler(Runnable handler) { this.window.addOpenHandler(handler); }
        @Override public void addCloseHandler(Consumer<InventoryCloseEvent.Reason> handler) { this.window.addCloseHandler(handler); }
        @Override public void addOutsideClickHandler(Consumer<ClickEvent> handler) {
            this.window.addOutsideClickHandler(click -> {
                ClickEvent event = new ClickEvent(click.getPlayer(), click.getClickType(), null, this.model.getUpperGui());
                event.setCancelled(click.isCancelled());
                try {
                    handler.accept(event);
                } finally {
                    click.setCancelled(event.isCancelled());
                }
            });
        }
    }

    static final class Session {
        private final Window window;
        private final Logger logger;
        private final List<ModernGuiBinding> bindings = new ArrayList<>();
        private WindowHandle delegate;
        private boolean disposed;
        private Throwable openFailure;

        private Session(Window window, Logger logger) { this.window = window; this.logger = logger; }
        private xyz.xenondevs.invui.gui.Gui bind(Window.Section section) {
            ModernGuiBinding binding = new ModernGuiBinding(this.window.gui(section));
            this.bindings.add(binding);
            return binding.gui();
        }
        private WindowHandle buildVendor() {
            xyz.xenondevs.invui.window.Window result = switch (this.window.type()) {
                case CHEST -> xyz.xenondevs.invui.window.Window.builder()
                        .setViewer(this.window.getViewer()).setTitle(this.window.getTitle())
                        .setUpperGui(this.bind(UPPER)).build();
                case CRAFTING -> xyz.xenondevs.invui.window.CraftingWindow.builder()
                        .setViewer(this.window.getViewer()).setTitle(this.window.getTitle())
                        .setCraftingGui(this.bind(CRAFTING)).setResultGui(this.bind(RESULT)).build();
                case FURNACE -> xyz.xenondevs.invui.window.FurnaceWindow.builder()
                        .setViewer(this.window.getViewer()).setTitle(this.window.getTitle())
                        .setInputGui(this.bind(INPUT)).setResultGui(this.bind(RESULT))
                        .setCookProgress(((FurnaceWindow) this.window).cookProgress())
                        .setBurnProgress(((FurnaceWindow) this.window).burnProgress()).build();
                case SMITHING -> xyz.xenondevs.invui.window.SmithingWindow.builder()
                        .setViewer(this.window.getViewer()).setTitle(this.window.getTitle())
                        .setUpperGui(this.bind(UPPER)).build();
                case STONECUTTER -> xyz.xenondevs.invui.window.StonecutterWindow.builder()
                        .setViewer(this.window.getViewer()).setTitle(this.window.getTitle())
                        .setUpperGui(this.bind(UPPER)).setButtonsGui(this.bind(BUTTONS)).build();
                case BREWING -> xyz.xenondevs.invui.window.BrewingWindow.builder()
                        .setViewer(this.window.getViewer()).setTitle(this.window.getTitle())
                        .setInputGui(this.bind(INPUT)).setFuelGui(this.bind(FUEL)).setResultGui(this.bind(RESULT))
                        .setBrewProgress(((BrewingWindow) this.window).brewProgress())
                        .setFuelProgress(((BrewingWindow) this.window).fuelProgress()).build();
            };
            return new InvUiWindowHandle(result, this.window);
        }
        private void dispose(InventoryCloseEvent.Reason reason) {
            if (this.disposed) return;
            this.disposed = true;
            this.bindings.forEach(ModernGuiBinding::close);
            this.bindings.clear();
            this.window.notifyClosed(reason, this.logger);
        }
    }
}
