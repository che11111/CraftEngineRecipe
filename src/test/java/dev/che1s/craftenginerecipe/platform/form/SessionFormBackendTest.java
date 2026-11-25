package dev.che1s.craftenginerecipe.platform.form;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.dialog.form.ActionButton;
import dev.che1s.craftenginerecipe.dialog.form.Dialog;
import dev.che1s.craftenginerecipe.dialog.form.DialogAction;
import dev.che1s.craftenginerecipe.dialog.form.DialogBase;
import dev.che1s.craftenginerecipe.dialog.form.DialogBody;
import dev.che1s.craftenginerecipe.dialog.form.DialogInput;
import dev.che1s.craftenginerecipe.dialog.form.DialogResponseView;
import dev.che1s.craftenginerecipe.dialog.form.DialogType;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 验证原生表单关闭和替换后，客户端保存的旧动作无法再次修改业务状态。 */
class SessionFormBackendTest {
    private static final DialogResponseView RESPONSE = new DialogResponseView() {
        @Override public String getText(String key) { return "提交的新搜索词"; }
        @Override public Boolean getBoolean(String key) { return true; }
    };

    @Test
    void closingFormsRevokesOldSearchAndConfigurationCallbacks() {
        RecordingBackend delegate = new RecordingBackend();
        SessionFormBackend backend = new SessionFormBackend(delegate);
        Player searcher = player(UUID.randomUUID());
        Player editor = player(UUID.randomUUID());
        AtomicReference<String> search = new AtomicReference<>("原搜索词");
        AtomicInteger configurationSaves = new AtomicInteger();
        Dialog searchForm = backend.guarded(searcher.getUniqueId(), form(button("搜索",
                (view, audience) -> search.set(view.getText("query")))));
        Dialog configurationForm = backend.guarded(editor.getUniqueId(), form(button("保存",
                (view, audience) -> configurationSaves.incrementAndGet())));

        backend.close(searcher);
        backend.close(editor);
        click(searchForm.type().actions().getFirst(), searcher);
        click(configurationForm.type().actions().getFirst(), editor);

        assertEquals("原搜索词", search.get());
        assertEquals(0, configurationSaves.get());
        assertEquals(2, delegate.closed);
    }

    @Test
    void replacingAFormRejectsOldActionsAndAcceptsTheNewActionOnlyOnce() {
        SessionFormBackend backend = new SessionFormBackend(new RecordingBackend());
        Player player = player(UUID.randomUUID());
        AtomicInteger oldActions = new AtomicInteger();
        AtomicInteger newActions = new AtomicInteger();
        Dialog older = backend.guarded(player.getUniqueId(), form(button("旧保存",
                (view, audience) -> oldActions.incrementAndGet())));
        Dialog newer = backend.guarded(player.getUniqueId(), form(button("新保存",
                (view, audience) -> newActions.incrementAndGet())));

        click(older.type().actions().getFirst(), player);
        click(newer.type().actions().getFirst(), player);
        click(newer.type().actions().getFirst(), player);

        assertEquals(0, oldActions.get());
        assertEquals(1, newActions.get());
    }

    @Test
    void foreignAndAnonymousAudiencesCannotConsumeTheOwnersAction() {
        SessionFormBackend backend = new SessionFormBackend(new RecordingBackend());
        Player owner = player(UUID.randomUUID());
        Player otherPlayer = player(UUID.randomUUID());
        AtomicInteger saves = new AtomicInteger();
        Dialog guarded = backend.guarded(owner.getUniqueId(), form(button("保存",
                (view, audience) -> saves.incrementAndGet())));
        ActionButton save = guarded.type().actions().getFirst();

        click(save, otherPlayer);
        save.action().callback().accept(RESPONSE, Audience.empty());
        assertEquals(0, saves.get());
        click(save, owner);
        click(save, owner);

        assertEquals(1, saves.get());
    }

    @Test
    void failedNativeCloseStillRevokesTheActionBeforePropagatingTheError() {
        RecordingBackend delegate = new RecordingBackend();
        delegate.closeFailure = new IllegalStateException("原生窗口关闭失败");
        SessionFormBackend backend = new SessionFormBackend(delegate);
        Player player = player(UUID.randomUUID());
        AtomicInteger saved = new AtomicInteger();
        Dialog guarded = backend.guarded(player.getUniqueId(), form(button("保存",
                (view, audience) -> saved.incrementAndGet())));

        assertSame(delegate.closeFailure, assertThrows(IllegalStateException.class, () -> backend.close(player)));
        click(guarded.type().actions().getFirst(), player);

        assertEquals(0, saved.get());
        assertEquals(1, delegate.closed);
    }

    @Test
    void failedNativeShutdownStillRevokesAllViewersActions() {
        RecordingBackend delegate = new RecordingBackend();
        delegate.shutdownFailure = new IllegalStateException("原生表单停用失败");
        SessionFormBackend backend = new SessionFormBackend(delegate);
        AtomicInteger saved = new AtomicInteger();
        Player first = player(UUID.randomUUID());
        Player second = player(UUID.randomUUID());
        Dialog firstForm = backend.guarded(first.getUniqueId(), form(button("第一位保存",
                (view, audience) -> saved.incrementAndGet())));
        Dialog secondForm = backend.guarded(second.getUniqueId(), form(button("第二位保存",
                (view, audience) -> saved.incrementAndGet())));

        assertSame(delegate.shutdownFailure, assertThrows(IllegalStateException.class, backend::shutdown));
        click(firstForm.type().actions().getFirst(), first);
        click(secondForm.type().actions().getFirst(), second);

        assertEquals(0, saved.get());
        assertEquals(1, delegate.stopped);
    }

