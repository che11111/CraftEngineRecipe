package dev.che1s.craftenginerecipe.platform.internal;

import dev.che1s.craftenginerecipe.platform.PlatformCapabilities;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;

/** 缓存可选公开方法；实例构造不依赖 Bukkit 服务端已启动。 */
public final class RuntimeCapabilities implements PlatformCapabilities {
    private static final Method GLOBAL_TICK_THREAD = RuntimeApi.optionalMethod(Bukkit.class, "isGlobalTickThread");
    private static final boolean FOLIA = RuntimeApi.optionalClass(
            "io.papermc.paper.threadedregions.RegionizedServer", Bukkit.class.getClassLoader()) != null;
    private static final boolean ITEM_MODELS = RuntimeApi.optionalMethod(ItemMeta.class, "setItemModel", NamespacedKey.class) != null
            && RuntimeApi.optionalMethod(ItemMeta.class, "getItemModel") != null;

    @Override
    public boolean isGlobalTickThread() {
        return GLOBAL_TICK_THREAD == null ? Bukkit.isPrimaryThread()
                : Boolean.TRUE.equals(RuntimeApi.invoke(GLOBAL_TICK_THREAD, null));
    }

    @Override
    public boolean itemModels() {
        return ITEM_MODELS;
    }
    @Override
    public boolean folia() {
        return FOLIA;
    }
}
