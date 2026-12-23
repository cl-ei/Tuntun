# cl-nas 后端需求清单（面向 Tuntun Android 客户端）

| 项 | 内容 |
| --- | --- |
| 编写日期 | 2026-12-23 |
| 客户端项目 | `Tuntun`（包名 `com.madliar.tuntun`） |
| 后端项目 | `cl-nas`（FastAPI + nginx，单 worker） |
| 适用版本 | Tuntun v0.2 登录与文件浏览，以及后续 v0.3+ |
| 目标 | 用最少的后端改动，支撑原生 App 登录、浏览、预览、上传下载、回收站和搜索，并保持 Web 端完全兼容 |

> 说明：这份清单是给 `cl-nas` 后端改造用的核对表，不涉及客户端代码。
> 优先级定义：
> - **P0 本次必须**：不改就无法稳定做原生 App 登录和会话管理。
> - **P1 建议同版**：改动很小，但能避免后续再为一个小功能单独发版。
> - **P2 可延后**：不属于 v0.2 阻塞项，等客户端功能真正需要时再做，本次不要顺手改。

---

## 0. 总体原则（改造前先看）

1. **不破坏 Web 端现有行为**
   - `GET /nas/login`、`POST /nas/login`（表单）、`GET /nas/logout`（302）、`/nas/browse`、上传页、回收站页、图片/文本/视频旧页面继续可用。
   - 现有成功响应的字段只允许**新增**，不允许改名或删除。
   - 业务错误继续使用 HTTP 200 + `{code, msg, data}`（如登录失败 `code=400`），不要改成 HTTP 非 200。
2. **未登录只分两种处理**
   - 页面路由：302 到 `/nas/login`，保持浏览器体验。
   - API / 上传 / 媒体资源：返回 HTTP 401 JSON，方便原生客户端稳定识别会话过期。
   - 判断必须使用带斜杠的前缀，避免把 `/nas/uploader` 误判为 `/nas/upload/`。
3. **CDN / 路径约定**
   - 现有 Cookie 的 `Path=/nas/`，因此**所有 App 会用的需要鉴权的接口必须位于 `/nas/` 下**（`/nas/api/*`、`/nas/upload/*`、`/nas/file/*`、`/nas/thumbnail/*`）。
   - **不要新增根路径的 `/api/*` 鉴权接口**：Cookie 不会自动带上，参考现有 `/api/caps` 的问题。
   - JSON 业务接口统一放 `/nas/api/*`；上传分片协议维持 `/nas/upload/*` 不变。
4. **发版策略**
   - 尽量把 P0 和 P1 合并为一次 `cl-nas` 发版，随后客户端再发版。
   - 不引入新依赖、不改 nginx、不改 Dockerfile、不改磁盘数据结构。
   - 业务接口的返回信封（`{code,msg,data}`）保持现状；上传协议与搜索接口的历史格式**不改**，由客户端做适配。

---

## 1. 现有接口盘点（改造前基线）

