package com.nexusstream.app;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/** Atualização pelo GitHub: a release mais recente (tag "v<versionName>", ex.: v2) traz o arquivo NexusStream.apk. */
final class Updater {
    /** Repositório público do GitHub com as releases do app: "usuario/repositorio". */
    static final String REPO = "Magos-Dev/nexus_streams";
    private static final String BASE = "https://github.com/" + REPO;

    interface Progress { void on(int percent); }

    private Updater() {}

    /** Número da release mais recente (tag "v3" vale 3), ou -1 se o repositório ainda não tem release. */
    static int latest() throws IOException {
        // /releases/latest responde com um redirecionamento para /releases/tag/vN: não gasta o limite da API do GitHub.
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + "/releases/latest").openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        try {
            String loc = c.getHeaderField("Location");
            Matcher m = loc == null ? null : Pattern.compile("/tag/v(\\d+)$").matcher(loc);
            return m != null && m.find() ? Integer.parseInt(m.group(1)) : -1;
        } finally {
            c.disconnect();
        }
    }

    /**
     * Confiança do sistema + ISRG Root X1. O GitHub entrega o APK por um servidor com certificado Let's Encrypt,
     * e o Android 6 a 7.1.0 não conhece essa raiz: sem isto o download cai com "Trust anchor not found".
     */
    private static SSLSocketFactory tls(Context ctx) throws Exception {
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
        ks.load(null, null);
        try (InputStream in = ctx.getResources().openRawResource(R.raw.isrg_root_x1)) {
            ks.setCertificateEntry("isrg", cf.generateCertificate(in));
        }
        X509TrustManager sys = trust(null), extra = trust(ks);
        X509TrustManager both = new X509TrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] c, String t) throws CertificateException {
                sys.checkClientTrusted(c, t);
            }
            @Override public void checkServerTrusted(X509Certificate[] c, String t) throws CertificateException {
                try { sys.checkServerTrusted(c, t); } catch (CertificateException e) { extra.checkServerTrusted(c, t); }
            }
            @Override public X509Certificate[] getAcceptedIssuers() { return sys.getAcceptedIssuers(); }
        };
        SSLContext sc = SSLContext.getInstance("TLS");
        sc.init(null, new TrustManager[]{both}, null);
        return sc.getSocketFactory();
    }

    private static X509TrustManager trust(KeyStore ks) throws Exception {
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(ks);
        for (TrustManager t : tmf.getTrustManagers()) if (t instanceof X509TrustManager) return (X509TrustManager) t;
        throw new IllegalStateException("sem TrustManager");
    }

    /** Baixa o APK da release para a pasta de cache. Falha se o arquivo vier incompleto. */
    static File download(Context ctx, int version, Progress p) throws Exception {
        File f = new File(ctx.getCacheDir(), "update/NexusStream.apk");
        f.getParentFile().mkdirs();
        SSLSocketFactory tls = tls(ctx);
        String url = BASE + "/releases/download/v" + version + "/NexusStream.apk";
        HttpURLConnection c = null;
        // Segue os redirecionamentos à mão para cada conexão usar a nossa confiança (github.com -> servidor de arquivos).
        for (int hop = 0; hop < 6; hop++) {
            c = (HttpURLConnection) new URL(url).openConnection();
            if (c instanceof HttpsURLConnection) ((HttpsURLConnection) c).setSSLSocketFactory(tls);
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            int code = c.getResponseCode();
            String loc = c.getHeaderField("Location");
            if (code / 100 != 3 || loc == null) break;
            url = new URL(new URL(url), loc).toString();
            c.disconnect();
        }
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            int total = c.getContentLength(), done = 0, last = -1;
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(f)) {
                byte[] buf = new byte[32768];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    done += n;
                    int pct = total > 0 ? (int) (done * 100L / total) : 0;
                    if (pct != last) { last = pct; p.on(pct); }
                }
            }
            if (total > 0 && done != total) throw new IOException("download incompleto");
        } finally {
            c.disconnect();
        }
        return f;
    }
}
