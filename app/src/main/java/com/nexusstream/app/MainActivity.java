package com.nexusstream.app;

import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.net.Uri;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.FileProvider;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Nexus Stream, uma tela só para celular, tablet e TV (toque, mouse ou controle remoto).
 * Barra lateral fina que abre ao receber o foco, categorias e grade de canais; o canal toca em tela cheia,
 * e a lista de canais aparece na lateral para trocar.
 */
public class MainActivity extends Base {
    private static final String[] MENU = {"CANAIS", "FILMES", "SÉRIES", "ESPORTES", "FAVORITOS", "CONFIGURAÇÕES"};
    private static final int[] MENU_ICON = {R.drawable.ic_tv, R.drawable.ic_movie, R.drawable.ic_series,
            R.drawable.ic_trophy, R.drawable.ic_star, R.drawable.ic_settings};
    // Aba de cada item do menu (índice em TABS). -2 = conta.
    private static final int[] MENU_TAB = {0, 1, 2, 3, FAV_TAB, -2};
    private static final int RAIL = 64, RAIL_OPEN = 240, PANEL = 340;  // larguras em dp
    private static final int PURPLE = 0xFFA78BFA;

    private final List<Channel> all = new ArrayList<>();
    private final List<Channel> inTab = new ArrayList<>();
    private final List<Channel> shown = new ArrayList<>();
    private final List<TextView> cards = new ArrayList<>();
    private final List<String> cardKeys = new ArrayList<>();
    private final List<LinearLayout> menuRows = new ArrayList<>();
    private final List<TextView> railLabels = new ArrayList<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable hideOsd = () -> this.osd.setVisibility(View.GONE);

    private int tab;
    private String category;            // null = todas as categorias da aba
    private Channel current;
    private boolean full, panelOpen, railOpen;
    private List<Channel> panelList = shown;   // canais mostrados na lista lateral da tela cheia

    private ExoPlayer player;
    private PlayerView playerView;
    private final List<String> recents = new ArrayList<>();   // URLs dos últimos canais, o mais novo primeiro
    private LinearLayout content, headerSection, cardRow, recentSection, recentRow;
    private View rail, fs, panel;
    private TextView osd, listLabel;
    private EditText search;
    private RecyclerView list, plist;
    private Adapter adapter;
    private PanelAdapter padapter;
    private GridLayoutManager glm;
    private LinearLayoutManager plm;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String saved = prefs.getString("recent", "");
        if (!saved.isEmpty()) recents.addAll(Arrays.asList(saved.split("\n")));

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        // targetSdk 37 desenha sob as barras do sistema: recua o conteúdo.
        root.setOnApplyWindowInsetsListener((v, in) -> {
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                    in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            return in;
        });