| 能力 | 方法与路径 | 现状 | 本次是否需要改 |
| --- | --- | --- | --- |
| 公开存活探测 | `GET /manifest.json` | 无需登录，返回 200 | 不改 |
| 登录 | `POST /nas/login` | 表单提交，返回 JSON + `Set-Cookie` | 功能已可用；P1 小幅增强 |
| 登出（Web） | `GET /nas/logout` | 302 到 `/nas/login` | 保留，不改 |
| 会话校验 | 无 | 缺失，只能用 `/nas/api/list` 兜底 | **P0 新增 `/nas/api/me`** |
| 登出（API） | 无 | 缺失 | **P0 新增 `POST /nas/api/logout`** |
| 目录列表 | `GET /nas/api/list` | 返回 entries / current_path / up_path / username / upload_page | P1 每条加 `mtime` |
| 新建文件夹 | `POST /nas/api/mkdir` | `{code,msg,data}` | 不改 |
| 重命名 | `POST /nas/api/rename` | `{code,msg,data}` | 不改 |
| 移动 | `POST /nas/api/move` | 返回 `done / skipped / failed`，不覆盖 | 不改 |
| 删除到回收站 | `POST /nas/api/delete` | 返回 `done / failed` | 不改（撤销接口见 P2） |
| 回收站列表/还原/彻底删除 | `/nas/api/trash`、`/trash/restore`、`/trash/purge` | 已有 | 不改 |
| 搜索 | `GET /nas/api/search` | 裸 `{items,pagination,truncated}`，快照缓存 | v0.2 不改；见 P2 |
| 文件内容/下载 | `GET /nas/file/{path}`、`?dl=1` | 需登录；生产走 nginx X-Accel-Redirect | 只改未登录 401；验证 Range |
| 缩略图 | `GET /nas/thumbnail/{path}` | 需登录，返回 PNG | 只改未登录 401 |
| 图片/视频旧页面 | `/nas/image/{path}`、`/nas/video/{path}` | HTML 页面，原生 App 不使用 | 不改 |
| 上传协议 | `/nas/upload/sync/plan`、`/init`、`/chunk`、`/complete`、`/cancel` | 已完整，支持秒传/分片/续传/冲突副本 | 不改协议；只补未登录与 caps |
| 上传环境/容量 | `GET /api/caps` | 在 `/nas/` 之外，Cookie 带不上 | P1 新增 `/nas/api/caps`，旧路径保留 |
| 页面未登录处理 | `ErrorCatchASGI` + `on_not_login` | 仅 `/nas/upload/` 返回 401；`/nas/api/*`、`/nas/file/*` 等 302 | **P0 按路径分流** |

---

## 2. P0：本次必须完成

### AUTH-01 未登录响应按路径分流（401 JSON vs 302）

- **现状**：`src/main.py` 的 `on_not_login` 只判断 `scope["path"].startswith("/nas/upload/")` 时返回 401 JSON，其余全部 302 到 `/nas/login`。原生客户端跟随 302 后会拿到 200 的 HTML 登录页，无法区分“业务正常返回”和“登录失效”。
- **要求**：未登录时按请求路径返回：

| 请求路径 | 未登录响应 |
| --- | --- |
| `/nas/api/*` | HTTP 401，`application/json` |
| `/nas/upload/*`（注意带斜杠） | HTTP 401，`application/json` |
| `/nas/file/*` | HTTP 401（建议同样 JSON） |
| `/nas/thumbnail/*` | HTTP 401（建议同样 JSON） |
| `/nas/browse`、`/nas/browse/*` | 保持 302 到 `/nas/login` |
| `/nas/image/*`、`/nas/video/*`、`/nas/text_viewer.html`、`/nas/trash`、`/nas/slideshow`、`/nas/uploader` | 保持 302 到 `/nas/login`（`/nas/uploader` 不能被 `/nas/upload/` 误匹配） |
| `/nas/login`、`/manifest.json`、`/nas/statics/*` | 公开，保持现状 |

- **401 响应体建议**（客户端主要判 HTTP 状态码，同时读取 `msg`）：

```json
{ "code": 401, "msg": "登录已失效，请重新登录", "data": {} }
```

- **实现注意**：
  - 前缀判断必须用 `/nas/upload/`、`/nas/api/`、`/nas/file/`、`/nas/thumbnail/`（或等值判断 `/nas/api` 等），不能只用 `/nas/upload`，否则 `/nas/uploader` 会被误伤。
  - 保持 `ErrorCatchASGI` 纯 ASGI 中间件不变，避免影响分片上传和流式下载。
  - 媒体接口也返回 401 而不是 302：图片加载库/视频播放器遇到 401 时客户端才能统一触发重新登录；若返回 200 HTML，播放器会报格式错误而不是会话过期。
- **验收**：
  - 清空 Cookie 后 `GET /nas/api/list?path=` 返回 HTTP 401 + JSON，不允许出现 302 或 200 HTML。
  - 清空 Cookie 后 `GET /nas/api/me`、`POST /nas/api/delete`、`GET /nas/upload/sync/plan` 均返回 401 JSON。
  - 清空 Cookie 后 `GET /nas/browse` 仍是 302 Location `/nas/login`。
  - `GET /nas/uploader` 未登录仍跳登录页，不能被 `/nas/upload/` 规则截成 401 JSON。

---

### AUTH-02 新增会话校验接口 `GET /nas/api/me`

