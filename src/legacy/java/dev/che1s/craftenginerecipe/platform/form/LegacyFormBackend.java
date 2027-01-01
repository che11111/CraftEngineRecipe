package dev.che1s.craftenginerecipe.platform.form;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.dialog.form.Dialog;
import org.bukkit.entity.Player;

/** 缺少原生 Dialog API 的服务端使用库存菜单与聊天输入呈现表单业务。 */
public final class LegacyFormBackend implements FormBackend {
    private volatile LegacyFormService service;

    @Override
    public void show(CraftEngineRecipePlugin plugin, Player player, Dialog dialog) {
        this.service(plugin).show(player, dialog);
    }

    @Override
    public boolean textInChat() { return true; }

    @Override
    public void close(Player player) {
        LegacyFormService current = this.service;
        if (current != null && player != null) current.close(player);
    }

    @Override
    public void shutdown() {
        LegacyFormService current;
        synchronized (this) {
            current = this.service;
            this.service = null;
        }
        if (current != null) current.shutdown();
    }

    private synchronized LegacyFormService service(CraftEngineRecipePlugin plugin) {
        if (this.service == null || this.service.isClosed()) {
            this.service = new LegacyFormService(plugin);
        } else if (!this.service.belongsTo(plugin)) {
            throw new IllegalStateException("表单后端已经绑定其他插件实例");
        }
        return this.service;
    }
}
