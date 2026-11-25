package dev.che1s.craftenginerecipe.platform;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** 资源发布时捕获模型映射，正式目录发布成功后再切换运行时快照。 */
public interface ModelResources {
    record Prepared(Map<String, String> aliases) {
        public Prepared { aliases = Map.copyOf(aliases); }
    }

    List<String> requiredCorePacks(List<String> base);

    Prepared prepare(Path stagedSubpacks) throws IOException;

    void publish(Prepared prepared);
}
