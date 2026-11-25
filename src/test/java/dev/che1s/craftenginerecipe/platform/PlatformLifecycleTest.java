package dev.che1s.craftenginerecipe.platform;

import dev.che1s.craftenginerecipe.dialog.form.Dialog;
import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.platform.form.FormBackend;
import dev.che1s.craftenginerecipe.platform.menu.MenuBackend;
import dev.che1s.craftenginerecipe.platform.menu.window.Window;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PlatformLifecycleTest {
    @Test
    void shutdownRevokesFormInputBeforeClosingMenus() {
        List<String> actions = new ArrayList<>();
        platform(actions, null).shutdown();
        assertEquals(List.of("forms", "menus"), actions);
    }

    @Test
    void failingFormShutdownStillClosesMenus() {
        List<String> actions = new ArrayList<>();
        RuntimeException failure = new IllegalStateException("表单停用失败");
        assertSame(failure, assertThrows(RuntimeException.class, () -> platform(actions, failure).shutdown()));
        assertEquals(List.of("forms", "menus"), actions);
    }

    private static Platform platform(List<String> actions, RuntimeException failure) {
        MenuBackend menus = new MenuBackend() {
            public void initialize(Plugin plugin) { }
            public void open(Window window) { }
            public void close(Window window) { }
            public Window getOpenWindow(Player player) { return null; }
            public void shutdown() { actions.add("menus"); }
        };
        FormBackend forms = new FormBackend() {
            public void show(CraftEngineRecipePlugin plugin, Player player, Dialog dialog) { }
            public void close(Player player) { }
            public void shutdown() {
                actions.add("forms");
                if (failure != null) throw failure;
            }
        };
        return new Platform(menus, forms, unused(ItemModelSupport.class), unused(RecipeAccess.class),
                unused(PlatformCapabilities.class));
    }

    private static <T> T unused(Class<T> contract) {
        return contract.cast(Proxy.newProxyInstance(contract.getClassLoader(), new Class<?>[]{contract},
                (proxy, method, arguments) -> { throw new AssertionError("停用时不应访问无关能力：" + method); }));
    }
}
