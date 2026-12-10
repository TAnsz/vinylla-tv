# 黑胶 TV（VinyllaTV）开发计划 v2

> 目标设备：小米电视 MiTV-ASSU0（heidi）· HyperOS 3.0 · Android 14 / API 34
> 设备参数见 `D:\Code\AICoding\MITV\tv.md`
> 代码目录：`D:\Code\AICoding\MITV\VinyllaTV`
> 仓库：https://github.com/TAnsz/vinylla-tv （public）
> 包名：`com.vinylla.tv`

## 1. 目标与定位

在小米电视上做一个原生安卓在线音乐播放器：搜索、在线播放、歌单/榜单、歌词、队列，全程遥控器 D-Pad 操作。
音源沿用洛雪（LX Music）自定义源脚本（.js），由用户在应用内导入；应用本身不内置任何音源与内容。

## 2. 关键技术判断（已核实官方文档与仓库）

1. **LX 自定义源规范**（官方文档 lxmusic.toside.cn/desktop/custom-source）：
   - 脚本为 UTF-8 JavaScript（ES6+），宿主暴露 `globalThis.lx`：`version` / `env` / `currentScriptInfo` / `EVENT_NAMES` / `on` / `send` / `request` / `utils`。
   - `utils` 需提供 `buffer.from`、`buffer.bufToString`、`crypto.aesEncrypt|md5|randomBytes|rsaEncrypt`、`zlib.inflate|deflate`。
   - 脚本 `send(EVENT_NAMES.inited, { sources })` 注册源（kw/kg/tx/wy/mg/local）；`on(EVENT_NAMES.request, ({source, action, info}) => Promise)` 处理请求。
   - **action 只有 `musicUrl`**（`local` 源额外支持 `lyric` / `pic`）。
   - 结论：**音源脚本只负责“给我播放地址/歌词/封面”**。搜索、榜单、歌单、歌曲元数据都不在脚本里，必须由应用自带元数据层（对齐 LX 内置 sdk 的各平台接口）。这是本项目工作量最大、也最容易因上游接口变动而失效的部分。
2. **rouroumusic-tv** 是原生 Java + XiaoMusic 服务端的客户端（不是 Compose），只借鉴交互与视觉：专辑封面毛玻璃背景、播放页歌词滚动、播放列表抽屉、D-Pad 焦点反馈、手机网页扫码配置。UI 我们全部用 Compose for TV 重写。
3. **设备限制**：32 位 ABI（armeabi-v7a）、3GB 内存、1920×1080@320dpi 逻辑分辨率、leanback_only。→ 不引入 NDK 依赖，控制依赖体积与图片缓存。

## 3. 技术选型

| 项 | 选择 |
|---|---|
| 语言 / UI | Kotlin 2.0.21 + Jetpack Compose + `androidx.tv:tv-material` 1.0.0（Compose for TV） |
| 构建 | AGP 8.7.3 / Gradle 8.9（wrapper）/ JDK 17 —— **在本机不安装，全部在 GitHub Actions 云端构建** |
| SDK | compileSdk 35 / minSdk 23 / targetSdk 34 |
| ABI | 纯 Kotlin/Java，不引 NDK → 天然支持 armeabi-v7a 32 位 |
| 播放 | Media3 ExoPlayer + OkHttpDataSource（自定义 Referer/UA/Header）+ MediaSessionService + 音频焦点 |
| 音源沙箱 | 离屏 WebView + JSBridge 实现 LX 宿主（request/buffer/crypto/zlib 全部原生实现）；备选 QuickJS AAR |
| 数据 | Room（收藏/歌单/历史/音源）+ DataStore（设置） |
| 歌词 | LRC + LX 逐字歌词（`lxlyric`）解析，居中高亮滚动 |
| 图片 | Coil + RenderEffect 毛玻璃 |
| 网络/序列化 | OkHttp + kotlinx.serialization |

## 4. 目录与模块

```
D:\Code\AICoding\MITV\VinyllaTV\
  app\                     应用壳、导航、DI
  core\designsystem\       TV 主题、焦点态、毛玻璃、通用组件
  core\player\             Media3 封装、播放队列、音频焦点、MediaSession
  core\source\             音源管理 + JS 沙箱 + LX 宿主桥
  core\metadata\           各平台元数据 provider（搜索/榜单/歌单/歌词）
  core\data\               Room、DataStore、仓库
  feature\home\            首页（推荐/榜单/最近）
  feature\search\          搜索
  feature\player\          播放页（封面毛玻璃 + 歌词）
  feature\playlist\        歌单/队列
  feature\settings\        设置、音源管理、诊断
```

