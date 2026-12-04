package com.nexusstream.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Carrega os canais ao vivo. Link de painel Xtream (get.php?username=..&password=..) usa a API do painel:
 * só os canais, com categorias e logos, em cerca de 1 MB. Qualquer outro link é lido como playlist M3U.
 */
final class M3u {
    private M3u() {}

    /** O painel recusou a conta (login errado, vencida ou bloqueada). */
    private static final class Rejected extends IOException {
        Rejected(String msg) { super(msg); }
    }

    static List<Channel> load(String addr) throws IOException {
        List<Channel> out = null;
        try {
            out = loadXtream(addr);
        } catch (Rejected e) {
            throw e;  // login errado ou conta vencida: não adianta tentar o M3U
        } catch (Exception e) {
            // painel sem API: cai para a leitura do M3U
        }
        if (out == null) {
            try (BufferedReader r = open(connect(addr))) {
                out = parse(r);
            } catch (IOException e) {
                // o painel responde 401/403/404 a usuário ou senha que não existem
                throw String.valueOf(e.getMessage()).matches("HTTP 40[134]")
                        ? new IOException("usuário ou senha inválidos") : e;
            }
        }
        if (out.isEmpty()) throw new IOException("nenhum canal na lista (confira usuário e senha)");
        return out;
    }

    private static List<Channel> loadXtream(String addr) throws Exception {
        URL u = new URL(addr);
        if (!u.getPath().endsWith("/get.php")) return null;
        String user = query(u, "username"), pass = query(u, "password");
        if (user == null || pass == null) return null;
        String auth = "/player_api.php?username=" + URLEncoder.encode(user, "UTF-8")
                + "&password=" + URLEncoder.encode(pass, "UTF-8");
        String q = auth + "&action=";

        // Sem "action" o painel devolve os dados da conta: serve para recusar login errado ou conta vencida.
        HttpURLConnection c = connect(u.getProtocol() + "://" + u.getAuthority() + auth);
        URL fin = c.getURL();  // endereço final, depois dos redirecionamentos
        String base = fin.getProtocol() + "://" + fin.getAuthority();
        JSONObject info = new JSONObject(text(c)).optJSONObject("user_info");
        if (info != null) {
            if (info.optInt("auth", 1) == 0) throw new Rejected("usuário ou senha inválidos");
            String st = info.optString("status", "Active");
            if (!st.equalsIgnoreCase("Active")) {
                throw new Rejected(st.equalsIgnoreCase("Expired") ? "conta vencida" : "conta " + st.toLowerCase());
            }
        }
        JSONArray cats = new JSONArray(text(connect(base + q + "get_live_categories")));
        Map<String, String> names = new HashMap<>();
        for (int i = 0; i < cats.length(); i++) {
            JSONObject o = cats.getJSONObject(i);
            // "Canais | Esportes" vira "Esportes"
            names.put(o.optString("category_id"),
                    o.optString("category_name").replaceFirst("^[^|]{1,20}\\|\\s*", ""));
        }

        JSONArray arr = new JSONArray(text(connect(base + q + "get_live_streams")));
        List<Channel> out = new ArrayList<>(arr.length());
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            String id = o.optString("stream_id"), name = o.optString("name");
            if (id.isEmpty()) continue;
            String icon = o.isNull("stream_icon") ? "" : o.optString("stream_icon");
            String group = names.get(o.optString("category_id"));
            out.add(new Channel(name.isEmpty() ? id : name, base + "/" + user + "/" + pass + "/" + id,
                    icon, group == null || group.isEmpty() ? "Outros" : group));
        }
        return out;
    }

    private static String query(URL u, String key) throws UnsupportedEncodingException {
        if (u.getQuery() == null) return null;
        for (String p : u.getQuery().split("&")) {
            int i = p.indexOf('=');
            if (i > 0 && p.substring(0, i).equals(key)) return URLDecoder.decode(p.substring(i + 1), "UTF-8");
        }
        return null;
    }

    /** Segue redirecionamentos à mão: HttpURLConnection não troca http por https sozinho. */
    private static HttpURLConnection connect(String addr) throws IOException {
        for (int i = 0; i < 5; i++) {
            HttpURLConnection c = (HttpURLConnection) new URL(addr).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            int code = c.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null) break;
                addr = new URL(new URL(addr), loc).toString();
                continue;
            }
            if (code >= 400) throw new IOException("HTTP " + code);
            return c;
        }
        throw new IOException("redirecionamentos demais");
    }

    private static BufferedReader open(HttpURLConnection c) throws IOException {
        return new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
    }

    private static String text(HttpURLConnection c) throws IOException {
        try (BufferedReader r = open(c)) {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[8192];
            int n;
            while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
            return sb.toString();
        }
    }

    static List<Channel> parse(BufferedReader r) throws IOException {
        List<Channel> out = new ArrayList<>();
        String line, name = null, logo = "", group = "Outros";
        while ((line = r.readLine()) != null) {
            line = line.trim();
            if (line.startsWith("#EXTINF")) {
                // O nome vem depois da última vírgula fora dos atributos entre aspas.
                int i = line.indexOf(',', Math.max(line.lastIndexOf('"'), 0));
                name = i >= 0 ? line.substring(i + 1).trim() : "";
                logo = attr(line, "tvg-logo");
                group = attr(line, "group-title");
                if (group.isEmpty()) group = "Outros";
            } else if (line.startsWith("#EXTGRP:")) {
                String g = line.substring(8).trim();
                if (!g.isEmpty()) group = g;
            } else if (!line.isEmpty() && !line.startsWith("#") && name != null) {
                // Filmes e séries de painel (centenas de milhares) estouram a memória de aparelho fraco.
                if (!line.contains("/movie/") && !line.contains("/series/")) {
                    out.add(new Channel(name.isEmpty() ? line : name, line, logo, group));
                }
                name = null;
            }
        }
        return out;
    }

    private static String attr(String line, String key) {
        int i = line.indexOf(key + "=\"");
        if (i < 0) return "";
        int s = i + key.length() + 2;
        int e = line.indexOf('"', s);
        return e < 0 ? "" : line.substring(s, e).trim();
    }
}
