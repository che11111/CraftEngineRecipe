package dev.che1s.craftenginerecipe.platform;

import dev.che1s.craftenginerecipe.platform.form.FormBackend;
import dev.che1s.craftenginerecipe.platform.menu.MenuBackend;
import org.bukkit.plugin.Plugin;

import java.util.Objects;

/** 公共业务访问平台能力的唯一入口，具体后端由构建目标提供。 */
public final class Platform {
    private final MenuBackend menus;
    private final FormBackend forms;
    private final ItemModelSupport items;
    private final RecipeAccess recipes;
    private final PlatformCapabilities capabilities;

    Platform(MenuBackend menus, FormBackend forms, ItemModelSupport items,
             RecipeAccess recipes, PlatformCapabilities capabilities) {
        this.menus = Objects.requireNonNull(menus);
        this.forms = Objects.requireNonNull(forms);
        this.items = Objects.requireNonNull(items);
        this.recipes = Objects.requireNonNull(recipes);
        this.capabilities = Objects.requireNonNull(capabilities);
    }

    /** 惰性创建不会注册监听器，也不会读取尚未就绪的服务端状态。 */
    public static Platform current() { return Holder.INSTANCE; }

    public MenuBackend menus() { return this.menus; }
    public FormBackend forms() { return this.forms; }
    public ItemModelSupport items() { return this.items; }
    public RecipeAccess recipes() { return this.recipes; }
    public PlatformCapabilities capabilities() { return this.capabilities; }

    public void initialize(Plugin plugin) { this.menus.initialize(plugin); }

    /** 先撤销输入回调，再关闭菜单；后端负责各自的线程归属与监听器清理。 */
    public void shutdown() {
        try {
            this.forms.shutdown();
        } finally {
            this.menus.shutdown();
        }
    }

    private static final class Holder {
        private static final Platform INSTANCE = PlatformProvider.create();
    }
}
