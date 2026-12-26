# 纸页 · zhiye-reader

一款面向 Android 的本地文档阅读器。选择文件夹后自动建立书架，提供沉浸阅读、分页和独立阅读进度。


## 界面预览

### 书架

![纸页书架，展示文档封面与阅读进度](docs/previews/shelf.png)

### 阅读页

![纸页阅读页，展示正文与底部页码](docs/previews/reader.png)

## 功能

- 递归扫描所选文件夹中的 TXT、PDF、DOCX。
- 三列纸页书架，显示阅读进度，可选择显示已知总页数。
- 左右滑动翻页，点击正文显示目录、跳页和阅读设置。
- 支持字号、行距、纸色和翻页动画设置。
- 每篇文档独立保存阅读位置。

## 支持范围

TXT 使用 UTF-8 编码，单文件上限 16 MB。DOCX 提取正文文本与段落，暂不保留图片、表格样式和复杂排版。PDF 保留原始页面，字号与纸色不会改变 PDF 内容。书页翻转为简化动画。目录按页展示正文节选，PDF 显示页码。

## 安装

从 GitHub Releases 下载 APK，在 Android 设备上安装。最低支持 Android 6.0（API 23）。调试包使用 Android 调试签名，适合本地体验。

## 使用

1. 打开纸页，点击书架右上角菜单。
2. 选择文件夹，并在系统选择器中授权访问。
3. 点击书籍封面进入阅读。左右滑动翻页，单击正文显示控制栏。
4. 通过设置调整字号、行距和纸色。返回书架后自动保留进度。

## 本地构建

需要 JDK 21、Android SDK Platform 36 和 Android SDK Build Tools。

```powershell
.\gradlew.bat :app:assembleDebug
```

APK 输出至 `app/build/outputs/apk/debug/app-debug.apk`。

```powershell
.\gradlew.bat :app:lintDebug
```

## 项目结构

- `app/src/main/java/cn/zhiye/reader/`：阅读器、书架和文档解析。
- `app/src/main/res/`：应用图标等资源。
- `gradle/wrapper/`：Gradle Wrapper。
- `docs/`：使用和实现说明。

## 发布

APK 作为 GitHub Release 附件分发，构建产物不纳入 Git。正式发布前应验证安装、文件夹授权、DOCX 正文和翻页体验。
