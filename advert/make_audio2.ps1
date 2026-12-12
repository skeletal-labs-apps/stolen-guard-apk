# Regenerates narration as ONE continuous, tightly stitched track:
# per-cue TTS -> silence trimmed from both ends -> cues joined with 0.22s gaps
# -> loudnorm. Writes narration2.wav + timings.json (segment boundaries for the
# scene warp in index.html). Target total ~42-48s.
# Usage: .\make_audio2.ps1 [-Rate 2] [-Gap 0.22]
param([int]$Rate = 1, [double]$Gap = 0.22, [double]$Target = 45)
$ErrorActionPreference = "Stop"
$dir = $PSScriptRoot

$ffmpeg = $env:FFMPEG
if (-not $ffmpeg) { $c = Get-Command ffmpeg -ErrorAction SilentlyContinue; if ($c) { $ffmpeg = $c.Source } }
if (-not $ffmpeg) { $ffmpeg = Join-Path $env:USERPROFILE ".antigravity-ide\extensions\kilocode.kilo-code-7.8.40-win32-x64\bin\ffmpeg.exe" }
if (-not (Test-Path $ffmpeg)) { throw "ffmpeg not found. Set `$env:FFMPEG to ffmpeg.exe path." }

# segment index: 0 hook, 1 find, 2 police, 3 brand, 4 sms, 5 alarm, 6 cta
$cues = @(
  @(0, "What if your phone got missing... right now?"),
  @(1, "What's the fastest step? Ask a friend to try Google Find My Phone..."),
  @(1, "No network. You're offline."),
  @(2, "Report it to the police? That could take weeks... even months."),
  @(3, "That's where Stolen Guard comes in."),
  @(4, "With or without internet, anybody nearby can help by sending one text message."),
  @(4, "STOLEN 4821. No internet needed."),
  @(5, "It locks itself and rings an alarm that cannot be silenced, crying out: This phone is lost!"),
  @(5, "Until you stop it with your Owner PIN."),
  @(6, "Download Stolen Guard today at stolen-guard dot web dot app."),
  @(6, "Install it today, keep your phone safe, and share this video with your friends. Nobody knows when anything can go wrong.")
)

$audioDir = Join-Path $dir "audio2"
New-Item -ItemType Directory -Path $audioDir -Force | Out-Null

function Invoke-Ffmpeg($argsList) {
  $old = $ErrorActionPreference; $ErrorActionPreference = "Continue"
  & $ffmpeg @argsList 2>$null | Out-Null
  $ErrorActionPreference = $old
}
function Get-Duration([string]$path) {
  $old = $ErrorActionPreference; $ErrorActionPreference = "Continue"
  $o = & $ffmpeg -i $path 2>&1 | Out-String
  $ErrorActionPreference = $old
  if ($o -match "Duration: (\d+):(\d+):([\d.]+)") { return [double]$Matches[1]*3600 + [double]$Matches[2]*60 + [double]$Matches[3] }
  return 0
}

Add-Type -AssemblyName System.Speech
$synth = New-Object System.Speech.Synthesis.SpeechSynthesizer
$synth.SelectVoice("Microsoft Zira Desktop")
$synth.Rate = $Rate
$synth.Volume = 100

$trimFilter = "silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.02,areverse,silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.02,areverse,aresample=44100"
$trimmed = @()
for ($i = 0; $i -lt $cues.Count; $i++) {
  $raw = Join-Path $audioDir ("cue{0:D2}.wav" -f ($i+1))
  $synth.SetOutputToWaveFile($raw); $synth.Speak([string]$cues[$i][1]); $synth.SetOutputToNull()
  $tr = Join-Path $audioDir ("cue{0:D2}_trim.wav" -f ($i+1))
  Invoke-Ffmpeg @("-y","-i",$raw,"-af",$trimFilter,"-ar","44100","-ac","1",$tr)
  $d = Get-Duration $tr
  $trimmed += $tr
  Write-Host ("cue{0:D2} seg{1}: trimmed {2:N2}s" -f ($i+1), $cues[$i][0], $d)
}
$synth.Dispose()

# timing layout: 0.15s lead-in, Gap between cues, 0.5s tail; then uniform
# tempo-fit (atempo) so the total lands on $Target seconds.
$starts = @(); $ends = @(); $t = 0.15
for ($i = 0; $i -lt $trimmed.Count; $i++) {
  $d = Get-Duration $trimmed[$i]
  $starts += $t; $ends += $t + $d
  $t = $t + $d + $Gap
}
$rawTotal = $ends[-1] + 0.5
$Tempo = [Math]::Round($rawTotal / $Target, 3)
if ($Tempo -lt 0.85) { $Tempo = 0.85 }
if ($Tempo -gt 1.3) { $Tempo = 1.3 }
Write-Host ("raw total {0:N2}s -> atempo {1} -> target {2}s" -f $rawTotal, $Tempo, $Target)
$starts = @($starts | ForEach-Object { [Math]::Round($_ / $Tempo, 3) })
$ends   = @($ends   | ForEach-Object { [Math]::Round($_ / $Tempo, 3) })
$total  = [Math]::Round($rawTotal / $Tempo, 3)

# segment boundaries: start of first cue in each segment (seg0 starts at 0)
$segStarts = @(0)
for ($s = 1; $s -le 6; $s++) {
  $idx = 0..($cues.Count-1) | Where-Object { [int]$cues[$_][0] -eq $s } | Select-Object -First 1
  $segStarts += $starts[$idx]
}
$segs = @($segStarts) + @($total)
Write-Host ("segs: " + ($segs -join ", ") + "  total=$total")

# gap wav
$gapWav = Join-Path $audioDir "gap.wav"
Invoke-Ffmpeg @("-y","-f","lavfi","-i","anullsrc=r=44100:cl=mono","-t",$Gap,"-ac","1",$gapWav)

# concat cue,gap,cue,gap,...cue  -> pad/trim to total -> loudnorm
$inputs = @(); $labels = ""
for ($i = 0; $i -lt $trimmed.Count; $i++) {
  $inputs += @("-i", $trimmed[$i]); $labels += "[$($inputs.Count/2 - 1):a]"
  if ($i -lt $trimmed.Count - 1) { $inputs += @("-i", $gapWav); $labels += "[$($inputs.Count/2 - 1):a]" }
}
$nIn = [int]($inputs.Count / 2)
$filter = $labels + "concat=n=$nIn`:v=0:a=1,atempo=$Tempo,apad,atrim=0:$total,loudnorm=I=-16:TP=-1.5:LRA=11,aresample=44100:ocl=mono,aformat=sample_rates=44100:channel_layouts=mono[out]"
$out = Join-Path $dir "narration2.wav"
$old = $ErrorActionPreference; $ErrorActionPreference = "Continue"
& $ffmpeg -y @inputs -filter_complex $filter -map "[out]" $out 2>&1 | Select-Object -Last 2
$ErrorActionPreference = $old

$cueInfo = for ($i = 0; $i -lt $cues.Count; $i++) {
  @{ seg = [int]$cues[$i][0]; start = $starts[$i]; end = $ends[$i]; text = [string]$cues[$i][1] }
}
$timings = @{ total = $total; segs = $segs; cues = @($cueInfo) }
$timings | ConvertTo-Json -Depth 4 | Set-Content (Join-Path $dir "timings.json") -Encoding UTF8
Write-Host "Wrote narration2.wav (probe $(Get-Duration $out)s) and timings.json"
