package com.nexusstream.app;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/** Programa que está no ar num canal, lido do guia (get_short_epg) do painel Xtream. */
final class Epg {
    final String title;
    /** Início e fim em segundos desde 1970. Zero quando o painel não informa. */
    final long start, stop;

    private Epg(String title, long start, long stop) {
        this.title = title;
        this.start = start;
        this.stop = stop;
    }

    /** Programa no ar agora, ou null se o canal não tem guia (ou não veio do painel Xtream). */
    static Epg now(Channel c) throws IOException, JSONException {
        // A URL do canal é base/usuario/senha/id (veja M3u.loadXtream). Outro formato não tem guia.
        URL u = new URL(c.url);
        String[] s = u.getPath().split("/");
        if (s.length != 4 || !s[3].matches("\\d+")) return null;
        URL api = new URL(u.getProtocol() + "://" + u.getAuthority() + "/player_api.php?username="
                + URLEncoder.encode(s[1], "UTF-8") + "&password=" + URLEncoder.encode(s[2], "UTF-8")
                + "&action=get_short_epg&stream_id=" + s[3] + "&limit=4");
        HttpURLConnection h = (HttpURLConnection) api.openConnection();
        h.setConnectTimeout(3000);
        h.setReadTimeout(3000);
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(h.getInputStream(), "UTF-8"))) {
            char[] buf = new char[4096];
            int n;
            while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
        } finally {
            h.disconnect();
        }
        JSONArray a = new JSONObject(sb.toString()).optJSONArray("epg_listings");
        if (a == null) return null;
        long now = System.currentTimeMillis() / 1000;
        JSONObject pick = null;
        for (int i = 0; i < a.length() && pick == null; i++) {
            JSONObject o = a.getJSONObject(i);
            if (o.optLong("start_timestamp") <= now && now < o.optLong("stop_timestamp")) pick = o;
        }
        // Painel com horário fora de hora: confia no que ele mesmo marca como "no ar".
        for (int i = 0; i < a.length() && pick == null; i++) {
            if (a.getJSONObject(i).optInt("now_playing") == 1) pick = a.getJSONObject(i);
        }
        // Sem horário não dá para mostrar o progresso: melhor não mostrar o programa.
        if (pick == null || pick.optLong("stop_timestamp") <= pick.optLong("start_timestamp")) return null;
        String title = decode(pick.optString("title"));
        return title.isEmpty() ? null
                : new Epg(title, pick.optLong("start_timestamp"), pick.optLong("stop_timestamp"));
    }

    /** O painel manda o título em base64. Se não for base64 de verdade, devolve o texto como veio. */
    private static String decode(String s) {
        try {
            String d = new String(Base64.decode(s, Base64.DEFAULT), "UTF-8").trim();
            for (int i = 0; i < d.length(); i++) {
                char ch = d.charAt(i);
                if (ch < 32 || ch == 0xFFFD) return s.trim();  // lixo de um decode que não era base64
            }
            return d;
        } catch (Exception e) {
            return s.trim();
        }
    }
}
