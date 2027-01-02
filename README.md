# 纸页

**面向 Android 的本地文档阅读器。**

纸页将手机里的 TXT、PDF 和 DOCX 文档整理成书架，提供分页阅读、纸色调整和阅读进度保存。适合阅读长文章、学习资料和个人笔记。

[下载 APK](https://github.com/Cpanoe/Android-Document-Viewer/releases) · [反馈问题](https://github.com/Cpanoe/Android-Document-Viewer/issues)

## 界面预览

### 书架与分类

| 主页 | 展开书架 |
| --- | --- |
| ![书架主页](docs/previews/shelf-home.jpg) | ![展开书架](docs/previews/shelf-expanded.jpg) |

书架支持展开、收起和嵌套分类，可拖动文档整理位置。

### 新建书架

![新建书架](docs/previews/new-shelf.jpg)

从底部弹层输入名称，实时查看字数和重名提示。

### 阅读体验

| 沉浸阅读 | 阅读工具 |
| --- | --- |
| ![沉浸阅读](docs/previews/reading.jpg) | ![阅读工具](docs/previews/reading-controls.jpg) |

点击正文呼出工具栏，查看进度、跳页或打开目录。左右滑动可翻页。

### 阅读设置

![阅读设置](docs/previews/reading-settings.jpg)

可以调整字号、行距、纸色、翻页效果，以及底部页码的显示和对齐方式。

## 简洁模式

主页默认开启简洁模式，隐藏书架标题后缀、文档数量和拖放提示。可在主页设置中关闭，恢复完整信息。

![简洁模式主页](docs/previews/simple-mode.png)

## 主要功能

- TXT、PDF、DOCX 本地阅读
- 书架分类、嵌套与拖动整理
- 滑动及覆盖翻页效果
- 每篇文档独立保存阅读位置
- ZIP 文档导入和书架备份恢复
- 导出备份时可选择是否包含阅读进度

## 安装与使用

1. 在 [Releases](https://github.com/Cpanoe/Android-Document-Viewer/releases) 下载 APK，并在 Android 设备上安装。
2. 打开纸页，通过主页菜单选择本地文件夹，或导入 ZIP。
3. 点击文档封面开始阅读。点击页面中央打开阅读工具。
4. 在主页菜单中导出书架备份。

最低支持 Android 6.0。当前发布的 APK 为调试签名包，适合体验和测试。

## 格式说明

PDF 按页面显示。DOCX 支持正文和部分段落样式，复杂排版的还原仍有局限。普通 ZIP 可导入其中的 TXT、PDF、DOCX 文档。

## 本地构建

需要 JDK 21 和 Android SDK Platform 36。

```powershell
.\gradlew.bat :app:assembleDebug
```

APK 输出至 `app/build/outputs/apk/debug/app-debug.apk`。

## 项目结构

- `app/src/main/java/cn/zhiye/reader/` 阅读、书架和备份实现
- `app/src/main/res/` Android 资源
- `docs/` 项目文档与截图

欢迎通过 [Issues](https://github.com/Cpanoe/Android-Document-Viewer/issues) 反馈排版、导入或阅读体验问题。

