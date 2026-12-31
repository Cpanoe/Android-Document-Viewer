# 纸页：一个简洁的 Android 本地文档阅读器

平时阅读课程资料、技术笔记和文章时，文件往往散落在不同文件夹里。我做了一个 Android 阅读器「纸页」，希望打开文件夹就能看到文档，点开后安静地阅读，并在下次打开时继续上次的位置。

## 一、界面预览

### 书架

![纸页书架](docs/previews/shelf.png)

书架按纸页封面展示文档，底部用细线和百分比表示阅读进度。右上角菜单提供文件夹选择和主页设置。

### 阅读页

![纸页阅读页](docs/previews/reader.png)

阅读时默认隐藏控制栏，底部显示页码。单击正文可以呼出控制栏，左右滑动可以翻页。

## 二、主要功能

- **本地文件夹书架**：通过系统文件夹选择器授权，自动扫描子目录中的 TXT、PDF 和 DOCX。
- **沉浸式阅读**：纸色背景、衬线正文、首行缩进与分页阅读。
- **阅读设置**：调整字号、行距、纸色与翻页动画。
- **阅读进度**：按文档保存页码，重新打开时恢复位置。
- **目录与跳页**：通过页码列表和正文节选定位阅读位置。

## 三、如何使用

1. 安装 Android APK，启动「纸页」。
2. 点击书架右上角菜单，选择文件夹。
3. 在系统选择器中确认要读取的目录。
4. 点击文档封面进入阅读，滑动翻页，单击正文打开设置。
5. 返回书架后再次打开同一文档，即可继续阅读。

## 四、实现思路

### 1. 文件夹访问

应用使用 Android 的文档树选择器获取目录 URI，通过 DocumentsContract 查询子文档。保存 URI 后，下次启动可以重新枚举目录。

### 2. 文本分页

TXT 和 DOCX 提取出的文本交给 StaticLayout 排版，根据可用页面高度记录每页的起始行。字号或行距变化后重新分页。

### 3. 文档格式

DOCX 是包含 XML 的压缩包，应用读取其中的 word/document.xml 提取正文段落。PDF 使用 Android 自带的 PdfRenderer 渲染页面。

### 4. 阅读状态

使用 SharedPreferences 保存文件夹 URI、文档页码和外观设置。每篇文档独立记录进度。

## 五、本地构建

项目使用 Java 和 Gradle。准备 JDK 21、Android SDK Platform 36 及 Build Tools 后，在项目目录执行

```powershell
.\gradlew.bat :app:assembleDebug
```

生成的 APK 位于 app/build/outputs/apk/debug/。最低支持 Android 6.0（API 23）。

## 六、目前的限制

DOCX 主要提取正文，图片和复杂格式暂未完整保留。PDF 使用固定版面，字号设置不会改变原始内容。书页翻转动画目前采用简化实现。

## 项目地址

[GitHub 项目](https://github.com/Cpanoe/Android-Document-Viewer)

[GitHub Releases](https://github.com/Cpanoe/Android-Document-Viewer/releases)

本文预览图对应项目仓库中的 docs/previews 目录。发布到 CSDN 时，可将图片上传至编辑器并替换图片链接。
