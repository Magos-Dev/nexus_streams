package com.nexusstream.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.extractor.DefaultExtractorsFactory;
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory;

import com.bumptech.glide.Glide;
import com.bumptech.glide.MemoryCategory;
import com.bumptech.glide.load.DecodeFormat;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Código comum da tela do app (MainActivity): login, player e ajudantes de desenho. */
abstract class Base extends Activity {
    /** Endereço do painel IPTV. O cliente só digita usuário e senha; para trocar de painel, mude aqui. */
    static final String SERVER = "http://wrevplay.win";

    static final int BG = 0xFF0A1424, CARD = 0xFF13213A, BORDER = 0xFF223A5E,
            CYAN = 0xFF22D3EE, MUTED = 0xFF8FA3C0, RED = 0xFFE5334B;
    // Cores dos cartões de categoria, em rodízio (o primeiro é o "Todos").
    static final int[][] GRADS = {
            {0xFF0EA5E9, 0xFF0B2F52}, {0xFF7C3AED, 0xFF9F1239}, {0xFF4338CA, 0xFF7E22CE},
            {0xFF0F766E, 0xFF1E293B}, {0xFFF97316, 0xFFFACC15}};

    // Abas do menu: título + trechos (sem acento, minúsculos) que procuramos no nome do grupo.
    static final String[][] TABS = {
            {"CANAIS"}, {"FILMES", "filme", "movie", "cine", "hbo"}, {"SÉRIES", "serie"},
            {"ESPORTES", "esport", "sport", "futebol", "soccer", "premiere", "espn", "jogos", "formula", "nba", "dazn"},
            {"FAVORITOS"}};
    static final int FAV_TAB = 4;

    SharedPreferences prefs;
    final Set<String> favs = new HashSet<>();
    private final Map<String, String> folded = new HashMap<>();

