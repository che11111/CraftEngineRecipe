package dev.che1s.cerweb;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** 管理网页配置、静态文件和资源缓存的根目录。 */
final class WebDataDirectory {
    static final String NAME = "cer_web_plugin";

    private WebDataDirectory() {}

    static Path open(Path extdata) throws IOException {
        return Files.createDirectories(extdata.resolve(NAME));
    }

    static Path resolveAsset(Path base, String configured) {
        return base.resolve(configured).normalize();
    }
}
