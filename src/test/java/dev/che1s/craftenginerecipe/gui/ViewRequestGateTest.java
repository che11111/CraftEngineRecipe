package dev.che1s.craftenginerecipe.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ViewRequestGateTest {
    @Test
    void slowOldResultCannotPublishOverTheNewRequest() {
        ViewRequestGate<String> requests = new ViewRequestGate<>();
        Object old = requests.begin("viewer");
        Object current = requests.begin("viewer");

        assertFalse(requests.isCurrent("viewer", old));
        assertFalse(requests.complete("viewer", old));
        assertTrue(requests.isCurrent("viewer", current));
        assertTrue(requests.complete("viewer", current));
        assertFalse(requests.complete("viewer", current));
    }

    @Test
    void leavingOrReloadingPreventsPendingResultsFromReopeningTheMenu() {
        ViewRequestGate<String> requests = new ViewRequestGate<>();
        Object leaving = requests.begin("leaving");
        Object reloading = requests.begin("reloading");
        requests.cancel("leaving");
        requests.clear();

        assertFalse(requests.complete("leaving", leaving));
        assertFalse(requests.complete("reloading", reloading));
    }
}
