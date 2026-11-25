package dev.che1s.craftenginerecipe.platform;

import dev.che1s.craftenginerecipe.platform.form.FormBackend;
import dev.che1s.craftenginerecipe.platform.form.LegacyFormBackend;
import dev.che1s.craftenginerecipe.platform.form.PaperDialogFormBackend;
import dev.che1s.craftenginerecipe.platform.form.SessionFormBackend;
import dev.che1s.craftenginerecipe.platform.internal.DefaultItemModelSupport;
import dev.che1s.craftenginerecipe.platform.internal.DefaultRecipeAccess;
import dev.che1s.craftenginerecipe.platform.internal.RuntimeCapabilities;
import dev.che1s.craftenginerecipe.platform.menu.PlatformMenuBackend;

/** 菜单固定使用 IF，表单按公开 Dialog API 的可用能力选择。 */
final class PlatformProvider {
    private PlatformProvider() { }

    static Platform create() {
        FormBackend forms = PaperDialogFormBackend.tryCreate();
        if (forms == null) forms = new LegacyFormBackend();
        else forms = new SessionFormBackend(forms);
        return new Platform(new PlatformMenuBackend(), forms,
                new DefaultItemModelSupport(), new DefaultRecipeAccess(), new RuntimeCapabilities());
    }
}
