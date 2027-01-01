package dev.che1s.cerweb;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.HexFormat;

/** 管理员提供证书指纹时，FTPS 控制连接和数据连接都校验叶证书。 */
final class PinnedFtps implements X509TrustManager {
    private final byte[] fingerprint;
    private PinnedFtps(String pin) { fingerprint = HexFormat.of().parseHex(pin); }

    static SSLContext context(String pin) throws GeneralSecurityException {
        var context = SSLContext.getInstance("TLS");
        context.init(null, new TrustManager[]{new PinnedFtps(pin)}, null);
        return context;
    }

    @Override public void checkServerTrusted(X509Certificate[] chain, String type) throws CertificateException {
        if (chain == null || chain.length == 0) throw new CertificateException("Missing FTPS certificate");
        chain[0].checkValidity();
        try {
            byte[] actual = MessageDigest.getInstance("SHA-256").digest(chain[0].getEncoded());
            if (!MessageDigest.isEqual(actual, fingerprint)) throw new CertificateException("FTPS certificate fingerprint mismatch");
        } catch (java.security.NoSuchAlgorithmException ex) { throw new CertificateException(ex); }
    }

    @Override public void checkClientTrusted(X509Certificate[] chain, String type) throws CertificateException {
        throw new CertificateException("Client certificate verification is unsupported");
    }

    @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
}
