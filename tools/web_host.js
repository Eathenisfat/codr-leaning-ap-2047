// Runs JavaScript programs and web pages the way the app does, in Chromium, for build_content.py --verify.
// stdin: [{js: code} | {page: html, check?: code, shot?: file, width?: n}, ...]
// stdout: [{out: [[kind, text], ...], ok, mark}, ...]
const fs = require("fs");
const path = require("path");
const { chromium } = require("playwright");
const assets = path.join(__dirname, "..", "app", "src", "main", "assets");
const read = (f) => fs.readFileSync(path.join(assets, f), "utf8");
const host = read("js/host.html").replace("//ACORN", () => read("js/acorn.js")).replace("//STEPS", () => read("js/steps.js"));

const wrap = (code) => /<html/i.test(code) ? code
  : `<!DOCTYPE html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"></head><body>${code}</body></html>`;

// the script is taken from HtmlPreview.kt, so that both are always the same
const kt = fs.readFileSync(path.join(__dirname, "..", "app/src/main/java/com/codr/app/ui/HtmlPreview.kt"), "utf8");
const source = kt.slice(kt.indexOf("val script = ") + 13, kt.indexOf("val at = html"));
const script = [...source.matchAll(/"((?:[^"\\]|\\.)*)"/g)].map((m) => m[1].replace(/\\n/g, "\n").replace(/\\\$/g, "\u0002")).join("");
const checked = (code, check) => {
  const html = wrap(code);
  if (!check) return html;
  const text = script.replace("$check", () => check).replace(/\u0002/g, "$");
  const at = html.toLowerCase().lastIndexOf("</body>");
  return at < 0 ? html + text : html.slice(0, at) + text + html.slice(at);
};

async function main() {
  const jobs = JSON.parse(fs.readFileSync(0, "utf8"));
  const results = new Array(jobs.length);
  const browser = await chromium.launch();
  let next = 0;
  async function worker() {
    const engine = await browser.newPage();
    let sink = null;
    await engine.exposeFunction("codrSend", (what, a, b) => sink && sink(what, a, b));
    await engine.addInitScript(() => {
      window.CodrHost = { ready() {}, out: (k, s) => codrSend("out", k, s), step() {}, done: () => codrSend("done") };
    });
    await engine.route("**/*", (r) => r.request().url() === "https://codr.invalid/" ? r.fulfill({ contentType: "text/html", body: host }) : r.abort());
    await engine.goto("https://codr.invalid/");
    while (next < jobs.length) {
      const i = next++, job = jobs[i], res = (results[i] = { out: [], ok: true, mark: null });
      if (job.js !== undefined) {
        await new Promise((done) => {
          const limit = setTimeout(() => { res.out.push([2, "never finished"]); res.ok = false; done(); }, 15000);
          sink = (what, k, s) => {
            if (res.mark !== null) return;
            if (what === "out" && s.startsWith("\u0001")) { res.mark = s.slice(1); what = "done"; }
            if (what === "out") { res.out.push([k, s]); if (k === 2) res.ok = false; return; }
            clearTimeout(limit);
            engine.evaluate("stopCode()").then(done);
          };
          engine.evaluate((c) => runCode(c, 10000), job.js);
        });
        sink = null;
        continue;
      }
      const context = await browser.newContext({ viewport: { width: job.width || 340, height: 300 }, deviceScaleFactor: 1 });
      const page = await context.newPage();
      let mark;
      const finished = new Promise((r) => (mark = r));
      await page.exposeFunction("codrMark", (m) => mark(m));
      await page.addInitScript(() => { window.CodrPage = { checked: (m) => codrMark(m) }; });
      page.on("console", (m) => {
        if (m.text().includes("codr-check")) return;
        if (m.type() === "error") res.ok = false;
        res.out.push([m.type() === "error" ? 2 : m.type() === "warning" ? 1 : 0, m.text()]);
      });
      page.on("pageerror", (e) => { if (!e.message.includes("codr-check")) { res.ok = false; res.out.push([2, "Uncaught " + e.name + ": " + e.message]); } });
      page.on("dialog", (d) => { res.out.push([3, d.type() + ": " + d.message()]); d.accept(); });
      const body = checked(job.page, job.check);
      let loaded = false;
      await page.route("**/*", (r) => {
        const url = r.request().url(), name = url.replace("https://preview.codr.invalid/", "");
        if (url === "https://preview.codr.invalid/" && !loaded) { loaded = true; return r.fulfill({ contentType: "text/html; charset=utf-8", body }); }
        if (r.request().isNavigationRequest() && r.request().frame() === page.mainFrame()) return r.abort();
        if (/^\w+\.svg$/.test(name) && fs.existsSync(path.join(assets, "web", name))) return r.fulfill({ contentType: "image/svg+xml", body: read("web/" + name) });
        return r.fulfill({ status: 404, body: "" });
      });
      await page.goto("https://preview.codr.invalid/", { waitUntil: "load", timeout: 15000 });
      if (job.check) res.mark = await Promise.race([finished, new Promise((r) => setTimeout(() => r(null), 12000))]);
      else await page.waitForTimeout(job.shot ? 400 : 120);
      if (job.shot) await page.screenshot({ path: job.shot, fullPage: true });
      await context.close();
    }
  }
  await Promise.all(Array.from({ length: Math.min(4, jobs.length) }, worker));
  await browser.close();
  process.stdout.write(JSON.stringify(results));
}
main().catch((e) => { console.error(e); process.exit(1); });
