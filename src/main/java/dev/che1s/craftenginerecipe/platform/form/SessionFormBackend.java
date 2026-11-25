package dev.che1s.craftenginerecipe.platform.form;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.dialog.form.ActionButton;
import dev.che1s.craftenginerecipe.dialog.form.Dialog;
import dev.che1s.craftenginerecipe.dialog.form.DialogAction;
import dev.che1s.craftenginerecipe.dialog.form.DialogType;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 为原生表单补充玩家会话边界，关闭或替换后立即撤销服务端仍保存的按钮回调。 */
public final class SessionFormBackend implements FormBackend, Listener {
    private final FormBackend delegate;
    private final Map<UUID, Object> sessions = new ConcurrentHashMap<>();
    private CraftEngineRecipePlugin boundPlugin;

    public SessionFormBackend(FormBackend delegate) {
        this.delegate = Objects.requireNonNull(delegate);
    }

    @Override
    public void show(CraftEngineRecipePlugin plugin, Player player, Dialog dialog) {
        Objects.requireNonNull(plugin);
        Objects.requireNonNull(player);
        Objects.requireNonNull(dialog);
        this.bind(plugin);
        UUID viewer = player.getUniqueId();
        Object token = new Object();
        Dialog guarded = this.guarded(viewer, dialog, token);
        try {
            this.delegate.show(plugin, player, guarded);
        } catch (RuntimeException | Error failure) {
            this.sessions.remove(viewer, token);
            throw failure;
        }
    }

    /** 只包装不可变表单模型，不依赖 Bukkit 服务端；每次创建都会使该玩家先前的表单失效。 */
    Dialog guarded(UUID viewer, Dialog dialog) {
        return this.guarded(viewer, dialog, new Object());
    }

    private Dialog guarded(UUID viewer, Dialog dialog, Object token) {
        Objects.requireNonNull(viewer);
        Objects.requireNonNull(dialog);
        this.sessions.put(viewer, token);
        try {
            DialogType layout = dialog.type();
            DialogType guardedLayout = new DialogType(layout.kind(),
                    layout.actions().stream().map(button -> this.guarded(viewer, token, button)).toList(),
                    layout.exitAction() == null ? null : this.guarded(viewer, token, layout.exitAction()),
                    layout.columns());
            return new Dialog(dialog.base(), guardedLayout);
        } catch (RuntimeException | Error failure) {
            this.sessions.remove(viewer, token);
            throw failure;
        }
    }

    private ActionButton guarded(UUID viewer, Object token, ActionButton button) {
        DialogAction action = button.action();
        DialogAction guarded = new DialogAction((response, audience) -> {
            // 自定义点击标识由服务端全局分发；其他玩家的重放不能消费原玩家的会话。
            if (!(audience instanceof Player player) || !viewer.equals(player.getUniqueId())) return;
            // 原生表单在按钮触发后关闭；先消费会话，阻止重放及同一表单的其他按钮再次提交。
            if (this.sessions.remove(viewer, token)) action.callback().accept(response, audience);
        }, action.options());
        return new ActionButton(button.label(), button.tooltip(), button.width(), guarded);
    }

    @Override
    public void close(Player player) {
        if (player == null) return;
        this.sessions.remove(player.getUniqueId());
        this.delegate.close(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        this.sessions.remove(event.getPlayer().getUniqueId());
    }

    private synchronized void bind(CraftEngineRecipePlugin plugin) {
        if (this.boundPlugin == plugin) return;
        if (this.boundPlugin != null) throw new IllegalStateException("表单后端已经绑定其他插件实例");
        Bukkit.getPluginManager().registerEvents(this, plugin);
        this.boundPlugin = plugin;
    }

    @Override
    public void shutdown() {
        this.sessions.clear();
        try {
            synchronized (this) {
                if (this.boundPlugin != null) {
                    HandlerList.unregisterAll(this);
                    this.boundPlugin = null;
                }
            }
        } finally {
            this.delegate.shutdown();
        }
    }
}
