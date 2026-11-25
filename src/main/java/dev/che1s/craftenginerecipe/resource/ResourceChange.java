package dev.che1s.craftenginerecipe.resource;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** 即使已调度的后续任务被取消，也会终结管理请求。 */
final class ResourceChange {
    private final AtomicBoolean completed = new AtomicBoolean();
    private final Runnable release;
    private final Consumer<Boolean> completion;

    ResourceChange(Runnable release, Consumer<Boolean> completion) {
        this.release = release;
        this.completion = completion;
    }

    boolean completed() {
        return this.completed.get();
    }

    void complete(boolean success) {
        if (!this.completed.compareAndSet(false, true)) return;
        this.release.run();
        this.completion.accept(success);
    }
}
