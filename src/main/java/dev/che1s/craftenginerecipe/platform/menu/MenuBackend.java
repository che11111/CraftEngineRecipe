package dev.che1s.craftenginerecipe.platform.menu;

import dev.che1s.craftenginerecipe.platform.menu.window.Window;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** 菜单平台边界；业务层不持有具体渲染库的对象。 */
public interface MenuBackend {
    void initialize(Plugin plugin);
    void open(Window window);
    void close(Window window);
    Window getOpenWindow(Player player);
    void shutdown();
}