- **现状**：缺失。客户端启动恢复登录态时没有轻量校验接口，只能调用 `/nas/api/list` 间接判断。
- **要求**：需要登录（`Depends(auth.login_required)`），成功返回：

HTTP 200：

```json
{ "code": 0, "msg": "ok", "data": { "username": "supernas" } }
```

建议同时带一个只增不减的协议标记，方便未来 App 判断后端能力：

```json
{ "code": 0, "msg": "ok", "data": { "username": "supernas", "api_version": 1 } }
```

- 未登录由 AUTH-01 统一返回 HTTP 401 JSON，不返回 302。
- 后续如需增加 `features`、服务端版本等字段，只允许追加到 `data`，客户端忽略未知字段。
- **验收**：
  - 带有效 `auth_token` Cookie 请求返回 `username`，且用户名与登录用户一致。
  - 删除服务端 token 文件、请求后返回 401。
  - 仅当 Cookie 的 Path 为 `/nas/` 时能正常携带（与现有登录一致）。

---

### AUTH-03 新增登出接口 `POST /nas/api/logout`

- **现状**：只有 Web 用的 `GET /nas/logout`，返回 302 到 `/nas/login`，并且会删服务端 token。原生客户端可勉强调用，但重定向和 HTML 语义不适合作为 API 客户端契约。
- **要求**：新增 `POST /nas/api/logout`，语义幂等：
  - 不强制要求登录依赖；即使 Cookie 缺失或 token 已失效也返回成功。
  - 读取 `auth_token`，若存在则从服务端存储删除该 token。
  - 无论是否有 token，都返回 HTTP 200：

```json
{ "code": 0, "msg": "ok", "data": {} }
```

  - 同时设置清除 Cookie 的响应头：

```http
Set-Cookie: auth_token=""; Path=/nas/; Max-Age=0; HttpOnly; SameSite=Lax
```

  （生产环境如 Cookie 带 `Secure`，清除时保持一致；`Path` 必须是 `/nas/`，否则浏览器/WebView 可能清不掉。）
  - 保留原有 `GET /nas/logout` 不动，给 Web 页面继续用。
- **验收**：
  - 登录后调用 `POST /nas/api/logout`，再用同一 Cookie 调 `/nas/api/me` 返回 401。
  - 无 Cookie 调用 `POST /nas/api/logout` 仍返回 200 `{code:0}`，不报错。
  - 响应包含清 Cookie 的 `Set-Cookie`，Path 为 `/nas/`。
  - Web 访问 `GET /nas/logout` 行为保持不变。

---

## 3. P1：强烈建议同版完成（改动很小，避免二次发版）

### AUTH-04 登录接口小幅增强（保持兼容）

- **现状**：`POST /nas/login` 已能完成登录，返回 JSON + `Set-Cookie`，可满足 App。当前问题：
  - 只接受 form/multipart，App 需要拼表单；
  - Cookie 没有 `SameSite` 和 `Secure`；
  - 响应 `data` 只有 `{next:"/nas/browse"}`，没有用户名。
- **要求**（全部向后兼容）：
  1. 除现有 form/multipart 外，兼容 `Content-Type: application/json` 的请求体 `{"username":"...","password":"..."}`，方便原生客户端统一使用 JSON。现有表单方式必须继续可用。
  2. 成功响应追加 `username`（只增字段）：

```json
{ "code": 0, "msg": "ok", "data": { "next": "/nas/browse", "username": "supernas" } }
```

  3. 失败保持 HTTP 200 + `{code:400,msg:"用户名或密码错误",data:{}}`，不要改成 HTTP 401，避免 Web 登录页要改。
  4. Cookie 标志建议：
     - `Path=/nas/`（不变）
     - `HttpOnly`（不变）
     - `Max-Age=2592000`（30 天，不变）
     - `SameSite=Lax`（新增）
     - `Secure`（仅 `IS_PROD` 时开启；本地 HTTP 开发环境若强制 Secure 会导致 Cookie 写不进去）
  5. 不要改用户名/密码校验逻辑，不引入新用户体系。
