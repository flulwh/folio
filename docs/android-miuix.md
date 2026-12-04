# 安卓 UI：Miuix（HyperOS）迁移规范

> 4.11.0 起，安卓端从 `compose-cupertino`（iOS 观感）整体换成 **Miuix**——
> 小米澎湃 OS 的 Compose 组件库，KernelSU / KSU 管理器用的就是这一套。
> 目标不是「换个颜色」，而是**每一个页面、每一个控件都换成 HyperOS 的形态**：
> 折叠大标题、白卡片分组、行内开关 / 箭头、胶囊分段控件、底部弹出面板、底部导航栏。
>
> 这份文档是所有页面改造的唯一依据。改任何页面前先读它。

---

## 1. 依赖与版本

`android/app/build.gradle.kts`：

```kotlin
implementation("top.yukonga.miuix.kmp:miuix:0.5.2")
implementation("androidx.compose.material:material-icons-extended:1.7.8")
```

- **必须锁 0.5.2**。0.6/0.7 依赖 Compose 1.9.3，0.8 以后依赖 Kotlin 2.3 的元数据，
  而本项目的 Kotlin 是 2.2.0、Compose BOM 是 2025.06.01，升级 miuix 必须先升工具链。
- 0.5.x **没有** `SuperBottomSheet`（0.5.2 才有，但那要 Compose 1.9），
  底部面板继续用项目自己的 `FolioSheet`（`ui/Sheet.kt`，已按 HyperOS 形态重写）。

## 2. 基础层（已改好，**不要动**）

| 文件 | 作用 |
|---|---|
| `ui/Theme.kt` | `FolioTheme` → `MiuixTheme`；5 个阅读底色预设映射成 Miuix 语义色板 |
| `ui/UiKit.kt` | 页面骨架与通用件：`FolioPageScaffold`、`FolioGroupCard`、`FolioSectionHeader`、`FolioSegmentedControl`、`FolioSwitchRow`、`FolioSliderRow`、`FolioFilterChip`、`FolioEmptyState`、`FolioNotice`、`FolioCardDivider`、`FolioPaletteSelector`、`FolioTextAction`、`FolioNavIcon` |
| `ui/Sheet.kt` | `FolioSheet`（底部面板宿主），HyperOS 圆角 + 拖拽关闭 |
| `ui/Dimens.kt` | 圆角等布局令牌（卡片 16dp、弹层 20dp） |
| `ui/FolioNav.kt` | 底部导航换成 `NavigationBar` |
| `ui/UiKitLegacy.kt` | **迁移期临时文件**，只为让老 `Section` 语法能编译；全部迁完后删除 |

取色一律走 `MiuixTheme.colorScheme.xxx`，取字号走 `MiuixTheme.textStyles.xxx`。

## 3. 页面形态（HyperOS 设置页的固定骨架）

```
┌ FolioPageScaffold(largeTitle = true)     ← 根页面（书架 / 同步 / 设置）
│  折叠大标题（32sp，滚动时收成小标题）
│  ┌ 内容（LazyColumn，务必带 Modifier.folioScroll()）
│  │  SmallTitle("分组名")                 ← FolioSectionHeader
│  │  Card { 行 / 行 / 行 }                ← FolioGroupCard
│  │     行与行之间：FolioCardDivider()    ← 左侧 16dp 缩进的发丝线
│  └
└ NavigationBar                            ← 底部导航（只在根页面）
```

- **根页面**用 `largeTitle = true`；**二级页**（字体商店、书源、公告、下载、同步详情）
  用默认的紧凑标题，并传 `onBack`。
- 内容滚动容器必须写 `Modifier.folioScroll()`，否则大标题不会折叠。
- 卡片外边距 16dp、圆角 16dp、内边距 0（行自己带 16dp 内边距）；
  一组里最后一行下面**不要**再加分割线。
- 页面底 = `background`（#F7F7F7），卡片 = `surface`（白）。

## 4. Cupertino → Miuix 映射表

