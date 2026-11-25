package dev.che1s.craftenginerecipe.dialog;

import dev.che1s.craftenginerecipe.dialog.form.BooleanDialogInput;
import dev.che1s.craftenginerecipe.dialog.form.DialogInput;
import dev.che1s.craftenginerecipe.dialog.form.DialogResponseView;
import dev.che1s.craftenginerecipe.dialog.form.SingleOptionDialogInput;
import dev.che1s.craftenginerecipe.dialog.form.TextDialogInput;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 回归输入校验失败后整页草稿被配置初值覆盖的问题。 */
class ConfigEditorDraftTest {
    @Test
    void invalidNumberKeepsItsOriginalTextAndAllOtherEditsAcrossRepeatedAttempts() {
        List<DialogInput> inputs = dataInputs("20", "30", true);
        Map<String, Object> response = new LinkedHashMap<>(Map.of(
                "poll", "201", "rotate", " 60 ", "auto", false));
        ConfigEditorDraft draft = ConfigEditorDraft.capture(inputs, response(response));

        List<ConfigEditorDraft.ValidationError> errors = draft.errors(inputs,
                Map.of("poll", new ConfigEditorDraft.NumberRange(10, 200),
                        "rotate", new ConfigEditorDraft.NumberRange(5, 200)), Set.of(), Set.of());
        assertEquals(List.of(new ConfigEditorDraft.ValidationError("poll", 10, 200)), errors);
        response.put("poll", "80");
        response.put("auto", true);

        List<DialogInput> reopened = draft.restore(dataInputs("80", "90", true));
        assertEquals("201", ((TextDialogInput) reopened.get(0)).initial());
        assertEquals(" 60 ", ((TextDialogInput) reopened.get(1)).initial());
        assertFalse(((BooleanDialogInput) reopened.get(2)).initial());
        assertEquals("201", draft.getText("poll"));

        ConfigEditorDraft corrected = ConfigEditorDraft.capture(reopened,
                response(Map.of("poll", "40", "rotate", " 60 ", "auto", false)));
        assertTrue(corrected.errors(reopened,
                Map.of("poll", new ConfigEditorDraft.NumberRange(10, 200),
                        "rotate", new ConfigEditorDraft.NumberRange(5, 200)), Set.of(), Set.of()).isEmpty());
        assertFalse(corrected.getBoolean("auto"));
        assertEquals(" 60 ", corrected.getText("rotate"));
    }

    @Test
    void allInvalidNumericFieldsReportTheirOwnInclusiveRanges() {
        List<DialogInput> inputs = List.of(text("poll", "20", 4), text("rotate", "30", 4),
                text("length", "32", 4), text("results", "200", 4));
        Map<String, ConfigEditorDraft.NumberRange> ranges = Map.of(
                "poll", new ConfigEditorDraft.NumberRange(10, 200),
                "rotate", new ConfigEditorDraft.NumberRange(5, 200),
                "length", new ConfigEditorDraft.NumberRange(1, 64),
                "results", new ConfigEditorDraft.NumberRange(1, 1000));
        ConfigEditorDraft draft = ConfigEditorDraft.capture(inputs,
                response(Map.of("poll", "9", "rotate", "x", "length", "65", "results", "0")));

        assertEquals(List.of(
                new ConfigEditorDraft.ValidationError("poll", 10, 200),
                new ConfigEditorDraft.ValidationError("rotate", 5, 200),
                new ConfigEditorDraft.ValidationError("length", 1, 64),
                new ConfigEditorDraft.ValidationError("results", 1, 1000)),
                draft.errors(inputs, ranges, Set.of(), Set.of()));
    }

    @Test
    void generalSettingsKeepTheSelectedPageAndEveryBoolean() {
        List<DialogInput> inputs = List.of(options("namespaces"),
                bool("personalization", true), bool("remember", true),
                bool("hotkey", false), bool("updates", true));
        ConfigEditorDraft draft = ConfigEditorDraft.capture(inputs,
                response(Map.of("landing", "workstations", "personalization", false,
                        "remember", false, "hotkey", true, "updates", false)));

        assertTrue(draft.errors(inputs, Map.of(), Set.of(), Set.of()).isEmpty());
        List<DialogInput> restored = draft.restore(inputs);
        SingleOptionDialogInput landing = (SingleOptionDialogInput) restored.getFirst();
        assertTrue(landing.entries().get(1).initial());
        assertFalse(landing.entries().getFirst().initial());
        assertFalse(((BooleanDialogInput) restored.get(1)).initial());
        assertFalse(((BooleanDialogInput) restored.get(2)).initial());
        assertTrue(((BooleanDialogInput) restored.get(3)).initial());
        assertFalse(((BooleanDialogInput) restored.get(4)).initial());
    }

