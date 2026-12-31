# 纸页 · zhiye-reader

纸页是一款 Android 本地文档阅读器，支持 TXT、PDF 和 DOCX。通过书架整理文档，调整阅读外观并保存阅读位置。

## 安装

前往 [GitHub Releases](https://github.com/Cpanoe/Android-Document-Viewer/releases) 下载 APK。支持 Android 6.0 及以上版本。当前提供的是调试签名安装包，适合体验和测试。

## 界面预览

### 书架

![纸页书架](docs/previews/shelf.png)

### 阅读页

![纸页阅读页](docs/previews/reader.png)

## 功能

- 浏览本地 TXT、PDF、DOCX 文档
- 创建书架分类，将文档移动到书架
- 左右滑动或点击页面两侧翻页，点击中间显示阅读控制
- 调整字号、纸色、翻页效果及底部页码显示和对齐方式
- 自动保存每篇文档的阅读位置
- 导入 ZIP 中的文档，或恢复纸页导出的书架备份
- 导出书架时可选择是否包含阅读进度

## 使用方法

1. 打开右上角菜单，选择“导入书架”并选择 ZIP，或通过“选择文件夹”访问本地文档。
2. 点击封面开始阅读，左右滑动翻页。
3. 点击阅读页面中央打开控制栏，在阅读设置中调整纸色、字号、翻页效果和底部页码。
4. 在主页菜单选择“导出书架”保存 ZIP 备份。

## 格式说明

PDF 按原始页面显示。DOCX 支持正文与部分段落样式，复杂排版的还原可能有限。ZIP 导入支持其中的 TXT、PDF 和 DOCX，目录可用于分类。

## 本地构建

需要 JDK 21 和 Android SDK Platform 36。

```powershell
.\gradlew.bat :app:assembleDebug
```

输出文件位于 `app/build/outputs/apk/debug/app-debug.apk`。

```powershell
.\gradlew.bat :app:lintDebug
```

## 项目结构

- `app/src/main/java/cn/zhiye/reader/` 阅读器、书架备份与本地文档实现
- `app/src/main/res/` Android 资源
- `UI/` 界面与动画参考原型
- `docs/` 项目说明与预览图

## 发布

版本号采用 `v1.0.0` 等标签。APK 通过 GitHub Release 附件分发，构建产物不纳入 Git。
