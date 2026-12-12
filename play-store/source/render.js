// Renders the Play Store graphics: node play-store/source/render.js
const { chromium } = require("playwright");
const path = require("path");
(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1080, height: 1920 }, deviceScaleFactor: 1 });
  const url = "file://" + path.join(__dirname, "posters.html");
  await page.goto(url);
  const out = path.join(__dirname, "..", "graphics");
  const shots = { s1: "01-geotag-photos", s2: "02-templates", s3: "03-video", s4: "04-weather-compass", s5: "05-share",
                  s6: "06-site-reports", s7: "07-customise", s8: "08-no-login" };
  for (const [k, name] of Object.entries(shots)) {
    await page.evaluate((n) => window.render(n), k);
    await page.screenshot({ path: path.join(out, `screenshot-${name}.png`), clip: { x: 0, y: 0, width: 1080, height: 1920 } });
    console.log("ok", name);
  }
  await page.setViewportSize({ width: 1024, height: 500 });
  await page.evaluate(() => window.render("feature"));
  await page.screenshot({ path: path.join(out, "feature-graphic-1024x500.png"), clip: { x: 0, y: 0, width: 1024, height: 500 } });
  console.log("ok feature");
  await browser.close();
})();
