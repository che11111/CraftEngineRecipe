package dev.che1s.craftenginerecipe.api.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.Objects;

/** 请求的 CER 重载成功完成后，在全局调度器上触发。 */
public final class CerReloadCompleteEvent extends Event {
    public enum Scope { ALL, CONFIG, RECIPE }

    private static final HandlerList HANDLERS = new HandlerList();
    private final Scope scope;

    public CerReloadCompleteEvent(Scope scope) {
        this.scope = Objects.requireNonNull(scope);
    }

    public Scope getScope() { return scope; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
