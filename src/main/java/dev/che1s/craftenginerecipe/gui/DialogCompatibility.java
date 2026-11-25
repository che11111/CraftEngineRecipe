package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.dialog.form.Dialog;
import org.bukkit.entity.Player;

/** 关闭当前平台的表单，并使尚未完成的旧版聊天输入失效。 */
final class DialogCompatibility {
    private DialogCompatibility() { }

    static void closeDialog(Player player) {
        if (player != null) Dialog.close(player);
    }
}
