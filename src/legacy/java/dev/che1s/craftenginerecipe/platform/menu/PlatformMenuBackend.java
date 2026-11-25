package dev.che1s.craftenginerecipe.platform.menu;

import dev.che1s.craftenginerecipe.platform.menu.window.Window;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import com.destroystokyo.paper.event.player.PlayerRecipeBookClickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.function.IntFunction;
import org.bukkit.inventory.ItemStack;
import io.papermc.paper.event.player.PlayerStonecutterRecipeSelectEvent;

/** Paper 旧版 IF 菜单后端，所有业务点击均在自有菜单边界内分发。 */
public final class PlatformMenuBackend implements MenuBackend, Listener {
    private final Map<UUID, LegacyMenuSession> windows = new ConcurrentHashMap<>();
    private final Map<UUID, LegacyMenuSession> opening = new ConcurrentHashMap<>();
    private final IfMenuWindow.Factory factory;
    private Plugin plugin;
    private NamespacedKey displayKey;

    public PlatformMenuBackend() { this(IfMenuWindowBridge::new); }
    PlatformMenuBackend(IfMenuWindow.Factory factory) { this.factory = factory; }

    @Override public synchronized void initialize(Plugin plugin) {
        Objects.requireNonNull(plugin, "插件不能为空");
        if (this.plugin == plugin) return;
        if (this.plugin != null) throw new IllegalStateException("菜单后端已经绑定其他插件");
        this.plugin = plugin;
        this.displayKey = new NamespacedKey(plugin, "slot");
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    NamespacedKey displayKey() { return this.displayKey; }
    Logger logger() { return this.plugin == null ? Logger.getLogger(PlatformMenuBackend.class.getName()) : this.plugin.getLogger(); }
    void opened(LegacyMenuSession session) { this.windows.put(session.window().getViewer().getUniqueId(), session); }
    IfMenuWindow createWindow(Window window, IfMenuLayout layout, IntFunction<ItemStack> icons) {
        return this.factory.create(this.plugin, window, layout, icons);
    }

    @Override public void open(Window window) {
        if (this.plugin == null) throw new IllegalStateException("菜单后端尚未初始化");
        this.close(window);
        window.beginOpen();
        LegacyMenuSession session = new LegacyMenuSession(this, window);
        this.opening.put(window.getViewer().getUniqueId(), session);
        try {
            session.open();
        } catch (RuntimeException | LinkageError error) {
            try {
                session.closeInventory();
            } catch (RuntimeException | LinkageError closeError) {
                error.addSuppressed(closeError);
            } finally {
                if (session.visible()) this.windows.put(window.getViewer().getUniqueId(), session);
                else this.windows.remove(window.getViewer().getUniqueId(), session);
                session.dispose(InventoryCloseEvent.Reason.PLUGIN, this.logger());
            }
            throw error;
        } finally {
            this.opening.remove(window.getViewer().getUniqueId(), session);
        }
    }

    @Override public void close(Window window) {
        LegacyMenuSession session = this.windows.get(window.getViewer().getUniqueId());
        if (session == null || session.window() != window) return;
        try {
            session.closeInventory();
        } finally {
            if (!session.visible()) this.windows.remove(window.getViewer().getUniqueId(), session);
            session.dispose(InventoryCloseEvent.Reason.PLUGIN, this.logger());
        }
    }

    private LegacyMenuSession session(Player player) {
        LegacyMenuSession session = this.windows.get(player.getUniqueId());
        return session != null && session.owns(player.getOpenInventory().getTopInventory()) ? session : null;
    }
    @Override public Window getOpenWindow(Player player) {
        LegacyMenuSession session = this.session(player);
        return session == null || session.closing() ? null : session.window();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        LegacyMenuSession session = this.session(player);
        if (session == null) return;
        event.setCancelled(true);
        // 包括移位、数字键、双击与创造模式设置槽位，展示物品始终不能转移。
        try {
            session.clicked(new ClickEvent(player, event.getClick(), event,
                    session.context(event.getRawSlot())), event.getRawSlot());
        } finally {
            event.setCancelled(true);
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player && this.session(player) != null) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.LOWEST)
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        LegacyMenuSession session = this.find(player.getUniqueId(), event.getInventory());
        if (session == null || !session.owns(event.getInventory())) return;
        try {
            session.clearDisplay();
        } finally {
            this.windows.remove(player.getUniqueId(), session);
            this.opening.remove(player.getUniqueId(), session);
            session.dispose(event.getReason(), this.logger());
        }
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        LegacyMenuSession session = this.windows.remove(event.getPlayer().getUniqueId());
        if (session != null) {
            try { session.clearDisplay(); }
            finally { session.dispose(InventoryCloseEvent.Reason.DISCONNECT, this.logger()); }
        }
    }

    private LegacyMenuSession find(UUID player, org.bukkit.inventory.Inventory inventory) {
        LegacyMenuSession session = this.windows.get(player);
        if (session != null && session.owns(inventory)) return session;
        session = this.opening.get(player);
        return session != null && session.owns(inventory) ? session : null;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        if (!(event.getView().getPlayer() instanceof Player player)) return;
        LegacyMenuSession session = this.find(player.getUniqueId(), event.getInventory());
        if (session != null) event.getInventory().setResult(session.icon(0));
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareSmithing(PrepareSmithingEvent event) {
        if (!(event.getView().getPlayer() instanceof Player player)) return;
        LegacyMenuSession session = this.find(player.getUniqueId(), event.getInventory());
        if (session != null) event.setResult(session.icon(3));
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onStonecutterSelect(PlayerStonecutterRecipeSelectEvent event) {
        if (this.find(event.getPlayer().getUniqueId(), event.getStonecutterInventory()) != null) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRecipeBook(PlayerRecipeBookClickEvent event) {
        if (this.session(event.getPlayer()) != null) event.setCancelled(true);
    }

    @Override public void shutdown() {
        for (LegacyMenuSession session : List.copyOf(this.windows.values())) {
            try {
                session.closeInventory();
            } catch (RuntimeException | LinkageError error) {
                this.logger().log(Level.WARNING, "停用时无法关闭旧版菜单", error);
            } finally {
                this.windows.remove(session.window().getViewer().getUniqueId(), session);
                session.dispose(InventoryCloseEvent.Reason.PLUGIN, this.logger());
            }
        }
        HandlerList.unregisterAll(this);
        this.opening.clear();
        this.plugin = null;
        this.displayKey = null;
    }
}
