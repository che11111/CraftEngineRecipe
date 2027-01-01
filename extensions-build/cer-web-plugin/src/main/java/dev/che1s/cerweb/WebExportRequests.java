package dev.che1s.cerweb;

import dev.che1s.craftenginerecipe.recipe.RecipeIndex.CatalogVersion;

/** 状态切换在全局调度器上执行。构建期间收到多个请求时只追加一次构建。 */
final class WebExportRequests {
    private CatalogVersion attempted;
    private long settingsRequest;
    private boolean reading;
    private boolean manual;
    private boolean requested;
    private boolean running;

    long readSettings(boolean fromCommand) {
        manual |= fromCommand;
        reading = true;
        return ++settingsRequest;
    }

    boolean finishSettings(long request, boolean valid, boolean followReload) {
        if (request != settingsRequest) return false;
        reading = false;
        boolean apply = valid && (manual || followReload);
        requested |= apply;
        manual = false;
        return apply;
    }

    boolean begin(CatalogVersion version, boolean automatic) {
        if (reading || running || !(requested || automatic && !version.equals(attempted))) return false;
        running = true;
        requested = false;
        attempted = version;
        return true;
    }

    void finish(boolean retry) {
        running = false;
        requested |= retry;
    }
}
