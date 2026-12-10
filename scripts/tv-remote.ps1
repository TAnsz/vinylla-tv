<#
.SYNOPSIS
    VinyllaTV adb 遥控器：一次启动，逐键把 adb shell input keyevent 下发给设备。

.DESCRIPTION
    只调用 adb shell input keyevent；不改代码、不装 APK、不动设备上的文件。
    启动后敲一个键立即下发一次按键 —— 不用回车、不用重启脚本。

    单键映射（不区分大小写）：
        w  /  ↑        19  KEYCODE_DPAD_UP
        s  /  ↓        20  KEYCODE_DPAD_DOWN
        a  /  ←        21  KEYCODE_DPAD_LEFT
        d  /  →        22  KEYCODE_DPAD_RIGHT
        k  /  回车     23  KEYCODE_DPAD_CENTER
        b              4   KEYCODE_BACK
        h              3   KEYCODE_HOME
        空格           85  KEYCODE_MEDIA_PLAY_PAUSE
        +             24  KEYCODE_VOLUME_UP
        -             25  KEYCODE_VOLUME_DOWN
        q              退出

    连发：
        单键模式 —— 先敲数字再敲键，如 5 然后 d = 右 5 次。
        行模式   —— 也可以直接写 d5 或 5d（读一行 + 回车）。

    行模式里没有空格键，用 p 代替播放/暂停；其余字符同单键映射。
    管道输入 stdin 或加 -Line 时自动走行模式。

.PARAMETER Serial
    指定设备序列号（adb devices 第一列），如 -Serial 4bc1c385。
    不给时：只有一台可用设备就自动选它，多于一台会列出来并让你重新指定。

.PARAMETER Trace
    每次按键后额外查一次前台 Activity（默认不查，省时间）。

.PARAMETER List
    只打印 adb devices 结果就退出，不进交互。

.PARAMETER Keys
    非交互批量发送，例如 -Keys d5,k,b。

.PARAMETER Line
    强制行模式（适合 ISE、或者控制台不支持逐键读取时）。

.PARAMETER Adb
    adb.exe 的完整路径。不给时按 ADB 环境变量 → PATH → WinGet 已知安装位置查找。

.EXAMPLE
    .\scripts\tv-remote.ps1
    自动选唯一可用设备，进入单键交互。

.EXAMPLE
    .\scripts\tv-remote.ps1 -Serial 4bc1c385 -Trace

.EXAMPLE
    .\scripts\tv-remote.ps1 -Keys d5,k,b
    右 5 次、确定、返回，然后退出。
#>
[CmdletBinding()]
param(
    [string]$Serial,
    [switch]$Trace,
    [switch]$List,
    [string[]]$Keys,
    [switch]$Line,
    [string]$Adb
)

$ErrorActionPreference = 'Stop'

$KeyCodes = @{
    'w' = 19
    's' = 20
    'a' = 21
    'd' = 22
    'k' = 23
    'b' = 4
    'h' = 3
    ' ' = 85
    'p' = 85
    '+' = 24
    '-' = 25
}

$KeyNames = @{
    'w' = 'DPAD_UP'
    's' = 'DPAD_DOWN'
    'a' = 'DPAD_LEFT'
    'd' = 'DPAD_RIGHT'
    'k' = 'DPAD_CENTER'
    'b' = 'BACK'
    'h' = 'HOME'
    ' ' = 'MEDIA_PLAY_PAUSE'
    'p' = 'MEDIA_PLAY_PAUSE'
    '+' = 'VOLUME_UP'
    '-' = 'VOLUME_DOWN'
}

function Find-AdbPath([string]$explicit) {
    if ($explicit) {
        if (Test-Path $explicit) { return $explicit }
        throw "找不到指定的 adb：$explicit"
    }
    if ($env:ADB -and (Test-Path $env:ADB)) { return $env:ADB }
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $known = Join-Path $env:LOCALAPPDATA 'Microsoft\WinGet\Packages\Google.PlatformTools_Microsoft.Winget.Source_8wekyb3d8bbwe\platform-tools\adb.exe'
    if (Test-Path $known) { return $known }
    $glob = Join-Path $env:LOCALAPPDATA 'Microsoft\WinGet\Packages\Google.PlatformTools*\platform-tools\adb.exe'
    $hit = Get-ChildItem -Path $glob -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($hit) { return $hit.FullName }
    return $null
}

