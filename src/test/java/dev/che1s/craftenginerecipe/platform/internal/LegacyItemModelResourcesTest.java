package dev.che1s.craftenginerecipe.platform.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;

class LegacyItemModelResourcesTest {
    @TempDir Path subpacks;

    @Test
    void resolvesTheActualDeclaredIdWithoutInventingCustomModelNumbers() throws Exception {
        Path file = this.subpacks.resolve("cer_test/configuration/items.yml");
        Files.createDirectories(file.getParent());
        String source = """
                items:
                  cer_test:previous:
                    material: paper
                    model:
                      type: minecraft:model
                      path: cer_test:item/previous
                  cer_test:with.dot:
                    material: paper
                    model:
                      path: cer_test:item/with.dot
                """;
        Files.writeString(file, source);
        assertEquals(Map.of(
                "cer_test:previous", "cer_test:previous",
                "cer_test:item/previous", "cer_test:previous",
                "cer_test:with.dot", "cer_test:with.dot",
                "cer_test:item/with.dot", "cer_test:with.dot",
                "minecraft:air", DefaultItemModelSupport.BLANK_ITEM), LegacyItemModelResources.aliases(this.subpacks));
        assertEquals(source, Files.readString(file));
    }

    @Test
    void anInvalidPublicationDoesNotSilentlyDiscardTheModelMapping() throws Exception {
        Path file = this.subpacks.resolve("cer_test/configuration/items.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "items: [invalid\n");
        assertThrows(java.io.IOException.class, () -> LegacyItemModelResources.aliases(this.subpacks));
    }

    @Test
    void preparingAnUnpublishedBundleCannotChangeTheActiveModelSnapshot() throws Exception {
        AtomicReference<Map<String, String>> published = new AtomicReference<>(Map.of("active:model", "active:item"));
        var resources = new LegacyItemModelResources(published::set);
        Path file = this.subpacks.resolve("cer_test/configuration/items.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "items:\n  cer_test:item:\n    model:\n      path: cer_test:model\n");

        var prepared = resources.prepare(this.subpacks);
        assertEquals(Map.of("active:model", "active:item"), published.get());
        Files.writeString(file, "items: [invalid\n");
        assertThrows(java.io.IOException.class, () -> resources.prepare(this.subpacks));
        assertEquals(Map.of("active:model", "active:item"), published.get());

        resources.publish(prepared);
        assertEquals("cer_test:item", published.get().get("cer_test:model"));
        assertThrows(UnsupportedOperationException.class, () -> published.get().put("other", "item"));
    }

    @Test
    void nativeModelsDoNotRequireLegacyPacksOrInterpretLegacyConfiguration() throws Exception {
        Path file = this.subpacks.resolve("cer_test/configuration/items.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "items: [invalid\n");
        var nativeResources = new NativeItemModelResources();
        assertEquals(List.of("cer_api_gui"), nativeResources.requiredCorePacks(List.of("cer_api_gui")));
        assertEquals(Map.of(), nativeResources.prepare(this.subpacks).aliases());
        assertFalse(nativeResources.requiredCorePacks(List.of()).contains(LegacyItemModelResources.PACK_DIRECTORY));
        var legacyResources = new LegacyItemModelResources(ignored -> { });
        assertEquals(List.of("cer_api_gui", LegacyItemModelResources.PACK_DIRECTORY),
                legacyResources.requiredCorePacks(List.of("cer_api_gui")));
        assertEquals(List.of(LegacyItemModelResources.PACK_DIRECTORY),
                legacyResources.requiredCorePacks(List.of(LegacyItemModelResources.PACK_DIRECTORY)));
    }

}