    @Test
    void confirmationAndMultiActionKeepPresentationAndCallbackOptions() {
        SessionFormBackend backend = new SessionFormBackend(new RecordingBackend());
        AtomicInteger saves = new AtomicInteger();
        AtomicInteger cancelled = new AtomicInteger();
        ActionButton save = button("保存", (view, audience) -> saves.incrementAndGet());
        ActionButton second = button("第二操作", (view, audience) -> { });
        ActionButton cancel = button("取消", (view, audience) -> cancelled.incrementAndGet());
        for (DialogType layout : List.of(DialogType.confirmation(save, cancel),
                DialogType.multiAction(List.of(save, second)).exitAction(cancel).columns(3).build())) {
            Player player = player(UUID.randomUUID());
            Dialog original = new Dialog(base(), layout);
            Dialog guarded = backend.guarded(player.getUniqueId(), original);

            assertSame(original.base(), guarded.base());
            assertEquals(layout.kind(), guarded.type().kind());
            assertEquals(layout.columns(), guarded.type().columns());
            assertEquals(layout.actions().size(), guarded.type().actions().size());
            for (int index = 0; index < layout.actions().size(); index++) {
                assertButtonPreserved(layout.actions().get(index), guarded.type().actions().get(index));
            }
            assertButtonPreserved(cancel, guarded.type().exitAction());

            click(guarded.type().exitAction(), player);
            click(guarded.type().actions().getFirst(), player);
        }
        assertEquals(2, cancelled.get());
        assertEquals(0, saves.get());
    }

    @Test
    void businessCallbackFailureCannotBeReplayed() {
        SessionFormBackend backend = new SessionFormBackend(new RecordingBackend());
        Player player = player(UUID.randomUUID());
        AtomicInteger attempts = new AtomicInteger();
        IllegalStateException failure = new IllegalStateException("业务保存失败");
        Dialog guarded = backend.guarded(player.getUniqueId(), form(button("保存", (view, audience) -> {
            attempts.incrementAndGet();
            throw failure;
        })));

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> click(guarded.type().actions().getFirst(), player)));
        click(guarded.type().actions().getFirst(), player);

        assertEquals(1, attempts.get());
    }

    @Test
    void acceptedCallbackReceivesTheOriginalResponseAndAudience() {
        SessionFormBackend backend = new SessionFormBackend(new RecordingBackend());
        Player player = player(UUID.randomUUID());
        AtomicReference<DialogResponseView> response = new AtomicReference<>();
        AtomicReference<Audience> audience = new AtomicReference<>();
        Dialog guarded = backend.guarded(player.getUniqueId(), form(button("保存", (view, viewer) -> {
            response.set(view);
            audience.set(viewer);
        })));

        click(guarded.type().actions().getFirst(), player);

        assertSame(RESPONSE, response.get());
        assertSame(player, audience.get());
    }

    private static void assertButtonPreserved(ActionButton original, ActionButton guarded) {
        assertEquals(original.label(), guarded.label());
        assertEquals(original.tooltip(), guarded.tooltip());
        assertEquals(original.width(), guarded.width());
        assertSame(original.action().options(), guarded.action().options());
    }

    private static Dialog form(ActionButton action) {
        return new Dialog(base(), DialogType.multiAction(List.of(action)).build());
    }

    private static DialogBase base() {
        return DialogBase.builder(Component.text("表单标题")).canCloseWithEscape(false).pause(true)
                .body(List.of(DialogBody.plainMessage(Component.text("表单说明"))))
                .inputs(List.of(DialogInput.text("query", Component.text("搜索词")).initial("原搜索词").build()))
                .build();
    }

    private static ActionButton button(String label, BiConsumer<DialogResponseView, Audience> callback) {
        return ActionButton.create(Component.text(label), Component.text(label + "说明"), 177,
                DialogAction.customClick(callback,
                        ClickCallback.Options.builder().uses(5).lifetime(Duration.ofMinutes(3)).build()));
    }

    private static void click(ActionButton button, Player player) {
        button.action().callback().accept(RESPONSE, player);
    }

    private static Player player(UUID uuid) {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, arguments) -> {
                    if (method.getName().equals("getUniqueId")) return uuid;
                    throw new AssertionError("不应访问玩家的其他状态：" + method.getName());
                });
    }

    private static final class RecordingBackend implements FormBackend {
        private int closed;
        private int stopped;
        private RuntimeException closeFailure;
        private RuntimeException shutdownFailure;

        @Override public void show(CraftEngineRecipePlugin plugin, Player player, Dialog dialog) {
            throw new AssertionError("会话包装测试无需打开真实表单");
        }
        @Override public void close(Player player) {
            this.closed++;
            if (this.closeFailure != null) throw this.closeFailure;
        }
        @Override public void shutdown() {
            this.stopped++;
            if (this.shutdownFailure != null) throw this.shutdownFailure;
        }
    }
}
