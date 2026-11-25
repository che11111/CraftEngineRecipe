package dev.che1s.craftenginerecipe.platform.form;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.dialog.form.ActionButton;
import dev.che1s.craftenginerecipe.dialog.form.BooleanDialogInput;
import dev.che1s.craftenginerecipe.dialog.form.Dialog;
import dev.che1s.craftenginerecipe.dialog.form.DialogAction;
import dev.che1s.craftenginerecipe.dialog.form.DialogBase;
import dev.che1s.craftenginerecipe.dialog.form.DialogInput;
import dev.che1s.craftenginerecipe.dialog.form.DialogResponseView;
import dev.che1s.craftenginerecipe.dialog.form.DialogType;
import dev.che1s.craftenginerecipe.dialog.form.SingleOptionDialogInput;
import dev.che1s.craftenginerecipe.dialog.form.TextDialogInput;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.function.Consumer;

/** 隔离可选的 Paper Dialog API，使 Java 21 的最低版本构建也能按能力启用原生表单。 */
public final class PaperDialogFormBackend implements FormBackend {
    private final Api api;

    private PaperDialogFormBackend(Api api) {
        this.api = api;
    }

    /** 只解析公开类型和方法，不初始化 Dialog 注册表；旧服缺少 API 时返回空值。 */
    public static PaperDialogFormBackend tryCreate() {
        Api api = Available.API;
        return api == null ? null : new PaperDialogFormBackend(api);
    }

    /** 允许以隔离的类加载器核验缺失或不完整 API，不影响默认能力缓存。 */
    static PaperDialogFormBackend tryCreate(ClassLoader loader) {
        Api api = Api.probe(loader);
        return api == null ? null : new PaperDialogFormBackend(api);
    }

    @Override
    public void show(CraftEngineRecipePlugin plugin, Player player, Dialog form) {
        DialogBase content = form.base();
        Object base = invoke(this.api.baseBuilder, null, content.title());
        invoke(this.api.baseCanClose, base, content.canCloseWithEscape());
        invoke(this.api.basePause, base, content.pause());
        invoke(this.api.baseBody, base, content.body().stream()
                .map(body -> invoke(this.api.plainMessage, null, body.text())).toList());
        invoke(this.api.baseInputs, base, content.inputs().stream().map(this::input).toList());
        Object builtBase = invoke(this.api.baseBuild, base);

        DialogType layout = form.type();
        Object type;
        if (layout.kind() == DialogType.Kind.CONFIRMATION) {
            type = invoke(this.api.confirmation, null,
                    this.button(layout.actions().getFirst()), this.button(layout.exitAction()));
        } else {
            type = invoke(this.api.multiAction, null,
                    layout.actions().stream().map(this::button).toList(),
                    layout.exitAction() == null ? null : this.button(layout.exitAction()), layout.columns());
        }
        Consumer<Object> configure = factory -> {
            Object builder = invoke(this.api.factoryEmpty, factory);
            invoke(this.api.entryBase, builder, builtBase);
            invoke(this.api.entryType, builder, type);
        };
        Object dialog = invoke(this.api.dialogCreate, null, configure);
        invoke(this.api.showDialog, player, dialog);
    }

    @Override
    public void close(Player player) {
        if (player == null) return;
        if (this.api.closeDialog != null) {
            invoke(this.api.closeDialog, player);
        } else if (player.getOpenInventory().getTopInventory().getType() == InventoryType.CRAFTING) {
            // 早期 Dialog API 尚未提供专用关闭方法；仅清理表单的默认窗口，避免关闭后来打开的菜单。
            player.closeInventory();
        }
    }

    private Object input(DialogInput input) {
        if (input instanceof TextDialogInput text) {
            TextDialogInput.MultilineOptions multiline = text.multiline();
            Object options = multiline == null ? null : invoke(this.api.multiline, null,
                    multiline.maxLines(), multiline.height());
            return invoke(this.api.text, null, text.key(), text.width(), text.label(),
                    text.labelVisible(), text.initial(), text.maxLength(), options);
        }
        if (input instanceof BooleanDialogInput bool) {
            return invoke(this.api.bool, null, bool.key(), bool.label(),
                    bool.initial(), bool.onTrue(), bool.onFalse());
        }
        if (input instanceof SingleOptionDialogInput option) {
            return invoke(this.api.singleOption, null, option.key(), option.width(),
                    option.entries().stream().map(entry -> invoke(this.api.optionEntry, null,
                            entry.value(), entry.label(), entry.initial())).toList(),
                    option.label(), option.labelVisible());
        }
        throw new IllegalArgumentException("不支持的表单字段：" + input.getClass().getName());
    }

