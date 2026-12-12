package com.gpsstamp.camera;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Draws the GPS stamp onto a canvas. The same code paints the live preview overlay,
 * the template picker thumbnails and the final full-resolution photo, so what you see is what you save.
 */
public final class StampRenderer {
    private StampRenderer() {}

    public static final String[] NAMES = {
            "Classic", "Advanced", "Minimal", "Report", "Coordinates", "Badge", "Ribbon", "Field Log"
    };
    public static final String[] DESCRIPTIONS = {
            "Map, place, address, coordinates and time on a dark card",
            "Classic plus weather, compass, altitude and accuracy chips",
            "Clean text in the corner, no background",
            "Site report bar with title, map and a data table",
            "Large coordinates on a band, ideal for surveying",
            "Compact rounded badge with a round map",
            "Coloured title ribbon on top, details at the bottom",
            "Monospaced data log with every reading"
    };

    private static final String BRAND = "GPS Stamp Camera";
    /** App logo drawn in front of the app tag; set once from resources (see U.initBrand). */
    public static volatile Bitmap logo;

    private static float brandWidth(Paint p) {
        float s = p.getTextSize();
        return (logo != null ? s * 1.35f + s * 0.35f : 0) + p.measureText(BRAND);
    }

    /** Draws logo + "GPS Stamp Camera" starting at x, text baseline at baseline. */
    private static void drawBrand(Canvas c, Paint p, float x, float baseline) {
        Paint.Align old = p.getTextAlign();
        p.setTextAlign(Paint.Align.LEFT);
        float ts = p.getTextSize();
        if (logo != null && !logo.isRecycled()) {
            float sz = ts * 1.35f, cy = baseline - ts * 0.36f;
            c.drawBitmap(logo, null, new RectF(x, cy - sz / 2f, x + sz, cy + sz / 2f), new Paint(Paint.FILTER_BITMAP_FLAG));
            x += sz + ts * 0.35f;
        }
        c.drawText(BRAND, x, baseline, p);
        p.setTextAlign(old);
    }

    /** Drawing context for one render pass. */
    private static final class R {
        Canvas c; int w, h; float u; StampData d; Prefs p; Bitmap map;
        int accent; int bg; boolean top; boolean imperial;
    }

    public static void draw(Canvas c, int w, int h, StampData d, Prefs p, Bitmap map) {
        draw(c, w, h, d, p, map, -1);
    }

    /** @param template template index, or -1 to use the saved preference. */
    public static void draw(Canvas c, int w, int h, StampData d, Prefs p, Bitmap map, int template) {
        R r = new R();
        r.c = c; r.w = w; r.h = h; r.d = d; r.p = p;
        r.map = p.showMap() ? map : null;
        float base = Math.min(w, h);
        r.u = base / 100f * (p.textScale() / 100f);
        r.accent = p.accent();
        r.bg = Color.argb(Math.round(p.opacity() * 2.55f), 0, 0, 0);
        r.top = p.positionTop();
        r.imperial = p.imperial();
        switch (template >= 0 ? template : p.template()) {
            case 1: classic(r, true); break;
            case 2: minimal(r); break;
            case 3: report(r); break;
            case 4: coordinates(r); break;
            case 5: badge(r); break;
            case 6: ribbon(r); break;
            case 7: fieldLog(r); break;
            default: classic(r, false); break;
        }
    }

    // ---------------------------------------------------------------- templates

