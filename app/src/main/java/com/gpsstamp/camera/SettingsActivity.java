package com.gpsstamp.camera;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** All stamp and camera options, built in code. Changes save instantly and show in the live preview at the top. */
public class SettingsActivity extends Activity {
    private Prefs prefs;
    private LinearLayout list;
    private TemplatesActivity.PreviewView preview;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.initBrand(this);
        prefs = new Prefs(this);
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);

        FrameLayout pf = new FrameLayout(this);
        int w = getResources().getDisplayMetrics().widthPixels;
        preview = new TemplatesActivity.PreviewView(this, prefs, -1);
        pf.addView(preview, new FrameLayout.LayoutParams(-1, -1));
        outer.addView(pf, new LinearLayout.LayoutParams(-1, Math.min(w * 9 / 16, U.dp(this, 260))));

        ScrollView sv = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, U.dp(this, 24));
        sv.addView(list);
        outer.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(outer);
        U.padForSystemBars(outer, false);
        build();
    }

    private void changed() {
        preview.invalidate();
    }

    private void build() {
        section("Template");
        action("Stamp template", new Getter() {
            @Override public String get() { return StampRenderer.NAMES[prefs.template()]; }
        }, new Runnable() {
            @Override public void run() { startActivity(new Intent(SettingsActivity.this, TemplatesActivity.class)); }
        });
        choice("Stamp position", Prefs.POSITION_TOP, new String[]{"Bottom", "Top"}, true);
        choice("Accent colour", Prefs.ACCENT, Prefs.ACCENT_NAMES, false);
        seek("Background opacity", Prefs.OPACITY, 0, 100, 60, "%");
        seek("Text size", Prefs.TEXT_SCALE, 70, 150, 100, "%");

        section("Custom text");
        text("Title / project name", Prefs.TITLE, "Shown instead of the place name, e.g. Site A – Inspection");
        text("Note", Prefs.NOTE, "Extra line, e.g. Plot 42, North gate");

        section("Show on stamp");
        toggle("Map", Prefs.SHOW_MAP, true);
        toggle("Address", Prefs.SHOW_ADDRESS, true);
        toggle("Latitude / longitude", Prefs.SHOW_LATLON, true);
        toggle("Date & time", Prefs.SHOW_DATETIME, true);
        toggle("Time zone (GMT offset)", Prefs.SHOW_TIMEZONE, true);
        toggle("Weather", Prefs.SHOW_WEATHER, true);
        toggle("Compass heading", Prefs.SHOW_COMPASS, true);
        toggle("Altitude", Prefs.SHOW_ALTITUDE, true);
        toggle("GPS accuracy", Prefs.SHOW_ACCURACY, true);
        toggle("Note", Prefs.SHOW_NOTE, true);
        toggle("App tag", Prefs.SHOW_WATERMARK, true);

        section("Map");
        choice("Map type", Prefs.MAP_TYPE, MapTiles.TYPES, false);
        seek("Map zoom", Prefs.MAP_ZOOM, 12, 19, 16, "");

        section("Formats");
        choice("Coordinates", Prefs.COORD_FORMAT, Formats.COORD_FORMATS, false);
        String[] dates = new String[Formats.DATE_FORMATS.length];
        for (int i = 0; i < dates.length; i++) dates[i] = Formats.date(System.currentTimeMillis(), i);
        choice("Date format", Prefs.DATE_FORMAT, dates, false);
        toggle("24-hour time", Prefs.USE_24H, false);
        choice("Units", Prefs.UNITS, new String[]{"Metric (m, °C, km/h)", "Imperial (ft, °F, mph)"}, false);

        section("Photo");
        toggle("Also save original (no stamp)", Prefs.SAVE_ORIGINAL, false);
        seek("JPEG quality", Prefs.JPEG_QUALITY, 60, 100, 92, "");

        section("Video");
        choice("Video quality", Prefs.VIDEO_QUALITY, new String[]{"Standard (720 × 960)", "High (1080 × 1440)"}, false);
        toggle("Record sound", Prefs.RECORD_AUDIO, true);

        section("About");
        action("Privacy policy", new Getter() {
            @Override public String get() { return "How the app handles location, camera and microphone"; }
        }, new Runnable() {
            @Override public void run() { U.openUrl(SettingsActivity.this, getString(R.string.privacy_url)); }
        });
        TextView about = new TextView(this);
        about.setText("GPS Stamp Camera works without any account or login. Photos are saved to Pictures/"
                + PhotoSaver.FOLDER + " with GPS EXIF tags, videos to Movies/" + PhotoSaver.FOLDER + " with the stamp burned in.\n\nMap data © OpenStreetMap contributors, OpenTopoMap, Esri. "
                + "Weather by Open-Meteo.com. Address lookup uses your phone's built-in geocoder.");
        about.setTextColor(0xFFB0B8C0);
        about.setTextSize(13);
        about.setPadding(U.dp(this, 16), U.dp(this, 4), U.dp(this, 16), U.dp(this, 8));
        list.addView(about);
    }

    interface Getter { String get(); }

    // ---------------------------------------------------------------- row builders

    private void section(String title) {
        TextView t = new TextView(this);
        t.setText(title.toUpperCase());
        t.setTextColor(0xFFFFC107);
        t.setTextSize(12);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLetterSpacing(0.08f);
        t.setPadding(U.dp(this, 16), U.dp(this, 22), U.dp(this, 16), U.dp(this, 6));
        list.addView(t);
    }

    private LinearLayout row(String label, String sub) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(U.dp(this, 56));
        r.setPadding(U.dp(this, 16), U.dp(this, 8), U.dp(this, 16), U.dp(this, 8));
        r.setBackgroundResource(android.R.drawable.list_selector_background);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(0xFFFFFFFF);
        l.setTextSize(16);
        texts.addView(l);
        TextView s = new TextView(this);
        s.setTextColor(0xFF9AA4AE);
        s.setTextSize(13);
        s.setTag("sub");
        if (sub != null) s.setText(sub);
        s.setVisibility(sub == null ? View.GONE : View.VISIBLE);
        texts.addView(s);
        r.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        list.addView(r, new LinearLayout.LayoutParams(-1, -2));
        return r;
    }

    private static void setSub(LinearLayout row, String s) {
        TextView t = (TextView) row.findViewWithTag("sub");
        t.setText(s);
        t.setVisibility(View.VISIBLE);
    }

    private void action(String label, final Getter value, final Runnable onClick) {
        final LinearLayout r = row(label, value.get());
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onClick.run(); }
        });
        r.setTag(value);
    }

    private void toggle(String label, final String key, boolean def) {
        LinearLayout r = row(label, null);
        final Switch sw = new Switch(this);
        sw.setChecked(prefs.getBool(key, def));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                prefs.put(key, on);
                changed();
            }
        });
        r.addView(sw);
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sw.toggle(); }
        });
    }

    /** Single-choice dialog; boolKey stores index 1 as true. */
    private void choice(final String label, final String key, final String[] options, final boolean boolKey) {
        final int cur = boolKey ? (prefs.getBool(key, false) ? 1 : 0) : prefs.getInt(key, 0);
        final LinearLayout r = row(label, options[Math.max(0, Math.min(options.length - 1, cur))]);
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int now = boolKey ? (prefs.getBool(key, false) ? 1 : 0) : prefs.getInt(key, 0);
                new AlertDialog.Builder(SettingsActivity.this)
                        .setTitle(label)
                        .setSingleChoiceItems(options, now, new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) {
                                if (boolKey) prefs.put(key, which == 1);
                                else prefs.put(key, which);
                                setSub(r, options[which]);
                                changed();
                                d.dismiss();
                            }
                        })
                        .show();
            }
        });
    }

    private void seek(String label, final String key, final int min, int max, int def, final String suffix) {
        final LinearLayout r = row(label, prefs.getInt(key, def) + suffix);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setGravity(Gravity.START);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(prefs.getInt(key, def) - min);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser) return;
                prefs.put(key, p + min);
                setSub(r, (p + min) + suffix);
                changed();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        r.addView(sb, new LinearLayout.LayoutParams(-1, -2));
    }

    private void text(final String label, final String key, final String hint) {
        String v = prefs.getString(key, "");
        final LinearLayout r = row(label, v.length() > 0 ? v : "Not set");
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                final EditText et = new EditText(SettingsActivity.this);
                et.setText(prefs.getString(key, ""));
                et.setHint(hint);
                et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
                et.setSingleLine(true);
                FrameLayout box = new FrameLayout(SettingsActivity.this);
                int p = U.dp(SettingsActivity.this, 20);
                box.setPadding(p, U.dp(SettingsActivity.this, 8), p, 0);
                box.addView(et);
                new AlertDialog.Builder(SettingsActivity.this)
                        .setTitle(label)
                        .setView(box)
                        .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                String s = et.getText().toString().trim();
                                prefs.put(key, s);
                                setSub(r, s.length() > 0 ? s : "Not set");
                                changed();
                            }
                        })
                        .setNeutralButton("Clear", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                prefs.put(key, "");
                                setSub(r, "Not set");
                                changed();
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        // Refresh "Stamp template" row after returning from the picker.
        for (int i = 0; i < list.getChildCount(); i++) {
            View v = list.getChildAt(i);
            if (v.getTag() instanceof Getter) setSub((LinearLayout) v, ((Getter) v.getTag()).get());
        }
        preview.invalidate();
    }
}