    private Object button(ActionButton button) {
        DialogAction action = button.action();
        Object callback = Proxy.newProxyInstance(this.api.callbackType.getClassLoader(),
                new Class<?>[]{this.api.callbackType}, (proxy, method, arguments) -> {
                    // 回调对象可能被服务端存入集合，保留普通对象的身份语义。
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "equals" -> proxy == arguments[0];
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "toString" -> "CraftEngineRecipe Dialog 回调";
                            default -> throw new IllegalStateException("不支持的对象方法：" + method);
                        };
                    }
                    if (!method.equals(this.api.callbackAccept)) {
                        throw new IllegalStateException("不支持的 Dialog 回调方法：" + method);
                    }
                    Object response = arguments[0];
                    action.callback().accept(new DialogResponseView() {
                        @Override
                        public String getText(String key) {
                            return (String) invoke(api.responseText, response, key);
                        }

                        @Override
                        public Boolean getBoolean(String key) {
                            return (Boolean) invoke(api.responseBoolean, response, key);
                        }
                    }, (Audience) arguments[1]);
                    return null;
                });
        Object nativeAction = invoke(this.api.customClick, null, callback, action.options());
        return invoke(this.api.button, null, button.label(), button.tooltip(), button.width(), nativeAction);
    }

    /** 调用阶段的服务端或业务错误必须向上传递，不能伪装成“不支持 Dialog”。 */
    private static Object invoke(Method method, Object receiver, Object... arguments) {
        try {
            return method.invoke(receiver, arguments);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("无法访问 Paper Dialog 公开方法：" + method, error);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error fatal) throw fatal;
            throw new IllegalStateException("Paper Dialog 调用失败：" + method, cause);
        }
    }

    private static final class Available {
        private static final Api API = Api.probe(PaperDialogFormBackend.class.getClassLoader());
    }

    /** 所有方法都取自公开接口，避免反射到服务端私有实现类。 */
    private static final class Api {
        private final Class<?> callbackType;
        private final Method baseBuilder;
        private final Method baseCanClose;
        private final Method basePause;
        private final Method baseBody;
        private final Method baseInputs;
        private final Method baseBuild;
        private final Method plainMessage;
        private final Method text;
        private final Method multiline;
        private final Method bool;
        private final Method singleOption;
        private final Method optionEntry;
        private final Method confirmation;
        private final Method multiAction;
        private final Method button;
        private final Method customClick;
        private final Method callbackAccept;
        private final Method responseText;
        private final Method responseBoolean;
        private final Method dialogCreate;
        private final Method factoryEmpty;
        private final Method entryBase;
        private final Method entryType;
        private final Method showDialog;
        private final Method closeDialog;

        private Api(ClassLoader loader) throws ClassNotFoundException, NoSuchMethodException {
            Class<?> dialog = type(loader, "io.papermc.paper.dialog.Dialog");
            Class<?> dialogLike = type(loader, "net.kyori.adventure.dialog.DialogLike");
            Class<?> base = type(loader, "io.papermc.paper.registry.data.dialog.DialogBase");
            Class<?> baseBuilder = type(loader, "io.papermc.paper.registry.data.dialog.DialogBase$Builder");
            Class<?> body = type(loader, "io.papermc.paper.registry.data.dialog.body.DialogBody");
            Class<?> input = type(loader, "io.papermc.paper.registry.data.dialog.input.DialogInput");
            Class<?> multiline = type(loader,
                    "io.papermc.paper.registry.data.dialog.input.TextDialogInput$MultilineOptions");
            Class<?> option = type(loader,
                    "io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput$OptionEntry");
            Class<?> actionButton = type(loader, "io.papermc.paper.registry.data.dialog.ActionButton");
            Class<?> action = type(loader, "io.papermc.paper.registry.data.dialog.action.DialogAction");
            Class<?> layout = type(loader, "io.papermc.paper.registry.data.dialog.type.DialogType");
            Class<?> factory = type(loader, "io.papermc.paper.registry.RegistryBuilderFactory");
            Class<?> entry = type(loader, "io.papermc.paper.registry.data.dialog.DialogRegistryEntry$Builder");
            Class<?> response = type(loader, "io.papermc.paper.dialog.DialogResponseView");
            this.callbackType = type(loader,
                    "io.papermc.paper.registry.data.dialog.action.DialogActionCallback");
            this.baseBuilder = base.getMethod("builder", Component.class);
            this.baseCanClose = baseBuilder.getMethod("canCloseWithEscape", boolean.class);
            this.basePause = baseBuilder.getMethod("pause", boolean.class);
            this.baseBody = baseBuilder.getMethod("body", List.class);
            this.baseInputs = baseBuilder.getMethod("inputs", List.class);
            this.baseBuild = baseBuilder.getMethod("build");
            this.plainMessage = body.getMethod("plainMessage", Component.class);
            this.text = input.getMethod("text", String.class, int.class, Component.class,
                    boolean.class, String.class, int.class, multiline);
            this.multiline = multiline.getMethod("create", Integer.class, Integer.class);
            this.bool = input.getMethod("bool", String.class, Component.class,
                    boolean.class, String.class, String.class);
            this.singleOption = input.getMethod("singleOption", String.class, int.class,
                    List.class, Component.class, boolean.class);
            this.optionEntry = option.getMethod("create", String.class, Component.class, boolean.class);
            this.confirmation = layout.getMethod("confirmation", actionButton, actionButton);
            this.multiAction = layout.getMethod("multiAction", List.class, actionButton, int.class);
            this.button = actionButton.getMethod("create", Component.class, Component.class, int.class, action);
            this.customClick = action.getMethod("customClick", this.callbackType, ClickCallback.Options.class);
            this.callbackAccept = this.callbackType.getMethod("accept", response, Audience.class);
            this.responseText = response.getMethod("getText", String.class);
            this.responseBoolean = response.getMethod("getBoolean", String.class);
            this.dialogCreate = dialog.getMethod("create", Consumer.class);
            this.factoryEmpty = factory.getMethod("empty");
            this.entryBase = entry.getMethod("base", base);
            this.entryType = entry.getMethod("type", layout);
            this.showDialog = Player.class.getMethod("showDialog", dialogLike);
            Method closeDialog;
            try {
                closeDialog = Player.class.getMethod("closeDialog");
            } catch (NoSuchMethodException olderApi) {
                closeDialog = null;
            }
            this.closeDialog = closeDialog;
        }

        private static Class<?> type(ClassLoader loader, String name) throws ClassNotFoundException {
            return Class.forName(name, false, loader);
        }

        private static Api probe(ClassLoader loader) {
            try {
                return new Api(loader);
            } catch (ClassNotFoundException | NoSuchMethodException | LinkageError unavailable) {
                return null;
            }
        }
    }
}
