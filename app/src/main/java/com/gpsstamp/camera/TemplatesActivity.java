package com.gpsstamp.camera;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Live previews of every stamp template; tap one to use it. */
public class TemplatesActivity extends Activity {
    private Prefs prefs;
    private LinearLayout list;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.initBrand(this);
        prefs = new Prefs(this);
        ScrollView sv = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = U.dp(this, 12);
        list.setPadding(pad, pad, pad, pad);
        sv.addView(list);
        setContentView(sv);
        U.padForSystemBars(sv, false);
        build();
    }

    private void build() {
        list.removeAllViews();
        TextView hint = new TextView(this);
        hint.setText("Tip: swipe left/right on the camera preview to switch templates quickly. "
                + "Fine-tune what each template shows in Settings.");
        hint.setTextColor(0xFFB0B8C0);
        hint.setTextSize(13);
        hint.setPadding(U.dp(this, 4), 0, U.dp(this, 4), U.dp(this, 12));
        list.addView(hint);

        int sel = prefs.template();
        for (int i = 0; i < StampRenderer.NAMES.length; i++) {
            final int idx = i;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(U.round(i == sel ? 0xFF3A3220 : 0xFF22262B, U.dp(this, 14)));
            card.setPadding(U.dp(this, 10), U.dp(this, 10), U.dp(this, 10), U.dp(this, 12));

            FrameLayout frame = new FrameLayout(this);
            PreviewView pv = new PreviewView(this, prefs, i);
            frame.addView(pv, new FrameLayout.LayoutParams(-1, -1));
            frame.setClipToOutline(true);
            frame.setBackground(U.round(0xFF000000, U.dp(this, 10)));
            int w = getResources().getDisplayMetrics().widthPixels - U.dp(this, 44);
            card.addView(frame, new LinearLayout.LayoutParams(-1, w * 3 / 4));

            TextView name = new TextView(this);
            name.setText((i == sel ? "✓  " : "") + StampRenderer.NAMES[i]);
            name.setTextColor(i == sel ? 0xFFFFC107 : 0xFFFFFFFF);
            name.setTextSize(17);
            name.setPadding(U.dp(this, 4), U.dp(this, 10), 0, 0);
            card.addView(name);
            TextView desc = new TextView(this);
            desc.setText(StampRenderer.DESCRIPTIONS[i]);
            desc.setTextColor(0xFFB0B8C0);
            desc.setTextSize(13);
            desc.setPadding(U.dp(this, 4), U.dp(this, 2), 0, 0);
            card.addView(desc);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = U.dp(this, 14);
            list.addView(card, lp);
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    prefs.put(Prefs.TEMPLATE, idx);
                    finish();
                }
            });
        }
    }

    /** Renders a template over a painted sample scene, landscape 4:3. */
    static final class PreviewView extends View {
        private final Prefs prefs;
        private final int template;

        PreviewView(Context c, Prefs p, int t) {
            super(c);
            prefs = p;
            template = t;
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            paintScene(c, w, h);
            StampData d;
            synchronized (Live.data) {
                d = Live.data.hasFix ? Live.data.copy() : StampData.sample();
            }
            d.time = System.currentTimeMillis();
            StampRenderer.draw(c, w, h, d, prefs, Live.map, template);
        }

        static void paintScene(Canvas c, int w, int h) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new LinearGradient(0, 0, 0, h * 0.6f, 0xFF5B9BD5, 0xFFBFE0F5, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
            p.setColor(0xFFFFF3C4);
            c.drawCircle(w * 0.78f, h * 0.2f, h * 0.08f, p);
            Path hills = new Path();
            hills.moveTo(0, h * 0.62f);
            hills.quadTo(w * 0.25f, h * 0.42f, w * 0.5f, h * 0.6f);
            hills.quadTo(w * 0.75f, h * 0.45f, w, h * 0.58f);
            hills.lineTo(w, h);
            hills.lineTo(0, h);
            hills.close();
            p.setColor(0xFF6E9E5A);
            c.drawPath(hills, p);
            p.setShader(new LinearGradient(0, h * 0.7f, 0, h, 0xFF557F45, 0xFF3D5E31, Shader.TileMode.CLAMP));
            c.drawRect(0, h * 0.72f, w, h, p);
            p.setShader(null);
            p.setColor(0xFF8D6E63);
            c.drawRect(w * 0.18f, h * 0.48f, w * 0.34f, h * 0.72f, p);
            p.setColor(0xFFB71C1C);
            Path roof = new Path();
            roof.moveTo(w * 0.15f, h * 0.49f);
            roof.lineTo(w * 0.26f, h * 0.38f);
            roof.lineTo(w * 0.37f, h * 0.49f);
            roof.close();
            c.drawPath(roof, p);
        }
    }
}
