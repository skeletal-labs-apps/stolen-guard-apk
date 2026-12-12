// Generalized advert renderer: portrait or landscape, timeline-warped to timings.json.
// Usage: node render2.mjs --portrait --out=stolen-guard-advert-portrait.mp4
//        node render2.mjs --out=stolen-guard-advert-v2.mp4
// Options: --fps=24 --timings=timings.json --audio=narration2.wav (or --audio=none)
import { spawnSync } from "node:child_process";
import { existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import puppeteer from "puppeteer-core";

const dir = dirname(fileURLToPath(import.meta.url));
const arg = (name, dflt) => {
  const hit = process.argv.find(a => a.startsWith(name + "="));
  return hit ? hit.slice(name.length + 1) : dflt;
};
const PORTRAIT = process.argv.includes("--portrait");
const FPS = Number(arg("--fps", "24"));
const OUT = arg("--out", PORTRAIT ? "stolen-guard-advert-portrait.mp4" : "stolen-guard-advert-v2.mp4");
const TIMINGS = arg("--timings", join(dir, "timings.json"));
const AUDIO = arg("--audio", join(dir, "narration2.wav"));
const W = PORTRAIT ? 1080 : 1920, H = PORTRAIT ? 1920 : 1080;
const CHROME = "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe";

function findFfmpeg() {
  const cands = [process.env.FFMPEG, "ffmpeg",
    join(process.env.USERPROFILE || "", ".antigravity-ide\\extensions\\kilocode.kilo-code-7.8.40-win32-x64\\bin\\ffmpeg.exe"),
    "C:\\ffmpeg\\bin\\ffmpeg.exe"].filter(Boolean);
  for (const c of cands) if (spawnSync(c, ["-version"], { encoding: "utf8" }).status === 0) return c;
  return null;
}
const ffmpeg = findFfmpeg();
if (!ffmpeg) throw new Error("ffmpeg not found (set FFMPEG=...)");

let segs = null, total = 58;
if (AUDIO !== "none" || existsSync(TIMINGS)) {
  if (existsSync(TIMINGS)) {
    const tj = JSON.parse(readFileSync(TIMINGS, "utf8").replace(/^\uFEFF/, ""));
    segs = tj.segs; total = Number(tj.total);
  }
}
const FRAMES = Math.round(FPS * total);
console.log(`${PORTRAIT ? "portrait" : "landscape"} ${W}x${H} fps=${FPS} total=${total}s frames=${FRAMES} segs=${segs} out=${OUT}`);

const framesDir = join(dir, PORTRAIT ? "frames-portrait" : "frames-v2");
if (existsSync(framesDir)) rmSync(framesDir, { recursive: true, force: true });
mkdirSync(framesDir, { recursive: true });

const browser = await puppeteer.launch({
  executablePath: CHROME, headless: true,
  args: ["--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=1", "--no-sandbox"],
});
const page = await browser.newPage();
await page.setViewport({ width: W, height: H, deviceScaleFactor: 1 });
let url = "file:///" + join(dir, "index.html").replaceAll("\\", "/") + "?capture=1&t=0";
if (PORTRAIT) url += "&portrait=1";
if (segs) url += "&segs=" + segs.join(",");
await page.goto(url, { waitUntil: "load", timeout: 60000 });
await page.waitForFunction(() => window.__ready === true, { timeout: 30000 });
const dur = await page.evaluate(() => window.__duration);
console.log("page __duration =", dur);
if (Math.abs(dur - total) > 0.01) throw new Error(`duration mismatch page=${dur} timings=${total}`);

const t0 = Date.now();
for (let i = 0; i < FRAMES; i++) {
  const t = i / FPS;
  await page.evaluate(tt => window.__setTime(tt), t);
  const buf = await page.screenshot({ type: "jpeg", quality: 90 });
  writeFileSync(join(framesDir, `frame_${String(i).padStart(5, "0")}.jpg`), buf);
  if (i % 240 === 0 || i === FRAMES - 1) console.log(`frame ${i}/${FRAMES} t=${t.toFixed(1)}s elapsed=${((Date.now() - t0) / 1000).toFixed(0)}s`);
}
await browser.close();
console.log("frames captured:", FRAMES);

const silent = join(dir, OUT.replace(/\.mp4$/, "-silent.mp4"));
const outPath = join(dir, OUT);
let r = spawnSync(ffmpeg, ["-y", "-framerate", String(FPS), "-i", join(framesDir, "frame_%05d.jpg"),
  "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "18", "-preset", "medium", "-movflags", "+faststart", silent], { stdio: "inherit" });
if (r.status !== 0) throw new Error("ffmpeg silent encode failed");

if (AUDIO !== "none" && existsSync(AUDIO)) {
  r = spawnSync(ffmpeg, ["-y", "-i", silent, "-i", AUDIO, "-map", "0:v", "-map", "1:a",
    "-c:v", "copy", "-c:a", "aac", "-b:a", "160k", "-ar", "44100", "-shortest", "-movflags", "+faststart", outPath], { stdio: "inherit" });
  if (r.status !== 0) throw new Error("ffmpeg mux failed");
  console.log("DONE (with narration):", outPath);
} else {
  console.log("DONE (silent):", silent);
}
