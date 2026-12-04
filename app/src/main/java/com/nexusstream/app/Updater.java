package com.nexusstream.app;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

    /** Baixa o APK da release para a pasta de cache. Falha se o arquivo vier incompleto. */
    static File download(Context ctx, int version, Progress p) throws IOException {
        File f = new File(ctx.getCacheDir(), "update/NexusStream.apk");
        f.getParentFile().mkdirs();
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + "/releases/download/v" + version
                + "/NexusStream.apk").openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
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