function Get-DeviceList([string]$adbPath) {
    $raw = & $adbPath devices 2>&1
    $list = @()
    foreach ($line in $raw) {
        if ($line -match '^\s*(\S+)\s+(device|unauthorized|offline)\s*$') {
            $list += [pscustomobject]@{ Serial = $matches[1]; State = $matches[2] }
        }
    }
    return $list
}

function Show-DeviceList($list) {
    if (-not $list -or $list.Count -eq 0) {
        Write-Host '（没有设备）' -ForegroundColor Yellow
        return
    }
    foreach ($d in $list) {
        $tag = if ($d.State -eq 'device') { '可用' } else { '不可用' }
        Write-Host ("  {0,-24} {1,-12} {2}" -f $d.Serial, $d.State, $tag)
    }
}

function Send-Key([string]$cmd, [int]$count) {
    if ($count -lt 1) { $count = 1 }
    $code = $KeyCodes[$cmd]
    $name = $KeyNames[$cmd]
    for ($i = 0; $i -lt $count; $i++) {
        $out = & $script:AdbPath -s $script:Target shell input keyevent $code 2>&1
        if ($LASTEXITCODE -ne 0) {
            Write-Host ("  下发失败 exit={0}：keyevent {1}" -f $LASTEXITCODE, $code) -ForegroundColor Red
            if ($out) { Write-Host ("  " + ($out -join ' ')) -ForegroundColor Red }
            return
        }
        if ($out) {
            Write-Host ("  adb 输出：" + ($out -join ' ')) -ForegroundColor DarkYellow
        }
    }
    Write-Host ("[{0}] {1} x{2} -> keyevent {3}" -f $cmd, $name, $count, $code)
    if ($Trace) {
        $hit = & $script:AdbPath -s $script:Target shell dumpsys activity activities 2>&1 |
            Select-String -Pattern 'mResumedActivity' | Select-Object -First 1
        if ($hit) { Write-Host ('    ' + $hit.Line.Trim()) } else { Write-Host '    （没取到 mResumedActivity）' }
    }
}

function Parse-Line([string]$text) {
    $tokens = @()
    foreach ($part in ($text -split '\s+')) {
        if (-not $part) { continue }
        if ($part -match '^([a-zA-Z+\-])(\d{1,3})$') {
            $tokens += [pscustomobject]@{ Cmd = $matches[1].ToLower(); Count = [int]$matches[2] }
        }
        elseif ($part -match '^(\d{1,3})([a-zA-Z+\-])$') {
            $tokens += [pscustomobject]@{ Cmd = $matches[2].ToLower(); Count = [int]$matches[1] }
        }
        elseif ($part -match '^([a-zA-Z+\-])$') {
            $tokens += [pscustomobject]@{ Cmd = $matches[1].ToLower(); Count = 1 }
        }
        elseif ($part -match '^(\d{1,3})$') {
            # 单独一个数字：等下一行的键
            $tokens += [pscustomobject]@{ Cmd = ''; Count = [int]$matches[1] }
        }
        else {
            Write-Host "看不懂：$part（可用：w a s d k b h p + -，或 d5 / 5d）" -ForegroundColor Yellow
        }
    }
    return $tokens
}

# ---------- 找 adb ----------
try {
    $AdbPath = Find-AdbPath $Adb
}
catch {
    Write-Host ($_.Exception.Message) -ForegroundColor Yellow
    exit 1
}
if (-not $AdbPath) {
    Write-Host '这台机器上没找到 adb：请把 platform-tools 加进 PATH，或用 -Adb 指定 adb.exe 的完整路径。' -ForegroundColor Yellow
    exit 1
}
$script:AdbPath = $AdbPath

# ---------- 选设备 ----------
$devices = @(Get-DeviceList $AdbPath)

if ($List) {
    Write-Host "adb：$AdbPath"
    Show-DeviceList $devices
    exit 0
}

$ready = @($devices | Where-Object { $_.State -eq 'device' })

