package dev.che1s.craftenginerecipe.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 在玩家线程和配置锁之外，按顺序序列化导航快照并写入磁盘。 */
public final class NavigationPersistence implements AutoCloseable {
    private final Logger logger;
    private final Executor executor;
    private final ExecutorService ownedExecutor;
    private CompletableFuture<Void> tail = CompletableFuture.completedFuture(null);
    private boolean closed;

    public NavigationPersistence(Logger logger) {
        this.logger = logger;
        this.ownedExecutor = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "CraftEngineRecipe-Navigation-Data");
            thread.setDaemon(true);
            return thread;
        });
        this.executor = this.ownedExecutor;
    }

    public NavigationPersistence(Logger logger, Executor executor) {
        this.logger = logger;
        this.executor = executor;
        this.ownedExecutor = null;
    }

    public static NavigationPersistence direct(Logger logger) {
        return new NavigationPersistence(logger, Runnable::run);
    }

    public synchronized CompletableFuture<Void> write(Path target, Supplier<YamlConfiguration> snapshot) {
        return this.enqueue(target, false, ignored -> snapshot.get());
    }

    synchronized CompletableFuture<Void> update(Path target, UnaryOperator<YamlConfiguration> edit) {
        return this.enqueue(target, true, edit);
    }

    private CompletableFuture<Void> enqueue(Path target, boolean loadCurrent, UnaryOperator<YamlConfiguration> edit) {
        if (this.closed) return CompletableFuture.failedFuture(new IllegalStateException("Navigation persistence is closed"));
        CompletableFuture<Void> result = this.tail.handle((ignored, error) -> null).thenRunAsync(() -> {
            try {
                writeYaml(edit.apply(loadCurrent ? readYaml(target) : null), target);
            } catch (IOException | InvalidConfigurationException | RuntimeException error) {
                this.logger.log(Level.SEVERE, "Cannot save navigation configuration " + target, error);
                throw new CompletionException(error);
            }
        }, this.executor);
        this.tail = result;
        return result;
    }

    /** 等待此前接受的所有写入；单次写入失败会记录日志并返回给调用方。 */
    public synchronized CompletableFuture<Void> flushAsync() {
        return this.tail.handle((ignored, error) -> null);
    }

    @Override
    public void close() {
        synchronized (this) {
            this.closed = true;
        }
        if (this.ownedExecutor == null) return;
        // 写入任务按链式执行；队列排空前仍需接受这些已注册的后续任务。
        try {
            this.flushAsync().get(5, TimeUnit.SECONDS);
        } catch (Exception error) {
            this.logger.log(Level.SEVERE, "Navigation configuration writes did not finish before shutdown", error);
            if (error instanceof InterruptedException) Thread.currentThread().interrupt();
        } finally {
            // 若慢速磁盘导致等待超时，守护工作线程仍会继续执行已接受的写入，
            // 并在最后一个后续任务完成后关闭，避免拒绝已经排队的写入。
            this.flushAsync().whenComplete((ignored, error) -> this.ownedExecutor.shutdown());
        }
    }

    static YamlConfiguration readYaml(Path target) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        if (Files.isRegularFile(target)) yaml.load(target.toFile());
        return yaml;
    }

    static void writeYaml(YamlConfiguration yaml, Path target) throws IOException {
        Path parent = target.toAbsolutePath().getParent();
        Files.createDirectories(parent);
        if (Files.isRegularFile(target)) {
            Files.copy(target, target.resolveSibling(target.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
        }
        Path temporary = Files.createTempFile(parent, target.getFileName().toString(), ".tmp");
        try {
            yaml.save(temporary.toFile());
            try {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
