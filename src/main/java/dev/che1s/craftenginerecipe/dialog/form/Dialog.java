package dev.che1s.craftenginerecipe.dialog.form;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.platform.Platform;
import org.bukkit.entity.Player;
import java.util.Objects;
import java.util.function.Consumer;

/** 业务服务创建统一表单，由构建目标选择对应的呈现后端。 */
public record Dialog(DialogBase base, DialogType type) {
    public Dialog { Objects.requireNonNull(base); Objects.requireNonNull(type); }
    public static Dialog create(Consumer<Factory> configuration) {
        Factory factory = new Factory();
        configuration.accept(factory);
        return new Dialog(factory.base, factory.type);
    }
    public void show(CraftEngineRecipePlugin plugin, Player player) { Platform.current().forms().show(plugin, player, this); }
    public static void close(Player player) { Platform.current().forms().close(player); }
    public static final class Factory {
        private DialogBase base;
        private DialogType type;
        public Factory empty() { return this; }
        public Factory base(DialogBase base) { this.base = base; return this; }
        public Factory type(DialogType type) { this.type = type; return this; }
    }
}