    /** Chamado na tela quando a lista de canais termina de carregar. */
    abstract void onPlaylist(List<Channel> channels);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("cfg", MODE_PRIVATE);
        favs.addAll(prefs.getStringSet("favs", new HashSet<>()));
        Glide.get(this).setMemoryCategory(MemoryCategory.LOW);  // cache de logos pela metade
    }

    /** O canal pertence à aba? (a aba CANAIS tem todos; FAVORITOS usa a lista de favoritos) */
    boolean matchesTab(int tab, Channel c) {
        if (tab == 0) return true;
        if (tab == FAV_TAB) return favs.contains(c.url);
        String g = folded.get(c.group);
        if (g == null) {
            g = Normalizer.normalize(c.group, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
            folded.put(c.group, g);
        }
        for (int i = 1; i < TABS[tab].length; i++) if (g.contains(TABS[tab][i])) return true;
        return false;
    }

    /** Liga ou desliga o favorito e guarda. Devolve true se agora é favorito. */
    boolean toggleFavorite(Channel c) {
        if (!favs.remove(c.url)) favs.add(c.url);
        prefs.edit().putStringSet("favs", new HashSet<>(favs)).apply();
        return favs.contains(c.url);
    }

    ImageView icon(int res, int color) {
        ImageView v = new ImageView(this);
        v.setImageResource(res);
        v.setColorFilter(color);
        return v;
    }

    /** Entra com a conta guardada, ou pede o login se ainda não há conta. */
    void startSession() {
        String user = prefs.getString("user", ""), pass = prefs.getString("pass", "");
        if (user.isEmpty() || pass.isEmpty()) getWindow().getDecorView().post(this::askLogin);
        else loadPlaylist(user, pass);
    }

    /** Carrega os canais da conta. Só guarda usuário e senha depois que o painel aceita. */
    void loadPlaylist(String user, String pass) {
        toast("Carregando canais...");
        new Thread(() -> {
            try {
                List<Channel> r = M3u.load(SERVER + "/get.php?username=" + URLEncoder.encode(user, "UTF-8")
                        + "&password=" + URLEncoder.encode(pass, "UTF-8") + "&type=m3u&output=ts");
                runOnUiThread(() -> {
                    prefs.edit().putString("user", user).putString("pass", pass).apply();
                    onPlaylist(r);
                    toast(r.size() + " canais");
                });
            } catch (Throwable e) {  // Throwable: falta de memória (OutOfMemoryError) também aparece na tela
                String m = friendly(e);
                runOnUiThread(() -> toast("Erro: " + m));
            }
        }).start();
    }

    private static String friendly(Throwable e) {
        if (e instanceof OutOfMemoryError) return "lista grande demais para este aparelho";
        if (e instanceof UnknownHostException || e instanceof ConnectException)
            return "sem internet ou servidor fora do ar";
        if (e instanceof SocketTimeoutException) return "tempo esgotado, tente de novo";
        if (e instanceof IOException && e.getMessage() != null) return e.getMessage();
        return e.toString();
    }

    /** Tela de login: usuário e senha do cliente. */
    void askLogin() {
        EditText user = field("Usuário"), pass = field("Senha");
        user.setText(prefs.getString("user", ""));
        pass.setText(prefs.getString("pass", ""));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(24), dp(20), dp(24), dp(8));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo_glyph);
        box.addView(logo, new LinearLayout.LayoutParams(dp(64), dp(64)));
        TextView title = tv("NEXUS STREAM", 18, Color.WHITE, true);
        title.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.topMargin = dp(8);
        box.addView(title, tp);
        TextView sub = tv("Entre com o usuário e a senha do seu plano", 13, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.setMargins(0, dp(4), 0, dp(16));
        box.addView(sub, sp);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
        fp.bottomMargin = dp(10);
        box.addView(user, fp);
        box.addView(pass, fp);

        AlertDialog.Builder d = new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setView(box)
                .setPositiveButton("Entrar", (x, w) -> {
                    String u = user.getText().toString().trim(), p = pass.getText().toString().trim();
                    if (u.isEmpty() || p.isEmpty()) toast("Erro: informe usuário e senha");
                    else loadPlaylist(u, p);
                })
                .setNegativeButton("Cancelar", null);
        if (!prefs.getString("user", "").isEmpty()) {
            d.setNeutralButton("Sair da conta", (x, w) -> {
                prefs.edit().remove("user").remove("pass").remove("last").apply();
                recreate();
            });
        }
        d.show();
    }

    /** Campo de texto do login. A senha fica visível: digitar às cegas com controle remoto dá erro. */
    private EditText field(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(MUTED);
        e.setTextColor(Color.WHITE);
        e.setSingleLine();
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setBackground(rounded(BG, 12, BORDER, 1));
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        return e;
    }

    /** Player mais leve: buffer menor (pouca RAM) e troca de decodificador se o de hardware falhar. */
    ExoPlayer newPlayer() {
        // O decodificador "c2.goldfish" só existe no emulador do Android Studio e falha com MPEG-TS ao vivo.
        // Sem ele o emulador usa o decodificador por software; num aparelho de verdade nada muda.
        MediaCodecSelector noEmulatorCodec = (mime, secure, tunneling) -> {
            List<MediaCodecInfo> ok = new ArrayList<>();
            for (MediaCodecInfo i : MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling)) {
                if (!i.name.startsWith("c2.goldfish")) ok.add(i);
            }
            return ok;
        };
        DefaultRenderersFactory rf = new DefaultRenderersFactory(this).setEnableDecoderFallback(true)
                .setMediaCodecSelector(noEmulatorCodec);
        DefaultLoadControl lc = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(15000, 30000, 1500, 3000)
                .setTargetBufferBytes(16 * 1024 * 1024)  // teto de 16 MB: o padrão chega a mais de 100 MB
                .build();
        // Painéis IPTV redirecionam o stream (às vezes de http para https) e entregam MPEG-TS ao vivo.
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true);
        DefaultExtractorsFactory ex = new DefaultExtractorsFactory().setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES
                        | DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS);
        return new ExoPlayer.Builder(this, rf)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(http, ex))
                .setLoadControl(lc).build();
    }

    /** Logo pequeno (64dp) em RGB_565, sem animação: gasta bem menos memória em aparelho fraco. */
    void loadLogo(ImageView iv, String url) {
        if (url.isEmpty()) {
            Glide.with(iv).clear(iv);
            iv.setImageResource(R.drawable.logo_glyph);
            return;
        }
        Glide.with(iv).load(url).override(dp(64)).format(DecodeFormat.PREFER_RGB_565).dontAnimate()
                .placeholder(R.drawable.logo_glyph).error(R.drawable.logo_glyph).into(iv);
    }

    TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    GradientDrawable rounded(int fill, int radiusDp, int stroke, int strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) g.setStroke(dp(strokeDp), stroke);
        return g;
    }

    GradientDrawable gradient(int a, int b, int radiusDp, int stroke, int strokeDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{a, b});
        g.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) g.setStroke(dp(strokeDp), stroke);
        return g;
    }

    void toast(String s) {
        Toast.makeText(this, s, s.startsWith("Erro") ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
    }

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
