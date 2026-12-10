# scripts

仓库里的辅助脚本。都不是构建的一部分，不会被 app 打包。

## tv-remote.ps1 —— adb 遥控器

电视/手机调试用的按键注入器。**只调用 `adb shell input keyevent`**：不装 APK、不改设备文件、不碰代码。

### 用法

```powershell
cd D:\Code\AICoding\MITV\VinyllaTV

# 只看设备，不进交互
.\scripts\tv-remote.ps1 -List

# 只有一台可用设备时，直接进单键交互
.\scripts\tv-remote.ps1

# 多台设备（如手机 + 电视都在线）时指定序列号
.\scripts\tv-remote.ps1 -Serial 4bc1c385

# 每次按键后顺便查前台 Activity（定位"现在停在哪个页面"）
.\scripts\tv-remote.ps1 -Serial 4bc1c385 -Trace

# 非交互批量发一串键：右 5 次、确定、返回
.\scripts\tv-remote.ps1 -Keys d5,k,b
```

### 单键映射（不区分大小写）

| 键 | 键名 | keyevent |
| --- | --- | --- |
| `w` / `↑` | 上 | 19 `KEYCODE_DPAD_UP` |
| `s` / `↓` | 下 | 20 `KEYCODE_DPAD_DOWN` |
| `a` / `←` | 左 | 21 `KEYCODE_DPAD_LEFT` |
| `d` / `→` | 右 | 22 `KEYCODE_DPAD_RIGHT` |
| `k` / `回车` | 确定 | 23 `KEYCODE_DPAD_CENTER` |
| `b` | 返回 | 4 `KEYCODE_BACK` |
| `h` | 主页 | 3 `KEYCODE_HOME` |
| `空格` | 播放/暂停 | 85 `KEYCODE_MEDIA_PLAY_PAUSE` |
| `+` | 音量加 | 24 `KEYCODE_VOLUME_UP` |
| `-` | 音量减 | 25 `KEYCODE_VOLUME_DOWN` |
| `q` | 退出脚本 | — |

交互模式下**敲一个键就发一次**，不用回车、不用重启脚本。

### 连发

- 单键模式：先敲数字再敲键 —— `5` 然后 `d` = 向右 5 次。
- 行模式（`-Line` 或 stdin 被重定向）：直接写 `d5` 或 `5d`，回车发送。
- 行模式里没有空格键，用 `p` 代替播放/暂停。

### 设备选择

脚本先跑 `adb devices`：

- 只有一台 `device` 状态 → 自动选它。
- 多台 → 列出来，提示用 `-Serial` 指定，然后退出。
- 没有可用设备（`unauthorized` / `offline` 也算不可用）→ 一句中文提示后退出。

`unauthorized` 表示设备上还没点"允许 USB 调试"，需要有人去设备前点一次，脚本不会替你点。

### adb 路径

按这个顺序找 `adb.exe`：`-Adb` 参数 → `$env:ADB` → `PATH` 里的 `adb` → WinGet 的固定安装位置。都找不到就一句中文提示退出。

本机已知路径：

```
C:\Users\citadm14\AppData\Local\Microsoft\WinGet\Packages\Google.PlatformTools_Microsoft.Winget.Source_8wekyb3d8bbwe\platform-tools\adb.exe
```

### 其他脚本

- `check_no_source_scripts.py` —— 守卫：仓库里不允许出现音源脚本（CI 里跑）。
- `check_so_align.py` —— 检查 APK / AAR 内的 `.so` 是否 16 KB 页对齐。
- `report_abis.py` —— 报告 APK 里带了哪些 ABI。