- **验收**：
  - 旧表单登录仍成功，Web 登录页不需要修改即可用。
  - JSON 登录成功并拿到带正确标志的 Cookie。
  - 错误密码返回 HTTP 200 + `code=400`，不泄露“用户不存在/密码错误”的区别。
  - 本地非 prod（`IS_PROD=false`）HTTP 环境下 Cookie 可正常保存，不被 Secure 拦截。

---

### LIST-01 目录列表条目增加 `mtime`

- **现状**：`GET /nas/api/list` 的条目字段只有 `type / kind / name / path / size`（目录无 `size`），没有修改时间。App 无法显示“修改时间”、按时间排序或做最近文件。
- **要求**：
  - 对目录和文件条目都增加 `mtime` 字段，类型为整数，单位 **Unix 纪元毫秒**（与上传协议里 `mtime` 的毫秒约定一致，避免 App 里两套单位）。
  - 其他字段、排序规则（目录优先、名称小写排序）、响应结构完全不变。
  - 单个条目 stat 失败（如并发删除/断链）不应让整个目录返回 500；可跳过该条目或给 `mtime:0`，保持与原行为兼容。
- **示例**：

```json
{
  "type": "file",
  "kind": "image",
  "name": "photo.jpg",
  "path": "photos/photo.jpg",
  "size": 1234567,
  "mtime": 1766400000000
}
```

- **验收**：
  - 文件与目录条目均含 `mtime`，值为 13 位毫秒整数。
  - 旧 Web 页面忽略 `mtime` 后功能不受影响。
  - 新建或上传文件后刷新列表，`mtime` 与实际文件一致。

---

### CAPS-01 新增 `GET /nas/api/caps`（容量/上传环境能力）

- **现状**：上传模块的 `caps` 路由挂在 `/api/caps`（根路径），而登录 Cookie 的 `Path=/nas/`，导致该接口自动带不上 Cookie；Web 上传页本身也已绕开它。
- **要求**：
  - 在 `/nas/api/caps` 提供**需要登录**的容量与环境信息，返回使用标准信封：

```json
{
  "code": 0,
  "msg": "ok",
  "data": {
    "ok": true,
    "reason": "",
    "platform": "linux",
    "linux": true,
    "fallocate": true,
    "mtime_ns": true,
    "case_sensitive": true,
    "name_max": 255,
    "free": 123456789012,
    "total": 987654321098,
    "checked_at": 1766400000.0
  }
}
```

  - 数据字段与现有 `/api/caps` 保持一致，`free` / `total` 单位为字节，`ok/reason` 反映上传环境是否可用。
  - 即使上传环境 `ok=false`，该接口也必须正常返回 200 JSON（让 App 能把不可用原因显示出来），不能返回 503。
  - 现有 `/api/caps`、`/api/ping` 保留不删（兼容旧行为），但 App 只使用 `/nas/api/caps`。
  - 可直接复用上传模块已有的 caps 生成逻辑/缓存，避免重复探测。
- **验收**：
  - 登录后 `GET /nas/api/caps` 返回 200 标准信封，含 free/total 和 ok/reason。
  - 未登录返回 401 JSON。
  - 在非 Linux 或 DATA_ROOT 不可用的环境，接口仍返回 `code:0`，`data.ok=false` 且 `data.reason` 可读，而不是 503。
  - Web 上传页行为不变。

---

### UPLOAD-01 上传协议保持现状，仅确认契约

- **结论**：上传模块已经足够，**本次不要重构上传协议**。
- 保留以下现有协议不变：
  - `POST /nas/upload/sync/plan`（JSON）→ `{upload, skip, need_hash, dups}`
  - `POST /nas/upload/init`（JSON，`mtime` 为毫秒）→ `{uid, chunk_size, total, missing}`
  - `POST /nas/upload/chunk?rel=&uid=&index=&to=`（裸 body 分片）
  - `POST /nas/upload/complete?rel=&uid=&to=` → `{ok, rel, path, dup}`
  - `POST /nas/upload/cancel?rel=&uid=&to=`
  - 错误格式历史遗留为 FastAPI `{detail: ...}`（如 503 的环境错误 `detail` 可能是对象），本次**不统一**，由客户端适配两种错误结构。
  - `mtime` 保持毫秒；冲突策略保持“新文件占原名、旧文件改为 `~N` 副本、不静默覆盖”。
  - 上传接口前缀保持在 `/nas/upload`，位于 Cookie `Path=/nas/` 下，鉴权失败由 AUTH-01 返回 401 JSON（该前缀当前已是 401，确认改造后仍保持）。
