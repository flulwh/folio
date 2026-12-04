# Android 客户端

Folio 的手机端，原生 Kotlin + Jetpack Compose，不套 WebView。

**3.0 起它是一台独立的阅读器**，不再是桌面端的遥控器：书可以只存在于手机上，
断网、关掉电脑也能读；桌面端从「必须先开的东西」降级成「可选的搬运工与云端代理」。
**4.10.0 起改为「书籍下载」**：安卓直接浏览奇书网固定目录、下载公开 TXT 并作为本机书离线阅读，不需要桌面或服务器；不再支持 Legado。

**3.1 再加一层「被管理」**：桌面端能看见这台手机、把书推过来 / 拉回去。
手机仍然没有后台任务，只在 App 打开且连上时才执行指令（见「设备管理」）。

`/api/library`（清单）· `/api/book/:id/download`（整文件，支持 Range）·
`/api/upload/chunk`（4MiB 分块）· `/api/toc` + `/api/chapter`（云端书）·
`/api/comic/:id/pages` + `/api/comic/:id/page`（漫画）。全部走
`X-Folio-Token`，桌面端不开也能用本机书。

## 三类书，两套同步规则

| | 本机文件书 | 桌面云端书（`isCloud`） | 历史书源占位（`isSourceBook`） |
| --- | --- | --- | --- |
| 正文 | 手机私有目录 `books/<id>.txt`（EPUB 为 `<id>.epub`） | 桌面端书源缓存，按章现取 | 不再执行规则或获取正文 |
| 断网 | **能读** | 提示「云端书需要连接桌面端才能阅读」 | 书架与进度保留；明确标为已不支持 |
| 同步 | 整文件双向（手机 ↔ 桌面端） | 不搬正文，只同步清单与进度 | **不参与任何桌面同步** |
| 缓存 | 文件本身是数据，不叫缓存 | 零磁盘缓存，正文只在内存待 3 章 | 不加载目录或章节 |

「没连桌面端」不是错误状态，只是少了搬运能力：书架照常打开、本机文件书和书源书照常显示，
云端书标 `需连接`。书源书从 `sourceId` 识别，桌面云端记录不会携带这个身份。

## 书籍下载（4.10.0）

固定站点 `https://www.qishuxia.com/`，首页与设置均有「书籍下载」入口。
分类取首页导航链接，排行保留分类及周 / 月 / 总分组，下一页仅采用网页提供的链接；不推测章节或分页接口。
详情页公开的 TXT 下载后按详情标题生成安全名称，经 `BookImporter` 规范化 UTF-8、正文哈希去重、原子写入私有文件。
同名不同正文按哈希分别保存；下载记录没有 `sourceId`，是可离线阅读和同步的普通本机书。

请求仅允许同一 HTTPS 主机（含重定向），最多 5 次请求；连接与读超时各 10 秒，总读取预算 60 秒。
目录页最大 2MiB、内存最多缓存 8 页，TXT 原始与 UTF-8 转码后均限 30MiB。
忽略下载响应中不可靠的字符集与文件名，严格 UTF-8 失败回退 GB18030；HTML、空内容和二进制均拒绝导入。
可取消和重试；取消网络读取最多等待当前读超时。网站可能返回 403 或 HTML 验证页面，此时提示失败，不绕过验证、不复制浏览器 Cookie。

旧 `sourceId` 字段保留用于解码和同步隔离；旧书架、进度及磁盘上的书源 JSON 不删除，但没有任何执行引擎或导入入口。

## 本机导入

「导入」走系统 `OpenMultipleDocuments`，可一次选多本（`text/plain`、`text/*`、`application/epub+zip`、`application/octet-stream`），
TXT / Markdown 单本上限 30MB、EPUB 200MB。

- 编码识别：UTF-8（含 BOM）→ UTF-16 → GB18030，都不行按 UTF-8 硬解并保留原文
- 正文落 `books/<id>.txt`，先写 `.part` 再原子改名，中断不留半本书
- **EPUB**：按扩展名或 zip 头 + `application/epub+zip` 识别，原字节落 `books/<id>.epub`，
  `format = "epub"`、`syncState = EXCLUDED`（本机专用，不上传桌面端）；阅读交给 Readium
