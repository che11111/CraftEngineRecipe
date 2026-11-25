package dev.che1s.craftenginerecipe.integration.extension;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;
import java.util.jar.JarFile;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * 安装核心 JAR 中内嵌的小型来源扩展。
 *
 * <p>extensions 目录本身就是首次运行标记；只要目录已存在，
 * 即使目录为空也跳过安装。使用同级临时目录暂存内容，
 * 避免内嵌资源缺失时留下不完整的扩展目录。</p>
 */
public final class BuiltInExtensionInstaller {
    static final String RESOURCE_DIRECTORY = "META-INF/cer-embedded-extensions/";
    static final String INDEX_RESOURCE = RESOURCE_DIRECTORY + "index.txt";

    private BuiltInExtensionInstaller() {
    }

    /**
     * 仅在扩展目录尚不存在时创建目录并填入扩展文件。
     *
     * @return 本次调用创建目录并安装内嵌扩展时返回 true
     */
    public static boolean installOnFirstRun(
            Path dataFolder,
            Function<String, InputStream> resources,
            Logger logger) {
        Path extensions = dataFolder.resolve(ExtensionManager.DIRECTORY_NAME);
        if (Files.exists(extensions, LinkOption.NOFOLLOW_LINKS)) return false;

        Path staging = null;
        try {
            Files.createDirectories(dataFolder);
            staging = Files.createTempDirectory(dataFolder, ".extensions-bootstrap-");
            List<String> embeddedExtensions = readIndex(resources);
            for (String fileName : embeddedExtensions) {
                String resourceName = RESOURCE_DIRECTORY + fileName;
                try (InputStream input = resources.apply(resourceName)) {
                    if (input == null) {
                        throw new IOException("Missing embedded extension resource " + resourceName);
                    }
                    Path target = staging.resolve(fileName);
                    Files.copy(input, target);
                    validateJar(target, fileName);
                }
            }
            moveIntoPlace(staging, extensions);
            staging = null;
            logger.info("Created " + extensions + " and installed "
                    + embeddedExtensions.size() + " bundled CraftEngineRecipe extension(s)");
            return true;
        } catch (FileAlreadyExistsException ignored) {
            // 其他初始化流程已先创建目录；该目录继续作为首次运行标记。
            return false;
        } catch (IOException | RuntimeException error) {
            logger.warning("Cannot install bundled CraftEngineRecipe extensions into "
                    + extensions + ": " + error.getMessage());
            return false;
        } finally {
            if (staging != null) deleteRecursively(staging);
        }
    }

    private static List<String> readIndex(Function<String, InputStream> resources) throws IOException {
        try (InputStream input = resources.apply(INDEX_RESOURCE)) {
            if (input == null) {
                throw new IOException("Missing embedded extension index " + INDEX_RESOURCE);
            }
            LinkedHashSet<String> files = new LinkedHashSet<>();
            try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8);
                 var lines = new java.io.BufferedReader(reader).lines()) {
                lines.map(String::trim)
                        .filter(line -> !line.isEmpty())
                        .forEach(line -> {
                            if (!line.matches("[A-Za-z0-9._-]+\\.jar")) {
                                throw new IllegalArgumentException(
                                        "Invalid embedded extension filename: " + line);
                            }
                            files.add(line);
                        });
            }
            if (files.isEmpty()) {
                throw new IOException("Embedded extension index is empty");
            }
            return List.copyOf(files);
        }
    }

    private static void validateJar(Path path, String fileName) throws IOException {
        try (JarFile jar = new JarFile(path.toFile(), false)) {
            if (jar.getManifest() == null) {
                throw new IOException("Bundled extension has no manifest: " + fileName);
            }
        }
    }

    private static void moveIntoPlace(Path staging, Path extensions) throws IOException {
        try {
            Files.move(staging, extensions, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(staging, extensions);
        }
    }

    private static void deleteRecursively(Path root) {
        try (Stream<Path> paths = Files.walk(root)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // 尽力清理本次调用专用的暂存目录。
                }
            });
        } catch (IOException ignored) {
            // 尽力清理暂存路径；该路径不会用作正式扩展目录。
        }
    }
}
