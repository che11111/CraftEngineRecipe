package dev.che1s.craftenginerecipe.platform.form;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.dialog.form.Dialog;
import org.bukkit.entity.Player;

/** 将统一表单模型交给适合当前服务端能力的呈现实现。 */
public interface FormBackend {
    void show(CraftEngineRecipePlugin plugin, Player player, Dialog dialog);

    void close(Player player);

    /** 聊天后端需要按客户端单条消息的容量分页。 */
    default boolean textInChat() { return false; }

    /** 释放表单会话和事件监听；重复调用安全，后续仍可重新打开表单。 */
    default void shutdown() { }
}
