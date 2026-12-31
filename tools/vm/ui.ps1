# PinkNote Pro · ADB 实机/模拟器交互辅助（dot-source 使用）
$script:Adb = 'D:\我的资料\deepseekWork\运行库和sdk\android-sdk\platform-tools\adb.exe'
$script:Dev = '127.0.0.1:16384'
$script:Proj = 'D:\我的资料\deepseekWork\android项目\PinkNotePro'
$script:Shots = Join-Path $script:Proj 'docs\screenshots'
New-Item -ItemType Directory -Force -Path $script:Shots | Out-Null

function Adb { & $script:Adb -s $script:Dev @args }
function DumpUi {
    & $script:Adb -s $script:Dev shell uiautomator dump /sdcard/ui.xml 2>$null | Out-Null
    $raw = (& $script:Adb -s $script:Dev exec-out cat /sdcard/ui.xml) -join "`n"
    return [xml]$raw
}
function ShowUi {
    $x = DumpUi
    $x.SelectNodes('//node[string-length(@text)>0 or string-length(@content-desc)>0]') | ForEach-Object {
        "text='{0}' desc='{1}' bounds={2} click={3}" -f $_.text, $_.'content-desc', $_.bounds, $_.clickable
    }
}
function TapBounds([string]$bounds) {
    if ($bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
        $cx = [int](([int]$Matches[1] + [int]$Matches[3]) / 2)
        $cy = [int](([int]$Matches[2] + [int]$Matches[4]) / 2)
        & $script:Adb -s $script:Dev shell input tap $cx $cy | Out-Null
        return $true
    }
    return $false
}
function TapText([string]$text, [switch]$Exact) {
    $x = DumpUi
    $nodes = $x.SelectNodes('//node')
    $matches = @()
    foreach ($n in $nodes) {
        if ($n.text -eq $text -or $n.'content-desc' -eq $text) { $matches += $n }
    }
    if (-not $Exact -and $matches.Count -eq 0) {
        foreach ($n in $nodes) {
            if ($n.text -like "*$text*" -or $n.'content-desc' -like "*$text*") { $matches += $n }
        }
    }
    if ($matches.Count -eq 0) { Write-Output "NOT FOUND: $text"; return $false }
    $clickable = $matches | Where-Object { $_.clickable -eq 'true' } | Select-Object -First 1
    if ($clickable) { TapBounds $clickable.bounds | Out-Null; return $true }
    TapBounds $matches[0].bounds | Out-Null
    return $true
}
function Shot([string]$name) {
    & $script:Adb -s $script:Dev shell screencap -p /sdcard/shot.png 2>$null | Out-Null
    & $script:Adb -s $script:Dev pull /sdcard/shot.png (Join-Path $script:Shots $name) 2>$null | Out-Null
    Write-Output "shot: $name"
}
function Key([int]$code) { & $script:Adb -s $script:Dev shell input keyevent $code | Out-Null }
function TypeText([string]$t) {
    $t2 = ($t -replace ' ', '%s') -replace "'", "'\''"
    & $script:Adb -s $script:Dev shell "input text '$t2'" | Out-Null
}
function Swipe([int]$x1, [int]$y1, [int]$x2, [int]$y2) { & $script:Adb -s $script:Dev shell input swipe $x1 $y1 $x2 $y2 300 | Out-Null }