- **不重复入架**：`contentHash = sha1(UTF-8 正文)`，撞上已有哈希就提示「《书名》已在书架里」
  并滚到那一本；书 id 还与桌面端下发的 id 归并，同一本书两台设备各导一次最后只剩一条

## 本地书同步

协议细节见 [lan-panel.md](lan-panel.md)，这里只说规则：

- **同一本书用 `contentHash`（sha1）判定**，不看文件名，改过名不会变成两本
- **上传** 4MiB 分块（`/api/upload/chunk`），单块 ≤6MiB；`offset` 不连续时服务端回 409
  带权威 `received`，从断点继续；收齐后服务端重算 sha1 再原子落盘
- **下载**走 `Range: bytes=N-` 续传，写 `.part` 后改名
- **两边都有但哈希不同** → 不猜不覆盖，标 `内容不一致` 挂起，等用户在同步状态页选
- **超过 30MB 不同步**（标 `仅本机`）；小于 20MB 的书连上就顺手搬（可关），
  计费流量下按「仅 Wi-Fi」让路

## 进度

与桌面端 `progress.json` 同构，字段名一字不差：

```jsonc
// 本机书
{ "paraIndex": 42, "chapterTitle": "第二章", "percent": 66.0, "updatedAt": 1794587125373 }
// 云端书 / 漫画（漫画的四个位置字段写的都是「话」）
{ "chapter": 417, "chapterIndex": 417, "windowBase": 417, "paraIndex": 42, "percent": 17.6 }
```

合并只有一条规则：**`updatedAt` 新的一方赢，字段浅合并**，不会用空值抹掉对端已有的信息。写入分三层，
任何一层断开都不丢：内存（滚动即刻更新）→ 本地磁盘（600ms 防抖写 `library/progress.json`）→
桌面端（1.5s 节流 POST `/api/progress`，失败进 `pending.json` 下次补写）。未配置桌面端或客户端创建失败
也按「待补写」处理，不抛未捕获异常；本机 EPUB / 漫画可以离线继续阅读。

**漫画按「话」对齐**：`chapter` / `chapterIndex` / `windowBase` / `paraIndex` 都写话序号，
`percent = (话下标 + 页下标 / 本话页数) / 话总数 × 100`（`core/ComicProgress.kt`）。话内页号不进
同步，只落在本机 `books.json` 的 `comicPage` 上 —— 换台设备从话首开始，好过污染两端口径。

## 零缓存

| 内容 | 落盘 | 说明 |
| --- | --- | --- |
| 本机书正文 | ✅ `books/<id>.txt` / `<id>.epub` | 这就是数据本身，不是缓存 |
| 云端文章节 | ❌ | `ChapterMemoryCache` 只留最近 3 章 |
| 固定下载目录 | ❌ | 最多 8 页 HTML 留在内存 |
| 漫画图片 / 封面 | ❌ | Coil 内存缓存（≤堆的 15%），`diskCache(null)` 不写 `cacheDir` |

自证靠读数：设置页「存储」里的**磁盘缓存**直接读 `cacheDir` 的实际大小，必须恒为 0，旁边挂
「零缓存」角标；单测 `ChapterMemoryCacheTest.读四章不产生任何磁盘文件` 断言文件数不变。

## 漫画阅读器

