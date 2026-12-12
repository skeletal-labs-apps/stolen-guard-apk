# Generates narration.wav (58s) with Windows System.Speech TTS, one cue per visual beat.
# Each cue is trimmed/tempo-fitted to its window, delayed to its start time, then mixed.
# Requires ffmpeg (PATH, $env:FFMPEG, or the known Kilo extension copy).
$ErrorActionPreference = "Stop"
$dir = $PSScriptRoot

$ffmpeg = $env:FFMPEG
if (-not $ffmpeg) { $c = Get-Command ffmpeg -ErrorAction SilentlyContinue; if ($c) { $ffmpeg = $c.Source } }
if (-not $ffmpeg) { $ffmpeg = Join-Path $env:USERPROFILE ".antigravity-ide\extensions\kilocode.kilo-code-7.8.40-win32-x64\bin\ffmpeg.exe" }
if (-not (Test-Path $ffmpeg)) { throw "ffmpeg not found. Set `$env:FFMPEG to ffmpeg.exe path." }

# start(s), end(s), text, TTS rate (-10..10)
$cues = @(
  @(0.8,   5.9,  "What if your phone got missing... right now?", 0),
  @(6.2,  10.9,  "What's the fastest step you could take? Ask a friend to try Google Find My Phone...", 1),
  @(11.0, 13.0,  "No network. You're offline.", 3),
  @(13.3, 16.3,  "Report it to the police?", 0),
  @(16.6, 19.9,  "That could take weeks... even months.", 1),
  @(21.6, 25.9,  "That's where Stolen Guard comes in.", 0),
  @(26.3, 29.9,  "The moment your phone goes missing, with or without internet,", 1),
  @(30.1, 34.9,  "anybody nearby can help, just by sending one text message: STOLEN 4821.", 2),
  @(35.3, 39.3,  "It locks itself and rings an alarm that cannot be silenced...", 1),
  @(39.5, 42.6,  "Crying out: This phone is lost!", 1),
  @(43.0, 46.9,  "Until YOU stop it with your Owner PIN.", 0),
  @(47.3, 52.3,  "Download Stolen Guard today, at stolen-guard dot web dot app.", 1),
  @(51.9, 57.7,  "Install it today. Keep your phone safe. Share this video with your friends. Nobody knows when anything can go wrong.", 3)
)

$audioDir = Join-Path $dir "audio"
New-Item -ItemType Directory -Path $audioDir -Force | Out-Null

Add-Type -AssemblyName System.Speech
$synth = New-Object System.Speech.Synthesis.SpeechSynthesizer
$synth.SelectVoice("Microsoft Zira Desktop")
$synth.Rate = 1
$synth.Volume = 100

function Get-Duration([string]$path) {
  $old = $ErrorActionPreference; $ErrorActionPreference = "Continue"
  $o = & $ffmpeg -i $path 2>&1 | Out-String
  $ErrorActionPreference = $old
  if ($o -match "Duration: (\d+):(\d+):([\d.]+)") { return [double]$Matches[1]*3600 + [double]$Matches[2]*60 + [double]$Matches[3] }
  return 0
}

$inputs = @(); $filters = @(); $n = $cues.Count
for ($i = 0; $i -lt $n; $i++) {
  $start = [double]$cues[$i][0]; $end = [double]$cues[$i][1]; $text = [string]$cues[$i][2]
  if ($cues[$i].Count -gt 3) { $synth.Rate = [int]$cues[$i][3] }
  $window = $end - $start
  $raw = Join-Path $audioDir ("cue{0:D2}.wav" -f ($i+1))
  $synth.SetOutputToWaveFile($raw)
  $synth.Speak($text)
  $synth.SetOutputToNull()
  $dur = Get-Duration $raw
  $use = $raw
  if ($dur -gt $window - 0.15) {
    $tempo = [Math]::Round($dur / ($window - 0.2), 3)
    $fit = Join-Path $audioDir ("cue{0:D2}_fit.wav" -f ($i+1))
    $old = $ErrorActionPreference; $ErrorActionPreference = "Continue"
    & $ffmpeg -y -i $raw -filter:a "atempo=$tempo" $fit 2>$null | Out-Null
    $ErrorActionPreference = $old
    $use = $fit
    Write-Host ("cue{0}: {1:N2}s too long for {2:N2}s window -> atempo {3}" -f ($i+1), $dur, $window, $tempo)
  } else {
    Write-Host ("cue{0}: {1:N2}s in {2:N2}s window (padded)" -f ($i+1), $dur, $window)
  }
  $inputs += @("-i", $use)
  $ms = [int]($start * 1000)
  $filters += "[$i]adelay=$ms|$ms,apad,atrim=0:58,aresample=44100[a$i]"
}
$synth.Dispose()

$mix = ($filters -join ";") + ";"
$labels = -join ((0..($n-1)) | ForEach-Object { "[a$_]" })
$mix += "$labels" + "amix=inputs=$n`:duration=longest,volume=$n,alimiter=limit=0.95,atrim=0:58[out]"

$out = Join-Path $dir "narration.wav"
$ErrorActionPreference = "Continue"
& $ffmpeg -y @inputs -filter_complex $mix -map "[out]" $out 2>&1 | Select-Object -Last 3
$ErrorActionPreference = "Stop"
Write-Host "Wrote $out (duration $(Get-Duration $out)s)"
