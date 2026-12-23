# Tuntun 开发说明（Develop.md）

> 给后续接手的人，以及辅助开发的 AI Agent。
> 动手前先读完本文件，再读 `README.md` 和 `docs/cl-nas-backend-requirements.md`。

## 1. 项目一句话

**Tuntun（囤囤）** 是一个只给自己用的 NAS 原生 Android 客户端，用来替代体验不好的 Web 前端。
后端是同机另一目录下的 `cl-nas`（Python FastAPI + nginx），部署在 NAS 上。

- Android 仓库：`C:\_PRIVATE_ROOT_UN\code\Android\Tuntun`
- GitHub：`https://github.com/cl-ei/Tuntun.git`（分支 `main`）
- 后端工程（本机参考副本）：`C:\Users\Administrator\Desktop\cl-nas`
- 后端线上地址（默认写死在 `AppConfig.kt`）：`https://nas.madliar.com:44444`
- 包名：`com.madliar.tuntun`
- 目标设备：Samsung Galaxy S24（adb 型号 `SM-S9210` / `SM_S9210`，One UI，Android 16）
- 仅自用，不分发

## 2. 当前状态（2026-12-23）

- 客户端版本 `0.1.0`，只是一个能安装运行的壳：
  - Compose + Material 3，暖琥珀主题，跟随系统深浅色
  - 底部三个 tab：首页 / 文件 / 设置
  - 首页「检测连接」调用公开的 `GET /manifest.json`
  - 文件页、设置页为占位
- **当前工作优先级**：先按 `docs/cl-nas-backend-requirements.md` 改造并验收 `cl-nas` 后端；
  后端发版完成后，再回客户端实现登录和文件功能。
- 截至本次提交，`cl-nas` 尚未按需求清单改造，客户端也尚未实现登录。

## 3. 技术栈与环境

| 项 | 值 |
| --- | --- |
| 语言 / UI | Kotlin + Jetpack Compose + Material 3 |
| minSdk / targetSdk / compileSdk | 26 / 36 / 37 |
| AGP / Gradle | 9.5.0 / 9.6.0 |
| Kotlin | 2.2.10（AGP 内置 Kotlin，`kotlin.compose` 插件） |
| Compose BOM | 2026.02.01 |
| JDK | Android Studio 自带 JBR：`C:\Program Files\Android\Android Studio\jbr` |
| Android SDK | `C:\Users\Administrator\AppData\Local\Android\Sdk`（写入 `local.properties`，不入库） |

`local.properties`、`.gradle/`、`.kotlin/`、`build/`、`.idea/` 都已被 `.gitignore` 忽略，换设备时重新生成即可。