- **验收**：
  - 用现有 Web 上传页完成一个小文件上传，行为无变化。
  - 带 Cookie 调用上传接口正常；无 Cookie 返回 401 JSON。
  - 中断后重新 `init` 能拿到已有 `missing` 分片列表（续传未被破坏）。

---

### MEDIA-01 媒体预览与下载：只做鉴权确认与 Range 验证

- **结论**：旧页面 `/nas/image`、`/nas/video`、`/nas/slideshow` 是 HTML，不让 App 依赖；App 直接使用：
  - 图片/文本/视频内容与下载：`GET /nas/file/{path}`（下载带 `?dl=1`）
  - 缩略图：`GET /nas/thumbnail/{path}`
- **要求**：
  - 两个接口未登录时返回 401（AUTH-01），已登录行为不变。
  - 生产环境经 nginx `X-Accel-Redirect` 返回的视频请求必须支持客户端 `Range` 请求，返回 `206 Partial Content` 和 `Content-Range`；下载响应保留原有 `Content-Disposition`（含中文文件名）。
  - 不要求改 `/nas/image`、`/nas/video` 页面逻辑。
- **验收**：
  - 带 Cookie `curl -I`/`Range: bytes=0-1023` 请求一个视频 `/nas/file/...`，返回 206 且长度正确（或至少浏览器/播放器可拖动进度）。
  - 带 `?dl=1` 下载中文名文件，文件名正确。
  - 缩略图接口带 Cookie 返回 PNG；无 Cookie 返回 401。

---

## 4. P2：暂不做，但记录在案（避免以后重复讨论）

> 以下都不是 v0.2 登录和基础文件管理的阻塞项。**本次发版不要顺手实现**，避免扩大改动面。

1. **搜索缓存失效/刷新**
   - 现状：`/nas/api/search` 使用家目录下的 `.cache_search_result` 快照，上传/新建/重命名/删除后不会自动更新，会搜不到新文件或搜到已删除文件。
   - 将来方案：在写操作成功后删除对应用户的快照，或提供 `POST /nas/api/search/refresh`；同时可给搜索结果增加 `mtime`、排序和类型筛选。
2. **删除撤销的回收站 key**
   - 现状：`POST /nas/api/delete` 只返回 `done/failed` 的虚拟路径，不返回 `.@trash/<时间戳>/<原路径>` key，客户端无法做 Snackbar “撤销”。
   - 将来方案：响应追加 `items: [{path, trash_key}]` 或提供批量撤销接口；本次 App 只提供“去回收站查看”。
3. **复制接口**
   - 后端明确砍掉了复制，只有移动/重命名。若 App 需要复制，可新增 `POST /nas/api/copy`（注意大目录耗时，需异步任务或限制）。
4. **目录分页**
   - 巨大目录一次返回全部 entries 可能很大。将来可加可选 `page/page_size`（默认仍返回全部，保证 Web 兼容）和 `pagination` 附加字段。
5. **会话持久化**
   - token 目前在 `/dev/shm/cl_nas_tokens`，NAS/容器重启后全部失效；客户端按 401 处理重新登录即可。若希望重启后仍免登录，再改为持久化目录，并注意 `MAX_TOKENS_PER_USER=5` 的淘汰策略。
6. **最近文件 / 照片流 / 收藏**
   - 需要后端新增聚合接口；依赖 LIST-01 的 `mtime`（搜索快照也需补时间），本次不做。
7. **安全增强**
   - 登录失败限流/延迟、修改密码接口、会话列表/踢设备、审计日志。
8. **回收站缩略图/预览策略**
   - 明确 `.@trash` 下的文件是否允许 `/nas/file`、`/nas/thumbnail` 访问，避免隐私或行为不一致。
