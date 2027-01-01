package dev.che1s.cerweb;

import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.apache.commons.net.ftp.FTPReply;
import org.apache.commons.net.ftp.FTPSClient;

import javax.net.ssl.SSLContext;
import java.io.*;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;

/** 使用被动模式和二进制传输的 FTP 连接，工作目录为配置的部署目录。 */
final class FtpSession implements AutoCloseable {
    private final FTPClient client;
    private String root;

    FtpSession(FtpSettings settings) throws IOException {
        if (settings.tls()) {
            try {
                var tls = new FTPSClient(false, settings.certificateSha256().isEmpty()
                        ? SSLContext.getDefault() : PinnedFtps.context(settings.certificateSha256()));
                tls.setEndpointCheckingEnabled(settings.certificateSha256().isEmpty());
                client = tls;
            } catch (GeneralSecurityException ex) {
                throw new IOException("Could not initialize the default TLS context", ex);
            }
        } else client = new FTPClient();

        client.setControlEncoding(StandardCharsets.UTF_8.name());
        client.setConnectTimeout(15_000);
        client.setDefaultTimeout(30_000);
        client.setDataTimeout(Duration.ofSeconds(60));
        client.setBufferSize(128 * 1024);
        try {
            client.connect(settings.host(), settings.port());
            require(FTPReply.isPositiveCompletion(client.getReplyCode()), "connect");
            require(client.login(settings.username(), settings.password()), "login");
            if (client instanceof FTPSClient tls) {
                tls.execPBSZ(0);
                tls.execPROT("P");
            }
            client.enterLocalPassiveMode();
            require(client.setFileType(FTP.BINARY_FILE_TYPE), "set transfer mode");
            require(client.changeWorkingDirectory(settings.directory()), "open website directory");
            root = client.printWorkingDirectory();
            require(root != null, "read working directory");
        } catch (IOException | RuntimeException ex) {
            close();
            throw ex;
        }
    }

    private void require(boolean ok, String action) throws IOException {
        if (!ok) {
            int code = client.getReplyCode();
            String response = String.valueOf(client.getReplyString()).toLowerCase(Locale.ROOT);
            boolean storageFull = response.contains("quota") || response.contains("no space left")
                    || response.contains("disk full") || response.contains("insufficient storage");
            throw new ReplyFailure(action, code, storageFull);
        }
    }

    static final class ReplyFailure extends IOException {
        final int code;
        final boolean storageFull;

        ReplyFailure(String action, int code, boolean storageFull) {
            super("FTP " + action + " failed (reply " + code + (storageFull ? ", server reports insufficient space" : "") + ")");
            this.code = code;
            this.storageFull = storageFull;
        }
    }

    void mkdir(String path) throws IOException {
        if (client.makeDirectory(path)) return;
        require(!FTPReply.isNegativeTransient(client.getReplyCode()), "create " + path);
        require(client.changeWorkingDirectory(path), "open " + path);
        require(client.changeWorkingDirectory(root), "return to website directory");
    }

    FTPFile[] entries(String path) throws IOException {
        FTPFile[] files;
        try {
            files = client.hasFeature("MLST") ? client.mlistDir(path) : client.listFiles(path);
        } catch (SocketTimeoutException ex) {
            throw new IOException("FTP login succeeded but the passive directory listing timed out. "
                    + "Check connectivity to the server's configured passive data ports.", ex);
        }
        require(FTPReply.isPositiveCompletion(client.getReplyCode()), "list " + path);
        return files;
    }

    Map<String, Long> sizes(String path) throws IOException {
        Map<String, Long> result = new HashMap<>();
        for (FTPFile file : entries(path)) if (file.isFile()) result.put(file.getName(), file.getSize());
        return result;
    }

    long size(String path) throws IOException {
        String size = client.getSize(path);
        if (size != null) {
            try {
                long bytes = Long.parseLong(size.trim());
                if (bytes >= 0) return bytes;
            } catch (NumberFormatException ignored) {}
            throw new IOException("Invalid FTP size for " + path);
        }
        int code = client.getReplyCode();
        if (code == 550) return -1;
        require(code == 500 || code == 502 || code == 504, "size " + path);
        int slash = path.lastIndexOf('/');
        String parent = slash < 0 ? "." : path.substring(0, slash);
        return sizes(parent).getOrDefault(path.substring(slash + 1), -1L);
    }

    void put(String path, InputStream in) throws IOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("FTP publication interrupted");
        require(client.storeFile(path, in), "upload " + path);
    }

    void commit(String temporary, String path) throws IOException {
        require(client.rename(temporary, path), "activate " + path);
    }

    String readText(String path, int maxBytes) throws IOException {
        InputStream in = client.retrieveFileStream(path);
        if (in == null && client.getReplyCode() == 550) return "";
        require(in != null, "read " + path);
        byte[] data;
        try (in) { data = in.readNBytes(maxBytes + 1); }
        require(client.completePendingCommand(), "finish reading " + path);
        if (data.length > maxBytes) throw new IOException("Remote file exceeded expected size");
        return new String(data, StandardCharsets.UTF_8);
    }

    void remove(String path) throws IOException {
        require(client.deleteFile(path) || client.getReplyCode() == 550, "remove unused " + path);
    }

    void rmdir(String path) throws IOException { client.removeDirectory(path); }

    @Override
    public void close() {
        if (client.isConnected()) try { client.disconnect(); } catch (IOException ignored) { }
    }
}
