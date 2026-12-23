# 囤囤（Tuntun）

只给自己用的 NAS 原生安卓客户端，用来替代体验不太好的 Web 前端。
后端是 `cl-nas`（Python FastAPI + nginx），默认地址已写死在 `AppConfig.kt`：

```
https://nas.madliar.com:44444
```

> 仅自用，不分发。

## 当前版本（v0.1.0）：一个能跑起来的壳

- Kotlin + Jetpack Compose + Material 3，暖琥珀品牌色，自动跟随系统深浅色
- 底部三个标签页：**首页** / **文件** / **设置**
- 首页的「检测连接」是真的：请求后端公开的 `GET /manifest.json`，
  返回 200 就显示在线与耗时，失败则显示原因
- 文件页、设置页目前是占位，给后续功能留位置
- 登录、文件浏览、上传下载、回收站等功能尚未实现（客户端开发前先完成后端适配，见下方开发文档）

## 开发文档

- [Develop.md](Develop.md)：项目背景、开发约定、后端接口速查、构建/安装流程、后续路线，**接手的开发者或 AI Agent 请先读这份**
- [docs/cl-nas-backend-requirements.md](docs/cl-nas-backend-requirements.md)：`cl-nas` 后端改造需求清单与验收清单（当前优先事项）

## 环境

| 项 | 值 |
| --- | --- |
| 包名 | `com.madliar.tuntun` |
| minSdk / targetSdk / compileSdk | 26 / 36 / 37 |
| AGP / Gradle | 9.5.0 / 9.6.0 |
| Kotlin | 2.2.10（AGP 内置 Kotlin，`kotlin.compose` 插件） |
| Compose BOM | 2026.02.01 |
| 目标设备 | Samsung Galaxy S24，One UI（Android 16） |

项目由本机 Android Studio 创建，`local.properties` 已指向本机 SDK。
JDK 使用 Android Studio 自带的 JBR 即可。

## 构建

在项目目录执行（命令行没有 `java` 时先指向 Android Studio 的 JBR）：

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat assembleDebug
```

产物：`app\build\outputs\apk\debug\app-debug.apk`

也可以直接用 Android Studio 打开桌面的 `Tuntun` 文件夹后点 Run。

## 无线调试安装（S24）

手机开启「开发者选项 → 无线调试」后，在电脑上（`adb` 位于 Android SDK 的 `platform-tools`）：

```powershell
adb pair <手机IP>:<配对端口>       # 输入手机屏幕上显示的 6 位配对码
adb connect <手机IP>:<调试端口>
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

之后改代码重新构建，再执行一次 `adb install -r` 即可覆盖安装。

## 目录结构

```
app/src/main/java/com/madliar/tuntun/
├── MainActivity.kt          # 入口 Activity，edge-to-edge + 主题
├── AppConfig.kt             # 后端地址、版本号（地址目前写死在这里）
├── TuntunApp.kt             # 应用外壳：底部导航 + 连接检测状态
├── data/
│   └── ServerProbe.kt       # 连通性探测（GET /manifest.json）
└── ui/
    ├── theme/               # 品牌色、配色方案、字体
    ├── home/HomeScreen.kt   # 首页：品牌头图、服务器卡片、功能预告
    ├── files/FilesScreen.kt # 文件页占位
    └── settings/SettingsScreen.kt
```

## 后端接口备忘（来自 `cl-nas`）

- 登录：`POST /nas/login`，表单 `username` / `password`，成功后 Set-Cookie
  `auth_token=...; Path=/nas/; HttpOnly`，响应 `{code: 0, msg: "ok", data: {next: "/nas/browse"}}`
- 目录列表：`GET /nas/api/list?path=<相对家目录的路径>`
  → `{code, msg, data: {entries: [{type, kind, name, path, size?}], current_path, up_path, username, upload_page}}`
- 其他：`/nas/api/mkdir`、`rename`、`move`、`delete`、`trash`、`search` 等，均为 `{code, msg, data}` 包装
- 文件直链：`/nas/file/<path>`、缩略图 `/nas/thumbnail/<path>`、图片 `/nas/image/<path>`、视频 `/nas/video/<path>`
- 未登录访问 API 返回 401 JSON（`/nas/upload/` 前缀）或 302 到 `/nas/login`

## 下一步候选

1. 登录页 + 持久化 Cookie（后续请求都走 `/nas/api/*`）
2. 文件页：目录浏览、面包屑、图片/文本/视频预览
3. 上传 / 下载、后台传输通知
4. 设置页：服务器地址可配置、退出登录、缓存清理
