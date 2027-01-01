package dev.che1s.craftenginerecipe.integration.kaleidoscope;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Lib 是 Bukkit 插件，各玩法模块由 Lib 的独立类加载器管理。 */
final class KaleidoscopeLibSource implements RecipeSource {
    private static final String COOKERY = "KaleidoscopeCookeryPlugin";
    private static final List<String> ADDONS = List.of("KaleidoscopeGrillingPlugin", "KaleidoscopeTavernPlugin",
            "KaleidoscopeWorldLiquorPlugin", "KaleidoscopeNetherPlugin");
    private final Function<String, Plugin> modules;
    private final SourceText text;
    private final KaleidoscopeRecipeSource.Options options;
    private Plugin kitchen;
    private KaleidoscopeRecipeSource source;

    KaleidoscopeLibSource(Plugin host, SourceText text, KaleidoscopeRecipeSource.Options options) {
        this.modules = moduleLookup(host);
        this.text = text;
        this.options = options;
    }

    private static Function<String, Plugin> moduleLookup(Plugin host) {
        try {
            Class<?> type = Class.forName("net.kaleidoscope.lib.api.runtime.ModulePlugin",
                    false, host.getClass().getClassLoader());
            Method find = type.getMethod("find", String.class);
            Method owner = type.getMethod("owner");
            Method context = type.getMethod("context");
            // BukkitModuleContext 实现类是包私有的，调用公开 ModuleContext 接口。
            Method active = context.getReturnType().getMethod("active");
            return name -> {
                if (!host.isEnabled()) return null;
                try {
                    Object candidate = find.invoke(null, name);
                    // find 在模块缺失时会退回 Bukkit 同名插件，不能误用独立版。
                    if (!type.isInstance(candidate) || owner.invoke(candidate) != host
                            || !Boolean.TRUE.equals(active.invoke(context.invoke(candidate)))) return null;
                    return (Plugin) candidate;
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException("Cannot query KaleidoscopeLib module " + name, error);
                }
            };
        } catch (ReflectiveOperationException | LinkageError error) {
            throw new IllegalStateException("Unsupported KaleidoscopeLib module API", error);
        }
    }

    @Override public String id() { return "kaleidoscope"; }

    @Override public boolean ready() {
        // /kaleidoscope load 可在 CER 启动之后才激活厨房，不会触发 Bukkit PluginEnableEvent。
        Plugin current = modules.apply(COOKERY);
        if (current != kitchen) {
            source = current == null ? null : new KaleidoscopeRecipeSource(current, text, options);
            kitchen = current;
        }
        return source != null && source.ready();
    }

    @Override public long revision() {
        if (!ready()) return 0;
        long revision = source.revision();
        for (String name : ADDONS) {
            Plugin module = modules.apply(name);
            if (module != null) {
                revision = 31 * revision + name.hashCode();
                revision = 31 * revision + ((Number) KaleidoscopeRecipeSource.call(module, "contentGeneration")).longValue();
                // 运行时成品覆盖不触发 CraftEngine 的内容重载。
                Object book = KaleidoscopeRecipeSource.call(module, "recipes");
                revision = 31 * revision + KaleidoscopeRecipeSource.call(book, "all").hashCode();
            }
        }
        return revision;
    }

    @Override public List<DisplayRecipe> capture() {
        if (!ready()) throw new IllegalStateException("KaleidoscopeLib cookery module is not ready");
        List<DisplayRecipe> out = new ArrayList<>(source.capture());
        for (String name : ADDONS) {
            Plugin module = modules.apply(name);
            if (module != null) {
                KaleidoscopeStations.append(module, text, options.requireBrowsePermission(), out);
            }
        }
        return List.copyOf(out);
    }
}
