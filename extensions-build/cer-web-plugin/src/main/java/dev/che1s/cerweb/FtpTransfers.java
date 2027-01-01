package dev.che1s.cerweb;

import org.apache.commons.net.ftp.FTPConnectionClosedException;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** 每个工作线程在连续操作间复用控制连接，重试时建立新会话。 */
final class FtpTransfers implements AutoCloseable {
    @FunctionalInterface
    interface Operation<T> {
        T execute(FtpSession session) throws IOException;
    }

    @FunctionalInterface
    interface Source {
        InputStream open() throws IOException;
    }

    private final FtpSettings settings;
    private final Consumer<String> log;
    private FtpSession session;

    FtpTransfers(FtpSettings settings, Consumer<String> log) {
        this.settings = settings;
        this.log = log;
    }

    /** 命令可能已经执行但回执丢失，因此这里的操作必须能够安全重试。 */
    <T> T run(String label, Operation<T> operation) throws IOException, InterruptedException {
        final int attempts = 5;
        for (int attempt = 1; ; attempt++) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            try {
                if (session == null) session = new FtpSession(settings);
                return operation.execute(session);
            } catch (IOException failure) {
                close();
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                if (attempt == attempts || !retryable(failure)) throw failure;
                long seconds = 1L << (attempt - 1);
                if (failure instanceof FtpSession.ReplyFailure reply && reply.code == 421) seconds *= 4;
                log.accept("FTP retry " + label + " (" + (attempt + 1) + "/" + attempts + ")");
                Thread.sleep(seconds * 1000 + ThreadLocalRandom.current().nextLong(500));
            }
        }
    }

    private static boolean retryable(IOException failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof FtpSession.ReplyFailure reply)
                return !reply.storageFull && reply.code >= 400 && reply.code < 500;
            if (cause instanceof SSLHandshakeException) return false;
            if (cause instanceof SocketTimeoutException || cause instanceof SocketException
                    || cause instanceof EOFException || cause instanceof FTPConnectionClosedException
                    || cause instanceof SSLException) return true;
        }
        return false;
    }

    /** 上传不可变文件，并修复目标路径上已有的不完整副本。 */
    void upload(String remote, long size, Source source) throws IOException, InterruptedException {
        String temporary = temporary(remote);
        try {
            run(remote, ftp -> {
                if (ftp.size(remote) == size) return null;
                if (ftp.size(temporary) != size) {
                    try (var stream = source.open()) {
                        ftp.put(temporary, stream);
                    }
                    if (ftp.size(temporary) != size) throw new EOFException("Incomplete FTP upload for " + remote);
                }
                ftp.commit(temporary, remote);
                return null;
            });
        } catch (IOException failure) {
            discardTemporary(temporary, failure);
            throw failure;
        }
    }

    void uploadText(String remote, String text) throws IOException, InterruptedException {
        int limit = Math.max(512 * 1024, text.getBytes(StandardCharsets.UTF_8).length);
        String current = run("read " + remote, ftp -> ftp.readText(remote, limit));
        if (!current.equals(text)) replaceText(remote, current, text, limit);
    }

    /** FTP 没有比较并交换操作，执行 RNTO 之前再次核对当前入口页。 */
    void replaceText(String remote, String expectedOld, String updated, int maxBytes)
            throws IOException, InterruptedException {
        byte[] content = updated.getBytes(StandardCharsets.UTF_8);
        if (content.length > maxBytes) throw new IOException("FTP text exceeds the size limit for " + remote);
        String temporary = temporary(remote);
        try {
            run("replace " + remote, ftp -> {
                String current = ftp.readText(remote, maxBytes);
                if (current.equals(updated)) return null;
                checkExpected(remote, expectedOld, current);
                ftp.put(temporary, new ByteArrayInputStream(content));
                if (!updated.equals(ftp.readText(temporary, maxBytes)))
                    throw new EOFException("Incomplete staged FTP text for " + remote);
                checkExpected(remote, expectedOld, ftp.readText(remote, maxBytes));
                ftp.commit(temporary, remote);
                return null;
            });
        } catch (IOException failure) {
            discardTemporary(temporary, failure);
            throw failure;
        }
    }

    private static void checkExpected(String remote, String expected, String actual) throws IOException {
        if (!expected.equals(actual)) throw new IOException("The remote FTP entry changed during publication: " + remote);
    }

    private static String temporary(String remote) {
        return remote.substring(0, remote.lastIndexOf('/') + 1) + "cer-upload-" + UUID.randomUUID() + ".tmp";
    }

    private void discardTemporary(String temporary, IOException failure) throws InterruptedException {
        try {
            run("discard temporary file", ftp -> {
                ftp.remove(temporary);
                return null;
            });
        } catch (IOException cleanup) {
            failure.addSuppressed(cleanup);
        }
    }

    static void uploadAll(FtpSettings settings, List<FtpSitePlan.Asset> files, Consumer<String> log, WebProgress progress)
            throws IOException, InterruptedException {
        if (files.isEmpty()) return;
        int workers = Math.min(settings.parallelism(), files.size());
        AtomicInteger next = new AtomicInteger();
        AtomicInteger finished = new AtomicInteger();
        try (var pool = Executors.newFixedThreadPool(workers, Thread.ofVirtual().name("CER FTP upload-", 0).factory())) {
            var done = new ExecutorCompletionService<Void>(pool);
            for (int w = 0; w < workers; w++) done.submit(() -> {
                try (var transfers = new FtpTransfers(settings, log)) {
                    int i;
                    while ((i = next.getAndIncrement()) < files.size()) {
                        var file = files.get(i);
                        transfers.upload(file.path(), file.size(), file::open);
                        int count;
                        synchronized (finished) {
                            count = finished.incrementAndGet();
                            progress.update("web-upload", count, files.size());
                        }
                        if (count % 250 == 0) log.accept("FTP files " + count + "/" + files.size());
                    }
                }
                return null;
            });
            try {
                for (int w = 0; w < workers; w++) done.take().get();
            } catch (ExecutionException ex) {
                if (ex.getCause() instanceof IOException io) throw io;
                if (ex.getCause() instanceof InterruptedException interrupted) throw interrupted;
                throw new IOException("FTP upload worker failed", ex.getCause());
            } finally {
                pool.shutdownNow();
            }
        }
    }

    @Override
    public void close() {
        if (session != null) session.close();
        session = null;
    }
}
