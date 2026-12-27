# KinRoute

Launcher.png 是桌面图标。QuickSettings.png 是单色快捷开关图形的深色预览。svg 文件夹包含矢量源文件。

将 android/res 的内容按目录合并至应用的 app/src/main/res。保留工程中其他资源。

- 桌面应用沿用 `@mipmap/ic_launcher`，已包含自适应、圆形、单色及五档分辨率的启动图标。
- 控制中心只需在 AndroidManifest.xml 中将 `.bg.TileService` 的图标改为 `@drawable/ic_kinroute_tile`。原有 TileService 已负责更新开关状态，无需新增服务。
- 系统负责绘制圆形背景和状态颜色。单色图形不带底板。原有通知可继续使用 `ic_menu`。

原型中的圆形开关仅用于预览。资源使用 Android SDK 36 的 aapt2 独立编译并链接。
