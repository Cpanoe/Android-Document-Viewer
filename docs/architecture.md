# 实现说明

## 文件访问

通过 Android 系统文档树选择器获取文件夹访问权限，并使用 DocumentsContract 枚举子目录。应用保存文件夹 URI，重启时重新扫描。权限撤销后需重新选择文件夹。

## 阅读

TXT 和 DOCX 正文使用 Android StaticLayout 按屏幕尺寸、字号和行距分页。DOCX 从压缩包中的 word/document.xml 提取段落。PDF 使用 Android PdfRenderer 渲染固定页面。

## 状态

SharedPreferences 保存文件夹 URI、每个文档的页码与进度、纸色、字号、行距及翻页效果。总页数在文档打开并完成分页后记录，未打开的文档可能显示页数未知。

## 界面

书架使用纸色封面和进度线。阅读页默认隐藏控制栏，点击正文显示导航和进度滑杆。目录、跳页及阅读设置采用底部弹层。