9. **错误响应统一**
   - 当前三种格式：`{code,msg,data}`（文件/回收站）、`{detail}`（上传/FastAPI 异常）、裸 `{items,pagination,truncated}`（搜索）。本次不做大改；新接口统一用 `{code,msg,data}` 和 HTTP 状态码即可。

---

## 5. 一次最小发版的改动落点建议

> 目标是只改少量文件，不新增依赖、不改 nginx、不改数据库（目前也没有数据库）。

| 文件 | 涉及需求 | 改动概要 |
| --- | --- | --- |
| `src/main.py` | AUTH-01 | `on_not_login(e, scope)` 按路径前缀返回 401 JSON 或 302；注意 `/nas/uploader` 与 `/nas/upload/` 的区分 |
| `src/routes/browser.py` | AUTH-02、AUTH-03、AUTH-04、LIST-01 | 新增 `GET /nas/api/me`、`POST /nas/api/logout`；登录接口兼容 JSON/追加 username/Cookie 标志；`_list_dir` 条目加 `mtime`（毫秒） |
| `src/upload/main.py` | CAPS-01 | 在 `api_router` 上新增 `/nas/api/caps`（复用现有 caps 数据，保留 `/api/caps` 兼容） |
| 已有路由 | 不变 | `/nas/api/list` 其余字段、mkdir/rename/move/delete、trash、search、/nas/file、/nas/thumbnail、上传协议、nginx 配置全部保持行为不变 |

**建议同版完成的判定**：上述表格全部完成即可作为“后端适配版”一次发版；发版后客户端再实现登录和文件页，不再需要为 P0/P1 单独发第二次后端版本。

---

## 6. 后端验收测试清单

> 用 `curl` / Postman 对生产或测试实例执行；Cookie 用 `-c cookies.txt` 保存，后续 `-b cookies.txt` 携带。`BASE=https://nas.madliar.com:44444`。

### 6.1 鉴权与会话

- [ ] 无 Cookie `GET $BASE/nas/api/list?path=` → HTTP 401 JSON，不是 302/HTML。
- [ ] 无 Cookie `GET $BASE/nas/api/me` → HTTP 401 JSON。
- [ ] 无 Cookie `POST $BASE/nas/api/logout` → HTTP 200 `{code:0}`（幂等），带清 Cookie 响应头。
- [ ] 无 Cookie `GET $BASE/nas/browse` → HTTP 302 到 `/nas/login`。
- [ ] 无 Cookie `GET $BASE/nas/uploader` → HTTP 302 到 `/nas/login`（不能被误判 401）。
- [ ] `POST $BASE/nas/login` 旧表单方式登录成功，`Set-Cookie` 含 `auth_token`、`Path=/nas/`、`HttpOnly`、`Max-Age` 30 天；生产含 `Secure`、`SameSite=Lax`。
- [ ] `POST $BASE/nas/login` JSON body 登录成功（P1）。
- [ ] 错误密码 → HTTP 200，JSON `code=400`，`msg` 为“用户名或密码错误”。
- [ ] 带 Cookie `GET $BASE/nas/api/me` → `code=0`，`data.username` 正确。
- [ ] 带 Cookie `POST $BASE/nas/api/logout` → 再调 `/nas/api/me` → 401。
- [ ] 服务重启后旧 Cookie 调 `/nas/api/me` → 401（按预期需重新登录）。
- [ ] 同一用户登录多于 `MAX_TOKENS_PER_USER` 次后最旧 token 失效 → 客户端收到 401 并重新登录。

### 6.2 文件与元数据

- [ ] 带 Cookie `GET $BASE/nas/api/list?path=` → 200，`code=0`，字段与旧版一致，且每个条目新增 13 位毫秒 `mtime`。
- [ ] 中文/空格文件名在 list、rename、move、delete 中正常。
- [ ] 新建文件夹、重命名、移动（含同名跳过/失败报告）、删除到回收站后，list 与旧 Web 页面行为一致。
- [ ] 回收站列表、还原（目标存在时失败提示）、彻底删除行为不变。
- [ ] 目录越界 `../` 仍被拒绝，403/400 语义不变。

### 6.3 媒体与预览