| 现在（Cupertino） | 换成（Miuix） |
|---|---|
| `CupertinoScaffold` | `FolioPageScaffold` / Miuix `Scaffold` |
| `CupertinoTopAppBar` | `TopAppBar`（大标题）/ `SmallTopAppBar` |
| `CupertinoText` | `top.yukonga.miuix.kmp.basic.Text`（`style = MiuixTheme.textStyles.body1` 等） |
| `CupertinoIcon` | `Icon(imageVector, contentDescription)` |
| `CupertinoButton` / `filledButtonColors()` | `Button(onClick) { Text(..., color = onPrimary) }` |
| 文字按钮 | `TextButton(text = "...", onClick = ...)` |
| `CupertinoSwitch` | `SuperSwitch(title, checked, onCheckedChange)` 或 `Switch` |
| `CupertinoSlider` | `Slider(progress, onProgressChange, minValue, maxValue)` / `FolioSliderRow` |
| `CupertinoSegmentedControl` | `FolioSegmentedControl` → `TabRowWithContour` |
| `CupertinoActivityIndicator` | `CircularProgressIndicator(progress = null, size = 18.dp)` |
| `CupertinoHorizontalDivider` | `FolioCardDivider()` / `HorizontalDivider` |
| `CupertinoSection` + `SectionItem` | `FolioGroupCard { SuperArrow / SuperSwitch / 自定义行 }` |
| `CupertinoTheme.colorScheme.accent` | `MiuixTheme.colorScheme.primary` |
| `.label` | `onSurface` |
| `.secondaryLabel` / `.tertiaryLabel` | `onSurfaceVariantSummary` / `onSurfaceVariantActions` |
| `.secondarySystemGroupedBackground` | `surface`（卡片） |
| `.systemGroupedBackground` | `background`（页面底） |
| `.systemFill` / `.secondarySystemFill` | `secondaryContainer` |
| `.separator` | `dividerLine` |
| `CupertinoNavigationBar` | `NavigationBar`（已在 `FolioNav.kt` 改好） |
| `CupertinoListSection` / 手写行 | `Card` + `BasicComponent` / `SuperArrow` |

### 行组件的选择

| 用法 | 组件 |
|---|---|
| 「标题 + 说明 + 右侧箭头 → 可点」 | `SuperArrow(title, summary, rightText, onClick)` |
| 「标题 + 说明 + 右侧开关」 | `SuperSwitch(title, summary, checked, onCheckedChange)` |
| 「标题 + 右侧当前值 + 可点、弹选项」 | `SuperDropdown(items, selectedIndex, title, onSelectedIndexChange)` |
| 「标题 + 右侧当前值 + 弹窗选择」 | `SuperSpinner(items, selectedIndex, title, onSelectedIndexChange)` |
| 自定义行（右侧放徽标 / 进度 / 两个按钮） | `BasicComponent(title, summary, leftAction, rightActions, onClick)` |
| 长按菜单 | `ListPopup(show, content = { ListPopupColumn { ... } })` |
| 确认弹窗 | `SuperDialog(show, title, summary, content) { 按钮行 }` |

## 5. 图标

- Miuix 自带图标（`top.yukonga.miuix.kmp.icon.icons.useful.*`）：
  `Back` `ArrowRight` `Search` `Cancel` `Refresh` `Settings` `Order` `Play` `Pause`
  `More` `Delete` `Edit` `Info` `Update` `Share` `Save` `Copy` `Cut` `Paste` `Scan`
  `New` `Move` `Rename` `Restore` `Stick` `Unstick` `Undo` `Redo` `Personal`
  `Remove` `SelectAll` `Confirm` `Like` `Unlike` `Blocklist` `AddSecret` `RemoveSecret`
- 缺的用 Material 图标：`Icons.Outlined.MenuBook`、`Icons.Outlined.BookmarkBorder`、
  `Icons.Outlined.Notifications`、`Icons.Outlined.Add`、`Icons.Outlined.Tune`、
  `Icons.Outlined.List`（自动镜像用 `Icons.AutoMirrored.Outlined.List`）。
- 用法：`Icon(imageVector = MiuixIcons.Useful.Back, contentDescription = "返回")`，
  **必须单独 import 扩展属性**，例如 `import top.yukonga.miuix.kmp.icon.icons.useful.Back`。
- 语义色只允许三种：主题蓝（可点 / 选中）、正文墨色、灰色说明；
  红色只给失败。

## 6. 禁止

- 禁止新增任何 `io.github.alexzhirkevich.cupertino.*` 的引用。
  （`icupertino` 依赖在全部页面迁完后由主程删除，删掉之后编译不过即视为遗留。）
- 禁止 Material3 组件（`androidx.compose.material3.*`）。
- 禁止写死颜色（`Color(0xFF...)`）——除阅读器里必须的遮罩（`ScrimTop` 等已有常量）。
- 禁止改业务逻辑、`SessionStore`、`net/`、`data/`。本轮只换皮。
- 禁止改 `ui/Theme.kt`、`ui/UiKit.kt`、`ui/Sheet.kt`、`ui/Dimens.kt`、`ui/FolioNav.kt`
  ——需要新组件就在自己文件里写私有 Composable，或先找主程加。

## 7. 自检

```bash
cd android
export JAVA_HOME='C:\Users\lwh\AppData\Local\Android\jdk-21.0.12.1+1'
export ANDROID_HOME='/c/Users/lwh/AppData/Local/Android/Sdk'
./gradlew :app:compileDebugKotlin
# 自己负责的文件里不该再有 cupertino：
grep -rn 'cupertino' app/src/main/java/com/folio/reader/ui/<你的文件>
```

编译通过 + 自己的文件零 cupertino 引用，才算改完。