    /** Template 0 / 1: map on the left, text on the right; "advanced" adds a row of chips. */
    private static void classic(R r, boolean advanced) {
        float u = r.u, m = 2.5f * u, pd = 2.2f * u;
        float cardW = Math.min(r.w - 2 * m, 1.75f * Math.min(r.w, r.h));
        float mapS = r.map != null ? 25f * u : 0;
        float textW = cardW - 2 * pd - (mapS > 0 ? mapS + pd : 0);

        Paint title = text(4.1f * u, Color.WHITE, true);
        Paint body = text(3.0f * u, Color.WHITE, false);
        Paint note = text(2.9f * u, 0xFFE0E0E0, false);
        note.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.ITALIC));

        List<Line> lines = new ArrayList<>();
        String place = placeOrTitle(r);
        for (String s : wrap(place, title, textW, 1)) lines.add(new Line(s, title));
        if (r.p.showAddress() && r.d.address.length() > 0)
            for (String s : wrap(r.d.address, body, textW, 2)) lines.add(new Line(s, body));
        if (r.p.showLatLon()) lines.add(new Line(fit(Formats.coords(r.d, r.p.coordFormat()), body, textW), body));
        if (r.p.showDateTime())
            lines.add(new Line(fit(Formats.dateTime(r.d.time, r.p, r.p.showTimezone()), body, textW), body));
        if (r.p.showNote() && r.p.note().length() > 0)
            for (String s : wrap(r.p.note(), note, textW, 2)) lines.add(new Line(s, note));

        List<String> chips = advanced ? chips(r) : new ArrayList<String>();
        Paint chipP = text(2.7f * u, Color.WHITE, false);
        float chipH = 5.2f * u, chipGap = 1.2f * u;
        List<List<String>> chipRows = flow(chips, chipP, cardW - 2 * pd, 2.4f * u, chipGap);

        float textH = linesHeight(lines, 0.35f * u);
        float upper = Math.max(textH, mapS);
        float chipsH = chipRows.isEmpty() ? 0 : chipRows.size() * chipH + (chipRows.size() - 1) * chipGap + pd * 0.8f;
        float cardH = upper + chipsH + 2 * pd;

        float left = (r.w - cardW) / 2f;
        float topY = r.top ? m + brandSpace(r) : r.h - m - cardH;
        RectF card = new RectF(left, topY, left + cardW, topY + cardH);
        fillRound(r.c, card, 2.4f * u, r.bg);

        if (r.p.showWatermark()) brandTag(r, card);

        if (r.map != null) {
            RectF mr = new RectF(left + pd, topY + pd + (upper - mapS) / 2f, left + pd + mapS, topY + pd + (upper - mapS) / 2f + mapS);
            drawMap(r, mr, 1.6f * u, false);
        }
        float tx = left + pd + (mapS > 0 ? mapS + pd : 0);
        float ty = topY + pd + (upper - textH) / 2f;
        drawLines(r.c, lines, tx, ty, 0.35f * u);

        float cy = topY + pd + upper + pd * 0.8f;
        for (List<String> row : chipRows) {
            float cx = left + pd;
            for (String s : row) {
                float cw = chipP.measureText(s) + 2.4f * u;
                RectF cr = new RectF(cx, cy, cx + cw, cy + chipH);
                fillRound(r.c, cr, chipH / 2f, 0x33FFFFFF);
                strokeRound(r.c, cr, chipH / 2f, withAlpha(r.accent, 170), 0.25f * u);
                drawCentered(r.c, s, cr, chipP);
                cx += cw + chipGap;
            }
            cy += chipH + chipGap;
        }
    }

    /** Template 2: shadowed text lines in the corner, no background. */
    private static void minimal(R r) {
        float u = r.u, m = 3f * u;
        Paint big = text(4.0f * u, Color.WHITE, true);
        Paint small = text(3.0f * u, Color.WHITE, false);
        shadow(big, u); shadow(small, u);
        big.setTextAlign(Paint.Align.RIGHT);
        small.setTextAlign(Paint.Align.RIGHT);
        float maxW = r.w * 0.8f;

        List<Line> lines = new ArrayList<>();
        lines.add(new Line(fit(placeOrTitle(r), big, maxW), big));
        if (r.p.showLatLon()) lines.add(new Line(fit(Formats.coordsShort(r.d, r.p.coordFormat()), small, maxW), small));
        if (r.p.showDateTime()) lines.add(new Line(fit(Formats.dateTime(r.d.time, r.p, false), small, maxW), small));
        if (r.p.showWeather() && r.d.hasWeather())
            lines.add(new Line(Formats.weatherEmoji(r.d.weatherCode) + " " + Formats.temp(r.d.tempC, r.imperial), small));
        if (r.p.showNote() && r.p.note().length() > 0) lines.add(new Line(fit(r.p.note(), small, maxW), small));

        float h = linesHeight(lines, 0.4f * u);
        float y = r.top ? m : r.h - m - h;
        drawLines(r.c, lines, r.w - m, y, 0.4f * u);

        if (r.map != null) {
            float s = 18f * u;
            RectF mr = new RectF(m, r.top ? m : r.h - m - s, m + s, r.top ? m + s : r.h - m);
            drawMap(r, mr, 1.4f * u, false);
            Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
            border.setStyle(Paint.Style.STROKE);
            border.setStrokeWidth(0.4f * u);
            border.setColor(Color.WHITE);
            r.c.drawRoundRect(mr, 1.4f * u, 1.4f * u, border);
        }
    }

    /** Template 3: full-width report bar with a coloured header and a key/value table. */
    private static void report(R r) {
        float u = r.u, pd = 2f * u;
        float headH = 6.5f * u;
        Paint headL = text(3.2f * u, contrastOn(r.accent), true);
        Paint headR = text(2.8f * u, contrastOn(r.accent), false);
        headR.setTextAlign(Paint.Align.RIGHT);
        Paint key = text(2.6f * u, withAlpha(r.accent, 255), true);
        Paint val = text(2.8f * u, Color.WHITE, false);

        float mapS = r.map != null ? 27f * u : 0;
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Location", r.d.place.length() > 0 ? r.d.place : "Locating…"});
        if (r.p.showAddress() && r.d.address.length() > 0) rows.add(new String[]{"Address", r.d.address});
        if (r.p.showLatLon()) rows.add(new String[]{"Coordinates", Formats.coordsShort(r.d, r.p.coordFormat())});
        String alt = r.d.hasAlt ? Formats.distance(r.d.alt, r.imperial) : "--";
        if (r.p.showAltitude() || r.p.showAccuracy()) {
            String s = (r.p.showAltitude() ? "Alt " + alt : "")
                    + (r.p.showAltitude() && r.p.showAccuracy() ? "   " : "")
                    + (r.p.showAccuracy() ? "Acc " + Formats.accuracy(r.d.accuracy, r.imperial) : "");
            rows.add(new String[]{"Elevation", s});
        }
        if (r.p.showCompass() && !Float.isNaN(r.d.heading)) rows.add(new String[]{"Heading", Formats.heading(r.d.heading)});
        if (r.p.showWeather() && r.d.hasWeather()) rows.add(new String[]{"Weather", weatherLine(r)});
        if (r.p.showNote() && r.p.note().length() > 0) rows.add(new String[]{"Note", r.p.note()});

        // Key column is as wide as the longest label, so "COORDINATES" never runs into its value.
        float keyW = 0;
        for (String[] row : rows) keyW = Math.max(keyW, key.measureText(row[0].toUpperCase(Locale.US)));
        keyW += 2f * u;
        float valW = r.w - 2 * pd - keyW - (mapS > 0 ? mapS + pd : 0);

        List<Line> keys = new ArrayList<>();
        List<Line> vals = new ArrayList<>();
        float lineGap = 0.3f * u;
        float tableH = 0;
        List<float[]> rowY = new ArrayList<>();
        for (String[] row : rows) {
            List<String> wrapped = wrap(row[1], val, valW, row[0].equals("Address") ? 2 : 1);
            float rh = wrapped.size() * (lineH(val) + lineGap);
            rowY.add(new float[]{tableH});
            keys.add(new Line(row[0].toUpperCase(Locale.US), key));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < wrapped.size(); i++) { if (i > 0) sb.append('\n'); sb.append(wrapped.get(i)); }
            vals.add(new Line(sb.toString(), val));
            tableH += rh + 0.6f * u;
        }
        float bodyH = Math.max(tableH, mapS) + 2 * pd;
        float total = headH + bodyH;
        float y0 = r.top ? 0 : r.h - total;

        Paint fill = new Paint();
        fill.setColor(r.accent);
        r.c.drawRect(0, y0, r.w, y0 + headH, fill);
        String title = r.p.title().length() > 0 ? r.p.title() : "SITE REPORT";
        float baseY = y0 + headH / 2f - (headL.ascent() + headL.descent()) / 2f;
        String dt = r.p.showDateTime() ? Formats.dateTime(r.d.time, r.p, r.p.showTimezone()) : "";
        float dtW = headR.measureText(dt);
        r.c.drawText(fit(title.toUpperCase(Locale.getDefault()), headL, r.w - 3 * pd - dtW), pd, baseY, headL);
        r.c.drawText(dt, r.w - pd, y0 + headH / 2f - (headR.ascent() + headR.descent()) / 2f, headR);

        fill.setColor(Color.argb(Math.max(170, Color.alpha(r.bg)), 12, 14, 18));
        r.c.drawRect(0, y0 + headH, r.w, y0 + total, fill);

        float bodyTop = y0 + headH + pd;
        if (r.map != null) {
            RectF mr = new RectF(pd, bodyTop + (bodyH - 2 * pd - mapS) / 2f, pd + mapS, bodyTop + (bodyH - 2 * pd - mapS) / 2f + mapS);
            drawMap(r, mr, 1f * u, false);
        }
        float kx = pd + (mapS > 0 ? mapS + pd : 0);
        float ty = bodyTop + (bodyH - 2 * pd - tableH) / 2f;
        for (int i = 0; i < keys.size(); i++) {
            float yy = ty + rowY.get(i)[0];
            float kBase = yy - val.ascent() + (lineH(val) - lineH(key)) / 2f;
            r.c.drawText(keys.get(i).text, kx, kBase, key);
            float vy = yy - val.ascent();
            for (String s : vals.get(i).text.split("\n")) {
                r.c.drawText(s, kx + keyW, vy, val);
                vy += lineH(val) + lineGap;
            }
        }
        if (r.p.showWatermark()) {
            Paint wm = text(2.2f * u, 0x99FFFFFF, false);
            drawBrand(r.c, wm, r.w - pd - brandWidth(wm), y0 + total - pd * 0.5f);
        }
    }

    /** Template 4: big coordinates on a translucent band with an accent rule. */
    private static void coordinates(R r) {
        float u = r.u, pd = 2.4f * u;
        int fmt = r.p.coordFormat();
        Paint big = text(6.2f * u, Color.WHITE, true);
        big.setTextAlign(Paint.Align.CENTER);
        Paint small = text(2.9f * u, 0xFFE6E6E6, false);
        small.setTextAlign(Paint.Align.CENTER);
        float maxW = r.w - 2 * pd;

        List<Line> lines = new ArrayList<>();
        if (!r.d.hasFix) {
            lines.add(new Line("Waiting for GPS…", big));
        } else if (fmt == 0) {
            lines.add(new Line(fit(String.format(Locale.US, "%.6f, %.6f", r.d.lat, r.d.lon), big, maxW), big));
        } else if (fmt == 3) {
            lines.add(new Line(fit(Formats.utm(r.d.lat, r.d.lon), big, maxW), big));
        } else {
            lines.add(new Line(fit(Formats.lat(r.d.lat, fmt), big, maxW), big));
            lines.add(new Line(fit(Formats.lon(r.d.lon, fmt), big, maxW), big));
        }
        StringBuilder sub = new StringBuilder();
        if (r.p.showAltitude() && r.d.hasAlt) sub.append("Alt ").append(Formats.distance(r.d.alt, r.imperial));
        if (r.p.showAccuracy() && r.d.accuracy >= 0) {
            if (sub.length() > 0) sub.append("   •   ");
            sub.append(Formats.accuracy(r.d.accuracy, r.imperial));
        }
        if (r.p.showCompass() && !Float.isNaN(r.d.heading)) {
            if (sub.length() > 0) sub.append("   •   ");
            sub.append(Formats.heading(r.d.heading));
        }
        if (sub.length() > 0) lines.add(new Line(fit(sub.toString(), small, maxW), small));
        if (r.p.showDateTime()) lines.add(new Line(fit(Formats.dateTime(r.d.time, r.p, r.p.showTimezone()), small, maxW), small));
        if (r.p.showAddress() && r.d.place.length() > 0) lines.add(new Line(fit(r.d.place, small, maxW), small));
        if (r.p.showNote() && r.p.note().length() > 0) lines.add(new Line(fit(r.p.note(), small, maxW), small));

        float h = linesHeight(lines, 0.5f * u) + 2 * pd;
        float y0 = r.top ? 0 : r.h - h;
        Paint fill = new Paint();
        fill.setColor(r.bg);
        r.c.drawRect(0, y0, r.w, y0 + h, fill);
        fill.setColor(r.accent);
        float rule = 0.7f * u;
        if (r.top) r.c.drawRect(0, y0 + h - rule, r.w, y0 + h, fill);
        else r.c.drawRect(0, y0, r.w, y0 + rule, fill);
        drawLines(r.c, lines, r.w / 2f, y0 + pd, 0.5f * u);

        if (r.map != null) {
            float s = 16f * u;
            float my = r.top ? y0 + h + 2 * u : y0 - s - 2 * u;
            RectF mr = new RectF(r.w - s - 2.5f * u, my, r.w - 2.5f * u, my + s);
            drawMap(r, mr, s / 2f, true);
        }
        if (r.p.showWatermark()) {
            Paint wm = text(2.2f * u, 0xCCFFFFFF, false);
            shadow(wm, u);
            float wy = r.top ? y0 + h + 4f * u : y0 - 1.5f * u;
            drawBrand(r.c, wm, 2.5f * u, wy);
        }
    }

    /** Template 5: compact pill-shaped badge with a circular map, bottom-left. */
    private static void badge(R r) {
        float u = r.u, m = 3f * u, pd = 1.8f * u;
        float mapD = r.map != null ? 17f * u : 0;
        float maxTextW = Math.min(r.w, r.h) * 0.62f;
        Paint t = text(3.4f * u, Color.WHITE, true);
        Paint s = text(2.6f * u, 0xFFEAEAEA, false);

        List<Line> lines = new ArrayList<>();
        lines.add(new Line(fit(shortPlace(r), t, maxTextW), t));
        if (r.p.showLatLon()) lines.add(new Line(fit(Formats.coordsShort(r.d, r.p.coordFormat()), s, maxTextW), s));
        if (r.p.showDateTime()) lines.add(new Line(fit(Formats.dateTime(r.d.time, r.p, false), s, maxTextW), s));
        if (r.p.showWeather() && r.d.hasWeather())
            lines.add(new Line(fit(Formats.weatherEmoji(r.d.weatherCode) + " " + Formats.temp(r.d.tempC, r.imperial)
                    + (r.p.showCompass() && !Float.isNaN(r.d.heading) ? "   🧭 " + Formats.heading(r.d.heading) : ""), s, maxTextW), s));
        else if (r.p.showCompass() && !Float.isNaN(r.d.heading))
            lines.add(new Line("🧭 " + Formats.heading(r.d.heading), s));

        float textW = 0;
        for (Line l : lines) textW = Math.max(textW, l.paint.measureText(l.text));
        float textH = linesHeight(lines, 0.3f * u);
        float inner = Math.max(textH, mapD);
        float h = inner + 2 * pd;
        float w = pd + (mapD > 0 ? mapD + pd * 1.3f : pd) + textW + pd * 2.2f;
        float y0 = r.top ? m : r.h - m - h;
        RectF card = new RectF(m, y0, m + w, y0 + h);
        fillRound(r.c, card, h / 2f, r.bg);
        strokeRound(r.c, card, h / 2f, r.accent, 0.45f * u);
        if (r.map != null) {
            RectF mr = new RectF(m + pd, y0 + pd + (inner - mapD) / 2f, m + pd + mapD, y0 + pd + (inner - mapD) / 2f + mapD);
            drawMap(r, mr, mapD / 2f, true);
        }
        float tx = m + pd + (mapD > 0 ? mapD + pd * 1.3f : pd);
        drawLines(r.c, lines, tx, y0 + pd + (inner - textH) / 2f, 0.3f * u);
        if (r.p.showWatermark()) {
            Paint wm = text(2.1f * u, 0xCCFFFFFF, false);
            shadow(wm, u);
            float wy = r.top ? card.bottom + 3f * u : card.top - 1.2f * u;
            drawBrand(r.c, wm, m + 1.5f * u, wy);
        }
    }

    /** Template 6: coloured title ribbon on top and a gradient detail band at the bottom. */
    private static void ribbon(R r) {
        float u = r.u, pd = 2.2f * u;
        float ribH = 6f * u;
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(withAlpha(r.accent, 235));
        r.c.drawRect(0, 0, r.w, ribH, fill);
        int on = contrastOn(r.accent);
        Paint rl = text(3.0f * u, on, true);
        Paint rr = text(2.7f * u, on, false);
        rr.setTextAlign(Paint.Align.RIGHT);
        String title = r.p.title().length() > 0 ? r.p.title() : shortPlace(r);
        String dt = r.p.showDateTime() ? Formats.dateTime(r.d.time, r.p, false) : "";
        float cy = ribH / 2f;
        r.c.drawText(dt, r.w - pd, cy - (rr.ascent() + rr.descent()) / 2f, rr);
        r.c.drawText(fit(title, rl, r.w - 3 * pd - rr.measureText(dt)), pd, cy - (rl.ascent() + rl.descent()) / 2f, rl);

        Paint big = text(3.5f * u, Color.WHITE, true);
        Paint small = text(2.8f * u, 0xFFEFEFEF, false);
        shadow(big, u * 0.6f); shadow(small, u * 0.6f);
        float mapS = r.map != null ? 20f * u : 0;
        float textW = r.w - 2 * pd - (mapS > 0 ? mapS + pd : 0);
        List<Line> lines = new ArrayList<>();
        if (r.p.showAddress() && r.d.address.length() > 0) {
            for (String s : wrap(r.d.address, big, textW, 2)) lines.add(new Line(s, big));
        } else {
            lines.add(new Line(fit(placeOrTitle(r), big, textW), big));
        }
        StringBuilder sb = new StringBuilder();
        if (r.p.showLatLon()) sb.append(Formats.coordsShort(r.d, r.p.coordFormat()));
        if (r.p.showAltitude() && r.d.hasAlt) sb.append(sb.length() > 0 ? "  |  " : "").append("Alt ").append(Formats.distance(r.d.alt, r.imperial));
        if (sb.length() > 0) lines.add(new Line(fit(sb.toString(), small, textW), small));
        StringBuilder sb2 = new StringBuilder();
        if (r.p.showWeather() && r.d.hasWeather()) sb2.append(weatherLine(r));
        if (r.p.showCompass() && !Float.isNaN(r.d.heading)) sb2.append(sb2.length() > 0 ? "  |  " : "").append(Formats.heading(r.d.heading));
        if (r.p.showAccuracy() && r.d.accuracy >= 0) sb2.append(sb2.length() > 0 ? "  |  " : "").append(Formats.accuracy(r.d.accuracy, r.imperial));
        if (sb2.length() > 0) lines.add(new Line(fit(sb2.toString(), small, textW), small));
        if (r.p.showNote() && r.p.note().length() > 0) lines.add(new Line(fit(r.p.note(), small, textW), small));
        if (r.p.showWatermark()) {
            Paint wm = text(2.1f * u, 0xBBFFFFFF, false);
            lines.add(new Line(BRAND, wm));
        }

        float textH = linesHeight(lines, 0.35f * u);
        float bandH = Math.max(textH, mapS) + 2 * pd;
        float gradH = bandH + 8f * u;
        Paint g = new Paint();
        int a = Math.max(120, Color.alpha(r.bg));
        g.setShader(new LinearGradient(0, r.h - gradH, 0, r.h, 0x00000000, Color.argb(a, 0, 0, 0), Shader.TileMode.CLAMP));
        r.c.drawRect(0, r.h - gradH, r.w, r.h, g);
        float y0 = r.h - bandH;
        drawLines(r.c, lines, pd, y0 + pd + (bandH - 2 * pd - textH) / 2f, 0.35f * u);
        if (r.map != null) {
            RectF mr = new RectF(r.w - pd - mapS, y0 + (bandH - mapS) / 2f, r.w - pd, y0 + (bandH + mapS) / 2f);
            drawMap(r, mr, 1.6f * u, false);
            strokeRound(r.c, mr, 1.6f * u, r.accent, 0.4f * u);
        }
    }

    /** Template 7: monospaced field log with every reading, map on the right. */
    private static void fieldLog(R r) {
        float u = r.u, m = 2.5f * u, pd = 2f * u;
        float cardW = Math.min(r.w - 2 * m, 1.75f * Math.min(r.w, r.h));
        float mapS = r.map != null ? 24f * u : 0;
        float textW = cardW - 2 * pd - (mapS > 0 ? mapS + pd : 0);

        Paint head = text(3.0f * u, r.accent, true);
        head.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        Paint mono = text(2.55f * u, Color.WHITE, false);
        mono.setTypeface(Typeface.MONOSPACE);

        String id = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date(r.d.time));
        List<Line> lines = new ArrayList<>();
        String t = r.p.title().length() > 0 ? r.p.title().toUpperCase(Locale.getDefault()) : "FIELD LOG";
        lines.add(new Line(fit(t + "  #" + id, head, textW), head));
        if (r.p.showLatLon()) {
            int fmt = r.p.coordFormat();
            if (fmt == 3) {
                lines.add(new Line(fit("UTM  : " + (r.d.hasFix ? Formats.utm(r.d.lat, r.d.lon) : "--"), mono, textW), mono));
            } else {
                lines.add(new Line(fit("LAT  : " + (r.d.hasFix ? Formats.lat(r.d.lat, fmt) : "--"), mono, textW), mono));
                lines.add(new Line(fit("LON  : " + (r.d.hasFix ? Formats.lon(r.d.lon, fmt) : "--"), mono, textW), mono));
            }
        }
        if (r.p.showAltitude()) lines.add(new Line("ALT  : " + (r.d.hasAlt ? Formats.distance(r.d.alt, r.imperial) : "--"), mono));
        if (r.p.showAccuracy()) lines.add(new Line("ACC  : " + Formats.accuracy(r.d.accuracy, r.imperial), mono));
        if (r.p.showCompass()) lines.add(new Line("HDG  : " + Formats.heading(r.d.heading), mono));
        if (r.p.showDateTime()) {
            lines.add(new Line(fit("DATE : " + Formats.date(r.d.time, r.p.dateFormat()), mono, textW), mono));
            lines.add(new Line(fit("TIME : " + Formats.time(r.d.time, r.p.use24h())
                    + (r.p.showTimezone() ? " " + Formats.gmtOffset(r.d.time) : ""), mono, textW), mono));
        }
        if (r.p.showWeather() && r.d.hasWeather())
            lines.add(new Line(fit("WX   : " + Formats.temp(r.d.tempC, r.imperial) + " "
                    + Formats.weatherText(r.d.weatherCode)
                    + (r.d.humidity >= 0 ? " RH" + r.d.humidity + "%" : ""), mono, textW), mono));
        if (r.p.showAddress()) {
            String addr = r.d.address.length() > 0 ? r.d.address : (r.d.place.length() > 0 ? r.d.place : "--");
            List<String> w = wrap(addr, mono, textW - mono.measureText("ADDR : "), 2);
            for (int i = 0; i < w.size(); i++) lines.add(new Line((i == 0 ? "ADDR : " : "       ") + w.get(i), mono));
        }
        if (r.p.showNote() && r.p.note().length() > 0)
            lines.add(new Line(fit("NOTE : " + r.p.note(), mono, textW), mono));

        float textH = linesHeight(lines, 0.3f * u);
        float inner = Math.max(textH, mapS);
        float cardH = inner + 2 * pd;
        float left = (r.w - cardW) / 2f;
        float y0 = r.top ? m + brandSpace(r) : r.h - m - cardH;
        RectF card = new RectF(left, y0, left + cardW, y0 + cardH);
        fillRound(r.c, card, 1f * u, Color.argb(Math.max(150, Color.alpha(r.bg)), 6, 10, 8));
        Paint bar = new Paint();
        bar.setColor(r.accent);
        r.c.drawRect(card.left, card.top, card.left + 0.8f * u, card.bottom, bar);
        if (r.p.showWatermark()) brandTag(r, card);
        drawLines(r.c, lines, left + pd + 0.6f * u, y0 + pd + (inner - textH) / 2f, 0.3f * u);
        if (r.map != null) {
            RectF mr = new RectF(card.right - pd - mapS, y0 + pd + (inner - mapS) / 2f, card.right - pd, y0 + pd + (inner + mapS) / 2f);
            drawMap(r, mr, 0.6f * u, false);
            drawCrosshair(r.c, mr, u);
        }
    }

    // ---------------------------------------------------------------- pieces

    private static List<String> chips(R r) {
        List<String> out = new ArrayList<>();
        StampData d = r.d;
        if (r.p.showWeather() && d.hasWeather()) {
            out.add(Formats.weatherEmoji(d.weatherCode) + " " + Formats.temp(d.tempC, r.imperial));
            if (d.humidity >= 0) out.add("💧 " + d.humidity + "%");
            if (!Double.isNaN(d.windKmh)) out.add("🌬️ " + Formats.speed(d.windKmh, r.imperial));
            if (!Double.isNaN(d.pressureHpa)) out.add(String.format(Locale.US, "%.0f hPa", d.pressureHpa));
        }
        if (r.p.showCompass() && !Float.isNaN(d.heading)) out.add("🧭 " + Formats.heading(d.heading));
        if (r.p.showAltitude() && d.hasAlt) out.add("⛰️ " + Formats.distance(d.alt, r.imperial));
        if (r.p.showAccuracy() && d.accuracy >= 0) out.add("🎯 " + Formats.accuracy(d.accuracy, r.imperial));
        return out;
    }

    private static String weatherLine(R r) {
        StampData d = r.d;
        String s = Formats.weatherEmoji(d.weatherCode) + " " + Formats.temp(d.tempC, r.imperial) + " " + Formats.weatherText(d.weatherCode);
        if (d.humidity >= 0) s += ", " + d.humidity + "% RH";
        if (!Double.isNaN(d.windKmh)) s += ", wind " + Formats.speed(d.windKmh, r.imperial);
        return s;
    }

    private static String placeOrTitle(R r) {
        String t = r.p.title();
        if (t.length() > 0) return t;
        if (r.d.place.length() > 0) return r.d.place;
        return r.d.hasFix ? "Current location" : "Locating…";
    }

    private static String shortPlace(R r) {
        if (r.p.title().length() > 0) return r.p.title();
        String p = r.d.place;
        if (p.length() == 0) return r.d.hasFix ? "Current location" : "Locating…";
        int i = p.indexOf(',');
        return i > 0 ? p.substring(0, i) : p;
    }

    private static float brandSpace(R r) {
        return r.p.showWatermark() ? 4f * r.u : 0;
    }

    /** Small "pin + app name" tag sitting just outside a card, top-right. */
    private static void brandTag(R r, RectF card) {
        float u = r.u;
        Paint p = text(2.2f * u, Color.WHITE, true);
        float tw = brandWidth(p) + 2.4f * u;
        float th = 3.6f * u;
        float y = card.top - th - 0.4f * u;
        RectF tag = new RectF(card.right - tw, y, card.right, y + th);
        fillRound(r.c, tag, 0.8f * u, r.bg);
        drawBrand(r.c, p, tag.left + 1.2f * u, tag.centerY() - (p.ascent() + p.descent()) / 2f);
    }

    private static void drawMap(R r, RectF dst, float radius, boolean circle) {
        Canvas c = r.c;
        c.save();
        Path clip = new Path();
        if (circle) clip.addOval(dst, Path.Direction.CW);
        else clip.addRoundRect(dst, radius, radius, Path.Direction.CW);
        c.clipPath(clip);
        Bitmap map = r.map;
        if (map != null && !map.isRecycled()) {
            int s = Math.min(map.getWidth(), map.getHeight());
            // Show the central ~62% of the fetched area so the map reads clearly at small sizes.
            int crop = Math.round(s * 0.62f);
            int x = (map.getWidth() - crop) / 2, y = (map.getHeight() - crop) / 2;
            Paint bp = new Paint(Paint.FILTER_BITMAP_FLAG);
            c.drawBitmap(map, new Rect(x, y, x + crop, y + crop), dst, bp);
        } else {
            Paint bg = new Paint();
            bg.setColor(0xFF37474F);
            c.drawRect(dst, bg);
            Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
            grid.setColor(0x55FFFFFF);
            grid.setStrokeWidth(Math.max(1f, dst.width() / 120f));
            for (int i = 1; i < 4; i++) {
                float gx = dst.left + dst.width() * i / 4f, gy = dst.top + dst.height() * i / 4f;
                c.drawLine(gx, dst.top, gx, dst.bottom, grid);
                c.drawLine(dst.left, gy, dst.right, gy, grid);
            }
        }
        drawPin(c, dst.centerX(), dst.centerY(), dst.width() / 9f);
        if (map != null) {
            Paint at = text(Math.max(6f, dst.width() / 16f), 0xFF333333, false);
            at.setTextAlign(Paint.Align.CENTER);
            String attribution = MapTiles.attribution(r.p.mapType());
            float tw = at.measureText(attribution) + dst.width() / 20f;
            float th = at.getTextSize() * 1.3f;
            Paint abg = new Paint();
            abg.setColor(0xB3FFFFFF);
            float ax = dst.centerX(), ay = circle ? dst.bottom - dst.height() * 0.12f : dst.bottom;
            c.drawRect(ax - tw / 2f, ay - th, ax + tw / 2f, ay, abg);
            c.drawText(attribution, ax, ay - th * 0.25f, at);
        }
        c.restore();
    }

    private static void drawPin(Canvas c, float x, float tipY, float size) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFE53935);
        float r = size * 0.55f;
        float cy = tipY - size * 1.1f;
        Path pin = new Path();
        pin.moveTo(x, tipY);
        pin.lineTo(x - r * 0.85f, cy + r * 0.45f);
        pin.lineTo(x + r * 0.85f, cy + r * 0.45f);
        pin.close();
        p.setShadowLayer(size * 0.2f, 0, size * 0.08f, 0x66000000);
        c.drawPath(pin, p);
        c.drawCircle(x, cy, r, p);
        p.clearShadowLayer();
        p.setColor(Color.WHITE);
        c.drawCircle(x, cy, r * 0.42f, p);
    }

    private static void drawCrosshair(Canvas c, RectF r, float u) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x99000000);
        p.setStrokeWidth(0.2f * u);
        c.drawLine(r.left, r.centerY(), r.right, r.centerY(), p);
        c.drawLine(r.centerX(), r.top, r.centerX(), r.bottom, p);
    }

    // ---------------------------------------------------------------- text helpers

    private static final class Line {
        final String text; final Paint paint;
        Line(String t, Paint p) { text = t; paint = p; }
    }

    private static Paint text(float size, int color, boolean bold) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTextSize(size);
        p.setColor(color);
        p.setTypeface(bold ? Typeface.create("sans-serif-medium", Typeface.BOLD) : Typeface.create("sans-serif", Typeface.NORMAL));
        return p;
    }

    private static void shadow(Paint p, float u) {
        p.setShadowLayer(0.6f * u, 0, 0.2f * u, 0xCC000000);
    }

    private static float lineH(Paint p) {
        return p.descent() - p.ascent();
    }

    private static float linesHeight(List<Line> lines, float gap) {
        float h = 0;
        for (int i = 0; i < lines.size(); i++) h += lineH(lines.get(i).paint) + (i > 0 ? gap : 0);
        return h;
    }

    private static void drawLines(Canvas c, List<Line> lines, float x, float y, float gap) {
        float yy = y;
        for (int i = 0; i < lines.size(); i++) {
            Line l = lines.get(i);
            if (i > 0) yy += gap;
            if (l.text == BRAND) drawBrand(c, l.paint, x, yy - l.paint.ascent());
            else c.drawText(l.text, x, yy - l.paint.ascent(), l.paint);
            yy += lineH(l.paint);
        }
    }

    private static void drawCentered(Canvas c, String s, RectF r, Paint p) {
        Paint.Align old = p.getTextAlign();
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText(s, r.centerX(), r.centerY() - (p.ascent() + p.descent()) / 2f, p);
        p.setTextAlign(old);
    }

    /** Truncate with an ellipsis so the text fits in maxW. */
    static String fit(String s, Paint p, float maxW) {
        if (s == null) return "";
        if (p.measureText(s) <= maxW) return s;
        String ell = "…";
        int n = p.breakText(s, true, Math.max(0, maxW - p.measureText(ell)), null);
        return s.substring(0, Math.max(0, n)).trim() + ell;
    }

    /** Word-wrap into at most maxLines lines; the last line is ellipsized. */
    static List<String> wrap(String s, Paint p, float maxW, int maxLines) {
        List<String> out = new ArrayList<>();
        if (s == null || s.trim().length() == 0) return out;
        String[] words = s.trim().split("\\s+");
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String trial = cur.length() == 0 ? words[i] : cur + " " + words[i];
            if (cur.length() == 0 || p.measureText(trial) <= maxW) {
                cur = new StringBuilder(trial);
            } else if (out.size() == maxLines - 1) {
                StringBuilder rest = new StringBuilder(cur);
                for (int k = i; k < words.length; k++) rest.append(' ').append(words[k]);
                out.add(fit(rest.toString(), p, maxW));
                return out;
            } else {
                out.add(fit(cur.toString(), p, maxW));
                cur = new StringBuilder(words[i]);
            }
        }
        if (cur.length() > 0) out.add(fit(cur.toString(), p, maxW));
        return out;
    }

    /** Lay chips out in rows that fit maxW. */
    private static List<List<String>> flow(List<String> items, Paint p, float maxW, float padX, float gap) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        float x = 0;
        for (String s : items) {
            float w = p.measureText(s) + padX;
            if (!row.isEmpty() && x + w > maxW) {
                rows.add(row);
                row = new ArrayList<>();
                x = 0;
            }
            row.add(s);
            x += w + gap;
        }
        if (!row.isEmpty()) rows.add(row);
        return rows;
    }

    private static void fillRound(Canvas c, RectF r, float rad, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        c.drawRoundRect(r, rad, rad, p);
    }

    private static void strokeRound(Canvas c, RectF r, float rad, int color, float width) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setColor(color);
        c.drawRoundRect(r, rad, rad, p);
    }

    private static int withAlpha(int color, int a) {
        return (color & 0x00FFFFFF) | (a << 24);
    }

    private static int contrastOn(int color) {
        double l = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color);
        return l > 150 ? 0xFF111111 : Color.WHITE;
    }
}
