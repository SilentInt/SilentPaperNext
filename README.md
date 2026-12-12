# 纸面 · SilentPaper Next

> 把启动器当作一页纸来排版的电子墨水桌面。没有滚动列表，没有下拉框，没有需要按像素微调的参数。

![version](https://img.shields.io/badge/version-v1.0-111111?style=flat-square)
![minSdk](https://img.shields.io/badge/minSdk-17-111111?style=flat-square)
![targetSdk](https://img.shields.io/badge/targetSdk-36-111111?style=flat-square)
![license](https://img.shields.io/badge/license-AGPL--3.0-111111?style=flat-square)

纸面是 SilentPaper 的彻底重写版：单 Activity、纯程序化 View、不使用 AndroidX / Compose，最低 Android 4.2（API 17）。
界面遵循五点原则：纸白黑字、用形状表达状态、一屏一页、胶囊选项、克制的网格。

## 下载

当前版本 **v1.0**，release APK 约 **163 KB**：

- [GitHub Releases · v1.0](https://github.com/SilentInt/SilentPaperNext/releases/tag/v1.0)
- 文件：`SilentPaperNext-v1.0.apk`

> APK 使用项目配置的 debug keystore 签名，仅供测试与体验。

<p align="center">
  <img src="docs/screenshots/home.png" width="45%" alt="纸白主页" />
  <img src="docs/screenshots/apps.png" width="45%" alt="应用页" />
</p>

## 美化示例

壁纸、字体与时钟都可以替换。下面是实机采集的自定义壁纸 / 字体效果：

<p align="center">
  <img src="docs/screenshots/home-beautified.png" width="45%" alt="自定义壁纸与字体主页" />
  <img src="docs/screenshots/wallpaper.png" width="45%" alt="壁纸选择页" />
</p>

<p align="center">
  <img src="docs/screenshots/apps-beautified.png" width="45%" alt="自定义壁纸下的应用页" />
  <img src="docs/screenshots/clocks.png" width="45%" alt="十二种时钟样式" />
</p>

横屏时底栏变为左侧竖栏，内容区使用剩余宽度：

<p align="center">
  <img src="docs/screenshots/landscape.png" width="90%" alt="横屏左侧导航栏" />
</p>

## 界面预览

<p align="center">
  <img src="docs/screenshots/settings.png" width="45%" alt="设置首页" />
  <img src="docs/screenshots/appearance.png" width="45%" alt="外观设置与双预览" />
</p>

<p align="center">
  <img src="docs/screenshots/help.png" width="45%" alt="使用说明" />
  <img src="docs/screenshots/about.png" width="45%" alt="关于与赞赏" />
</p>

> 所有演示图均由实机（1404 × 1872 电子墨水屏）采集，未使用模拟器。

## 功能

### 主页

- 图标主页与文字主页，两种模式共用密度、紧凑程度、分割线/网格线设置。
- 应用网格分页，不滚动；时钟不会被应用网格或文字覆盖，放不下的应用进入下一页。
- 长按应用可固定、隐藏、卸载或查看应用信息。
- 文字主页可单独调整文字大小、左中右对齐，以及“文字位置”（文字对齐线在屏幕宽度上的百分比）。
- 启动应用后返回主页，使用频率排序会在与时钟同一次刷新中更新。

### 时钟

- 十二种样式：分栏、冒号、堆叠、数码管、胶囊、翻页、圆环、竖线、横排、线框、表盘、点阵。
- 点阵时钟右侧显示 35 点电量量表；电量未知时自动收起。
- 小 / 标准 / 大三档，字号相对屏幕宽度固定，位置调整不会改变字号。
- 上下位置：上 / 中 / 下；内部对齐：左 / 中 / 右。
- 横向位置滑块移动的是**时钟块中线**在屏幕上的百分比，而不是某一侧边缘。
- 日期可关闭；点时钟打开 WiFi 传输。状态栏的 WiFi/蓝牙点击开关，长按打开系统设置；WiFi 连接时显示 SSID，蓝牙连接时显示已连接设备名。

### 外观

- 壁纸：纸白、点阵、图片，分竖屏/横屏两个槽位；用「竖屏壁纸 / 横屏壁纸」胶囊切换编辑方向。一个方向为纸白时，会自动沿用另一方向已设置的壁纸。
- 图片页顶部“从设备选择”调用系统文件选择器；下方扫描 `/sdcard/Pictures`、`DCIM`、`Download`、`Downloads`、`wifi_transfer` 的图片缩略图，点选即应用。
- 图片按屏幕比例铺满并混入纸色，支持淡化程度。
- 字体可从设备选择，也可扫描 `/sdcard/Fonts`、`Download`、`Downloads`、`wifi_transfer`。字体影响整个应用，包括设置页与底栏。
- 界面字号四档：小 / 标准 / 大 / 特大。
- 横屏时底部导航自动变为左侧 48dp 竖栏，内容区、主页、应用页与预览同步重排；竖屏恢复底栏。
- 默认隐藏状态栏与导航栏。

### 应用与图标

- 按名称、固定优先或使用频率排序。
- 线条图标 / 系统图标；自定义图标包（`appfilter` 映射）。
- 长按单个应用可直接卸载；也可在管理页批量卸载。
- 批量管理：隐藏、显示、卸载；隐藏应用会从主页和正常应用列表消失，管理页临时显示全部应用以便恢复。

### 备份与恢复

- 设置 → 系统 → 备份设置，导出 `.ipbk` 备份包。
- 可选是否把**横竖屏壁纸图片**和**字体文件**一起打包；包内同时保存配置与应用数据。
- 恢复时缺少壁纸或字体，会自动回退纸白和系统默认字体。
- `.ipbk` 已注册为可打开文件；在文件管理器中点开即可导入，也可从恢复设置里手动选择。
- 兼容旧版 JSON 备份的恢复。

### 系统

- WiFi 传输：打开页面即启动，浏览器访问页面显示的地址上传；文件保存到 `/sdcard/wifi_transfer`，可打开或删除。
- 锁屏：通过设备管理器实现；首次使用会引导激活。
- 设备管理器、存储权限、蓝牙权限均在需要时请求。

## 快速开始

### 环境

- JDK 21
- Android SDK Platform 36
- Gradle Wrapper（随项目提供）
- Android Gradle Plugin 9.0.0，Kotlin 2.2.0

项目只依赖一个本地 jar：`libs/zxing-core-3.5.1.jar`（二维码），不使用 AndroidX / Compose。

### 构建

```bash
export JAVA_HOME=/path/to/jdk-21
export ANDROID_HOME=/path/to/android-sdk
./gradlew assembleDebug
```

APK 输出：

```text
app/build/outputs/apk/debug/app-debug.apk
```

安装到设备：

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Release 构建（R8 全量裁剪，APK 约 163 KB）：

```bash
./gradlew assembleRelease
```

输出：

```text
app/build/outputs/apk/release/app-release.apk
```

> Release 使用项目配置的 debug keystore 签名，仅供测试与体验。

运行单元测试：

```bash
./gradlew testDebugUnitTest
```

应用声明了 `HOME` 分类，可在系统设置中设为默认桌面；也可在设置 → 系统 → 使用说明中查看手势与功能说明。

### 代码结构

```text
app/src/main/java/ink/paper/
├── MainActivity.kt          # 单 Activity、窗口、页面切换与渲染编排
├── LauncherController.kt    # 状态、导航、应用操作
├── BackupArchive.kt         # .ipbk 备份读写与资源校验
├── FilePickers.kt           # 系统文件选择器（含 API 17 回退）
├── TransferController.kt    # WiFi 传输服务、URL、二维码与权限
├── core/                    # 配置模型/编解码、持久化、布局尺寸、应用数据
├── data/                    # 应用列表、图标、字体、WiFi 传输
├── ui/                      # 程序化 View、分页容器、弹层与预览
└── util/                    # 状态栏、二维码、排版与通用绘制

app/src/test/java/ink/paper/ # PageState / LauncherConfigJson / JsonFileWriter 单元测试
```

主要持久化文件：

- `filesDir/launcher.json` — 用户配置
- `filesDir/apps.json` — 隐藏/固定/使用次数/标签缓存
- `filesDir/wallpaper.img` — 当前壁纸图片
- `filesDir/fonts/` — 导入的字体

## 权限说明

| 权限 | 用途 |
|---|---|
| `QUERY_ALL_PACKAGES` | 枚举已安装应用 |
| `REQUEST_DELETE_PACKAGES` | 应用管理中卸载 |
| `ACCESS_NETWORK_STATE` | 判断网络连接状态 |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Android 8.1+ 读取当前 WiFi SSID（连接时才显示） |
| `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` | 旧版本系统扫描字体、壁纸与 WiFi 传输目录 |
| `MANAGE_EXTERNAL_STORAGE` | Android 11+ 浏览本地图片与字体 |
| `INTERNET` | 局域网 WiFi 传输服务 |
| `BLUETOOTH_CONNECT` | Android 12+ 蓝牙状态与快捷开关 |
| `BIND_DEVICE_ADMIN` | 设备管理器锁屏（仅激活后使用） |

## 更新记录

### v1.0（2026-12-11）

- 支持 Android 4.2（minSdk 17）：主题按 API 拆分，文件选择器增加旧系统回退。
- 主页/应用页实例复用、弹层独立绘制、后台合并写盘、首屏图标预载。
- 长按应用菜单新增「卸载应用」；矩阵时钟恢复 35 点电量显示。
- 配置/应用数据在 `onStop` / `onDestroy` 同步落盘，避免丢失最后一次修改。
- R8 全量裁剪未使用的条码格式，release APK 从 355 KB 降至约 163 KB。
- 增加 `PageState`、配置 JSON、后台写盘等单元测试。

## 来源与许可

- 设计源自 [SilentInt/YotaPaper](https://github.com/SilentInt/YotaPaper)，遵循 GNU AGPL-3.0。
- 时钟样式参考 [gezimos/inkOS](https://github.com/gezimos/inkOS)（GPLv3），按几何参数重绘。
- 二维码：[ZXing Core 3.5.1](https://github.com/zxing/zxing)（Apache-2.0）。
- 本项目以 GNU AGPL-3.0 发布，许可证见 [LICENSE](LICENSE)。

关于页包含微信赞赏二维码：**微信投喂编程猫猫一根猫条**。

版本：**v1.0**