竖向整页流，item 先按屏宽等比占位（`aspectRatio`），图片到位前列表不跳高；双指缩放 / 双击放大交给
[Telephoto](https://github.com/saket/telephoto) 的 `ZoomableAsyncImage`，图片加载与预取由
[Coil](https://github.com/coil-kt/coil) 负责；读到本话 80% 预取下一话；单页失败只影响那一页（占位显示原因 + 重试）。

## EPUB 阅读（4.0.0）

EPUB 由 [Readium](https://github.com/readium/kotlin-toolkit) 渲染，Compose 只提供加载态、失败提示与返回入口：

- `data/EpubLibrary.kt` 负责「落盘文件 → `Publication`」，按书 id 只留一份，离开阅读页时关闭
- `ui/book/EpubHostFragment.kt` 用 `EpubNavigatorFactory` 生成子 Fragment（**在 `super.onCreate` 前设置工厂**，
  否则旋屏恢复时拿不到）；
- `ui/book/EpubReaderScreen.kt` 通过 `FragmentContainerView`（固定 id `epub_container`）把宿主挂进 Compose；
  顶部导航栏位于正文上方，不覆盖 Readium 内容；正文容器按 `PageContentMaxWidth` 居中，
  页边距按容器宽度换算，首次排版读取设置中的字号、行距与页边距
- 阅读位置：本机 `files/library/epub-progress.json` 存 `href` / `progression` / `totalProgression`（精确到章内），
  同时把全书百分比写进 `progress.json` 参与双端同步——桌面端只有百分比、没有 `href`，按比例落位
- 位置写盘：宿主 Fragment 用 `viewLifecycleOwner.lifecycleScope` 订阅 `EpubNavigatorFragment.currentLocator`，
  翻页停止 2 秒后写一次（连续翻页只落最后一处），离开页面 / `onPause` 时立即再写一次；
  scope 跟随宿主销毁，不再用未托管 `CoroutineScope` 兜底

## 连接桌面端

1. 桌面端：设置 → 网络 → 打开「局域网面板」，记下地址（形如 `http://192.168.1.3:7788`）与访问码
2. 手机：设置 → 桌面端连接，填地址与访问码，或点「搜索桌面端」
3. 点「测试连接」，看到「桌面端 2.7.0 · api 2 · 端口 7788 · 12ms」即为通

两者要在同一个 Wi-Fi，Windows 防火墙第一次询问选「允许访问」。搜索是 5 秒 UDP 广播，只在点的
时候发；App 没有前台服务、没有轮询，不读的时候不跑循环。

## 设备管理（3.1）

桌面端设置 →「我的手机」里能看到这台手机，并把书推过来 / 拉回去。手机侧只做三件事：
**报身份、收事件、执行指令**。

### 身份

`installId` 在第一次发设备请求时懒生成（UUID），写进 SharedPreferences，永不变更；
重装即换新，桌面端当作新设备。设备名取 `Build.MODEL`。所有请求统一带五个头：

```
X-Folio-Device: <installId>          X-Folio-Device-Name: <URL 编码的型号>
X-Folio-Platform: android            X-Folio-App-Version: 3.3.0
X-Folio-Api-Version: 2
```

不带头的请求能过鉴权但不建档 —— 旧版客户端与旧版桌面端都不受影响。

### 前台在线通道

App 在前台（`ON_START`）时挂一根 `/api/events` 的 SSE 长连接，退到后台（`ON_STOP`）
立即断开。桌面端一入队就 `publish('command')`，手机收到事件立刻拉队列执行，
不用等下一次手动同步。

**这是红线**：没有 WorkManager、没有前台服务、没有轮询。App 一死连接就没了，
桌面端显示「离线」是真的离线，不会出现「对着锁屏手机发指令、等一个永远不执行的队列」。

掉线 3 秒后重连。桌面端没有设备接口（心跳 404）时整条通道**静默关闭**，
既不改连接状态、也不弹错误 —— 只是设备管理不可用。

### 四条路由

| 方法 | 路径 | 手机什么时候调 |
| --- | --- | --- |
| POST | `/api/device/heartbeat` | 连上时、每次重连前；顺便拿 `pending` 条数 |
| GET | `/api/device/commands` | 收到 `command` 事件、或心跳报有积压 |
| POST | `/api/device/commands/:id/receipt` | 每条执行完（`done` / `failed` + `error`） |
| POST | `/api/device/snapshot` | 连接后 / 对齐结束 / 退出阅读器，60s 节流 |

### 指令与失败原因

四类指令逐条串行执行：`push-book`（Range 下载 + sha1 校验）、`remove-book`、
`pull-book`（4MiB 分块上传）、`refresh-snapshot`（立刻上报一次快照，跳过 60s 节流）。
前三类都复用 3.0 已有的传输代码，指令本身不携带字节；`refresh-snapshot` 没有 hash，
只复用 `SyncEngine.reportSnapshot(force = true)`。

| 回执 `error` | 什么时候出现 |
| --- | --- |
| `insufficient_space` | 剩余空间不够这本书 |
| `too_large` | 超过 30MiB 同步上限 |
| `hash_mismatch` | 下载完 sha1 对不上，已丢弃 |
| `network_interrupted` | 传到一半断了 |
| `user_rejected` | 删唯一副本时用户点了取消 |
| `source_gone` | 桌面端已经没有这份副本 |
| `unsupported` | 手机端版本太旧，不支持这条指令 |

**删唯一副本必须问人**：`remove-book{unique:true}` 会先弹「把《书名》从手机上删掉？」，
红字说明「手机上是唯一副本，手机端会再问你一次。」。点确认才动文件；点取消回执
`user_rejected`，正文一个字节都不改。

过期指令在桌面端清扫，手机领不到；迟到的回执会被 404 拒绝，不会把过期指令「救活」。

### 痕迹同步（3.3.0）

书签 / 划线 / 笔记走 `/api/marks`，与进度分开：一次拉整份，合并后再把差异推回去。
两端 id 不同，按 `kind|chapterNo|paraIndex` 对齐；`updatedAt` 新者胜。

删除不能靠并集判断，所以 `library/marks-sync.json` 保存「上次同步成功」的指纹。
本地有、远端没有、且本地自上次同步后没动过 → 判定为远端删除；反向同理，
由手机把 `remove` 列表显式发给桌面端。没有快照（首次同步）时只做并集，不会误删。

桌面端 `/api/marks` 返回 404（2.8.x 及更早）时整段同步静默跳过，
书架与进度照常，不把「老桌面端」判成同步失败。

## 构建

JDK 17+、Android SDK（`compileSdk 35`、`build-tools 35`）。

```bash
cd android && ./gradlew assembleDebug testDebugUnitTest
```

调试包包名带 `.debug` 后缀，可与正式包共存。正式签名由 `FOLIO_KEYSTORE` / `FOLIO_KEYSTORE_PASSWORD` / `FOLIO_KEY_ALIAS` / `FOLIO_KEY_PASSWORD`
四个环境变量提供，**缺任一变量时 release 构建直接失败**，不再回落到 debug 签名（否则用户装了 debug 包就无法升级，只能卸载重装丢书库）。
keystore 与口令不入库：CI 从仓库 secrets 的 `FOLIO_KEYSTORE_BASE64` 还原到 `$RUNNER_TEMP`，再注入上面四个变量。产物在 `android/app/build/outputs/apk/`。

## 测试

执行 `./gradlew testDebugUnitTest assembleDebug` 验证。测试数量以 Gradle XML 报告为准，避免维护过期的手工统计。
`BookCatalogTest` 覆盖分类、三周期榜单、详情、下一页、字符集误报、HTML 拒绝、同源限制、安全文件名和普通本机导入去重。
`SourceBookIsolationTest` 与 `SourceProgressIsolationTest` 保留历史数据及同步隔离回归，书源执行器相关测试已随功能移除。
其他测试继续覆盖本机导入、阅读进度、局域网同步、漫画、EPUB 和阅读器正文；局域网集成测试缺少环境时会跳过。

## 数据位置

`files/library/` 保存书架真相 `books.json`、进度 `progress.json`、待补写 `pending.json`、每本书的 `sync-state.json`，
旧版遗留的书源清单 `sources.json` 和替换规则 `source-rules.json`；EPUB 的阅读位置单独存 `epub-progress.json`；
本机正文在 `files/books/<id>.txt`（EPUB 为 `<id>.epub`，导入中为 `.txt.part` / `.epub.part`），字体在 `files/fonts/<id>.<ttf|otf>`（清单 `installed.json`，
目录缓存在 `files/library/font-catalog.json`），设置在 `shared_prefs/folio_settings.xml`。
`cacheDir` 下没有 Folio 的文件 —— 这是红线，不是巧合。从 2.5 升上来时 `Migration` 会把老
`library/books.json` 的 `{"books":[...]}` 迁成顶层数组，并删掉 `offline/` 里那批章节副本。

## 字体商店（3.5.2）

目录来自公开仓库 [flulwh/folio-fonts](https://github.com/flulwh/folio-fonts) 的 `catalog.json`，
字体本体是该仓库 Release `v1` 的 assets —— 与桌面端 `electron/font-store.js` 共用同一份清单、同一套 id。

- 先直连目录里的 `file.url`，支持 `Range` 续传；失败且配置了桌面端地址时，回退到局域网
  `GET /api/font/:id/download`（桌面端 2.9.4+，且那台机器要先装过同一款字体）
- 落盘前依次校验：`.part` 长度等于 `file.size`、sha256 等于 `file.sha256`、文件头是 ttf / otf / ttc 的 magic；
  任一项不符就删掉 `.part`，不写清单
- 目录缓存 7 天；缓存过期又连不上 GitHub 时用**安装包自带的快照**（`assets/font-catalog.json`）打开商店，
  联网后「刷新」再换回远端；安装仍需要网络或桌面端
- 已安装与商店两段列表的 LazyColumn key 带 `installed-` / `catalog-` 前缀，
  同一款字体同时出现在两段时不会因重复 key 崩溃
- 选中状态是 `folio_settings.xml` 的 `user_font_id`，为空时用 `font_family`（宋体 / 黑体）；
  删除当前字体会把 `user_font_id` 清空，自动回落
- 正文与排版预览都走 `ui/FontFamilies.kt`：按「路径 + 大小 + mtime」缓存最近 4 款 FontFamily，
  文件被删或解析失败时回落到系统字体

## UI 架构（4.11.0 / Miuix · HyperOS）

界面层统一用 [Miuix](https://github.com/miuix-kotlin-multiplatform/miuix)（小米澎湃 OS 的 Compose 组件库，
KSU / KernelSU 管理器同款）：折叠大标题、白卡片分组、行内箭头/开关/下拉、胶囊分段控件、
底部导航、弹层全部是 Miuix 的 `Super*` / `TabRowWithContour` / `NavigationBar` 组件。
色板仍是纸 / 墨 / 朱（`ui/Theme.kt`），强调色从 iOS 的 systemBlue 换成澎湃蓝 `#3482FF`。

**依赖锁 `top.yukonga.miuix.kmp:miuix:0.5.2`**：0.6/0.7 依赖 Compose 1.9.3、0.8+ 依赖 Kotlin 2.3 元数据，
而本项目是 Kotlin 2.2.0 + Compose BOM 2025.06.01，升级 miuix 必须先升整条工具链。
0.5.x 没有对外开放 `SuperBottomSheet`（底部面板宿主 `ui/Sheet.kt` 自己实现）与
`LocalDialogStates`（所以确认弹窗用 `Dialog` 自绘，不要试图自己托管 Miuix 弹窗宿主）。
完整迁移规范见 `docs/android-miuix.md`。

布局尺寸集中在 `ui/Dimens.kt`（卡片圆角 16dp、弹层 20dp），页面骨架、顶栏、分组卡片、分段控件、
筛选胶囊、开关行、滑杆行、空态与加载态由 `ui/UiKit.kt` 提供。主要触控目标不小于 44dp；
常规页面内容最宽 840dp，书架最宽 1120dp，底部面板 720dp，确认弹窗 360dp，小说与漫画控件列 680dp。

大标题折叠依赖 `Modifier.folioScroll()`（把页面滚动接到顶栏的 `nestedScrollConnection` 上），
滚动容器忘了加它，大标题就只会停在展开态——这是新增页面最容易漏的一处。

页面导航用 [Voyager](https://github.com/adrielcafe/voyager)：`ui/FolioNav.kt` 里一个 `Navigator` + `SlideTransition`，
每个页面是 `Screen` 对象，跨页共享状态放在应用级 `ui/session/SessionStore.kt`，
页面各自的 `ScreenModel` 只表示生命周期锚点。

图片统一走 [Coil](https://github.com/coil-kt/coil)：`data/ComicImage.kt` / `data/CoverImage.kt` 注册 Fetcher，
`FolioApp` 里 `diskCache(null)` + 内存缓存 15%。漫画缩放用 [Telephoto](https://github.com/saket/telephoto)。

| 文件 | 职责 |
| --- | --- |
| `ui/FolioNav.kt` | 导航栈：书架 / 小说 / 漫画 / EPUB / 设置 / 同步 / 字体商店 / 书籍下载 |
| `ui/Dimens.kt` | 页面、卡片、面板、触控与阅读器的统一布局令牌 |
| `ui/UiKit.kt` | 共享页面骨架、顶栏、分组卡片、表单控件与状态组件 |
| `ui/session/SessionStore.kt` | 应用级状态：书架、阅读、同步、落盘、网络 |
| `ui/model/ScreenModels.kt` | 各页面的 Voyager `ScreenModel` |
| `ui/ReaderScreen.kt` | 阅读页：浮动 HUD、点击 / 音量键翻页、滚动与翻页双模式切换 |
| `ui/reader/ReaderPager.kt` | 翻页模式：按章用 `TextMeasurer` 分页，超长段落按行切分，页脚显示页码 |
| `ui/reader/*Sheet.kt` | 目录 / 搜索 / 痕迹 / 排版四套面板 |
| `ui/book/EpubReaderScreen.kt` | EPUB：Compose 外壳 + Readium Fragment |
| `ui/ShelfScreen.kt` | 书架：共享顶栏、横滚胶囊筛选、按宽度自适应的封面墙 |
| `ui/DownloadScreen.kt` | 固定目录、详情、TXT 下载与阅读入口 |
| `ui/NoticeScreen.kt` | 公告中心：加载、空态、错误、已读与刷新 |
| `ui/SettingsScreen.kt` | 设置：六组分组卡片（连接 / 同步 / 排版 / 翻页 / 外观 / 本机），开关 / 滑杆 / 分段 |
| `ui/SyncStatusScreen.kt` | 同步报告：状态卡、逐本账本、等宽诊断 |
| `ui/FontStoreScreen.kt` | 字体商店：已安装列表 + 目录卡片、下载进度、真字形预览 |
| `ui/ComicReaderScreen.kt` | 漫画：深色图片区 + 浮动顶底栏 + 话目录面板 |

阅读方式存在 `folio_settings.xml` 的 `reading_mode`（`scroll` / `paged`），默认滚动。
翻页模式只对「当前章」分页，四十多万段的长篇也不会在打开时整本排版；
分页随字号 / 行距 / 页边距 / 屏幕尺寸变化自动重算。
宽屏（平板 / 横屏）上正文与浮动控件列最宽 `ReaderColumn = 680dp`，多出来的宽度均分到左右；
滚动模式的手势区仍是整屏，翻页模式的分页宽度按收窄后的列宽计算。控件展开时，
正文底部预留对应空间，错误提示与底部动作栏使用同一组阅读器安全边距。

## 已知限制

- **明文 HTTP**：局域网内不加密，访问码是唯一的门，别把端口映射到公网。
- **云端书必须连着桌面端**：想整本离线请用本机导入（云端书不做离线副本）。
- **超过 30MB 的书不同步**，只在本机读；封面取不到时退回首字色块。
- **EPUB 进度按百分比同步**：手机导入的 EPUB 文件不上传，但桌面端已有的 EPUB 可以整包下到手机；
  两端读同一本书时用 `percent` 互相续读（桌面端没有 CFI 就按比例落到最接近的位置）。PDF 仍只在桌面端读。
- **字体下载要能连上 GitHub 或桌面端**：两条都不通时商店能开（缓存目录）但装不了；已装字体不受影响。
