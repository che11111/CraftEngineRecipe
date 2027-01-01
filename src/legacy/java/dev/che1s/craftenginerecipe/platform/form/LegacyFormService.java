package dev.che1s.craftenginerecipe.platform.form;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.dialog.form.ActionButton;
import dev.che1s.craftenginerecipe.dialog.form.BooleanDialogInput;
import dev.che1s.craftenginerecipe.dialog.form.ChatInputDraft;
import dev.che1s.craftenginerecipe.dialog.form.Dialog;
import dev.che1s.craftenginerecipe.dialog.form.DialogBody;
import dev.che1s.craftenginerecipe.dialog.form.DialogInput;
import dev.che1s.craftenginerecipe.dialog.form.FormValues;
import dev.che1s.craftenginerecipe.dialog.form.SingleOptionDialogInput;
import dev.che1s.craftenginerecipe.dialog.form.TextDialogInput;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.time.Duration;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/** 旧版表单的库存事件与聊天回调均通过同一玩家会话校验，防止迟到响应重新打开窗口。 */
final class LegacyFormService implements Listener {
    private static final int PAGE_SIZE = 45;
    private final CraftEngineRecipePlugin plugin;
    private final NamespacedKey displayKey;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    private volatile boolean closed;

    LegacyFormService(CraftEngineRecipePlugin plugin) {
        this.plugin = plugin;
        this.displayKey = new NamespacedKey(plugin, "slot");
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    boolean belongsTo(CraftEngineRecipePlugin plugin) { return this.plugin == plugin; }

    boolean isClosed() { return this.closed; }

    void close(Player player) {
        this.sessions.remove(player.getUniqueId());
        if (player.getOpenInventory().getTopInventory().getHolder() instanceof Session session
                && session.owner() == this) player.closeInventory();
    }

    void show(Player player, Dialog dialog) {
        if (this.closed || player == null || !player.isOnline() || !this.plugin.data().isReady()) return;
        Session session = new Session(player, dialog, this.plugin.data().generation());
        this.sessions.put(player.getUniqueId(), session);
        session.render();
        Duration lifetime = session.buttons.stream().map(button -> button.action().options().lifetime())
                .min(Duration::compareTo).orElse(Duration.ofMinutes(5));
        long ticks = Math.max(1, Math.min(12_000, lifetime.toMillis() / 50));
        this.plugin.tasks().playerLater(player, () -> {
            if (this.sessions.remove(player.getUniqueId(), session)) {
                if (player.getOpenInventory().getTopInventory() == session.inventory) player.closeInventory();
                player.sendMessage(this.text(player, "expired", "表单已过期，请重新打开。", "This form expired. Please open it again."));
            }
        }, ticks);
    }

    private Component text(Player player, String key, String chinese, String english, String... arguments) {
        var language = this.plugin.lang(player);
        return language.componentOr("ui.legacy-form." + key,
                language.locale().startsWith("zh") ? chinese : english, arguments);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Session session = this.sessions.get(player.getUniqueId());
        if (session == null || event.getView().getTopInventory() != session.inventory) return;
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= session.inventory.getSize()) return;
        boolean reverse = event.getClick().isRightClick();
        this.plugin.tasks().playerLater(player, () -> {
            if (session.current() && player.getOpenInventory().getTopInventory() == session.inventory) {
                session.click(slot, reverse);
            }
        }, 1);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Session session = this.sessions.get(player.getUniqueId());
        if (session != null && event.getView().getTopInventory() == session.inventory) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        Session session = this.sessions.get(event.getPlayer().getUniqueId());
        if (session != null && event.getInventory() == session.inventory && session.waiting == null) {
            this.sessions.remove(event.getPlayer().getUniqueId(), session);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        Session session = this.sessions.get(event.getPlayer().getUniqueId());
        if (session != null && event.getInventory() != session.inventory) {
            this.sessions.remove(event.getPlayer().getUniqueId(), session);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onChat(AsyncChatEvent event) {
        Session session = this.sessions.get(event.getPlayer().getUniqueId());
        if (session == null) return;
        Input waiting = session.waiting;
        if (waiting == null) return;
        event.setCancelled(true);
        String input = PlainTextComponentSerializer.plainText().serialize(event.message());
        // 异步聊天事件只读取文本和会话令牌；所有玩家操作回到实体调度器。
        this.plugin.tasks().player(session.player, () -> session.accept(waiting, input));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Session session = this.sessions.get(event.getPlayer().getUniqueId());
        if (session == null || session.waiting == null) return;
        String command = event.getMessage().trim();
        if (!command.equalsIgnoreCase("/cancel") && !command.equalsIgnoreCase("/clear")
                && !command.equalsIgnoreCase("/done")) return;
        event.setCancelled(true);
        Input waiting = session.waiting;
        this.plugin.tasks().player(session.player, () -> session.accept(waiting, command));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { this.sessions.remove(event.getPlayer().getUniqueId()); }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() == this.plugin) this.shutdown();
    }

    void shutdown() {
        if (this.closed) return;
        this.closed = true;
        List<Session> open = List.copyOf(this.sessions.values());
        this.sessions.clear();
        for (Session session : open) {
            // 停用时不向其他区域线程读写背包；Paper 主线程可直接清理自己的旧版表单。
            if (Bukkit.isOwnedByCurrentRegion(session.player)
                    && session.player.getOpenInventory().getTopInventory() == session.inventory) {
                session.player.closeInventory();
            }
        }
        HandlerList.unregisterAll(this);
    }

    private record Input(TextDialogInput field, ChatInputDraft draft) { }

    private final class Session implements InventoryHolder {
        private final Player player;
        private final Dialog dialog;
        private final long generation;
        private final FormValues values;
        private final Inventory inventory;
        private final List<ActionButton> buttons;
        private final Map<ActionButton, Integer> uses = new IdentityHashMap<>();
        private volatile Input waiting;
        private int page;

        private Session(Player player, Dialog dialog, long generation) {
            this.player = player;
            this.dialog = dialog;
            this.generation = generation;
            this.values = new FormValues(dialog.base().inputs());
            List<ActionButton> buttons = new ArrayList<>(dialog.type().actions());
            if (dialog.type().exitAction() != null) buttons.add(dialog.type().exitAction());
            this.buttons = List.copyOf(buttons);
            if (this.buttons.size() > 6) throw new IllegalArgumentException("too many form actions");
            this.inventory = Bukkit.createInventory(this, 54, dialog.base().title());
            this.buttons.forEach(button -> this.uses.put(button, button.action().options().uses()));
        }

        @Override public Inventory getInventory() { return this.inventory; }

        private LegacyFormService owner() { return LegacyFormService.this; }

        private boolean current() {
            if (sessions.get(this.player.getUniqueId()) != this) return false;
            if (!this.player.isOnline() || !plugin.data().isReady() || plugin.data().generation() != this.generation) {
                sessions.remove(this.player.getUniqueId(), this);
                return false;
            }
            return true;
        }

        private void render() {
            if (!this.current()) return;
            this.inventory.clear();
            List<DialogInput> fields = this.dialog.base().inputs();
            for (int slot = 0; slot < PAGE_SIZE && this.page * PAGE_SIZE + slot < fields.size(); slot++) {
                DialogInput field = fields.get(this.page * PAGE_SIZE + slot);
                List<Component> lore = new ArrayList<>();
                Material material = Material.NAME_TAG;
                if (field instanceof BooleanDialogInput bool) {
                    boolean value = Boolean.TRUE.equals(this.values.value(field.key()));
                    material = value ? Material.LIME_DYE : Material.GRAY_DYE;
                    lore.add(Component.text(value ? bool.onTrue() : bool.onFalse()));
                } else if (field instanceof SingleOptionDialogInput option) {
                    material = Material.BOOK;
                    String value = (String) this.values.value(field.key());
                    option.entries().stream().filter(entry -> entry.value().equals(value)).findFirst()
                            .ifPresent(entry -> lore.add(entry.label()));
                } else {
                    String value = String.valueOf(this.values.value(field.key()));
                    value.lines().limit(7).forEach(line -> lore.add(Component.text(
                            line.length() > 100 ? line.substring(0, 100) + "…" : line, NamedTextColor.GRAY)));
                }
                lore.add(text(this.player, "edit-hint", "点击编辑，右键反向切换选项。", "Click to edit; right-click cycles options backwards."));
                this.inventory.setItem(slot, icon(material, field.label(), lore));
            }
            if (!this.dialog.base().body().isEmpty()) this.inventory.setItem(45, icon(Material.WRITABLE_BOOK,
                    this.dialog.base().title(), this.dialog.base().body().stream().map(DialogBody::text).toList()));
            if (this.page > 0) this.inventory.setItem(46, icon(Material.ARROW,
                    text(this.player, "previous-page", "上一页", "Previous page"), List.of()));
            if ((this.page + 1) * PAGE_SIZE < fields.size()) this.inventory.setItem(47, icon(Material.ARROW,
                    text(this.player, "next-page", "下一页", "Next page"), List.of()));
            for (int i = 0; i < this.buttons.size(); i++) {
                ActionButton button = this.buttons.get(i);
                Material material = button == this.dialog.type().exitAction() ? Material.BARRIER : Material.EMERALD;
                this.inventory.setItem(48 + i, icon(material, button.label(),
                        button.tooltip() == null ? List.of() : List.of(button.tooltip())));
            }
            if (this.player.getOpenInventory().getTopInventory() != this.inventory) this.player.openInventory(this.inventory);
        }

        private void click(int slot, boolean reverse) {
            if (slot < PAGE_SIZE) {
                int index = this.page * PAGE_SIZE + slot;
                if (index >= this.dialog.base().inputs().size()) return;
                DialogInput field = this.dialog.base().inputs().get(index);
                if (field instanceof TextDialogInput text) {
                    this.waiting = new Input(text, new ChatInputDraft(text.multiline() != null, text.maxLength()));
                    this.player.closeInventory();
                    String initial = String.valueOf(this.values.value(field.key()));
                    Component prompt = text.label();
                    if (text.multiline() == null && !initial.isEmpty() && initial.length() <= 256) {
                        prompt = prompt.clickEvent(net.kyori.adventure.text.event.ClickEvent.suggestCommand(initial));
                    }
                    this.player.sendMessage(prompt);
                    this.player.sendMessage(text(this.player, text.multiline() == null ? "enter-text" : "enter-lines",
                            text.multiline() == null
                                    ? "在聊天输入新值；/clear 清空，/cancel 取消。"
                                    : "逐条发送多行内容；/done 提交，/clear 清空，/cancel 取消。",
                            text.multiline() == null
                                    ? "Type the new value in chat; /clear clears it and /cancel cancels."
                                    : "Send each line in chat; /done submits, /clear clears, and /cancel cancels."));
                } else {
                    this.values.cycle(field.key(), reverse ? -1 : 1);
                    this.render();
                }
                return;
            }
            if (slot == 46 && this.page > 0) { --this.page; this.render(); return; }
            if (slot == 47 && (this.page + 1) * PAGE_SIZE < this.dialog.base().inputs().size()) { ++this.page; this.render(); return; }
            int action = slot - 48;
            if (action < 0 || action >= this.buttons.size()) return;
            ActionButton button = this.buttons.get(action);
            int remaining = this.uses.get(button);
            if (remaining == 0) return;
            if (remaining > 0) this.uses.put(button, remaining - 1);
            boolean repeatable = button.action().options().uses() != 1;
            if (!repeatable) {
                sessions.remove(this.player.getUniqueId(), this);
                this.player.closeInventory();
            }
            try {
                button.action().callback().accept(this.values.snapshot(), this.player);
            } catch (RuntimeException | LinkageError error) {
                sessions.remove(this.player.getUniqueId(), this);
                plugin.getLogger().log(Level.WARNING, "Cannot submit legacy form", error);
            }
        }

        private void accept(Input input, String value) {
            if (!this.current() || this.waiting != input) return;
            switch (input.draft().accept(value)) {
                case WAITING -> this.player.sendMessage(text(this.player, "line-added",
                        "已收集 {lines} 行，输入 /done 提交。", "Collected {lines} lines; type /done to submit.",
                        "lines", String.valueOf(input.draft().lines())));
                case TOO_LONG -> this.player.sendMessage(text(this.player, "too-long",
                        "最多允许 {max} 个字符。", "At most {max} characters are allowed.",
                        "max", String.valueOf(input.draft().limit())));
                case CANCEL -> { this.waiting = null; this.render(); }
                case COMMIT -> {
                    if (this.values.text(input.field().key(), input.draft().committed())) {
                        this.waiting = null;
                        this.render();
                    }
                }
            }
        }
    }

    private ItemStack icon(Material material, Component name, List<Component> lore) {
        ItemStack stack = new ItemStack(material);
        var meta = stack.getItemMeta();
        meta.displayName(name);
        meta.lore(lore);
        // 与核心的创造模式封包保护共用标记，关闭菜单后的重放也会被拒绝。
        meta.getPersistentDataContainer().set(this.displayKey, PersistentDataType.BYTE, (byte) 1);
        stack.setItemMeta(meta);
        return stack;
    }
}
