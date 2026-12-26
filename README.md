# 纸页 Android 阅读器

面向 Android 的简洁阅读应用，支持通过系统文件选择器打开 UTF-8 TXT 和 PDF。

## 使用

打开文档后左右滑动翻页，单击页面呼出目录、跳页和阅读设置。设置中可选择暖纸、日间白、护眼绿或夜间配色，并调整 TXT 字号。阅读位置会自动保存，下次启动时恢复。

TXT 目录根据常见章节标题识别，未识别到标题时显示页码列表。PDF 使用固定版面，目录入口提供页码列表，夜间模式保留 PDF 原始页面颜色。TXT 支持最大 16 MB。

## 构建

安装 JDK 21、Android SDK Platform 36 和 Android SDK Build Tools。使用 Android Studio 打开项目，或运行

```powershell
.\gradlew.bat :app:assembleDebug
```

APK 位于 `app/build/outputs/apk/debug/`。最低支持 Android 6.0（API 23）。
