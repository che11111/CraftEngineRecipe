package dev.che1s.craftenginerecipe.dialog;

import dev.che1s.craftenginerecipe.dialog.form.*;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class FormValuesTest {
    @Test
    void selectedDefaultsAndCyclicChoicesMatchTheNativeForm() {
        var name = Component.text("choice");
        FormValues values = new FormValues(List.of(
                DialogInput.singleOption("choice", name, List.of(
                        SingleOptionDialogInput.OptionEntry.create("one", name, false),
                        SingleOptionDialogInput.OptionEntry.create("two", name, true))).build(),
                DialogInput.bool("enabled", name).initial(true).build()));
        assertEquals("two", values.snapshot().getText("choice"));
        values.cycle("choice", 1);
        assertEquals("one", values.snapshot().getText("choice"));
        values.cycle("choice", -1);
        assertEquals("two", values.snapshot().getText("choice"));
        values.cycle("enabled", 1);
        assertEquals(Boolean.FALSE, values.snapshot().getBoolean("enabled"));
    }

    @Test
    void submittedResponsesStayImmutableAndTextLimitsAreEnforced() {
        FormValues values = new FormValues(List.of(
                DialogInput.text("text", Component.text("text")).initial("old").maxLength(4).build()));
        var captured = values.snapshot();
        assertFalse(values.text("text", "longer"));
        assertEquals("old", values.snapshot().getText("text"));
        assertTrue(values.text("text", "new"));
        assertEquals("old", captured.getText("text"));
        assertEquals("new", values.snapshot().getText("text"));
        assertNull(captured.getBoolean("text"));
    }

    @Test
    void duplicatedFieldIdsFailBeforeShowingAForm() {
        var field = DialogInput.text("text", Component.text("text")).build();
        assertThrows(IllegalArgumentException.class, () -> new FormValues(List.of(field, field)));
        assertThrows(IllegalArgumentException.class, () -> DialogBase.builder(Component.text("title"))
                .inputs(List.of(field, field)).build());
    }
}
