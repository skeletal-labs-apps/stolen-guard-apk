// Render advert/index.html to video by frame capture with puppeteer-core + Chrome, then ffmpeg.
// Usage: node render.mjs [fps]     (default 24)
// Finds ffmpeg in PATH, %FFMPEG%, or common install spots. Falls back to silent WebM-less frames only.
import { spawnSync } from "node:child_process";
import { existsSync, mkdirSync, rmSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import puppeteer from "puppeteer-core";

const dir = dirname(fileURLToPath(import.meta.url));
const FPS = Number(process.argv[2] || 24);
const DURATION = 58;
const FRAMES = Math.round(FPS * DURATION);
const CHROME = "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe";

function findFfmpeg() {
  const cands = [
    process.env.FFMPEG,
    "ffmpeg",
    join(process.env.USERPROFILE || "", ".antigravity-ide\\extensions\\kilocode.kilo-code-7.8.40-win32-x64\\bin\\ffmpeg.exe"),
    "C:\\ffmpeg\\bin\\ffmpeg.exe",
  ].filter(Boolean);
  for (const c of cands) {
    const r = spawnSync(c, ["-version"], { encoding: "utf8" });
    if (r.status === 0) return c;
  }
  return null;
}

const ffmpeg = findFfmpeg();
if (!ffmpeg) { console.error("ffmpeg not found (set FFMPEG=C:\\path\\ffmpeg.exe). Frames can still be captured."); }
else console.log("ffmpeg:", ffmpeg);

const framesDir = join(dir, "frames");
if (existsSync(framesDir)) rmSync(framesDir, { recursive: true, force: true });
mkdirSync(framesDir, { recursive: true });

const browser = await puppeteer.launch({
  executablePath: CHROME,
  headless: true,
  args: ["--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=1", "--no-sandbox"],
});
const page = await browser.newPage();
await page.setViewport({ width: 1920, height: 1080, deviceScaleFactor: 1 });
await page.goto("file:///" + join(dir, "index.html").replaceAll("\\", "/") + "?capture=1&t=0", { waitUntil: "load", timeout: 60000 });
await page.waitForFunction(() => window.__ready === true, { timeout: 30000 });

const t0 = Date.now();
for (let i = 0; i < FRAMES; i++) {
  const t = i / FPS;
  await page.evaluate(tt => window.__setTime(tt), t);
  const buf = await page.screenshot({ type: "jpeg", quality: 90 });
  writeFileSync(join(framesDir, `frame_${String(i).padStart(5, "0")}.jpg`), buf);
  if (i % 120 === 0 || i === FRAMES - 1) console.log(`frame ${i}/${FRAMES} t=${t.toFixed(1)}s elapsed=${((Date.now() - t0) / 1000).toFixed(0)}s`);
}
await browser.close();
console.log("frames captured:", FRAMES);

if (ffmpeg) {
  const silent = join(dir, "stolen-guard-advert-silent.mp4");
  const base = [ "-y", "-framerate", String(FPS), "-i", join(framesDir, "frame_%05d.jpg") ];
  let r = spawnSync(ffmpeg, [...base, "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "18", "-preset", "medium", "-movflags", "+faststart", silent], { stdio: "inherit" });
  if (r.status !== 0) throw new Error("ffmpeg silent encode failed");

  const narration = join(dir, "narration.wav");
  const out = join(dir, "stolen-guard-advert.mp4");
  if (existsSync(narration)) {
    r = spawnSync(ffmpeg, ["-y", "-i", silent, "-i", narration, "-map", "0:v", "-map", "1:a", "-c:v", "copy", "-c:a", "aac", "-b:a", "160k", "-ar", "44100", "-shortest", "-movflags", "+faststart", out], { stdio: "inherit" });
    if (r.status !== 0) throw new Error("ffmpeg mux failed");
    console.log("DONE (with narration):", out);
  } else {
    console.log("DONE (silent, no narration.wav):", silent);
  }
}
