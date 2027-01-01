package dev.che1s.craftenginerecipe.integration.pylon;

import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PylonProcessDetailsTest {
    @Test
    void hydraulicFracturingUsesTheConfiguredSandAmount() {
        var settings = new YamlConfiguration();
        settings.set("ticks-to-create-fracture", 7200);
        settings.set("machine-ticks-per-sand", 10);
        settings.set("tick-interval", 5);
        assertEquals(144, PylonProcessDetails.fractureSandAmount(settings));
        settings.set("ticks-to-create-fracture", 1500);
        assertEquals(30, PylonProcessDetails.fractureSandAmount(settings));
        settings.set("machine-ticks-per-sand", 0);
        assertEquals(1, PylonProcessDetails.fractureSandAmount(settings));
    }

    @Test
    void missingRebarSettingsStillAllowRecipeImport() {
        assertEquals(1, PylonProcessDetails.fractureSandAmount(this));
        var notes = PylonProcessDetails.describe("condensation_separator", this, SourceText.fallbacks(), true);
        assertTrue(notes.stream().anyMatch(note -> note.contains("steam") && note.contains("coolant")));
        assertTrue(notes.stream().anyMatch(note -> note.contains("mB")));
    }
}
