// Browser-canvas port of app/src/main/java/com/gpsstamp/camera/StampRenderer.java.
// Used only to draw the store screenshots so the stamps match what the app produces.
(function () {
  const BRAND = "GPS Stamp Camera";
  let LOGO = null;
  window.setStampLogo = (img) => { LOGO = img; };
  function brandWidth(ctx, p) { return (LOGO ? p.size * 1.7 : 0) + measure(ctx, p, BRAND); }
  function drawBrand(ctx, p, x, baseline) {
    const q = Object.assign({}, p, { align: "left" });
    if (LOGO) { const sz = p.size * 1.35, cy = baseline - p.size * 0.36; ctx.drawImage(LOGO, x, cy - sz / 2, sz, sz); x += sz + p.size * 0.35; }
    text(ctx, q, BRAND, x, baseline);
  }
  const ACCENTS = ["#FFC107", "#4CAF50", "#2196F3", "#F44336", "#FFFFFF", "#AB47BC", "#FF7043", "#26C6DA"];

  function rgba(hex, a) {
    const n = parseInt(hex.slice(1), 16);
    return `rgba(${(n >> 16) & 255},${(n >> 8) & 255},${n & 255},${a})`;
  }
  function contrastOn(hex) {
    const n = parseInt(hex.slice(1), 16);
    const l = 0.299 * ((n >> 16) & 255) + 0.587 * ((n >> 8) & 255) + 0.114 * (n & 255);
    return l > 150 ? "#111111" : "#FFFFFF";
  }

  // ---- "Paint"
  function paint(size, color, bold, family) {
    return { size, color, bold, family: family || "Roboto", align: "left", shadow: 0, italic: false };
  }
  function font(p) {
    return `${p.italic ? "italic " : ""}${p.bold ? "700" : "400"} ${p.size}px ${p.family}, "Noto Color Emoji"`;
  }
  function measure(ctx, p, s) { ctx.font = font(p); return ctx.measureText(s).width; }
  function ascent(p) { return p.size * 0.93; }
  function lineH(p) { return p.size * 1.17; }
  function text(ctx, p, s, x, baseline) {
    ctx.save();
    ctx.font = font(p);
    ctx.fillStyle = p.color;
    ctx.textAlign = p.align;
    ctx.textBaseline = "alphabetic";
    if (p.shadow) { ctx.shadowColor = "rgba(0,0,0,.8)"; ctx.shadowBlur = p.shadow * 1.2; ctx.shadowOffsetY = p.shadow * 0.33; }
    ctx.fillText(s, x, baseline);
    ctx.restore();
  }
  function fit(ctx, s, p, maxW) {
    if (measure(ctx, p, s) <= maxW) return s;
    let lo = 0, hi = s.length;
    while (lo < hi) { const m = (lo + hi + 1) >> 1; if (measure(ctx, p, s.slice(0, m) + "…") <= maxW) lo = m; else hi = m - 1; }
    return s.slice(0, lo).trim() + "…";
  }
  function wrap(ctx, s, p, maxW, maxLines) {
    const out = [];
    if (!s) return out;
    const words = s.trim().split(/\s+/);
    let cur = "";
    for (let i = 0; i < words.length; i++) {
      const trial = cur ? cur + " " + words[i] : words[i];
      if (!cur || measure(ctx, p, trial) <= maxW) cur = trial;
      else if (out.length === maxLines - 1) { out.push(fit(ctx, [cur].concat(words.slice(i)).join(" "), p, maxW)); return out; }
      else { out.push(fit(ctx, cur, p, maxW)); cur = words[i]; }
    }
    if (cur) out.push(fit(ctx, cur, p, maxW));
    return out;
  }
  function linesHeight(lines, gap) { return lines.reduce((h, l, i) => h + lineH(l.p) + (i ? gap : 0), 0); }
  function drawLines(ctx, lines, x, y, gap) {
    let yy = y;
    lines.forEach((l, i) => { if (i) yy += gap; if (l.t === BRAND) drawBrand(ctx, l.p, x, yy + ascent(l.p)); else text(ctx, l.p, l.t, x, yy + ascent(l.p)); yy += lineH(l.p); });
  }
  function roundRect(ctx, x, y, w, h, r) { ctx.beginPath(); ctx.roundRect(x, y, w, h, r); }
  function fillRound(ctx, x, y, w, h, r, color) { roundRect(ctx, x, y, w, h, r); ctx.fillStyle = color; ctx.fill(); }
  function strokeRound(ctx, x, y, w, h, r, color, lw) { roundRect(ctx, x, y, w, h, r); ctx.strokeStyle = color; ctx.lineWidth = lw; ctx.stroke(); }
  function centered(ctx, s, x, y, w, h, p) {
    const q = Object.assign({}, p, { align: "center" });
    text(ctx, q, s, x + w / 2, y + h / 2 + p.size * 0.35);
  }

  // ---- formats (subset of Formats.java)
  const pad = (n, w) => String(n).padStart(w, "0");
  function axis(v, fmt, hemi) {
    const a = Math.abs(v);
    if (fmt === 1) {
      let deg = Math.floor(a), minF = (a - deg) * 60, min = Math.floor(minF), sec = (minF - min) * 60;
      return `${deg}°${pad(min, 2)}'${sec.toFixed(1).padStart(4, "0")}"${hemi}`;
    }
    if (fmt === 2) { const deg = Math.floor(a); return `${deg}°${((a - deg) * 60).toFixed(3).padStart(6, "0")}'${hemi}`; }
    return v.toFixed(6) + "°";
  }
  const F = {
    lat: (v, f) => axis(v, f, v >= 0 ? "N" : "S"),
    lon: (v, f) => axis(v, f, v >= 0 ? "E" : "W"),
    coords(d, f) {
      if (f === 3) return d.utm;
      if (f === 0) return `Lat ${F.lat(d.lat, 0)}  Long ${F.lon(d.lon, 0)}`;
      return `${F.lat(d.lat, f)}  ${F.lon(d.lon, f)}`;
    },
    coordsShort(d, f) {
      if (f === 3) return d.utm;
      if (f === 0) return `${d.lat.toFixed(6)}, ${d.lon.toFixed(6)}`;
      return `${F.lat(d.lat, f)} ${F.lon(d.lon, f)}`;
    },
    dateTime: (d, zone) => d.date + "  " + d.time + (zone ? "  GMT +05:30" : ""),
    heading: (h) => { const dirs = ["N", "NE", "E", "SE", "S", "SW", "W", "NW"]; return `${dirs[Math.round(h / 45) % 8]} ${Math.round(h)}°`; },
  };

  function placeOrTitle(r) { return r.p.title || r.d.place; }
  function shortPlace(r) { return r.p.title || r.d.place.split(",")[0]; }
  function weatherLine(r) { const d = r.d; return `${d.wxEmoji} ${d.temp} ${d.wxText}, ${d.humidity}% RH, wind ${d.wind}`; }
  function chips(r) {
    const d = r.d, out = [];
    if (r.p.weather) { out.push(`${d.wxEmoji} ${d.temp}`, `\u{1F4A7} ${d.humidity}%`, `\u{1F32C}️ ${d.wind}`, `${d.pressure} hPa`); }
    if (r.p.compass) out.push(`\u{1F9ED} ${F.heading(d.heading)}`);
    if (r.p.altitude) out.push(`⛰️ ${d.alt}`);
    if (r.p.accuracy) out.push(`\u{1F3AF} ${d.acc}`);
    return out;
  }

  function drawMap(r, x, y, w, h, radius, circle) {
    const c = r.c;
    c.save();
    c.beginPath();
    if (circle) c.ellipse(x + w / 2, y + h / 2, w / 2, h / 2, 0, 0, Math.PI * 2); else c.roundRect(x, y, w, h, radius);
    c.clip();
    c.drawImage(r.map, x, y, w, h);
    // pin
    const s = w / 9, px = x + w / 2, tip = y + h / 2, rr = s * 0.55, cy = tip - s * 1.1;
    c.fillStyle = "#E53935"; c.shadowColor = "rgba(0,0,0,.4)"; c.shadowBlur = s * 0.2;
    c.beginPath(); c.moveTo(px, tip); c.lineTo(px - rr * 0.85, cy + rr * 0.45); c.lineTo(px + rr * 0.85, cy + rr * 0.45); c.closePath(); c.fill();
    c.beginPath(); c.arc(px, cy, rr, 0, Math.PI * 2); c.fill();
    c.shadowBlur = 0; c.fillStyle = "#fff"; c.beginPath(); c.arc(px, cy, rr * 0.42, 0, Math.PI * 2); c.fill();
    // attribution
    const at = paint(Math.max(6, w / 16), "#333", false);
    const label = "© OpenStreetMap", tw = measure(c, at, label) + w / 20, th = at.size * 1.3;
    const ay = circle ? y + h - h * 0.12 : y + h;
    c.fillStyle = "rgba(255,255,255,.7)"; c.fillRect(x + w / 2 - tw / 2, ay - th, tw, th);
    text(c, Object.assign(at, { align: "center" }), label, x + w / 2, ay - th * 0.25);
    c.restore();
  }

  function brandTag(r, cx, cy, cw) {
    const u = r.u, p = paint(2.2 * u, "#fff", true);
    const tw = brandWidth(r.c, p) + 2.4 * u, th = 3.6 * u, y = cy - th - 0.4 * u;
    fillRound(r.c, cx + cw - tw, y, tw, th, 0.8 * u, r.bg);
    drawBrand(r.c, p, cx + cw - tw + 1.2 * u, y + th / 2 + p.size * 0.35);
  }

  // ---- templates
  function classic(r, advanced) {
    const c = r.c, u = r.u, m = 2.5 * u, pd = 2.2 * u;
    const cardW = Math.min(r.w - 2 * m, 1.75 * Math.min(r.w, r.h));
    const mapS = r.p.map ? 25 * u : 0;
    const textW = cardW - 2 * pd - (mapS ? mapS + pd : 0);
    const title = paint(4.1 * u, "#fff", true), body = paint(3.0 * u, "#fff", false), note = paint(2.9 * u, "#E0E0E0", false);
    note.italic = true;
    const lines = [];
    wrap(c, placeOrTitle(r), title, textW, 1).forEach((t) => lines.push({ t, p: title }));
    if (r.p.address) wrap(c, r.d.address, body, textW, 2).forEach((t) => lines.push({ t, p: body }));
    if (r.p.latlon) lines.push({ t: fit(c, F.coords(r.d, r.p.coordFormat), body, textW), p: body });
    if (r.p.datetime) lines.push({ t: fit(c, F.dateTime(r.d, true), body, textW), p: body });
    if (r.p.note) wrap(c, r.p.note, note, textW, 2).forEach((t) => lines.push({ t, p: note }));

    const chipP = paint(2.7 * u, "#fff", false), chipH = 5.2 * u, gap = 1.2 * u;
    const rows = [];
    if (advanced) {
      let row = [], x = 0;
      chips(r).forEach((s) => { const w = measure(c, chipP, s) + 2.4 * u; if (row.length && x + w > cardW - 2 * pd) { rows.push(row); row = []; x = 0; } row.push(s); x += w + gap; });
      if (row.length) rows.push(row);
    }
    const textH = linesHeight(lines, 0.35 * u), upper = Math.max(textH, mapS);
    const chipsH = rows.length ? rows.length * chipH + (rows.length - 1) * gap + pd * 0.8 : 0;
    const cardH = upper + chipsH + 2 * pd;
    const left = (r.w - cardW) / 2, top = r.p.top ? m + 4 * u : r.h - m - cardH;
    fillRound(c, left, top, cardW, cardH, 2.4 * u, r.bg);
    if (r.p.watermark) brandTag(r, left, top, cardW);
    if (mapS) drawMap(r, left + pd, top + pd + (upper - mapS) / 2, mapS, mapS, 1.6 * u, false);
    drawLines(c, lines, left + pd + (mapS ? mapS + pd : 0), top + pd + (upper - textH) / 2, 0.35 * u);
    let cy = top + pd + upper + pd * 0.8;
    rows.forEach((row) => {
      let cx = left + pd;
      row.forEach((s) => {
        const cw = measure(c, chipP, s) + 2.4 * u;
        fillRound(c, cx, cy, cw, chipH, chipH / 2, "rgba(255,255,255,.2)");
        strokeRound(c, cx, cy, cw, chipH, chipH / 2, rgba(r.accent, 0.67), 0.25 * u);
        centered(c, s, cx, cy, cw, chipH, chipP);
        cx += cw + gap;
      });
      cy += chipH + gap;
    });
  }

  function report(r) {
    const c = r.c, u = r.u, pd = 2 * u, headH = 6.5 * u;
    const on = contrastOn(r.accent);
    const headL = paint(3.2 * u, on, true), headR = paint(2.8 * u, on, false);
    headR.align = "right";
    const key = paint(2.6 * u, r.accent, true), val = paint(2.8 * u, "#fff", false);
    const mapS = r.p.map ? 27 * u : 0;
    const rows = [["Location", r.d.place], ["Address", r.d.address], ["Coordinates", F.coordsShort(r.d, r.p.coordFormat)],
      ["Elevation", `Alt ${r.d.alt}   Acc ${r.d.acc}`], ["Heading", F.heading(r.d.heading)], ["Weather", weatherLine(r)]];
    if (r.p.note) rows.push(["Note", r.p.note]);
    const keyW = Math.max(...rows.map(([k]) => measure(c, key, k.toUpperCase()))) + 2 * u;
    const valW = r.w - 2 * pd - keyW - (mapS ? mapS + pd : 0);
    const gap = 0.3 * u;
    let tableH = 0;
    const laid = rows.map(([k, v]) => {
      const w = wrap(c, v, val, valW, k === "Address" ? 2 : 1);
      const y = tableH;
      tableH += w.length * (lineH(val) + gap) + 0.6 * u;
      return { k, w, y };
    });
    const bodyH = Math.max(tableH, mapS) + 2 * pd, total = headH + bodyH, y0 = r.h - total;
    c.fillStyle = r.accent; c.fillRect(0, y0, r.w, headH);
    const dt = F.dateTime(r.d, true), dtW = measure(c, headR, dt);
    text(c, headL, fit(c, (r.p.title || "SITE REPORT").toUpperCase(), headL, r.w - 3 * pd - dtW), pd, y0 + headH / 2 + headL.size * 0.35);
    text(c, headR, dt, r.w - pd, y0 + headH / 2 + headR.size * 0.35);
    c.fillStyle = "rgba(12,14,18,.82)"; c.fillRect(0, y0 + headH, r.w, bodyH);
    const bodyTop = y0 + headH + pd;
    if (mapS) drawMap(r, pd, bodyTop + (bodyH - 2 * pd - mapS) / 2, mapS, mapS, u, false);
    const kx = pd + (mapS ? mapS + pd : 0), ty = bodyTop + (bodyH - 2 * pd - tableH) / 2;
    laid.forEach(({ k, w, y }) => {
      const yy = ty + y;
      text(c, key, k.toUpperCase(), kx, yy + ascent(val) + (lineH(val) - lineH(key)) / 2);
      let vy = yy + ascent(val);
      w.forEach((s) => { text(c, val, s, kx + keyW, vy); vy += lineH(val) + gap; });
    });
    if (r.p.watermark) { const wm = paint(2.2 * u, "rgba(255,255,255,.6)", false); drawBrand(c, wm, r.w - pd - brandWidth(c, wm), y0 + total - pd * 0.5); }
  }

  function coordinates(r) {
    const c = r.c, u = r.u, pd = 2.4 * u, f = r.p.coordFormat;
    const big = paint(6.2 * u, "#fff", true), small = paint(2.9 * u, "#E6E6E6", false);
    big.align = small.align = "center";
    const maxW = r.w - 2 * pd, lines = [];
    if (f === 0) lines.push({ t: fit(c, `${r.d.lat.toFixed(6)}, ${r.d.lon.toFixed(6)}`, big, maxW), p: big });
    else if (f === 3) lines.push({ t: r.d.utm, p: big });
    else { lines.push({ t: F.lat(r.d.lat, f), p: big }); lines.push({ t: F.lon(r.d.lon, f), p: big }); }
    lines.push({ t: `Alt ${r.d.alt}   •   ${r.d.acc}   •   ${F.heading(r.d.heading)}`, p: small });
    lines.push({ t: F.dateTime(r.d, true), p: small });
    lines.push({ t: r.d.place, p: small });
    const h = linesHeight(lines, 0.5 * u) + 2 * pd, y0 = r.h - h;
    c.fillStyle = r.bg; c.fillRect(0, y0, r.w, h);
    c.fillStyle = r.accent; c.fillRect(0, y0, r.w, 0.7 * u);
    drawLines(c, lines, r.w / 2, y0 + pd, 0.5 * u);
    if (r.p.map) { const s = 16 * u; drawMap(r, r.w - s - 2.5 * u, y0 - s - 2 * u, s, s, s / 2, true); }
    if (r.p.watermark) { const wm = paint(2.2 * u, "rgba(255,255,255,.8)", false); wm.shadow = u; drawBrand(c, wm, 2.5 * u, y0 - 1.5 * u); }
  }

  function badge(r) {
    const c = r.c, u = r.u, m = 3 * u, pd = 1.8 * u, mapD = r.p.map ? 17 * u : 0;
    const maxTextW = Math.min(r.w, r.h) * 0.62;
    const t = paint(3.4 * u, "#fff", true), s = paint(2.6 * u, "#EAEAEA", false);
    const lines = [{ t: fit(c, shortPlace(r), t, maxTextW), p: t },
      { t: F.coordsShort(r.d, r.p.coordFormat), p: s },
      { t: F.dateTime(r.d, false), p: s },
      { t: `${r.d.wxEmoji} ${r.d.temp}   \u{1F9ED} ${F.heading(r.d.heading)}`, p: s }];
    const textW = Math.max(...lines.map((l) => measure(c, l.p, l.t)));
    const textH = linesHeight(lines, 0.3 * u), inner = Math.max(textH, mapD), h = inner + 2 * pd;
    const w = pd + (mapD ? mapD + pd * 1.3 : pd) + textW + pd * 2.2, y0 = r.h - m - h;
    fillRound(c, m, y0, w, h, h / 2, r.bg);
    strokeRound(c, m, y0, w, h, h / 2, r.accent, 0.45 * u);
    if (mapD) drawMap(r, m + pd, y0 + pd + (inner - mapD) / 2, mapD, mapD, mapD / 2, true);
    drawLines(c, lines, m + pd + (mapD ? mapD + pd * 1.3 : pd), y0 + pd + (inner - textH) / 2, 0.3 * u);
    if (r.p.watermark) { const wm = paint(2.1 * u, "rgba(255,255,255,.8)", false); wm.shadow = u; drawBrand(c, wm, m + 1.5 * u, y0 - 1.2 * u); }
  }

  function ribbon(r) {
    const c = r.c, u = r.u, pd = 2.2 * u, ribH = 6 * u, on = contrastOn(r.accent);
    c.fillStyle = rgba(r.accent, 0.92); c.fillRect(0, 0, r.w, ribH);
    const rl = paint(3 * u, on, true), rr = paint(2.7 * u, on, false); rr.align = "right";
    const dt = F.dateTime(r.d, false);
    text(c, rr, dt, r.w - pd, ribH / 2 + rr.size * 0.35);
    text(c, rl, fit(c, r.p.title || shortPlace(r), rl, r.w - 3 * pd - measure(c, rr, dt)), pd, ribH / 2 + rl.size * 0.35);
    const big = paint(3.5 * u, "#fff", true), small = paint(2.8 * u, "#EFEFEF", false);
    big.shadow = small.shadow = 0.6 * u;
    const mapS = r.p.map ? 20 * u : 0, textW = r.w - 2 * pd - (mapS ? mapS + pd : 0);
    const lines = wrap(c, r.d.address, big, textW, 2).map((t) => ({ t, p: big }));
    lines.push({ t: fit(c, `${F.coordsShort(r.d, r.p.coordFormat)}  |  Alt ${r.d.alt}`, small, textW), p: small });
    lines.push({ t: fit(c, `${weatherLine(r)}  |  ${F.heading(r.d.heading)}`, small, textW), p: small });
    if (r.p.watermark) lines.push({ t: BRAND, p: paint(2.1 * u, "rgba(255,255,255,.73)", false) });
    const textH = linesHeight(lines, 0.35 * u), bandH = Math.max(textH, mapS) + 2 * pd, gradH = bandH + 8 * u;
    const g = c.createLinearGradient(0, r.h - gradH, 0, r.h);
    g.addColorStop(0, "rgba(0,0,0,0)"); g.addColorStop(1, "rgba(0,0,0,.7)");
    c.fillStyle = g; c.fillRect(0, r.h - gradH, r.w, gradH);
    const y0 = r.h - bandH;
    drawLines(c, lines, pd, y0 + pd + (bandH - 2 * pd - textH) / 2, 0.35 * u);
    if (mapS) {
      drawMap(r, r.w - pd - mapS, y0 + (bandH - mapS) / 2, mapS, mapS, 1.6 * u, false);
      strokeRound(c, r.w - pd - mapS, y0 + (bandH - mapS) / 2, mapS, mapS, 1.6 * u, r.accent, 0.4 * u);
    }
  }

  function fieldLog(r) {
    const c = r.c, u = r.u, m = 2.5 * u, pd = 2 * u;
    const cardW = Math.min(r.w - 2 * m, 1.75 * Math.min(r.w, r.h)), mapS = r.p.map ? 24 * u : 0;
    const textW = cardW - 2 * pd - (mapS ? mapS + pd : 0);
    const head = paint(3 * u, r.accent, true, "Roboto Mono"), mono = paint(2.55 * u, "#fff", false, "Roboto Mono");
    const f = r.p.coordFormat, L = (t) => ({ t: fit(c, t, mono, textW), p: mono });
    const lines = [{ t: fit(c, (r.p.title || "FIELD LOG").toUpperCase() + "  #" + r.d.id, head, textW), p: head },
      L("LAT  : " + F.lat(r.d.lat, f === 3 ? 0 : f)), L("LON  : " + F.lon(r.d.lon, f === 3 ? 0 : f)),
      L("ALT  : " + r.d.alt), L("ACC  : " + r.d.acc), L("HDG  : " + F.heading(r.d.heading)),
      L("DATE : " + r.d.date), L("TIME : " + r.d.time + " GMT +05:30"),
      L(`WX   : ${r.d.temp} ${r.d.wxText} RH${r.d.humidity}%`)];
    wrap(c, r.d.address, mono, textW - measure(c, mono, "ADDR : "), 2).forEach((s, i) => lines.push({ t: (i ? "       " : "ADDR : ") + s, p: mono }));
    const textH = linesHeight(lines, 0.3 * u), inner = Math.max(textH, mapS), cardH = inner + 2 * pd;
    const left = (r.w - cardW) / 2, y0 = r.h - m - cardH;
    fillRound(c, left, y0, cardW, cardH, u, "rgba(6,10,8,.8)");
    c.fillStyle = r.accent; c.fillRect(left, y0, 0.8 * u, cardH);
    if (r.p.watermark) brandTag(r, left, y0, cardW);
    drawLines(c, lines, left + pd + 0.6 * u, y0 + pd + (inner - textH) / 2, 0.3 * u);
    if (mapS) drawMap(r, left + cardW - pd - mapS, y0 + pd + (inner - mapS) / 2, mapS, mapS, 0.6 * u, false);
  }

  function minimal(r) {
    const c = r.c, u = r.u, m = 3 * u;
    const big = paint(4 * u, "#fff", true), small = paint(3 * u, "#fff", false);
    big.shadow = small.shadow = u; big.align = small.align = "right";
    const lines = [{ t: placeOrTitle(r), p: big }, { t: F.coordsShort(r.d, r.p.coordFormat), p: small },
      { t: F.dateTime(r.d, false), p: small }, { t: `${r.d.wxEmoji} ${r.d.temp}`, p: small }];
    const h = linesHeight(lines, 0.4 * u);
    drawLines(c, lines, r.w - m, r.h - m - h, 0.4 * u);
    if (r.p.map) {
      const s = 18 * u;
      drawMap(r, m, r.h - m - s, s, s, 1.4 * u, false);
      strokeRound(c, m, r.h - m - s, s, s, 1.4 * u, "#fff", 0.4 * u);
    }
  }

  window.drawStamp = function (ctx, w, h, d, opts, mapImg) {
    const p = Object.assign({
      template: 0, coordFormat: 0, title: "", note: "", top: false, opacity: 60, textScale: 100, accent: 0,
      map: true, address: true, latlon: true, datetime: true, weather: true, compass: true, altitude: true, accuracy: true, watermark: true,
    }, opts);
    const r = { c: ctx, w, h, d, p, map: mapImg, u: Math.min(w, h) / 100 * (p.textScale / 100),
      accent: ACCENTS[p.accent], bg: `rgba(0,0,0,${p.opacity / 100})` };
    [() => classic(r, false), () => classic(r, true), () => minimal(r), () => report(r), () => coordinates(r),
      () => badge(r), () => ribbon(r), () => fieldLog(r)][p.template]();
  };
  window.STAMP_NAMES = ["Classic", "Advanced", "Minimal", "Report", "Coordinates", "Badge", "Ribbon", "Field Log"];
  window.STAMP_DESCRIPTIONS = [
    "Map, place, address, coordinates and time on a dark card",
    "Classic plus weather, compass, altitude and accuracy chips",
    "Clean text in the corner, no background",
    "Site report bar with title, map and a data table",
    "Large coordinates on a band, ideal for surveying",
    "Compact rounded badge with a round map",
    "Coloured title ribbon on top, details at the bottom",
    "Monospaced data log with every reading",
  ];
})();