if ($Serial) {
    $picked = $devices | Where-Object { $_.Serial -eq $Serial } | Select-Object -First 1
    if (-not $picked) {
        Write-Host "设备 $Serial 不在 adb devices 列表里。当前设备：" -ForegroundColor Yellow
        Show-DeviceList $devices
        exit 1
    }
    if ($picked.State -ne 'device') {
        Write-Host "设备 $Serial 当前状态是 $($picked.State)，还不能下发按键。" -ForegroundColor Yellow
        Write-Host '  （unauthorized = 要在那台设备屏幕上点一次「允许 USB 调试」）' -ForegroundColor Yellow
        exit 1
    }
    $script:Target = $Serial
}
elseif ($ready.Count -eq 1) {
    $script:Target = $ready[0].Serial
}
elseif ($ready.Count -eq 0) {
    Write-Host '没有可用的设备。当前 adb devices：' -ForegroundColor Yellow
    Show-DeviceList $devices
    if ($devices.Count -gt 0) {
        Write-Host '  全部设备都不是 device 状态：unauthorized 需要到设备上点一次「允许 USB 调试」。' -ForegroundColor Yellow
    }
    else {
        Write-Host '  一台都没连上：检查 USB 线 / 无线调试地址。' -ForegroundColor Yellow
    }
    exit 1
}
else {
    Write-Host '有多台可用设备，请用 -Serial 指定一台：' -ForegroundColor Yellow
    Show-DeviceList $ready
    Write-Host ('  例如：.\scripts\tv-remote.ps1 -Serial ' + $ready[0].Serial)
    exit 1
}

# ---------- 批量模式 ----------
if ($Keys -and $Keys.Count -gt 0) {
    foreach ($chunk in $Keys) {
        foreach ($t in (Parse-Line $chunk)) {
            if ($t.Cmd -eq 'q') { exit 0 }
            if (-not $t.Cmd) { continue }
            Send-Key $t.Cmd $t.Count
        }
    }
    exit 0
}

# ---------- 交互模式 ----------
Write-Host ''
Write-Host "设备：$($script:Target)" -ForegroundColor Cyan
Write-Host 'w/a/s/d 方向   k=确定   b=返回   h=Home   p 或空格=播放暂停   +/-=音量   q=退出' -ForegroundColor DarkGray
Write-Host '连发：先敲数字再敲键（5 然后 d = 右 5 次）' -ForegroundColor DarkGray
Write-Host ''

$interactive = (-not $Line) -and (-not [Console]::IsInputRedirected)

if ($interactive) {
    Write-Host '（单键模式，敲键即发；Ctrl+C 退出）' -ForegroundColor DarkGray
    $pending = 0
    while ($true) {
        $key = [Console]::ReadKey($true)
        $ch = [string]$key.KeyChar

        if ($ch -match '^[0-9]$') {
            if ($pending -eq 0 -and $ch -eq '0') { continue }
            $pending = [Math]::Min($pending * 10 + [int]$ch, 999)
            Write-Host ("  连发计数 {0}，等下一个键…" -f $pending) -ForegroundColor DarkGray
            continue
        }

        $cmd = $null
        switch ($key.Key) {
            'UpArrow' { $cmd = 'w' }
            'DownArrow' { $cmd = 's' }
            'LeftArrow' { $cmd = 'a' }
            'RightArrow' { $cmd = 'd' }
            'Enter' { $cmd = 'k' }
            'Spacebar' { $cmd = ' ' }
            'OemPlus' { $cmd = '+' }
            'Add' { $cmd = '+' }
            'OemMinus' { $cmd = '-' }
            'Subtract' { $cmd = '-' }
            'Escape' { $cmd = 'q' }
            default {
                $lower = $ch.ToLower()
                if ($KeyCodes.ContainsKey($lower)) { $cmd = $lower }
            }
        }

        if (-not $cmd) {
            Write-Host '  这个键没有映射（w/a/s/d/k/b/h/p/+/-/q）' -ForegroundColor Yellow
            continue
        }
        if ($cmd -eq 'q') {
            Write-Host '退出。' -ForegroundColor Cyan
            exit 0
        }

        $count = if ($pending -gt 0) { $pending } else { 1 }
        $pending = 0
        Send-Key $cmd $count
    }
}
else {
    Write-Host '（行模式：输入 d、d5、5d、k 后回车；q 退出）' -ForegroundColor DarkGray
    $pending = 0
    while ($true) {
        $line = Read-Host '> '
        if ($null -eq $line) { break }
        $line = $line.Trim()
        if ($line -eq '') { continue }
        foreach ($t in (Parse-Line $line)) {
            if ($t.Cmd -eq '') {
                $pending = [Math]::Min($pending * 10 + $t.Count, 999)
                Write-Host ("  连发计数 {0}" -f $pending) -ForegroundColor DarkGray
                continue
            }
            if ($t.Cmd -eq 'q') {
                Write-Host '退出。' -ForegroundColor Cyan
                exit 0
            }
            $count = $t.Count
            if ($pending -gt 0 -and $count -le 1) { $count = $pending; $pending = 0 }
            Send-Key $t.Cmd $count
        }
    }
}
