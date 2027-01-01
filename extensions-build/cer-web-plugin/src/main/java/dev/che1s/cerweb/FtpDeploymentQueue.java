package dev.che1s.cerweb;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/** 独立于导出流程和 Paper 调度器，在后台发布不可变的本地快照。 */
final class FtpDeploymentQueue implements AutoCloseable {
    private record Job(Path site, FtpSitePlan plan, FtpSettings settings, WebProgress progress) { }

    private final Logger log;
    private Job pending;
    private Thread worker;
    private boolean closed;

    FtpDeploymentQueue(Logger log) { this.log = log; }

    void submit(Path site, FtpSettings settings, WebProgress progress) throws IOException {
        // 导出时会整体替换站点目录。硬链接保留上传所需的原文件，
        // 即使后续导出已经清理先前的本地版本，也可以继续读取。
        Path copy = Files.createTempDirectory(site.getParent(), ".ftp-site-");
        Job job = null;
        try (var walk = Files.walk(site)) {
            for (var path : (Iterable<Path>) walk::iterator) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Snapshot cancelled");
                if (site.relativize(path).equals(Path.of("data", "graph-icons.js"))) continue;
                Path target = copy.resolve(site.relativize(path));
                if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
                    Files.createDirectories(target);
                } else if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                    try {
                        Files.createLink(target, path);
                    } catch (IOException | UnsupportedOperationException ex) {
                        Files.copy(path, target);
                    }
                }
            }
            // 清单和内容哈希只计算一次；重试上传时复用同一不可变计划。
            job = new Job(copy, FtpSitePlan.build(copy), settings, progress);
        } catch (IOException | RuntimeException ex) {
            discard(job);
            throw ex;
        }
        progress.update("web-queued", 0, 0);
        Job superseded;
        synchronized (this) {
            if (closed) superseded = job;
            else {
                superseded = pending;
                pending = job;
                if (worker == null) worker = Thread.ofVirtual().name("CER FTP deployment").start(this::drain);
            }
        }
        discard(superseded);
    }

    private void drain() {
        while (true) {
            Job job;
            synchronized (this) {
                job = pending;
                pending = null;
                if (job == null) {
                    worker = null;
                    return;
                }
            }
            try {
                publish(job);
            } finally {
                discard(job);
            }
        }
    }

    private synchronized boolean superseded() {
        return closed || pending != null || Thread.currentThread().isInterrupted();
    }

    private void publish(Job job) {
        for (int attempt = 1; attempt <= 3 && !Thread.currentThread().isInterrupted(); attempt++) {
            try {
                boolean published = FtpSitePublisher.publish(
                        job.plan(), job.settings(), log::info, this::superseded, job.progress());
                job.progress().finish(published);
                return;
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ex) {
                if (superseded()) return;
                String reason = Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())
                        .replace(job.settings().password(), "…").replace(job.settings().username(), "…")
                        .replaceAll("[\\r\\n]", " ");
                log.warning("FTP publication failed (" + attempt + "/3): " + reason);
                if (attempt == 3) return;
                job.progress().update("web-retry", 0, 0);
                try {
                    TimeUnit.SECONDS.sleep(5L * attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private void discard(Job job) {
        if (job == null) return;
        job.progress().finish(false);
        try {
            StaticSite.delete(job.site());
        } catch (IOException ex) {
            log.warning("Could not remove local FTP snapshot " + job.site().getFileName());
        }
    }

    @Override
    public void close() {
        Job cancelled;
        synchronized (this) {
            closed = true;
            cancelled = pending;
            pending = null;
            if (worker != null) worker.interrupt();
        }
        discard(cancelled);
    }
}
