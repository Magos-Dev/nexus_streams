package com.nexusstream.app;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Mostra o motivo da queda do app. Roda em processo separado (ver o manifest), então não cai junto. */
public class CrashActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        float d = getResources().getDisplayMetrics().density;
        int pad = (int) (16 * d);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(0xFF0A1424);
        box.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("O app fechou por um erro. Tire uma foto desta tela e envie.");
        title.setTextColor(0xFF22D3EE);
        title.setTextSize(16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(title);

        TextView msg = new TextView(this);
        msg.setText(getIntent().getStringExtra("text"));
        msg.setTextColor(Color.WHITE);
        msg.setTextSize(11);
        msg.setTypeface(Typeface.MONOSPACE);
        ScrollView sv = new ScrollView(this);
        sv.addView(msg);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, 0, 1);
        sp.topMargin = pad / 2;
        box.addView(sv, sp);

        Button close = new Button(this);
        close.setText("Fechar");
        close.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
        cp.gravity = Gravity.END;
        cp.topMargin = pad / 2;
        box.addView(close, cp);

        setContentView(box);
    }
}
