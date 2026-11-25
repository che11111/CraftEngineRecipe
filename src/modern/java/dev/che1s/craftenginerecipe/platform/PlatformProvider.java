package dev.che1s.craftenginerecipe.platform;

import dev.che1s.craftenginerecipe.platform.form.ModernFormBackend;
import dev.che1s.craftenginerecipe.platform.form.SessionFormBackend;
import dev.che1s.craftenginerecipe.platform.internal.DefaultItemModelSupport;
import dev.che1s.craftenginerecipe.platform.internal.DefaultRecipeAccess;
import dev.che1s.craftenginerecipe.platform.internal.RuntimeCapabilities;
import dev.che1s.craftenginerecipe.platform.menu.PlatformMenuBackend;

/** 现代发行包装配 InvUI 菜单和 Paper 原生表单，公共业务不感知实现类型。 */
final class PlatformProvider {
    private PlatformProvider() { }

    static Platform create() {
        return new Platform(new PlatformMenuBackend(), new SessionFormBackend(new ModernFormBackend()),
                new DefaultItemModelSupport(), new DefaultRecipeAccess(), new RuntimeCapabilities());
    }
}
