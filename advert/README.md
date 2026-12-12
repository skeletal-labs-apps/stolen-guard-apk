# Stolen Guard — advert video

Motion-graphics adverts rendered from a deterministic HTML/CSS/JS scene.
The Android app (`app/`) and website (`hosting/`) are untouched.

## Files

| File | What it is |
|---|---|
| `stolen-guard-advert-portrait.mp4` | **Portrait 1080×1920 (9:16)** for WhatsApp Status / Instagram Reels — H.264, 24 fps, 45.0 s, tightly stitched narration. Stacked reframe (not a crop): headline top, phone upper-middle, captions in the lower third, stacked CTA. |
| `stolen-guard-advert-v2.mp4` | **Landscape v2** — same compressed 45.0 s cut at 1920×1080 with the stitched narration. |
| `stolen-guard-advert.mp4` | Original 58 s landscape cut (1920×1080, per-line narration) — kept for reference. |
| `index.html` | The scene. Self-contained (inline SVG logo, system/serif fonts with fallbacks — no network needed). Supports `?portrait=1` (1080×1920) and `?segs=…` timeline warp (see below). |
| `render2.mjs` | Generalized renderer: `node render2.mjs [--portrait] [--out=…]` — reads `timings.json`, warps the timeline, captures frames, muxes `narration2.wav`. |
| `render.mjs` + `make_audio.ps1` | Original 58 s pipeline (v1). |
| `make_audio2.ps1` | Regenerates `narration2.wav` + `timings.json`: per-cue TTS, silence-trimmed both ends, joined with 0.22 s gaps, tempo-fit to 45 s, loudnorm. |
| `narration.wav` / `narration2.wav` | Narration tracks for v1 / v2+portrait (`audio/`, `audio2/` hold per-cue WAVs). |
| `timings.json` | Segment boundaries + cue timings from `make_audio2.ps1`, fed to the scene warp. |
| `package.json` | `puppeteer-core` dependency for the renderers. |

## Preview the scene in a browser

Open `index.html` — it auto-plays the timeline on a loop (58 s by default).
Add `?t=<seconds>` to scrub to an exact frame, `&portrait=1` for the 9:16 layout,
and `&segs=0,2.7,10.088,14.544,16.454,25.774,33.491,44.984` (from `timings.json`)
for the compressed 45 s timing. `window.__setTime(t)` is the master clock;
`window.__setTimeline([...])` re-times the segments; `window.__duration` follows.

## Re-render the videos

Prerequisites (this machine): Chrome at
`C:\Program Files\Google\Chrome\Application\chrome.exe`, Node, and an `ffmpeg.exe`
(found automatically in PATH, `$env:FFMPEG`, or the Kilo extension copy).

```powershell
npm install                          # puppeteer-core (drives installed Chrome)
.\make_audio2.ps1                    # narration2.wav + timings.json (45 s, tight stitch)
node render2.mjs --portrait --out=stolen-guard-advert-portrait.mp4
node render2.mjs --out=stolen-guard-advert-v2.mp4
# original 58s cut:
.\make_audio.ps1; node render.mjs 24
```

Each renderer deletes/recreates its `frames-*/` dir, writes a `-silent.mp4`,
then muxes the WAV to AAC. The scene logic runs on the original 58 s timeline;
`__setTimeline` warp-maps the new segment boundaries onto it piecewise-linearly,
so sub-events (typing, lock, PIN) scale proportionally per segment.

## Timeline

Original (58 s): 0–6 hook · 6–13 Find My Phone fails · 13–20 police wait ·
20–26 brand · 26–35 SMS `STOLEN 4821` · 35–47 alarm/PIN · 47–58 CTA.
Compressed v2/portrait (45 s): segment starts 0 / 2.7 / 10.1 / 14.5 / 16.5 /
25.8 / 33.5, end 45.0 — same beats, tighter script, captions re-aligned to the
new cue timings (Find-offline caption at ~71% of its segment, spoken-code
typing timed to complete as “STOLEN 4821” is spoken, PIN dots fill on the
“until you stop it” cue). Every visual is a pure function of the master clock.

## Notes / honest limits

- Narration is synthetic TTS (Zira). v2/portrait audio: inter-cue gaps 0.24–0.26 s
  (silencedetect); the longest silence anywhere else is 0.83 s — a punctuation
  pause *inside* a cue (e.g. “No network. … You’re offline.”), plus a 0.65 s tail.
- Fonts: Fraunces/Manrope requested with Georgia/Segoe UI fallbacks — no network
  dependency at render time.
- No siren/music bed — voice + burned-in captions only.