### 构建

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat assembleDebug
```

产物：`app\build\outputs\apk\debug\app-debug.apk`

### 无线调试安装（S24）

```powershell
$env:Path += ";$env:LOCALAPPDATA\Android\Sdk\platform-tools"
adb pair <手机IP>:<配对端口>       # 输入手机屏幕上的 6 位配对码（仅首次/重新配对需要）
adb connect <手机IP>:<调试端口>
adb -s <手机IP>:<调试端口> install -r app\build\outputs\apk\debug\app-debug.apk
adb -s <手机IP>:<调试端口> shell am start -n com.madliar.tuntun/.MainActivity
```

> 手机 IP 和端口由「无线调试」页面动态给出；`adb devices -l` 确认在线后再安装。
> 多设备时始终用 `-s <serial>` 指定目标，避免装错设备。

## 4. 后端接口速查（来自 `cl-nas` 当前实现）

> 详细改造需求和验收见 `docs/cl-nas-backend-requirements.md`。以下先记录现状。

- 登录：`POST /nas/login`，表单 `username` / `password`（后端建议后续兼容 JSON）；
  成功返回 `{code:0, msg:"ok", data:{next:"/nas/browse"}}` 并 `Set-Cookie: auth_token=...; Path=/nas/; HttpOnly; Max-Age=30天`
  - 失败是 HTTP 200 + `{code:400, msg:"用户名或密码错误"}`
  - Cookie 的 `Path=/nas/`，所有需要鉴权的接口都必须位于 `/nas/` 下
- 登出：现有 `GET /nas/logout`（302，Web 用）；需求中新增 `POST /nas/api/logout`
- 会话校验：需求中新增 `GET /nas/api/me`
- 目录列表：`GET /nas/api/list?path=<相对家目录的路径>`
  → `{code,msg,data:{entries:[{type,kind,name,path,size?,mtime(待加)}],current_path,up_path,username,upload_page}}`
- 文件操作：`POST /nas/api/mkdir`、`rename`、`move`、`delete`（移入回收站）
- 回收站：`GET /nas/api/trash`、`POST /nas/api/trash/restore`、`POST /nas/api/trash/purge`
- 搜索：`GET /nas/api/search?q=&scope=&page=&page_size=`（返回裸 `{items,pagination,truncated}`，不是标准信封；基于 `.cache_search_result` 快照）
- 媒体：`GET /nas/file/<虚拟路径>`（`?dl=1` 下载）、`GET /nas/thumbnail/<虚拟路径>`；均需登录 Cookie
  - `/nas/image/...`、`/nas/video/...` 是旧 HTML 页面，原生 App 不用
- 上传协议（已完整，不重构）：
  - `POST /nas/upload/sync/plan`、`/nas/upload/init`、`/nas/upload/chunk`、`/nas/upload/complete`、`/nas/upload/cancel`
  - 支持秒传/分片/断点续传；`mtime` 使用毫秒；冲突时新文件占原名，旧文件变 `~N` 副本
  - 错误格式是 FastAPI `{detail}` 而非 `{code,msg,data}`，客户端分别适配
- 上传容量：现有 `GET /api/caps` 在 `/nas/` 外，带不上 Cookie；需求中新增 `/nas/api/caps`

### 后端已知坑 / 注意点

- 未登录时目前仅 `/nas/upload/` 返回 401 JSON，其余 API/媒体会 302 到登录页；需按需求清单改造成 401 JSON（客户端主要靠 HTTP 401 判定会话过期）。
- `/nas/upload/` 前缀判断不能误伤 `/nas/uploader` 页面。
- token 存在 NAS 的 `/dev/shm/cl_nas_tokens`，重启后失效；同用户最多保留 5 个 token，旧设备会被淘汰。客户端遇 401 重新登录即可，不要当崩溃。
- 搜索快照不会自动更新，新增/删除文件后可能搜不到或搜到旧结果（P2，本次不改）。
- 没有复制接口，只有重命名/移动/删除；删除后不返回回收站 key，不能立即“撤销”。
- `GET /nas/api/caps` 上线前不要依赖 `/api/caps`。

## 5. 已定稿的交互方向（客户端实现时遵循）

### 登录与会话

1. 启动：读本地保存的 Cookie → 调 `GET /nas/api/me` 校验 → 有效进入主界面，401 去登录页；网络错误不清本地 Cookie，只提示离线/重试。
2. 登录页：服务器地址（默认预填、可折叠修改）、用户名、密码（可显隐）、loading 防重复提交；只保存 Cookie，不保存明文密码。
3. 错误分类：网络/超时/TLS 一类；`code=400` 用户名或密码错误一类；其他显示后端 `msg`。
4. 全局 401 处理：清本地会话 → 提示“登录已过期，请重新登录” → 登录后尽量回到原目录/预览；上传任务先暂停并保留断点。
5. 退出：二次确认 → 调 `POST /nas/api/logout` → 清本地 Cookie/缓存；即使请求失败也本地退出并提示。
6. 底部 tab 保留 首页 / 文件 / 设置，但**登录后默认落在「文件」**；首页只做状态/快捷入口，不承担核心功能。

### 文件功能

- 根目录 = 当前用户家目录；顶部面包屑可横向滚动、可点任意层级跳转。
- 列表默认，后续可加网格；目录优先；支持下拉刷新、空状态、错误重试。
- 返回优先级：关预览 → 退多选 → 回上级 → 根目录双击退出。
- 长按进入多选；批量操作显示 `done/skipped/failed` 汇总和失败原因。
- 删除 = 移入回收站，确认弹窗；成功后提示并可去回收站（首期不做 Snackbar 撤销）。
- 移动用目录选择器，不允许选自身/子目录；同名不覆盖，后端跳过/失败策略照实显示。
- 预览：图片全屏缩放+同目录滑动；视频原生播放器走 `/nas/file`（依赖 Range）；文本内置查看器；其他文件下载/外部打开。所有媒体请求都带 Cookie。
- 回收站：列表支持还原和彻底删除（彻底删除二次确认、不可恢复）。

### 上传下载

- 上传：当前目录作为目标，系统文件选择器多选；前台服务 + 通知；按后端协议实现 plan → hash(按需) → init → chunk → complete；支持断点续传与取消；跳过和 `~N` 副本要向用户说明。
- 下载：带 Cookie 的 Range 下载，保存到系统下载目录或用户指定位置；通知显示进度。

## 6. 目录结构

```text
app/src/main/java/com/madliar/tuntun/
├── MainActivity.kt          # 入口 Activity，edge-to-edge + 主题
├── AppConfig.kt             # 后端地址、版本号
├── TuntunApp.kt             # 应用外壳：底部导航 + 连接检测状态
├── data/
│   └── ServerProbe.kt       # 连通性探测（GET /manifest.json）
└── ui/
    ├── theme/               # 品牌色、配色方案、字体
    ├── home/HomeScreen.kt   # 首页
    ├── files/FilesScreen.kt # 文件页占位
    └── settings/SettingsScreen.kt
docs/
└── cl-nas-backend-requirements.md  # 后端改造需求与验收清单
```

## 7. 后续路线

1. **先完成后端**：按 `docs/cl-nas-backend-requirements.md` 做 P0（401 分流、`/nas/api/me`、`/nas/api/logout`）和 P1（登录增强、list `mtime`、`/nas/api/caps`、Range 验收），逐条打勾验收。
2. **客户端 v0.2**：登录/退出/会话过期处理 + 文件列表/面包屑/刷新 + 图片/视频/文本预览 + 新建/重命名/移动/删除 + 设置页账号/退出。
3. **客户端 v0.3**：多选批量、回收站、上传/下载与传输中心。
4. **客户端 v0.4**：搜索、排序、网格、缓存、生物识别等。

## 8. 给 AI Agent / 后续开发者的约定

- 先读 `README.md`、本文件、`docs/cl-nas-backend-requirements.md`，再改代码。
- 后端改造和客户端改造分属两个工程：本仓库只放 Android 客户端和后端需求文档；不要去改本机桌面上的 `cl-nas` 副本，除非用户明确要求。
- 如果后端接口实际实现与需求清单不一致，先向用户指出差异，不要自行猜测字段或悄悄兼容错误行为。
- 保持 Kotlin 代码风格与现有文件一致（4 空格缩进、Compose Material 3、中文界面文案与中文注释）。
- 新增依赖前先确认必要；优先使用平台/已有依赖（目前只有 Compose、Activity、Core KTX、Lifecycle）。
- 不提交 `local.properties`、`.idea/`、`.gradle/`、`.kotlin/`、`build/`，不提交任何密码、Cookie、token、真实设备 IP 或私密日志。
- 构建验证用 `.\gradlew.bat assembleDebug`；设备连接方式见上文。
- 提交前用 `git status` 检查变更；除非用户明确要求，不要 `git push`。