M0 阶段先只建 `app` 单模块跑通构建与装机，M1 起按上表拆分模块，避免一开始就踩多模块配置问题。

## 5. 构建与发布（云端 CI）

- 本机只写代码：**不装 JDK 17、不装新 SDK**（本机仅 JDK 11 + Gradle 5.0，只用于生成 wrapper）。
- 推送 `master` 或开 PR → GitHub Actions 自动构建 `assembleDebug`，APK 作为 artifact 下载。
- workflow：`.github/workflows/build.yml`，`ubuntu-latest` + Temurin JDK 17 + `android-actions/setup-android` + Gradle 缓存。
- 装机：本机 `adb install -r app-debug.apk`（GitHub runner 进不了家用局域网，云端只负责编译）。电视需先点“允许 USB 调试”。
- release 签名后续接入：keystore 放仓库 Secrets（用户已有私有库 `TAnsz/keystore` 可复用）。

## 6. 里程碑（每步都可装机验收）

| 阶段 | 内容 | 验收标准 | 预估 |
|---|---|---|---|
| M0 | 骨架：仓库 + CI + Compose TV 空壳 | 云端出 APK，电视上安装启动成功，遥控器可移动焦点 | 0.5 天 |
| M1 | 播放内核：URL/本地播放、后台播放、MediaSession、遥控器播放键 | 给一个直链 mp3/flac 能播，切后台不断 | 1 天 |
| M2 | 音源引擎：音源导入（本地 .js / URL / 手机网页推送）、沙箱执行、inited 解析、musicUrl 解析 | 导入真实音源 → 输入歌曲 ID → 拿到可播放 URL 并播放 | 1.5 天 |
| M3 | 元数据层：kw/kg/wy 搜索 + 榜单 + 歌单 + 歌词，聚合搜索 | 搜关键词出结果，点歌能播 | 2–3 天 |
| M4 | 界面：首页/搜索/播放页/歌词/队列/设置，毛玻璃视觉，全 D-Pad | 全流程无遥控器死角 | 2 天 |
| M5 | 打磨：音质切换、缓存、失败重试与降级、音源自检页、崩溃兜底 | 弱网/源失效时有明确提示与降级 | 1–2 天 |

## 7. 团队与分工

| Bot | 模型 | 职责 |
|---|---|---|
| 总管（我） | DeepSeek-V4.1-Flash | 架构、接口契约、代码评审、集成、验收把关 |
| 音源（音源与元数据工程师） | Qwen4-35B | JS 沙箱与 LX 宿主桥、各平台元数据 provider（token 大户） |
| 界面（Compose TV 界面工程师） | Qwen4-35B | 设计系统、各页面、焦点与动效（token 大户） |
| 联调（构建与联调工程师） | DeepSeek-V4-Flash | Gradle/CI、adb 装机、logcat、回归脚本 |

## 8. 风险与对策

1. **元数据接口易变/需签名**：provider 插件化，先跑通 1 个源再扩；接口失败降级到“仅音源直连”。
2. **音源脚本兼容性**：严格按官方规范实现宿主；提供“音源自检”页显示每个源 inited 结果与报错堆栈。
3. **32 位 / 3GB 内存**：不引 NDK、限制图片缓存、避免大依赖。
4. **4K 电视缩放**：按 1920×1080@320dpi 设计，dp 布局 + 大字号 + 安全边距。
5. **adb unauthorized**：需用户在电视上点“允许 USB 调试”。
6. **磁盘**：D 盘仅剩 14.4GB，Gradle 缓存走云端，本机不留构建产物。
7. **合规**：应用不内置音源与内容，仅运行用户自备音源脚本；仓库公开但同样不托管任何音源/内容。

## 9. 待确认

1. 首批元数据平台：酷我 + 酷狗 + 网易 三个是否够（QQ 需签名、咪咕后补）。
2. 是否需要手机网页推送配置/音源（扫码配置）。
3. 电视 adb 授权是否现在处理（需要人到电视前点一下）。