    @Test
    void bookValidationRetainsUnicodeTextMultilineLoreAndItsControlMetadata() {
        TextDialogInput name = DialogInput.text("name", Component.text("配方书名称"))
                .width(270).labelVisible(false).maxLength(256).initial("原名称").build();
        TextDialogInput lore = DialogInput.text("lore", Component.text("说明"))
                .width(320).maxLength(4096).initial("原说明")
                .multiline(TextDialogInput.MultilineOptions.create(10, 160)).build();
        List<DialogInput> inputs = List.of(bool("enabled", true), bool("crafting", true), name, lore);
        String editedLore = "<#79CFC9>保留中文与 {left}\r\n第二行 {right}\n";
        ConfigEditorDraft draft = ConfigEditorDraft.capture(inputs,
                response(Map.of("enabled", false, "crafting", false, "name", "  ", "lore", editedLore)));

        assertEquals(List.of(ConfigEditorDraft.ValidationError.required("name")),
                draft.errors(inputs, Map.of(), Set.of("name"), Set.of("lore")));
        List<DialogInput> restored = draft.restore(inputs);
        assertFalse(((BooleanDialogInput) restored.getFirst()).initial());
        assertFalse(((BooleanDialogInput) restored.get(1)).initial());
        TextDialogInput restoredName = (TextDialogInput) restored.get(2);
        assertEquals("  ", restoredName.initial());
        assertEquals(name.width(), restoredName.width());
        assertEquals(name.labelVisible(), restoredName.labelVisible());
        assertEquals(name.maxLength(), restoredName.maxLength());
        assertSame(name.label(), restoredName.label());
        TextDialogInput restoredLore = (TextDialogInput) restored.get(3);
        assertEquals(editedLore, restoredLore.initial());
        assertEquals(lore.multiline(), restoredLore.multiline());
        assertEquals(editedLore, draft.getText("lore"));
    }

    @Test
    void omittedFieldsAreRejectedButReopenWithThePreviousFormValue() {
        List<DialogInput> inputs = dataInputs("41", "61", false);
        ConfigEditorDraft draft = ConfigEditorDraft.capture(inputs,
                response(Map.of("poll", "xyz", "rotate", "60")));

        assertNull(draft.getBoolean("auto"));
        assertEquals(List.of(ConfigEditorDraft.ValidationError.required("auto")),
                draft.errors(inputs, Map.of(), Set.of(), Set.of()));
        List<DialogInput> restored = draft.restore(dataInputs("20", "30", true));
        assertEquals("xyz", ((TextDialogInput) restored.getFirst()).initial());
        assertFalse(((BooleanDialogInput) restored.get(2)).initial());
    }

    @Test
    void unknownOptionIsRejectedAndKeepsThePreviousValidSelection() {
        List<DialogInput> inputs = List.of(options("workstations"));
        ConfigEditorDraft draft = ConfigEditorDraft.capture(inputs, response(Map.of("landing", "forged")));

        assertEquals(List.of(ConfigEditorDraft.ValidationError.required("landing")),
                draft.errors(inputs, Map.of(), Set.of(), Set.of()));
        SingleOptionDialogInput restored = (SingleOptionDialogInput) draft.restore(
                List.of(options("namespaces"))).getFirst();
        assertTrue(restored.entries().get(1).initial());
        assertFalse(restored.entries().getFirst().initial());
    }

    private static List<DialogInput> dataInputs(String poll, String rotate, boolean autoReload) {
        return List.of(text("poll", poll, 4), text("rotate", rotate, 4), bool("auto", autoReload));
    }

    private static TextDialogInput text(String key, String initial, int maximum) {
        return DialogInput.text(key, Component.text(key)).initial(initial).maxLength(maximum).build();
    }

    private static BooleanDialogInput bool(String key, boolean initial) {
        return DialogInput.bool(key, Component.text(key)).initial(initial).onTrue("开启").onFalse("关闭").build();
    }

    private static SingleOptionDialogInput options(String selected) {
        return DialogInput.singleOption("landing", Component.text("主页"), List.of(
                SingleOptionDialogInput.OptionEntry.create("namespaces", Component.text("分类"), selected.equals("namespaces")),
                SingleOptionDialogInput.OptionEntry.create("workstations", Component.text("合成器"), selected.equals("workstations"))))
                .width(270).labelVisible(false).build();
    }

    private static DialogResponseView response(Map<String, ?> values) {
        return new DialogResponseView() {
            @Override public String getText(String key) {
                return values.get(key) instanceof String value ? value : null;
            }
            @Override public Boolean getBoolean(String key) {
                return values.get(key) instanceof Boolean value ? value : null;
            }
        };
    }
}