- [ ] 带 Cookie `GET $BASE/nas/file/<path>?dl=1` 下载成功，中文文件名正确。
- [ ] 带 Cookie 对视频发 `Range: bytes=0-1023` → 生产返回 206 + `Content-Range`。
- [ ] 带 Cookie `GET $BASE/nas/thumbnail/<图片路径>` → 返回 PNG。
- [ ] 无 Cookie 访问 `/nas/file/...`、`/nas/thumbnail/...` → 401（不是 302/HTML）。
- [ ] 旧 `/nas/image/...`、`/nas/video/...` 页面仍可正常打开。

### 6.4 上传

- [ ] 无 Cookie `POST $BASE/nas/upload/sync/plan` → 401 JSON。
- [ ] 带 Cookie 按现有 Web 上传页上传小文件、大文件（> 8MB 分片）、断点续传、取消，全部正常。
- [ ] 同名不同内容再次上传：新文件占原名，旧文件变成 `~N` 副本（`complete.dup` 有值）。
- [ ] 同名同内容/同大小同 mtime 文件在 `plan` 阶段进入 `skip`。
- [ ] `GET $BASE/nas/api/caps` 带 Cookie 返回 200 标准信封，含 `free`/`total`/`ok`/`reason`；无 Cookie 返回 401。
- [ ] 在上传环境不可用（`ok=false`）时 `/nas/api/caps` 仍返回 200 + 可读 reason（不是 503）。

### 6.5 兼容性回归

- [ ] Web 登录页登录、错误提示正常。
- [ ] Web 浏览页目录列表、搜索、新建、重命名、移动、删除、回收站正常。
- [ ] Web 图片查看、视频播放、文本查看页面正常。
- [ ] Web 上传页正常。
- [ ] 现有 `/manifest.json` 仍返回 200，旧客户端首页探测成功。

---

## 7. 客户端（Tuntun）对后端的假设与约束

> 写在这里方便后端改造时核对“客户端会怎么用”。

1. **会话识别**：App 用 HTTP 状态码 401 表示登录失效；HTTP 200 + `code` 非 0 是业务错误（不触发登出，只提示 `msg`）。上传接口和搜索接口的错误/返回格式可能不是 `{code,msg,data}`，由 App 分别解析。
2. **Cookie 管理**：App 保存登录响应里的 `auth_token`，对所有 `/nas/` 下的请求带 Cookie；不保存密码。服务器地址默认 `https://nas.madliar.com:44444`，可修改但切换地址必须重新登录。
3. **启动流程**：读本地 Cookie → `GET /nas/api/me`；401 则去登录页，网络错误则提示离线并允许重试/修改地址；不把网络错误当登录失效清空本地 Cookie。
4. **文件路径**：API 中的 `path` 都是相对用户家目录的虚拟路径（无前导 `/`，根为 `""`）；文件/缩略图 URL 为 `/nas/file/<URL编码后的虚拟路径>`、`/nas/thumbnail/<URL编码后的虚拟路径>`。
5. **上传**：目标目录 `to` 使用当前虚拟目录路径（相对用户家目录）；`mtime` 毫秒；分片失败/退后台后可重新 `init` 续传；上传完成后可能产生 `~N` 副本，需要在 UI 中告知。
6. **下载/预览**：所有媒体请求由同一个带 Cookie 的 HTTP 客户端发出；视频用 `/nas/file` 的 Range 播放；图片列表用 `/nas/thumbnail`，全屏预览用 `/nas/file`。
7. **回收站**：删除后 App 不假设能立即撤销，只提示“已移入回收站”并提供入口；还原冲突依赖后端返回的 `failed` 原因。
8. **响应兼容**：App 忽略响应中未知的新增字段；后端不得删除或改名已有字段。

---

## 8. 结论 / 发版前核对

- 最小阻塞改动（P0）：**AUTH-01、AUTH-02、AUTH-03**，只涉及 `src/main.py` 和 `src/routes/browser.py`。
- 建议同版完成（P1）：**AUTH-04、LIST-01、CAPS-01、MEDIA-01 验证**，几乎都是新增/追加字段，不改已有协议。
- 不要动的部分：上传分片协议、搜索返回结构、回收站接口、旧页面路由、nginx 配置、上传模块解耦结构。
- 验收全部打勾后，再开始改 Tuntun APK。
