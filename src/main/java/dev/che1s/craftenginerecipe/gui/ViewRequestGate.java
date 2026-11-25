package dev.che1s.craftenginerecipe.gui;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 仅允许最新且尚未结束的异步视图请求发布结果。 */
final class ViewRequestGate<K> {
    private final Map<K, Object> requests = new ConcurrentHashMap<>();

    Object begin(K viewer) {
        Object request = new Object();
        this.requests.put(viewer, request);
        return request;
    }

    boolean complete(K viewer, Object request) {
        return this.requests.remove(viewer, request);
    }

    boolean isCurrent(K viewer, Object request) {
        return this.requests.get(viewer) == request;
    }

    void cancel(K viewer) {
        this.requests.remove(viewer);
    }

    void clear() {
        this.requests.clear();
    }
}
