package dev.che1s.cerweb;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;

record FtpSettings(String host, int port, String directory, String username, String password,
                   boolean tls, String certificateSha256, int parallelism) {
    static FtpSettings read(YamlConfiguration yaml) throws IOException {
        String host = yaml.getString("ftp.host", "").trim();
        String username = yaml.getString("ftp.username", "");
        String directory = yaml.getString("ftp.directory", "/");
        int port = yaml.getInt("ftp.port", 21);
        int parallelism = yaml.getInt("ftp.parallelism", 4);
        String variable = yaml.getString("ftp.password-env", "").trim();
        String password = variable.isEmpty() ? yaml.getString("ftp.password", "") : System.getenv(variable);
        boolean tls = yaml.getBoolean("ftp.tls");
        String pin = yaml.getString("ftp.certificate-sha256", "").replace(":", "").trim().toLowerCase(java.util.Locale.ROOT);
        if (!pin.isEmpty() && (!tls || !pin.matches("[a-f0-9]{64}")))
            throw new IOException("A certificate SHA-256 fingerprint requires explicit FTPS and 64 hex digits");
        if (host.isBlank() || host.contains("/") || host.contains("@") || username.isBlank() || password == null
                || password.isEmpty() || port < 1 || port > 65535 || parallelism < 1 || parallelism > 8
                || unsafe(host) || unsafe(username) || unsafe(password) || unsafe(directory)) {
            throw new IOException("Invalid FTP configuration. Check host, port, directory, credentials and parallelism.");
        }
        return new FtpSettings(host, port, directory, username, password, tls, pin, parallelism);
    }

    private static boolean unsafe(String value) {
        return value.chars().anyMatch(Character::isISOControl);
    }

    @Override
    public String toString() { return "FTP settings"; }
}
