# 黑胶 TV · VinyllaTV

小米电视上的原生 Android 在线音乐播放器，Compose for TV 实现，音源使用洛雪（LX Music）自定义源脚本。

- 目标设备：小米电视 MiTV-ASSU0（heidi）· HyperOS 3.0 · Android 14 / API 34 · armeabi-v7a（32 位）
- 包名：`com.vinylla.tv`
- 技术栈：Kotlin 2.0.21 + Jetpack Compose + `androidx.tv:tv-material` 1.0.0 + Media3 ExoPlayer
- 构建：AGP 8.7.3 / Gradle 8.9 / JDK 17，全部在 GitHub Actions 云端构建

## 开发计划

见 [docs/PLAN.md](docs/PLAN.md)。

## 构建

本机不安装 Android 工具链，推送即触发云端构建：

```
git push origin master
```

GitHub Actions 会跑 `./gradlew assembleDebug`，产物在 workflow 的 artifact 中下载。

本机安装到电视：

```
adb connect 192.168.31.212:5555
adb install -r app-debug.apk
```

## 说明

本仓库不包含、不托管任何音源脚本或音乐内容。应用只提供 LX 自定义源的运行环境，音源与内容由使用者自行准备。
