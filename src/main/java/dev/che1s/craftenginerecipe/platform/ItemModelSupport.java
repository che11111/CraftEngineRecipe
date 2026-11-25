package dev.che1s.craftenginerecipe.platform;

import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** 为业务提供模型读写，并封装对应的资源准备策略。 */
public interface ItemModelSupport {
    /** 旧版可能更换模型载体，调用方应接收返回值后再设置名称和提示。 */
    ItemStack apply(ItemStack stack, String model);

    String get(ItemMeta meta);

    boolean has(ItemMeta meta);

    ModelResources resources();
}
