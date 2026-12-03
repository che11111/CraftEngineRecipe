package dev.che1s.craftenginerecipe.compat;

import net.momirealms.craftengine.core.util.Key;
import org.junit.jupiter.api.Test;

import static dev.che1s.craftenginerecipe.compat.CraftEngineCompatibility.SelectorKind;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CraftEngineCompatibilityTest {
    @Test
    void readsItemAndTagSelectorsByPublicCapabilities() {
        var item = CraftEngineCompatibility.selector(new ItemSelector(Key.of("test:item")));
        var tag = CraftEngineCompatibility.selector(new TagSelector(Key.of("test:tag")));

        assertEquals(SelectorKind.ITEM, item.kind());
        assertEquals("test:item", item.displayText());
        assertEquals(SelectorKind.TAG, tag.kind());
        assertEquals("#test:tag", tag.displayText());
    }

    @Test
    void preservesUnknownFutureSelectorRepresentations() {
        var selector = CraftEngineCompatibility.selector(new FutureSelector("future:shape"));

        assertEquals(SelectorKind.UNKNOWN, selector.kind());
        assertEquals("future:shape", selector.displayText());
    }

    @Test
    void acceptsFutureSelectorReturnTypesWithTheSameCapability() {
        var selector = CraftEngineCompatibility.selector(new FutureItemSelector("future:item"));

        assertEquals(SelectorKind.ITEM, selector.kind());
        assertEquals("future:item", selector.displayText());
    }

    private record ItemSelector(Key id) {
    }

    private record TagSelector(Key tag) {
    }

    private record FutureSelector(String value) {
        @Override
        public String toString() {
            return this.value;
        }
    }

    private record FutureItemSelector(String id) {
    }
}
