package dev.che1s.craftenginerecipe.platform.internal;

import dev.che1s.craftenginerecipe.platform.ModelResources;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** 原生模型字段直接使用资源路径，不需要载体别名或附加资源包。 */
final class NativeItemModelResources implements ModelResources {
    @Override
    public List<String> requiredCorePacks(List<String> base) {
        return List.copyOf(base);
    }

    @Override
    public Prepared prepare(Path stagedSubpacks) {
        return new Prepared(Map.of());
    }

    @Override
    public void publish(Prepared prepared) { }
}
