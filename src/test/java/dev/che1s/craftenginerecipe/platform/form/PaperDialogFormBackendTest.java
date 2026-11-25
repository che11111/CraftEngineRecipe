package dev.che1s.craftenginerecipe.platform.form;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** 使用实际编译 API 和隔离的缺失 API 场景检查表单后端选择。 */
class PaperDialogFormBackendTest {
    private static final String DIALOG = "io.papermc.paper.dialog.Dialog";
    private static final String CALLBACK =
            "io.papermc.paper.registry.data.dialog.action.DialogActionCallback";

    @Test
    void actualClasspathSelectsTheSupportedBackendWithoutStartingAServer() {
        var server = Bukkit.getServer();

        PaperDialogFormBackend backend = PaperDialogFormBackend.tryCreate();

        if (dialogApiPresent()) assertNotNull(backend);
        else assertNull(backend);
        assertSame(server, Bukkit.getServer());
    }

    @Test
    void missingDialogApiSafelyUsesTheFallback() {
        var server = Bukkit.getServer();

        assertNull(PaperDialogFormBackend.tryCreate(without(DIALOG)));

        assertSame(server, Bukkit.getServer());
    }

    @Test
    void incompleteCallbackApiDoesNotEnableAnUnusableBackend() {
        assumeTrue(dialogApiPresent());
        var server = Bukkit.getServer();

        assertNull(PaperDialogFormBackend.tryCreate(without(CALLBACK)));

        assertSame(server, Bukkit.getServer());
    }

    private static boolean dialogApiPresent() {
        try {
            Class.forName(DIALOG, false, Player.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException absent) {
            return false;
        }
    }

    /** 屏蔽单项可选能力，其他类型继续使用真实依赖，避免伪造一套 Paper API。 */
    private static ClassLoader without(String missingClass) {
        return new ClassLoader(Player.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.equals(missingClass)) throw new ClassNotFoundException(name);
                return super.loadClass(name, resolve);
            }
        };
    }
}
