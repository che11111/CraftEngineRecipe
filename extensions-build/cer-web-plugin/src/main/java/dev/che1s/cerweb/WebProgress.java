package dev.che1s.cerweb;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.gui.AdminProgress;

/** Workers may finish after CERWeb is disabled. Only the first terminal event wins. */
final class WebProgress {
    static final WebProgress NONE = new WebProgress(null);
    private AdminProgress.Job job;

    private WebProgress(AdminProgress.Job job) { this.job = job; }

    static WebProgress begin(CraftEngineRecipePlugin core, String kind, String phase) {
        // Older core releases can still export without the web progress vocabulary.
        if (core.lang().textOr("progress." + kind, "").isEmpty()) return NONE;
        return new WebProgress(core.progress().begin(kind, phase));
    }

    synchronized void update(String phase, int completed, int total) {
        if (job != null) job.update(phase, completed, total);
    }

    synchronized void finish(boolean success) {
        if (job != null) {
            job.finish(success);
            job = null;
        }
    }
}
