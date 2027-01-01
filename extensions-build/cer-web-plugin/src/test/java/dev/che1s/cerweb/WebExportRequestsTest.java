package dev.che1s.cerweb;

import dev.che1s.craftenginerecipe.recipe.RecipeIndex.CatalogVersion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WebExportRequestsTest {
    private final WebExportRequests requests = new WebExportRequests();
    private final CatalogVersion before = new CatalogVersion(1, 0, 0, 0);
    private final CatalogVersion after = new CatalogVersion(2, 0, 0, 0);

    @Test void reloadCanForceExportWithNoCatalogChangeAndAutoExportOff() {
        assertTrue(requests.begin(before, true));
        requests.finish(false);
        long read = requests.readSettings(false);
        assertFalse(requests.begin(after, true));
        assertTrue(requests.finishSettings(read, true, true));
        assertTrue(requests.begin(before, false));
        requests.finish(false);
        assertFalse(requests.begin(before, true));
    }

    @Test void reloadAndPollingDuringExportProduceOneFollowUp() {
        assertTrue(requests.begin(before, true));
        long first = requests.readSettings(false);
        long second = requests.readSettings(false);
        assertFalse(requests.finishSettings(first, true, true));
        assertTrue(requests.finishSettings(second, true, true));
        assertFalse(requests.begin(after, true));
        requests.finish(false);
        assertTrue(requests.begin(after, true));
        requests.finish(false);
        assertFalse(requests.begin(after, true));
    }

    @Test void disabledHookLeavesAutomaticAndManualExportIndependent() {
        long read = requests.readSettings(false);
        assertFalse(requests.finishSettings(read, true, false));
        assertFalse(requests.begin(before, false));
        assertTrue(requests.begin(before, true));
        requests.finish(false);
        requests.readSettings(true);
        long laterReload = requests.readSettings(false);
        assertTrue(requests.finishSettings(laterReload, true, false));
        assertTrue(requests.begin(before, false));
    }

    @Test void failedConfigReadAndInterruptedCaptureCanRecover() {
        long invalid = requests.readSettings(true);
        assertFalse(requests.finishSettings(invalid, false, true));
        assertFalse(requests.begin(before, false));
        assertTrue(requests.begin(before, true));
        requests.finish(true);
        assertTrue(requests.begin(after, false));
        requests.finish(false);
        assertFalse(requests.begin(after, true));
    }
}