        // Conteúdo, ao lado do menu fino.
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-1, -1);
        cp.leftMargin = dp(RAIL);
        root.addView(content, cp);

        search = new EditText(this);
        search.setHint("Pesquisa");
        search.setHintTextColor(MUTED);
        search.setTextColor(Color.WHITE);
        search.setTextSize(15);
        search.setSingleLine();
        search.setBackground(lit(rounded(CARD, 12, BORDER, 1), 12));
        search.setPadding(dp(14), 0, dp(14), 0);
        Drawable lens = getDrawable(android.R.drawable.ic_menu_search).mutate();
        lens.setTint(MUTED);
        search.setCompoundDrawablesWithIntrinsicBounds(lens, null, null, null);
        search.setCompoundDrawablePadding(dp(8));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) {}
            public void afterTextChanged(Editable e) { applyFilter(); }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(44));
        sp.setMargins(dp(16), dp(12), dp(16), 0);
        content.addView(search, sp);

        // Cabeçalho rolável da lista: banner, categorias e título da lista.
        headerSection = new LinearLayout(this);
        headerSection.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(150));
        bp.setMargins(dp(4), dp(14), dp(4), 0);
        headerSection.addView(buildBanner(), bp);
        recentSection = new LinearLayout(this);
        recentSection.setOrientation(LinearLayout.VERTICAL);
        recentSection.setVisibility(View.GONE);
        recentSection.addView(label("ÚLTIMOS CANAIS", dp(18)));
        HorizontalScrollView rs = new HorizontalScrollView(this);
        rs.setHorizontalScrollBarEnabled(false);
        recentRow = new LinearLayout(this);
        recentRow.setPadding(dp(4), 0, dp(6), 0);
        rs.addView(recentRow);
        recentSection.addView(rs, new LinearLayout.LayoutParams(-1, -2));
        headerSection.addView(recentSection);
        headerSection.addView(label("CATEGORIAS", dp(18)));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        cardRow = new LinearLayout(this);
        cardRow.setPadding(dp(4), 0, dp(6), 0);
        hs.addView(cardRow);
        headerSection.addView(hs, new LinearLayout.LayoutParams(-1, -2));
        listLabel = label("", dp(18));
        headerSection.addView(listLabel);

        // Grade de canais (colunas conforme a largura, ver sizeGrid); o cabeçalho ocupa a linha inteira.
        adapter = new Adapter();
        list = new RecyclerView(this);
        glm = new GridLayoutManager(this, 3);
        glm.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int p) { return p == 0 ? glm.getSpanCount() : 1; }
        });
        list.setLayoutManager(glm);
        list.setAdapter(adapter);
        list.setHasFixedSize(true);
        list.setItemAnimator(null);
        list.setClipToPadding(false);
        list.setPadding(dp(12), 0, dp(12), dp(16));
        content.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));

        rail = buildRail();
        root.addView(rail, new FrameLayout.LayoutParams(dp(RAIL), -1));
        fs = buildFullscreen();
        root.addView(fs, new FrameLayout.LayoutParams(-1, -1));

        // Foco no menu (controle remoto ou mouse): abre os nomes; foco fora dele: fecha.
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((old, now) -> {
            if (!full && now != null) setRail(inRail(now));
        });

        setContentView(root);
        sizeGrid();
        applyFilter();
        getWindow().getDecorView().post(list::requestFocus);
        startSession();
        checkUpdate();
    }

    // ---- fundo com realce ----

    /** Fundo que ganha borda ciana grossa quando o item tem o foco do controle ou o mouse em cima. */
    private Drawable lit(GradientDrawable normal, int radiusDp) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, ring(normal, radiusDp));
        s.addState(new int[]{android.R.attr.state_hovered}, ring(normal, radiusDp));
        s.addState(new int[]{}, normal);
        return s;
    }

    private Drawable ring(GradientDrawable normal, int radiusDp) {
        return new LayerDrawable(new Drawable[]{normal.getConstantState().newDrawable().mutate(),
                rounded(0x2622D3EE, radiusDp, CYAN, 3)});
    }

    /** Deixa o item selecionável por controle remoto (D-pad) e aumenta um pouco quando recebe o foco. */
    private <T extends View> T focus(T v) {
        v.setFocusable(true);
        v.setOnFocusChangeListener((x, on) -> { x.setScaleX(on ? 1.05f : 1f); x.setScaleY(on ? 1.05f : 1f); });
        return v;
    }

    // ---- banner ----

    private View buildBanner() {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(gradient(0xFF0F4C75, 0xFF4A2A86, 16, 0, 0));

        TextView t = tv("Assista de\nQualquer Lugar", 24, Color.WHITE, true);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.TOP);
        tp.setMargins(dp(20), dp(24), dp(20), 0);
        f.addView(t, tp);

        Button go = new Button(this);
        go.setText("Assistir");
        go.setAllCaps(false);
        go.setTypeface(Typeface.DEFAULT_BOLD);
        go.setTextColor(0xFF04121F);
        go.setBackground(lit(rounded(CYAN, 20, 0, 0), 20));
        go.setMinHeight(0);
        go.setMinimumHeight(0);
        go.setPadding(dp(22), 0, dp(22), 0);
        go.setOnClickListener(v -> watch());
        FrameLayout.LayoutParams gp = new FrameLayout.LayoutParams(-2, dp(38), Gravity.START | Gravity.BOTTOM);
        gp.setMargins(dp(20), 0, 0, dp(16));
        f.addView(go, gp);

        TextView live = tv("Ao Vivo", 12, Color.WHITE, true);
        live.setBackground(rounded(RED, 6, 0, 0));
        live.setPadding(dp(8), dp(3), dp(8), dp(3));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.TOP);
        lp.setMargins(0, dp(12), dp(12), 0);
        f.addView(live, lp);
        return f;
    }

    // ---- menu lateral ----

    private View buildRail() {
        LinearLayout d = new LinearLayout(this);
        d.setOrientation(LinearLayout.VERTICAL);
        d.setPadding(dp(8), dp(12), dp(8), dp(12));

        LinearLayout head = railRow(R.drawable.ic_menu, "NEXUS STREAM");
        ((ImageView) head.getChildAt(0)).setColorFilter(Color.WHITE);
        head.setOnClickListener(v -> setRail(!railOpen));
        d.addView(head, rowParams(dp(16)));

        for (int i = 0; i < MENU.length; i++) {
            final int idx = i;
            if (MENU_TAB[i] == -2) d.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1));  // empurra para baixo
            LinearLayout row = railRow(MENU_ICON[i], MENU[i]);
            row.setOnClickListener(v -> selectMenu(idx));
            d.addView(row, rowParams(dp(4)));
            menuRows.add(row);
        }
        styleMenu();

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setBackgroundColor(0xFF070E1C);
        sv.addView(d, new ViewGroup.LayoutParams(-1, -2));
        return sv;
    }

    private LinearLayout.LayoutParams rowParams(int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(52));
        p.bottomMargin = bottom;
        return p;
    }

    /** Linha do menu: ícone fixo e nome (o nome só aparece com o menu aberto). */
    private LinearLayout railRow(int iconRes, String label) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), 0, dp(12), 0);
        row.addView(icon(iconRes, PURPLE), new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView t = tv(label, 15, Color.WHITE, true);
        t.setSingleLine();
        t.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMarginStart(dp(16));
        row.addView(t, lp);
        railLabels.add(t);
        row.setBackground(lit(rounded(0, 14, 0, 0), 14));
        row.setFocusable(true);
        return row;
    }

    private boolean inRail(View v) {
        for (View p = v; p != null; ) {
            if (p == rail) return true;
            ViewParent vp = p.getParent();
            p = vp instanceof View ? (View) vp : null;
        }
        return false;
    }

    private void setRail(boolean open) {
        if (open == railOpen) return;
        railOpen = open;
        for (TextView t : railLabels) t.setVisibility(open ? View.VISIBLE : View.GONE);
        ViewGroup.LayoutParams lp = rail.getLayoutParams();
        ValueAnimator a = ValueAnimator.ofInt(lp.width, dp(open ? RAIL_OPEN : RAIL)).setDuration(150);
        a.addUpdateListener(v -> {
            lp.width = (int) v.getAnimatedValue();
            rail.requestLayout();
        });
        a.start();
    }

    private void selectMenu(int i) {
        int t = MENU_TAB[i];
        setRail(false);
        if (t == -2) { askLogin(); return; }
        tab = t;
        category = null;
        styleMenu();
        rebuildAll();
        list.requestFocus();
    }

    private void styleMenu() {
        for (int i = 0; i < menuRows.size(); i++) {
            boolean on = MENU_TAB[i] == tab;  // -2 (conta) nunca vale uma aba
            LinearLayout row = menuRows.get(i);
            row.setBackground(lit(on ? gradient(0xFF7C3AED, 0xFF22D3EE, 14, 0, 0) : rounded(0, 14, 0, 0), 14));
            ((ImageView) row.getChildAt(0)).setColorFilter(on ? Color.WHITE : PURPLE);
        }
    }

    // ---- tela cheia ----

    private View buildFullscreen() {
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(Color.BLACK);
        f.setVisibility(View.GONE);
        f.setKeepScreenOn(true);

        player = newPlayer();
        player.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(PlaybackException e) {
                Throwable root = e;
                while (root.getCause() != null) root = root.getCause();
                String why = String.valueOf(root.getMessage());
                toast("Erro no canal: " + e.getErrorCodeName() + " (" + root.getClass().getSimpleName() + ": "
                        + (why.length() > 120 ? why.substring(0, 120) : why) + ")");
            }
        });
        playerView = new PlayerView(this);
        playerView.setUseController(false);
        playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        playerView.setPlayer(player);
        f.addView(playerView, new FrameLayout.LayoutParams(-1, -1));

        // PlayerView sem controles não trata toque: esta camada transparente abre e fecha a lista de canais.
        View tap = new View(this);
        tap.setOnClickListener(v -> showPanel(!panelOpen));
        f.addView(tap, new FrameLayout.LayoutParams(-1, -1));

        osd = tv("", 18, Color.WHITE, true);
        osd.setBackground(rounded(0xAA000000, 10, 0, 0));
        osd.setPadding(dp(16), dp(8), dp(16), dp(8));
        osd.setVisibility(View.GONE);
        FrameLayout.LayoutParams op = new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.TOP);
        op.setMargins(dp(24), dp(24), 0, 0);
        f.addView(osd, op);

        panel = buildPanel();
        panel.setTranslationX(-dp(PANEL));
        f.addView(panel, new FrameLayout.LayoutParams(dp(PANEL), -1, Gravity.START));
        return f;
    }

    private View buildPanel() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setBackgroundColor(0xF0070E1C);
        p.setClickable(true);  // engole o toque: não fecha a lista ao tocar nela
        p.setPadding(dp(12), dp(16), dp(12), dp(8));
        TextView head = tv("CANAIS", 15, CYAN, true);
        head.setLetterSpacing(0.1f);
        head.setPadding(dp(8), 0, 0, dp(10));
        p.addView(head);
        padapter = new PanelAdapter();
        plist = new RecyclerView(this);
        plm = new LinearLayoutManager(this);
        plist.setLayoutManager(plm);
        plist.setAdapter(padapter);
        plist.setItemAnimator(null);
        p.addView(plist, new LinearLayout.LayoutParams(-1, 0, 1));
        return p;
    }

    private void setFullscreen(boolean on) {
        if (on == full) return;
        full = on;
        fs.setVisibility(on ? View.VISIBLE : View.GONE);
        content.setVisibility(on ? View.GONE : View.VISIBLE);
        rail.setVisibility(on ? View.GONE : View.VISIBLE);
        if (!on) {
            player.stop();
            panelOpen = false;
            panel.setTranslationX(-dp(PANEL));
            osd.setVisibility(View.GONE);
            buildRecents();
            list.post(list::requestFocus);
        }
        setRequestedOrientation(on ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                if (on) {
                    c.hide(WindowInsets.Type.systemBars());
                    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                } else {
                    c.show(WindowInsets.Type.systemBars());
                }
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(on ? View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY : 0);
        }
    }

    /** Mostra ou esconde a lista de canais da lateral (só em tela cheia). */
    private void showPanel(boolean open) {
        if (!full) return;
        panelOpen = open;
        if (open) {
            panelList = shown.contains(current) ? shown : all;
            padapter.notifyDataSetChanged();
            final int idx = Math.max(0, panelList.indexOf(current));
            plm.scrollToPositionWithOffset(idx, dp(160));
            panel.animate().translationX(0).setDuration(150);
            plist.post(() -> {
                View v = plm.findViewByPosition(idx);
                (v != null ? v : plist).requestFocus();
            });
        } else {
            panel.animate().translationX(-dp(PANEL)).setDuration(150);
            plist.clearFocus();
        }
    }

    /** Troca de canal sem abrir a lista: +1 próximo, -1 anterior. */
    private void zap(int dir) {
        List<Channel> l = shown.contains(current) ? shown : all;
        if (l.isEmpty()) return;
        int n = l.size();
        play(l.get(((l.indexOf(current) + dir) % n + n) % n));
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (full && !panelOpen && e.getAction() == KeyEvent.ACTION_DOWN) {
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_CHANNEL_UP:
                    zap(1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                case KeyEvent.KEYCODE_CHANNEL_DOWN:
                    zap(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_MENU:
                    showPanel(true);
                    return true;
                default:
            }
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onBackPressed() {
        if (panelOpen) showPanel(false);
        else if (full) setFullscreen(false);
        else if (railOpen) setRail(false);
        else super.onBackPressed();
    }

    // ---- dados ----

    @Override
    void onPlaylist(List<Channel> r) {
        all.clear();
        all.addAll(r);
        tab = 0;
        category = null;
        styleMenu();
        rebuildAll();
    }

    /** Refaz a lista da aba, os cartões de categoria e a grade de canais. */
    private void rebuildAll() {
        inTab.clear();
        for (Channel c : all) if (matchesTab(tab, c)) inTab.add(c);
        buildRecents();
        buildCategories();
        applyFilter();
    }

    /** Botão "Assistir": volta ao último canal visto, ou ao primeiro da lista. */
    private void watch() {
        if (all.isEmpty()) { askLogin(); return; }
        String last = prefs.getString("last", "");
        for (Channel c : all) if (c.url.equals(last)) { play(c); return; }
        play(all.get(0));
    }

    private void play(Channel c) {
        Channel prev = current;
        current = c;
        prefs.edit().putString("last", c.url).apply();
        addRecent(c);
        player.setMediaItem(MediaItem.fromUri(c.url));
        player.prepare();
        player.play();
        osd.setText(c.name);
        osd.setVisibility(View.VISIBLE);
        ui.removeCallbacks(hideOsd);
        ui.postDelayed(hideOsd, 3000);
        setFullscreen(true);
        int a = shown.indexOf(prev), n = shown.indexOf(c);
        if (a >= 0) adapter.notifyItemChanged(a + 1);
        if (n >= 0) adapter.notifyItemChanged(n + 1);
    }

    private void toggleFav(Channel c) {
        toast(toggleFavorite(c) ? "Adicionado aos favoritos" : "Removido dos favoritos");
        if (tab == FAV_TAB) rebuildAll();
        else adapter.notifyItemChanged(shown.indexOf(c) + 1);
    }

    /** Refaz os cartões de categoria a partir dos grupos da aba. */
    private void buildCategories() {
        cardRow.removeAllViews();
        cards.clear();
        cardKeys.clear();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Channel c : inTab) {
            Integer n = counts.get(c.group);
            counts.put(c.group, n == null ? 1 : n + 1);
        }
        addCard(null, "Todos", inTab.size());
        for (Map.Entry<String, Integer> e : counts.entrySet()) addCard(e.getKey(), e.getKey(), e.getValue());
        styleCards();
    }

    private void addCard(String key, String name, int n) {
        TextView t = tv(name + "\n" + n + " canais", 13, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(8), dp(8), dp(8));
        t.setMaxLines(3);
        t.setEllipsize(TextUtils.TruncateAt.END);
        focus(t).setOnClickListener(v -> { category = key; styleCards(); applyFilter(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(120), dp(84));
        lp.setMarginEnd(dp(10));
        cardRow.addView(t, lp);
        cards.add(t);
        cardKeys.add(key);
    }

    private void styleCards() {
        for (int i = 0; i < cards.size(); i++) {
            boolean on = Objects.equals(cardKeys.get(i), category);
            int[] g = GRADS[i % GRADS.length];
            cards.get(i).setBackground(lit(gradient(g[0], g[1], 14, on ? CYAN : 0x33FFFFFF, on ? 3 : 1), 14));
        }
    }

    private void applyFilter() {
        String q = search.getText().toString().trim().toLowerCase();
        shown.clear();
        for (Channel c : inTab) {
            if ((category == null || category.equals(c.group)) && (q.isEmpty() || c.lower.contains(q))) shown.add(c);
        }
        listLabel.setText(all.isEmpty() ? "Abra CONFIGURAÇÕES e entre com seu usuário e senha"
                : inTab.isEmpty() ? (tab == FAV_TAB ? "Nenhum favorito: segure um canal para favoritar"
                        : "Nenhum canal nesta aba")
                : (tab == 0 ? "AGORA NA TV" : TABS[tab][0]) + " (" + shown.size() + ")");
        adapter.notifyDataSetChanged();
    }

    /** Colunas da grade conforme a largura da tela (sem a barra lateral). */
    private void sizeGrid() {
        glm.setSpanCount(Math.max(3, (getResources().getConfiguration().screenWidthDp - RAIL) / 140));
    }

    @Override
    public void onConfigurationChanged(Configuration cfg) {
        super.onConfigurationChanged(cfg);
        sizeGrid();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (player != null) player.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacksAndMessages(null);
        if (player != null) player.release();
    }

    // ---- grade de canais ----

    private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override public int getItemCount() { return shown.size() + 1; }
        @Override public int getItemViewType(int p) { return p == 0 ? 0 : 1; }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
            if (type == 0) {
                FrameLayout box = new FrameLayout(MainActivity.this);
                box.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
                return new RecyclerView.ViewHolder(box) {};
            }
            Row r = newCard(56);
            RecyclerView.LayoutParams rp = new RecyclerView.LayoutParams(-1, dp(132));
            rp.setMargins(dp(4), 0, dp(4), dp(8));
            r.itemView.setLayoutParams(rp);
            return r;
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder h, int p) {
            if (p == 0) {
                ViewGroup box = (ViewGroup) h.itemView;
                if (headerSection.getParent() != box) {
                    ViewGroup old = (ViewGroup) headerSection.getParent();
                    if (old != null) old.removeView(headerSection);
                    box.addView(headerSection, new FrameLayout.LayoutParams(-1, -2));
                }
            } else {
                ((Row) h).bind(shown.get(p - 1));
            }
        }
    }

    private final class Row extends RecyclerView.ViewHolder {
        final ImageView logo;
        final TextView name;

        Row(View v, ImageView logo, TextView name) {
            super(v);
            this.logo = logo;
            this.name = name;
        }

        void bind(Channel c) {
            name.setText((favs.contains(c.url) ? "★ " : "") + c.name);
            loadLogo(logo, c.logo);
            boolean on = c == current;
            itemView.setBackground(lit(rounded(CARD, 14, on ? CYAN : BORDER, on ? 2 : 1), 14));
            itemView.setOnClickListener(v -> play(c));
            itemView.setOnLongClickListener(v -> { toggleFav(c); return true; });
        }
    }

    // ---- lista lateral da tela cheia ----

    private final class PanelAdapter extends RecyclerView.Adapter<PRow> {
        @Override public int getItemCount() { return panelList.size(); }

        @Override
        public PRow onCreateViewHolder(ViewGroup parent, int type) {
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), 0, dp(8), 0);
            row.setFocusable(true);
            RecyclerView.LayoutParams rp = new RecyclerView.LayoutParams(-1, dp(56));
            rp.bottomMargin = dp(4);
            row.setLayoutParams(rp);
            TextView num = tv("", 13, MUTED, true);
            num.setGravity(Gravity.CENTER);
            row.addView(num, new LinearLayout.LayoutParams(dp(40), -2));
            ImageView logo = new ImageView(MainActivity.this);
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            logo.setPadding(dp(3), dp(3), dp(3), dp(3));
            logo.setBackground(rounded(0xFF0A1428, 8, 0, 0));
            row.addView(logo, new LinearLayout.LayoutParams(dp(38), dp(38)));
            TextView name = tv("", 14, Color.WHITE, true);
            name.setSingleLine();
            name.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1);
            np.setMarginStart(dp(10));
            row.addView(name, np);
            return new PRow(row, num, logo, name);
        }

        @Override
        public void onBindViewHolder(PRow h, int p) {
            Channel c = panelList.get(p);
            h.num.setText(String.valueOf(p + 1));
            h.name.setText(c.name);
            loadLogo(h.logo, c.logo);
            boolean on = c == current;
            h.itemView.setBackground(lit(rounded(on ? 0x3322D3EE : 0x14FFFFFF, 12, on ? CYAN : 0, on ? 2 : 0), 12));
            h.itemView.setOnClickListener(v -> {
                showPanel(false);
                play(c);
            });
        }
    }

    private static final class PRow extends RecyclerView.ViewHolder {
        final TextView num, name;
        final ImageView logo;

        PRow(View v, TextView num, ImageView logo, TextView name) {
            super(v);
            this.num = num;
            this.logo = logo;
            this.name = name;
        }
    }

    // ---- últimos canais ----

    /** Cartão de canal (logo, nome e etiqueta Ao Vivo), usado na grade e nos últimos canais. */
    private Row newCard(int logoDp) {
        FrameLayout card = focus(new FrameLayout(this));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setPadding(dp(8), dp(8), dp(8), dp(8));
        ImageView logo = new ImageView(this);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setPadding(dp(4), dp(4), dp(4), dp(4));
        logo.setBackground(rounded(0xFF0A1428, 12, 0, 0));
        col.addView(logo, new LinearLayout.LayoutParams(dp(logoDp), dp(logoDp)));
        TextView name = tv("", 12, Color.WHITE, true);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.topMargin = dp(8);
        col.addView(name, np);
        card.addView(col, new FrameLayout.LayoutParams(-1, -1));

        TextView live = tv("Ao Vivo", 9, Color.WHITE, true);
        live.setBackground(rounded(RED, 6, 0, 0));
        live.setPadding(dp(5), dp(1), dp(5), dp(1));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        lp.setMargins(dp(6), dp(6), 0, 0);
        card.addView(live, lp);
        return new Row(card, logo, name);
    }

    /** Guarda o canal no topo dos últimos assistidos (no máximo 10). */
    private void addRecent(Channel c) {
        recents.remove(c.url);
        recents.add(0, c.url);
        while (recents.size() > 10) recents.remove(recents.size() - 1);
        prefs.edit().putString("recent", TextUtils.join("\n", recents)).apply();
    }

    /** Refaz a fila de últimos canais. Só aparece na aba CANAIS e quando há algum canal assistido. */
    private void buildRecents() {
        recentRow.removeAllViews();
        if (tab == 0) {
            for (String u : recents) {
                for (Channel c : all) {
                    if (!c.url.equals(u)) continue;
                    Row r = newCard(48);
                    r.bind(c);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(150), dp(112));
                    lp.setMarginEnd(dp(10));
                    recentRow.addView(r.itemView, lp);
                    break;
                }
            }
        }
        recentSection.setVisibility(recentRow.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    // ---- atualização pelo GitHub ----

    /** Pergunta ao GitHub se há versão nova (no máximo uma vez por hora). */
    private void checkUpdate() {
        if (System.currentTimeMillis() - prefs.getLong("upd", 0) < 3600_000L) return;
        new Thread(() -> {
            try {
                int v = Updater.latest();
                prefs.edit().putLong("upd", System.currentTimeMillis()).apply();
                if (v > Integer.parseInt(getPackageManager().getPackageInfo(getPackageName(), 0).versionName)) {
                    runOnUiThread(() -> askUpdate(v));
                }
            } catch (Exception e) {
                // sem internet ou sem release ainda: tenta de novo na próxima abertura
            }
        }).start();
    }

    private void askUpdate(int v) {
        if (isFinishing() || isDestroyed()) return;
        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Nova versão disponível")
                .setMessage("Atualizar o Nexus Stream agora?")
                .setPositiveButton("Atualizar", (d, w) -> downloadUpdate(v))
                .setNegativeButton("Depois", null)
                .show();
    }

    private void downloadUpdate(int v) {
        AlertDialog d = new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setMessage("Baixando atualização... 0%")
                .setCancelable(false)
                .show();
        new Thread(() -> {
            try {
                File f = Updater.download(this, v, p -> runOnUiThread(
                        () -> d.setMessage("Baixando atualização... " + p + "%")));
                runOnUiThread(() -> {
                    d.dismiss();
                    installUpdate(f);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    d.dismiss();
                    toast("Erro: não foi possível baixar a atualização");
                });
            }
        }).start();
    }

    /** Abre o instalador do Android com o APK baixado (o cliente confirma com um toque). */
    private void installUpdate(File f) {
        try {
            Uri u = FileProvider.getUriForFile(this, getPackageName() + ".files", f);
            startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(u, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (Exception e) {
            toast("Erro: não foi possível abrir o instalador");
        }
    }

    // ---- helpers ----

    private TextView label(String s, int topPx) {
        TextView t = tv(s, 15, Color.WHITE, true);
        t.setLetterSpacing(0.05f);
        t.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        t.setPadding(dp(4), topPx, dp(4), dp(10));
        return t;
    }
}
