# DSH-Mobile UI MD3 审计与 App-wide 信息架构重构方案

- 仓库：`/root/workspace/DSH-Mobile`
- 审计基线：`main` `7e5d3fc`（只读审计；仅新增本文件，未修改任何源码、未 commit/push）
- 日期：2026-12-17
- 统计口径：除特别注明外，**生产 UI** 指 `app/src/main/java/com/labteto/dshmobile/ui`、`app/src/github/java/com/labteto/dshmobile/ui`、`sharedUi/src/commonMain/kotlin` 下路径含 `/ui/` 的 `.kt` 文件；不含测试、`androidMain`/`iosMain` 平台实现和资源 XML。数字由脚本对基线源码实测；关键结论后附 `文件:行`。
- 阅读材料：`docs/ARCHITECTURE.md`（Theme 章）、`docs/ADAPTIVE.md`、`README.md` 截图/What you can do 章节（第 47–105 行）、`docs/images`（Ink 1080×2340 截图、旧版 498×1080 截图、on-device 与 releases 截图）、主题/组件/屏幕源码、`build.gradle.kts` 与 `sharedUi/build.gradle.kts`、`app/build.gradle.kts`、`gradle/libs.versions.toml`、androidTest/截图测试与 CI。

## 0. 结论摘要

1. **现状是一套成熟、集中管理但完全自研的 Ink/Paper 设计系统，而不是 Material 3 应用。** 生产 UI 共 **318 个 Kotlin 文件 / 80,014 行**（App main UI 144/37,966；App github UI 13/4,821；sharedUi commonMain UI 161/37,227）。主题层集中了 **70 个 DsColors 语义颜色角色、32 个 DsType 文本样式、23 个 DsShapes 形状常量（含别名）、9 个 DsSizes 尺寸、11 个 DsSpacing 间距**；生产源码里以 `DsTheme.colors` 引用 **569 处/151 文件**、`DsType.` **1,039 处/137 文件**、`DsSpacing.` **1,067 处/117 文件**、`DsShapes.` **358 处/111 文件**。
2. **颜色纪律很好，但角色体系不是 MD3。** 生产代码的原始 `Color(0x…)` 共 **200 个**，全部集中在 3 个主题文件（`Color.kt` 132、`Appearance.kt` 56、`Theme.kt` 12；另 8 个在测试）。没有动态取色/Material Color Utilities/HCT tonal palette；`ColorScheme` 只映射了 29 个参数，至少 7 个 M3 角色（`onTertiary`、`tertiaryContainer`、`onTertiaryContainer`、`inversePrimary`、`surfaceTint`、`surfaceBright`、`surfaceDim`）未设置而回落到基线默认值。
3. **Typography/Shape/Motion 是自研比例尺。** Geist 4 个字重 + Geist Mono 3 个字重（7 个 TTF，Android 与 iOS 各有字节一致副本）；`DsTypography` 只填了 15 个 M3 typography 角色中的 12 个（缺 `displaySmall`、`headlineLarge`、`headlineSmall`）；`DsMaterialShapes` 为非标准映射（extraSmall 6dp / small 14dp / medium 12dp / large 20dp / extraLarge 24dp）。
4. **Material 3 混用比例低且碎片化。** 各屏从未使用 `MaterialTheme.colorScheme` 或 `MaterialTheme.typography`（生产 UI 中均为 0 处）；M3 导入以 `Text`(132 文件)、`Icon`(81)、`Surface`(41) 为主；没有使用 M3 `Button`、`Card`、`FilterChip`、`SegmentedButton`、`TopAppBar`、`NavigationRail/NavigationBar`、`ListItem`、`Snackbar`、`TabRow`、`FloatingActionButton`。只有 `ModalNavigationDrawer`+`ModalDrawerSheet`（各 1 处）、`ModalBottomSheet`（1 处，封装在 `DsBottomSheet`）、`DropdownMenu`（生产 2 处，1 处在 DsMenu 封装内）、M3 `Switch`（2 个调用点，与自研 `DsSwitch` 并存）、M3 `TextButton`（3 处）等零星使用。
5. **导航是手写状态路由，未使用 Navigation Compose。** 依赖里声明了 `androidx.navigation:navigation-compose`（`libs.versions.toml:93`、`app/build.gradle.kts:225`），但代码中没有 `NavHost`/`navController`（0 处）。根路由只有 `Connect/Main/Settings/Pair` 四个（`sharedUi/src/commonMain/kotlin/com/labteto/dshmobile/ui/RootRoute.kt:6-26`），其余页面靠 `rememberSaveable` 布尔/枚举状态和全局 overlay host 叠出。
6. **响应式是亮点也是例外。** `ShellPlan` 使用 Material 的 WindowSizeClass（compact/medium/expanded）与 WindowManager 折叠/铰链几何，支持列表停靠、三栏、桌面态上下分屏和可拖动 pane（`docs/ADAPTIVE.md`、`sharedUi/.../adaptive/ShellPlan.kt`），并有 `ShellPlanTest`/`AdaptiveShellTest`/`WindowFoldTest`。但它不是 MD3 自适应组件（没有 NavigationRail、List-detail pane scaffold、M3 Scaffold/insets 体系）。
7. **最大的产品问题是信息架构，而不是像素。** 设置页 `SettingsScreen.kt` 单文件 1,227 行，最多同时出现 **14 个分组块（12 个 `SettingsCard` + 内置运行时卡 + Termux 卡）**，单页长滚动、无搜索；语言/余额、外观、聊天、连接、通知、后台连接、模型、Harness 设置、内置运行时/Termux、Add-ons、Plugins、数据、更新、支持、关于混排。抽屉 More 菜单最多 10 项，并同时出现两种 “Projects”；归档同时存在于抽屉筛选 chip 与设置页顶部 tab；自动连接/自动启动设置分散在 Connect、Settings、Runtime 控制页三处；Models、Plugins/Add-ons、Runtime、Updates 均有多个入口且命名不统一。详见第 3 节。
8. **测试基础不错但没有视觉回归。** 共 **2,660 个 `@Test`**（androidTest 42 文件/267 个，sharedUi commonTest 88/946，sharedUi androidUnitTest 5/15，app test 94/911，testGithub 47/509，testPlay 2/12）。CI 只在 Android 编译 androidTest（`compileGithubDebugAndroidTestKotlin`），不跑 connected tests；像素/截图相关测试是“抓出 PNG 到设备文件”供人工 adb pull（`SheetScreenshotTest`、`UsageCardTest`、`CompactWorkspaceSectionTest`、`DrawerTitleRowTest` 等），没有基准图 diff；iOS 在 CI 跑模拟器场景并只检查截图文件存在（`.github/workflows/ci.yml` 286–359 行）。

## 1. 当前风格概括：Ink / Paper 自研设计系统

### 1.1 规模与 token 使用实测

| 项 | 实测 | 证据 |
|---|---:|---|
| 生产 UI 文件/行数 | 318 / 80,014 | app main UI 144/37,966；app github UI 13/4,821；sharedUi commonMain UI 161/37,227 |
| 主题目录 | 13 个 `.kt`（含测试与平台 Type） | `sharedUi/src/commonMain/.../ui/theme/` + `androidMain/Type.android.kt` + `iosMain/Type.ios.kt` |
| `DsColors` 字段 | 70 | `Theme.kt:20-96` |
| `DsType` 样式 | 32 | `Type.kt:41-125` |
| `DsShapes` 常量（含别名） | 23 | `Shape.kt:54-104` |
| `DsSizes` / `DsSpacing` | 9 / 11 | `Shape.kt:112-139` / `Spacing.kt:9-42` |
| 原始 `Color(0x…)` | 生产 200；测试 8 | `Color.kt` 132、`Appearance.kt` 56、`Theme.kt` 12；`CaptionContrastTest` 4、`SheetScreenshotTest` 4 |
| 直接读 `Ds.` 原始色板 | 121 处 / 4 文件（主题外 8 处） | `Color.kt` 102、`Theme.kt` 11、`ContextMeter.kt` 6、`DetailsPanel.kt` 2 |
| 生产 UI token 引用 | `DsTheme.colors` 569/151 文件；`DsType.` 1,039/137；`DsSpacing.` 1,067/117；`DsShapes.` 358/111；`DsAnimations.` 224/56；`DsSizes.` 35/16 | 源码统计 |
| 硬编码尺寸 | `.dp` 1,489 处；`.sp` 10 处（其中 6 处在 Markdown/CodeBlocks/BinaryViews，主题 Type.kt 4 处） | 生产 UI 源码统计 |
| 字体资源 | 7 个 TTF（Geist regular/medium/semibold/bold；Geist Mono regular/medium/semibold） | `sharedUi/src/androidMain/res/font/` 与 `sharedUi/src/commonMain/composeResources/font/` 各一份；`SharedResourcesTest` 162–173 行逐字节校验 |
| 字符串资源 | App 1,569 key / 34 个 `strings*.xml` × 11 locale；sharedUi 667 key × 11 locale；合计 2,236 key | 见 3.7 |
| 测试 | `@Test` 总计 2,660 | 见 2.11 |

### 1.2 颜色系统（Ink 深色 / Paper 浅色）

- **原始色板**：`Color.kt:24-158` 定义 `Ds` 对象：Ink 21 级中性色（冷绿黑，`#FFFFFF`→`#050506`）、Paper 31 级暖纸色（`#FFFFFF`→`#1B1A17`）、保留的 Bluish 旧别名 19 个、Deepseek 品牌蓝 10 个、Green/Red/Amber 语义族、两套语法高亮色与 ContextMeter 三色。全部是手工十六进制值。
- **语义角色**：`DsDark`/`DsLight`（`Color.kt:163-311`）各定义一套别名（bgBase/bgLayer1-3、borderL1-3、brandPrimary/onBrandPrimary、label*、accent*、error*/success*/warn*、userBubble、composerCard、sidebar、codeBlock*、syntax* 等），`Theme.kt:98-174` 映射成 70 字段的 `DsColors`。深色画布 `#0B0C0F`、浅色画布 `#F7F6F2`（`Color.kt:167/240`）。
- **强调色**：`AccentPalette` 7 个预设（Ink/Violet/Teal/Green/Amber/Rose/Mono，含各自 dark/light fill/hover/soft/on 共 8 色）+ 任意自定义色（`Appearance.kt:77-159`）；自定义色由 `AccentDerivation.kt:92-128` 用 HSL 明度搜索求解，保证 on-accent 对比度 ≥4.5、accent 对画布与 soft tint ≥3.0（`AccentDerivation.kt:21-25`），不是 Material 的 HCT 色调板。
- **AMOLED**：`amoled()` 只改 9 个画布/容器 rung（`Theme.kt:208-218`）。
- **输出到 M3**：`materialLightScheme`/`materialDarkScheme`（`Theme.kt:240-302`）在 `DshTheme` 里传给 `MaterialTheme(colorScheme = scheme)`。`DsTheme.colors`/`LocalDsColors` 才是全屏实际读取的调色板（569 处）；`MaterialTheme.colorScheme` 在生产 UI 中 0 次读取。

### 1.3 字体与排版

- **字体**：Geist 4 个 UI 字重 + Geist Mono 3 个字重；Android 作为 `R.font.*` 加载（`sharedUi/src/androidMain/.../theme/Type.android.kt:10-21`），iOS 从 Compose Resources 读 TTF 交给 Skia（`Type.ios.kt:27-38`）。字体只含拉丁子集，其余 10 种语言落到平台 Noto fallback（`ARCHITECTURE.md` Theme 段；`Type.kt:30-40`）。Android 打开 `includeFontPadding = true`。
- **字阶**：32 个具名样式（`Type.kt:41-125`）：display24(30/40, -1.05sp)、hero26(26/36)、large20(20/29)、title17(17/26)、label12、base16、body15、std14、rowTitle(15/23)、small13、xsmall12、caption11、button(14/20)、buttonLarge、tabText、dockTitle、statsText/mono13/mono12、Markdown mdH1-H4/mdBody/mdSmall/mdCode、bubbleText。行高普遍 ≥1.5× 字号以容纳 Thai/Arabic/CJK fallback（`Type.kt:30-39`）。
- **M3 映射**：`DsTypography`（`Type.kt:128-141`）只覆盖 12 个 M3 角色：displayLarge/Medium、headlineMedium、titleLarge/Medium/Small、bodyLarge/Medium/Small、labelLarge/Medium/Small；**缺 displaySmall、headlineLarge、headlineSmall**。各屏直接用 `DsType.*` 并显式传 `style`/`color`，生产 UI 中 `MaterialTheme.typography` 0 处、`LocalTextStyle`/`provideTextStyle` 0 处。

### 1.4 形状、间距、尺寸与动效

- **DsShapes（`Shape.kt:54-104`）**：一套“四类角色”手写半径：容器（卡片/审批卡 18dp、composer 20dp、sheet 顶部 28dp、dialog 24dp、menu/toast 14dp、code 12dp）；交互控件统一 12dp（`control`，含旧别名 buttonCapsule/buttonSmall）；大按钮 14dp；气泡 18dp 带一侧 6dp 尖角；tag 6dp / pill 999dp；行选中 12dp。`DsMaterialShapes`（`Shape.kt:141-147`）把 M3 五个 shape 槽映射为 extraSmall=6dp(chip)、small=14dp(menu)、medium=12dp(code)、large=20dp(composer)、extraLarge=24dp(dialog) —— 与 M3 标准的 4/8/12/16/28dp 级别不一致。
- **DsSizes（`Shape.kt:112-139`）**：touchTarget 48dp、field 48dp、button 44dp、buttonLarge 52dp、buttonCompact 36dp、chip 36dp、chipCompact 28dp、tag 24dp、topBar 52dp。
- **DsSpacing（`Spacing.kt`）**：4/6/8/8/12/12/16/20/24/32/48dp，全量 token 使用 1,067 处；但生产 UI 仍有 1,489 处硬编码 `.dp`。
- **DsAnimations（`Animation.kt:39-221`）**：自研曲线 `inkStandard cubic-bezier(.2,.8,.2,1)`、`inkDecelerate (.2,.9,.15,1)`、`inkOvershoot (.3,1.5,.5,1)`；按压缩放 0.97（200ms/Spring）、列表重排 spring、progress spring、screenEnter/Exit（fade+slide+scale）、push/page/pop/card/dock/chrome/tray/sheet 过渡；屏幕切换 `AnimatedContent` 使用 `screenEnter togetherWith screenExit`（`AppRoot.kt:171-175`）。
- **触感**：`DsHaptics` 词表（tap/toggle/selection/confirm/reject/attention/longPress/tick），由 `LocalHapticsEnabled`/`LocalHapticStrength` 控制，Android 实现见 `app/src/main/java/.../ui/components/AndroidHaptics.kt`、`HapticEngine.kt`；`HapticPlannerTest` 覆盖。

### 1.5 自研组件盘点（`sharedUi/src/commonMain/.../ui/components/`）

| 能力 | 自研实现 | 关键行为/尺寸 |
|---|---|---|
| Button | `DsButton.kt` | 6 变体（Primary/Info/Attention/Ghost/Outline/Danger）、3 尺寸（44/36/52dp 视觉，`height()` 固定）、按压 0.97 缩放 + 触感、自绘 hover/disabled、`rememberFocusBorder`；无 M3 Button |
| 图标按钮 | `DsIconButton.kt` | 48dp 触摸，bare 圆形按压或 bordered 48dp 12dp 圆角；hover tooltip（Pointer.kt）；`DsIconMenu.kt` 下拉菜单 |
| Card | `DsCard.kt` | 18dp 圆角、bgLayer1 填充、1dp borderL2、按压填充用 `active` 色、无阴影/tonal elevation |
| Chip/Pill | `DsFilterChip.kt`、`DsPill.kt` | FilterChip 视觉 36dp/48dp 命中、全圆、选中用 brandPrimary、Role.Tab；DsPill 24dp tag 6dp 圆角 / 36dp 可点 pill |
| Segmented | `DsSegmented.kt` | 12dp 轨道、滑动 thumb、spring 520/0.85、高度 36/40/44dp、可选横向滚动 + edge fade；Role.Tab/RadioButton |
| 搜索框/输入框 | `DsSearchField.kt`（BasicTextField 48dp 圆角 12）、`DsScaffold.kt` 的 `DsTextField`（OutlinedTextField + 自定义颜色）、`connect/InkField.kt` | 三套输入实现；无统一 error/supporting text 规则 |
| BottomSheet | `DsBottomSheet.kt` | 包 M3 `ModalBottomSheet`，28dp 顶角、`skipPartiallyExpanded=true`、去默认 dragHandle、自绘 4dp grabber/标题关闭按钮、`LocalDsSheetHide` 动画关闭、内容窗 insets=systemBars(横+底)∪ime |
| Dialog/Toast | `Overlays.kt`、`DsWindow.kt`、`DsFullScreenPage.kt` | 自研 `DsDialog`（DsWindow 全屏窗口、24dp 圆角、bgLayer2、1dp border、8dp shadow、max 520dp/88% 高、底部 actions 固定）；顶部居中 `DsToastHost`（6dp shadow、3s）；`WindowRulesTest` 禁止直接 Compose `Dialog`/`AlertDialog`/`Popup`/`ModalBottomSheet` |
| 顶部栏 | `DsScaffold.kt` 的 `DsTopBar`（56dp、17sp 标题） | 仅简单页面使用；Chat 顶栏与 Settings 头部均手写 |
| 列表行 | `DsRowItem`（56dp min、leading/trailing/chevron） | 但各屏仍有大量手写 Row + `Modifier.clickable`（生产 90 处 clickable、67 处带 role） |
| Switch | `ToggleRow.kt` 的 `DsSwitch` + `ToggleRow` | 50×30dp 轨道/24dp 活塞、overshoot 弹簧；整行 56dp 可点，Role.Switch；M3 Switch 另有 2 个调用点 |
| 进度 | `DsScaffold.kt:230-262` `DsProgress`（3dp 自绘） | 另混用 M3 `LinearProgressIndicator` 7 个调用点、`CircularProgressIndicator` 14 个调用点、自绘 PullToRefresh 指示器、Splash 自定义 3dp 滑动条 |
| 下拉刷新 | `PullToRefresh.kt` | 复用 M3 `pullToRefresh` 手势/nested-scroll，自绘 Ink 环/对勾指示器，placement offset 避免重组 |
| 交互接管面板 | `InteractionPanels.kt`、`QuestionComposer.kt` | 审批/计划评审/问题卡自研，含 warn 暖色、滚动上限、按钮始终可见 |
| 内容组件 | `Markdown.kt`（868 行）、`CodeBlocks.kt`、`ToolCards.kt`、`ChatToolCards.kt`、`ThinkingPanel.kt`、`ContextMeter.kt`、`OutputViewer.kt`、`Hold.kt`、`HoldCopy.kt`、`Overlays.kt` 的 `DsMenu`/`HoverTooltip`、`EmptyHero.kt`、`StateDot.kt`、`Shimmer.kt`、`MascotMark.kt` 等 | 聊天、工具卡、Markdown 是自研渲染；图标在 commonMain 不能依赖 androidx material-icons（0 导入），改由 `DsIcons.kt`（1,538 行）与 `FeatherIcons.kt` 拷贝矢量路径；App 模块另有 136 处 `androidx.compose.material.icons` 导入 |

### 1.6 Material 3 混用实测

- **构建依赖**：App 用 Compose BOM `2026.05.01`（androidx Compose 1.11.2 / Material3 1.4.0）、`androidx.compose.material3`、`material-icons-extended`、`navigation-compose`（未使用）、`window`/`window-core`（`gradle/libs.versions.toml:13-16,61-68,78-151`；`app/build.gradle.kts:203-239`）。`:sharedUi` 用 Compose Multiplatform `1.11.1` + `cmp.material3` `1.9.0`（映射到 androidx Material3 1.4.0），`androidx-window-core-multiplatform 1.5.0`（`sharedUi/build.gradle.kts:78-99`，`libs.versions.toml:149-151`）。
- **M3 import 统计（生产源码，按类）**：`Text` 132 文件、`Icon` 81、`Surface` 41、`CircularProgressIndicator` 12、`HorizontalDivider` 11、`TextField` 11、`LinearProgressIndicator` 5、`minimumInteractiveComponentSize` 5、`pulltorefresh.*` 4、`TextFieldDefaults` 4、`Checkbox` 3 文件、`OutlinedTextField` 3、`OutlinedTextFieldDefaults` 3、`RadioButton` 3、`RadioButtonDefaults` 3、`Switch` 3 文件（2 调用点）、`TextButton` 3、`ExperimentalMaterial3Api` 3、`DrawerValue`/`rememberDrawerState`/`Slider` 各 1（另有 `DropdownMenu`/`DropdownMenuItem`/`ModalDrawerSheet`/`ModalNavigationDrawer`/`ModalBottomSheet`/`PlainTooltip`/`TooltipBox` 各 1，均为完全限定或内部封装）、`Shapes`/`MaterialTheme`/`darkColorScheme`/`lightColorScheme`/`Typography` 仅 `theme/` 1 文件。
- **调用点实测（生产源码）**：M3 `Surface` 72 处/44 文件、`TextField` 19 处/12 文件、`CircularProgressIndicator` 14/12、`HorizontalDivider` 13/11、`LinearProgressIndicator` 7/7、`RadioButton` 5/4、`OutlinedTextField` 4/3、`TextButton` 3/3、`Checkbox` 3/3、`Switch` 2/2、`ModalBottomSheet` 1（DsBottomSheet 内）、`ModalNavigationDrawer` 1（AdaptiveShell 内）、`DropdownMenu` 2（Overlays/DsMenu 与 TerminalPanel）、`PlainTooltip`/`TooltipBox` 1（Pointer.kt）、`OutlinedCard` 1（`ChatNodeItem.kt:311` 完全限定名）。
- **未使用的 M3 组件**：`Button`/`OutlinedButton`/`FilledTonalButton`/`ElevatedButton`、`Card`/`ElevatedCard`（仅 1 个 OutlinedCard）、`FilterChip`/`AssistChip`/`InputChip`/`SuggestionChip`、`SegmentedButton`、`NavigationDrawerItem`、`NavigationRail`、`NavigationBar`、`TopAppBar`/`CenterAlignedTopAppBar`、`ListItem`、`Snackbar`/`SnackbarHost`、`TabRow`/`PrimaryTabRow`、`FloatingActionButton`、`Badge`、`AlertDialog`/`BasicAlertDialog`、`PullToRefreshBox`（只有底层 modifier）、`ExposedDropdownMenuBox`。
- **主题桥接**：`DshTheme`（`Theme.kt:329-364`）同时提供 `LocalDsColors`、`LocalThemeCustomization`、`LocalHaptics*`、`LocalHapticPlatform`、按 `FontSizeOption.scale` 放大的 `LocalDensity`，并写入 `MaterialTheme(colorScheme, typography=DsTypography, shapes=DsMaterialShapes)`。`AppRoot.kt:132-138` 还把 `LocalIndication` 替换为自研 `rememberAppIndication(accent)`（FocusRing.kt，2dp 焦点环 + 自绘按压/悬停填充），但注释明确 M3 `Surface(onClick)` 控件不会读取它而走 Material ripple（`FocusRing.kt:33-39`）。

### 1.7 导航、响应式与状态保持概况

- **根路由**：`RootRoute { Connect, Main, Settings, Pair }`（`RootRoute.kt:6`）；`rootRouteOf` 优先级 `showSettings > showPair > CONNECTED > RECONNECTING(hasConnected) > Connect`（`RootRoute.kt:20-26`）；Android `AppRoot.kt:150-191` 用 `AnimatedContent` + `FormPane` 包裹 Settings/Pair/Connect。
- **状态路由**：Settings/Models/HarnessSettings/UiAddons/PluginManager/Archived 等均为 composable 内的 `rememberSaveable`/`remember` 状态；`ModelsScreenHost` 挂在 AppRoot 最外层（`AppRoot.kt:215`），BuiltIn runtime/desktop overlay 由 `BuiltInOverlays` 全局挂载（`app/src/github/.../distribution/BuiltInOverlays.kt:14-20`），更新弹窗由 `UpdatesHost` 包裹整个 UI（`AppRoot.kt:165`）。
- **自适应**：`ShellPlan`（`sharedUi/.../adaptive/ShellPlan.kt:26-284`）决定 Compact（modal drawer）/ListDocked（列表 300–360dp 可调）/ThreePane（+ Details 340dp），分行 Tabletop 上下分区；`AdaptiveShell`（同目录 342 行）用 `movableContentOf` 保持面板状态，`MainScreen.kt:168-393` 接线；`docs/ADAPTIVE.md` 记录键盘快捷键、ChromeOS 窗口、折叠态与测试方式。
- **Insets/IME**：主工程 common UI 中 `safeDrawing` 仅 6 处/2 文件、`imePadding` 1 处、`navigationBarsPadding` 2 处、`statusBarsPadding` 2 处；系统栏/键盘主要由 `DsFullScreen.kt`（androidMain，`windowInsetsPadding`）、`DsBottomSheet` 的 `contentWindowInsets`、各页 `safeDrawingPadding` 和 `FormPane` 处理。
- **测试线索**：`README.md:47-100` 截图与功能说明；`docs/images/ink/*.png` 1080×2340、`docs/images/light.png`/`dark.png` 498×1080；`docs/ADAPTIVE.md` 列出 AVD 验证步骤；`SheetScreenshotTest`/`UsageCardTest` 写 PNG 到 `filesDir`/`getExternalFilesDir` 供人工检查。

## 2. 与标准 Material Design 3 的差距

### 2.1 颜色（M3 tonal roles / dynamic color）

- **不是 M3 角色模型**：`DsColors` 是 70 个扁平语义色（`bgLayer1-3`、`borderL1-3`、`labelPrimary/Secondary/Tertiary/Caption`、`hover/active`、`userBubble`、`composerCard`、`sidebar`、`codeBlockBg` 等），不是 M3 的 `primary/onPrimary/primaryContainer/... / surfaceContainer* / outline* / inverse*` tonal 体系；`ColorScheme` 只是导出映射，且只设置了 29 个参数（`Theme.kt:240-302`）。未映射的 `onTertiary`、`tertiaryContainer`、`onTertiaryContainer`、`inversePrimary`、`surfaceTint`、`surfaceBright`、`surfaceDim` 继承 `lightColorScheme`/`darkColorScheme` 默认基线值，任何读这些角色的 M3 组件会出现未主题化颜色。
- **角色语义与 M3 冲突**：`primary = accent`（蓝），但主按钮 `DsButton` 的 Primary 用 `brandPrimary`（深色为白、浅色为近黑）与 `onBrandPrimary`（`DsButton.kt:79-86`），并非 M3 `primary` 填充；`secondary = labelSecondary`、`onSecondary = bgBase`、`tertiary = warn`，属于借用而非色调角色。成功/警告色没有 M3 对应角色（M3 仅 error 有 container 语义），仍靠扩展 token，缺少 tonal container/on-container 对。
- **无 tonal palette / HCT**：自定义色用 HSL 明度搜索（`AccentDerivation.kt:92-128`），只改 accent 相关角色（`withAccent` 仅更新 accent/accentHover/accentTertiary/onAccent/accentBorder/buttonInfoFill/buttonInfoHover/sidebarNavAccent/citation，`Theme.kt:183-200`），其余语义色不随之生成，达不到 M3 由 seed 生成整套 tonal roles 的可预测对比与层级。
- **无动态取色（Material You）**：生产代码没有 `dynamicLightColorScheme`/`dynamicDarkColorScheme`/`material-color-utilities`（0 处），无法跟随 Android 12+ 壁纸/系统主题；也没有 M3 对比度等级（standard/medium/high）或 `surfaceTint` 色调叠加。
- **表面层级用固定背景 + 1dp 边框表达**（`bgBase/bgLayer1/2/3` + `borderL1/2/3`），与 M3 用 `surfaceContainerLowest..Highest`/tonal elevation 区分容器的方式不同；阴影仅 13 处 `shadowElevation`、1 处 `tonalElevation`。
- **暗色/AMOLED**：AMOLED 只覆盖 9 个颜色（`Theme.kt:208-218`），未走 M3 暗色 tonal 规则；缺少 M3 `surfaceDim/surfaceBright` 等暗色层次。
- **迁移利好**：原始色值集中，生产 UI 无散落 `Color(0x…)`，可先在主题层建立完整 M3 ColorScheme 并把 `DsColors` 做别名桥接；但仅映射颜色不能自动获得 tonal 层次，需要同步替换组件和 Surface 用法。

### 2.2 Typography

- **比例尺偏离**：32 个 `DsType` 角色自定义 30/26/20/17/16/15/14/13/12/11sp 与负 letter spacing（如 display24 `letterSpacing=-1.05sp`，`Type.kt:67`），不是 M3 15 角色的类型系统（Display/Headline/Title/Body/Label 各 3 档、em tracking 规范）。`DsTypography` 只覆盖 12/15 个角色（缺 `displaySmall`、`headlineLarge`、`headlineSmall`）。
- **显式样式覆盖默认**：生产 UI `MaterialTheme.typography` 0 处；1,039 处 `DsType.*` 直接传入 `Text`；没有 `LocalTextStyle`/`provideTextStyle` 继承体系，导致 M3 组件默认字阶与自研文字样式不可统一。
- **字体**：Geist 是品牌字体（MD3 允许可换品牌字体），但仅拉丁子集；Android `includeFontPadding=true` + 自定高行距（Thai/CJK fallback 需要）与 M3 默认行高/metrics 不一致。若要严格 MD3，需要把 M3 type roles 保留、尺寸/行高/字距按 M3 或 Material 3 Expressive 规范重新映射 Geist，并验证 11 语言与 RTL 不裁切。
- **缺强调样式/响应式字体**：没有 M3 Expressive 的 emphasized type styles、没有窗口大小响应式字阶；fontScale 仅通过 `Density` 线性缩放（`Theme.kt:341-342`）。

### 2.3 Shape

- `DsShapes` 的卡片/控件/标签/弹层四类角色不是 M3 的 `extraSmall/small/medium/large/extraLarge`；`DsMaterialShapes` 把 medium(12dp) 映射给 code、large(20dp) 给 composer、extraLarge(24dp) 给 dialog（`Shape.kt:141-147`），与 M3 默认（XS 4/S 8/M 12/L 16/XL 28）不同。
- 业务层自定义圆角较多：`18dp` 卡片、`12dp` 控件、`28dp` sheet、`24dp` dialog、`6dp` tag、`999dp` pill；切换标准 MD3 后 M3 组件默认形状（Card 12dp、Dialog 28dp、BottomSheet 28dp 顶角、Chip 8dp、Button 全圆/stadium）会与现有 token 冲突，必须统一 token 映射。
- 全圆 vs 胶囊：M3 标准 Filled/Outlined/Text Button 默认全圆（ShapeKeyTokens.CornerFull），当前大按钮仅 14dp 圆角（`Shape.kt:62`），与 MD3 明显不同。

### 2.4 状态层与 elevation

- **M3 state layer 缺失**：没有按 hover/focus/pressed/dragged/disabled 的 8%/10%/12% content-color 状态层 token；自研 `hover`/`active` 为固定半透明叠加（`Color.kt:187-190,260-263`）与 `.97` scale 弹簧（`DsButton.kt:73-77`），局部 disabled 透明度不统一（`DsButton` 0.45、`DsIconButton` 0.4）。
- **两套按压语言并存**：`rememberAppIndication` 只接管 foundation 的 `clickable/toggleable/selectable`；M3 `Surface(onClick)` 的 `DsButton`/`DsIconButton`/`DsFilterChip`/`DsPill` 走 Material ripple，而 `DsCard`/自绘行用自绘填充和 scale（`FocusRing.kt:33-57`、`DsCard.kt:65-86`）。标准 MD3 应统一为 Material ripple/state layer。
- **Elevation 少且不系统**：`tonalElevation` 仅 1 处，`shadowElevation` 13 处（DsDialog 8dp、DsToast 6dp、ReorderHint 4dp、ApprovalPanel 2dp 等）；大量层级靠 1dp border + bgLayer 差。M3 的 level 0–5 elevation/tonal color 叠加未实现。
- **Hover/active 颜色不随背景表面调整**：`hover`/`active` 在主题里是固定 alpha 值（浅色 `Color(0x0F26241F)`、深色 `Color(0x14FFFFFF)`），不是基于 on-surface 的 M3 state layer。

### 2.5 组件逐项对照（要求项）

| 类别 | 当前实现（证据） | 标准 MD3 | 差距与影响 |
|---|---|---|---|
| Button | `DsButton.kt`：Primary/Info/Attention/Ghost/Outline/Danger，44/36/52dp，`height()` 固定，`.97` 缩放 + 触感，自研 hover，无 M3 import | Filled / Filled tonal / Outlined / Text / Elevated 5 类 + FAB；高 40dp（视觉）、最小 48dp 触达；全圆形状；state layer + ripple；icon 位 | Primary 不是 `primary` 角色；无 tonal/elevated 对应；按钮样式不统一；需替换所有 `DsButton` 调用点和按钮语义 |
| IconButton | `DsIconButton.kt`：48dp 圆形按压/48dp bordered；`DsIconMenu.kt` | M3 IconButton（标准/有填充/有边框，视觉 40dp、48dp 触达）；IconToggleButton | 自绘 scale/hover；与 M3 ripple 交互不同；无 `FilledTonalIconButton`/`IconToggleButton` 语义 |
| Card | `DsCard.kt`：18dp 圆角、bgLayer1、1dp border、无阴影；生产仅 1 处完全限定 `OutlinedCard` | Filled / Elevated / Outlined Card，形状 medium(12dp)，tonal/shadow elevation，内边距 16dp | 外观和层次完全是 Ink 规范；无 M3 三类 Card 的选择；升层靠边框 |
| Chip | `DsFilterChip.kt`（36dp/48dp，pills，Role.Tab，无 icon）、`DsPill.kt`（24/36dp，6dp tag/999 pill） | FilterChip / AssistChip / InputChip / SuggestionChip，高 32dp、形状 8dp、leading/trailing icon、selected check | 没有 M3 chip 的 icon/selected-check/容器语义；pills 与 tags 混用；无 Badge |
| SegmentedButton | `DsSegmented.kt`：12dp 轨道+滑动 thumb，36/40dp，Role.Tab/RadioButton，手写 spring | SingleChoice/MultiChoice SegmentedButton，40dp 高，outline 边框，选中带 check icon，全圆或分段 | 无多选；选中态无 check/icon；自绘 thumb 与 M3 indicator 语义不同；Connect 模式/语言/字号/发送模式等都依赖它 |
| TextField | `DsSearchField.kt`（BasicTextField 48dp 圆角 12）、`DsScaffold.kt` `DsTextField`（OutlinedTextField + 自定义 colors）、`connect/InkField.kt`；生产另有 19 处 M3 `TextField`/4 处 `OutlinedTextField`，12 文件混用 | Filled/Outlined TextField：56dp 高、浮动 label、supporting/error text、前后 icon、字符计数、形状 XS/无边框填充 | 三套输入实现与尺寸；搜索框是自绘 well 而非 SearchBar/OutlinedTextField；错误信息靠页面手写 Text，不是 M3 supporting/error；M3 TextField 与自研聚焦边框不一致 |
| BottomSheet | `DsBottomSheet.kt` 包装 `ModalBottomSheet`：固定 28dp 顶角、`skipPartiallyExpanded=true`、`dragHandle=null`、自绘 grabber/标题关闭按钮、bgLayer2 | M3 ModalBottomSheet：默认 28dp 顶部、drag handle、部分展开锚点、surfaceContainerLow、最大宽 640dp（大屏）、sheetContent 语义 | 无法部分展开；drag handle 自绘；颜色/标题字阶不走 M3；大屏宽度约束需确认；所有 sheet（命令/模型/历史/预设/子代理/团队/权限/任务输出/轨迹/账户等）都继承该封装 |
| Dialog | `Overlays.kt` `DsDialog` 通过 `DsWindow` 建全屏窗口：24dp 圆角、max 520dp、88% 高、8dp shadow、手写 scrim 点击；`WindowRulesTest` 禁止 AlertDialog/Compose Dialog | M3 BasicAlertDialog（28dp 圆角、280–560dp、title/text/actions 版式）或 AlertDialog；M3 对话框 width/insets 规则 | 自研版式与 M3 默认差异大，需要统一为 M3 对话框（同时更新 WindowRulesTest 白名单） |
| TopAppBar | `DsTopBar`（56dp、title17）；ChatTopBar 两行自绘 + 自绘 tab；Settings/Models/HarnessSettings 各自手写头部（`DsScaffold.kt:50-90`、`ChatTopBar.kt:135-330`） | M3 TopAppBar（Small 64dp / Medium 112dp / Large 152dp / CenterAligned），scrolledContainerColor/insets/scroll behavior/action slots | 无 M3 TopAppBar；无滚动行为；全屏页需自行处理 status bar insets；标题字号 17sp 非 M3 titleLarge 22sp |
| NavigationDrawer | `AdaptiveShell.kt:141-156` 使用 `ModalNavigationDrawer`+`ModalDrawerSheet`：`RectangleShape`、手动 90% 宽、WindowInsets(0)、手写 `SessionDrawer`；没有 NavigationDrawerItem；medium 用可拖动自定义 Row，未用 NavigationRail/PermanentDrawer | ModalNavigationDrawer / NavigationDrawer + NavigationDrawerItem + NavigationRail（medium）/PermanentNavigationDrawer（expanded），标准宽度 360dp、形状、active indicator | 不能自动得到 M3 drawer 项状态层、选中 pill 与无障碍语义；当前宽度/圆角/sheet 形状非 M3；无 rail；无 secondary drawer 分组标题规范 |
| ListItem | `DsRowItem`（56dp min、icon/title/subtitle/trailing/chevron），大量手写行（设置、模型、服务器、插件、运行时） | M3 ListItem：1/2/3-line 高度 56/72/88dp、leading/trailing slot、overline、supporting text、容器色 | 行高、排版、点击层不统一；无 overline/3-line 规范；缺少 divider/inset 规则 |
| Switch | `ToggleRow.kt` 自研 `DsSwitch`（50×30、24dp knob、overshoot）；M3 `Switch` 2 个调用点（`DetailsPanel.kt:1350`、`ConnectContent.kt:1303`） | M3 Switch：52×32、thumb 24/20（选中带 icon）、state layer、Role.Switch、默认色 primary/onSurfaceVariant | 同一应用同时有两种开关外观（Settings Chat 用 DsSwitch，Details 权限/Connect 自动连接用 M3 Switch）；尺寸/可访问状态不同 |
| Checkbox/Radio | M3 `Checkbox` 导入 3 文件（HarnessSettingsPages/SettingsControls/SheetPermission）、`RadioButton` 导入 3 文件（SettingsControls/BalanceCurrencyPicker/WorkStepDisplayPicker），`SettingsControls` 自定义默认颜色 | M3 Checkbox/RadioButton 标准 18/20dp 视觉、48dp 触达、state layer | 直接混用但颜色手配；缺少统一 Radio/Checkbox 表单行；Segment 承担了大部分单选 |
| Progress | `DsProgress` 自绘 3dp；M3 `LinearProgressIndicator` 7 调用点/7 文件、`CircularProgressIndicator` 14/12；`PullToRefresh` 自绘；Splash 自绘 | M3 Linear/CircularProgressIndicator：标准 4dp 轨道、圆角、wavy/stop indicator、ProgressIndicatorDefaults | 至少四种进度视觉；尺寸/描边（14/16/18/20dp、2dp stroke）不一；PullToRefresh 未用 `PullToRefreshBox` 默认指示器 |
| Snackbar | `DsToastHost` 顶部居中自绘 plate、3s、6dp shadow | M3 SnackbarHost（底部、Snackbar/SnackbarHostState、action button、dismiss） | 非 M3 组件；无 action/undo；顶部位置与键盘/insets 交互需重做 |
| Tabs | `ChatTopBar` 自绘 `ChatTabRow`/`ChatTabButton`；Settings 用 `DsSegmented` Role.Tab；Connect 模式用 DsSegmented | M3 PrimaryTabRow/SecondaryTabRow/ScrollableTabRow + Tab indicator；Bottom Navigation/NavigationRail 视 IA | 自绘 tab 无 M3 indicator/animation；页签与 segmented 控件语义混用 |
| PullToRefresh | `PullToRefresh.kt`：M3 `pullToRefresh` modifier + 自绘 Ink 指示器；`rememberPullToRefresh` | M3 `PullToRefreshBox` + `PullToRefreshDefaults.Indicator` | 可用底层手势，但品牌自绘指示器与状态语义不是 M3 标准；需保留功能或改为 M3 默认 |
| Menu/Tooltip | `Overlays.kt` 的 `DsMenu` 包 `DropdownMenu`（1 处）；`DsIconMenu`；`Pointer.kt` 的 `HoverTooltip` 包 `TooltipBox/PlainTooltip`（1 处） | M3 `DropdownMenu`/`MenuItem`、`ExposedDropdownMenuBox`、`TooltipBox`/`PlainTooltip`/`RichTooltip` | 菜单容器/宽度/高度/项样式手写；tooltip 基本只服务鼠标悬停；长按菜单是自研 HoldMenu |
| Badge | `DsPill` 24dp tag / 36dp pill | M3 Badge（small 6dp / large 16dp）、status badge 与 chip 区分 | tag 与 chip 混用同一组件（`DsPill` 依 onClick 切换）；无 M3 badge |
| FAB/NavBar/Rail | 无 | FloatingActionButton、NavigationBar/NavigationRail | 无 M3 导航栏/轨/悬浮按钮；启动任务条是自研 StartTaskBar |
| Icons | `DsIcons.kt`（1,538 行 Material 拷贝）+ `FeatherIcons.kt`（commonMain）；App 136 处 material-icons-extended 导入 | Material Symbols/Icons（Rounded/Outlined 等）与 M3 图标尺寸 24dp/20dp 规范 | 两套图标来源 + 自绘 DsIcons；sharedUi 不能用 androidx icons，迁移需统一图标资产与尺寸/光学对齐；`DsIconsTest`/`FeatherIconsTest`/`DsIconsMatchMaterialTest` 约束现有路径 |

### 2.6 导航与信息架构（摘要，详见第 3 节）

手写状态路由不是违规（MD3 不强制 Navigation 组件），但带来：无路由表/无深链/返回栈隐式；全局 overlay host（Models、Runtime、Desktop、Updates）与页面内 overlay（Sheets/Dialogs）混用；Settings 是唯一大 hub 且同时混入 Archived 页签；完整 IA 结构详见第 3 节。Material 3 层面还缺 M3 NavigationDrawerItem/NavigationRail/Scaffold/SnackbarHost 的标准返回与 insets 行为。

### 2.7 无障碍

- **触控目标**：设计 token `DsSizes.touchTarget=48dp`（`Shape.kt:113`），`DsFilterChip`/`DsPill`/`DsIconButton`/`ToggleRow` 显式做到 48dp/56dp；`DsButton` 视觉高度 44/36/52dp，靠 M3 `Surface(onClick)` 的隐式最小触达（若在其上套自定义布局很容易丢失），生产代码显式 `minimumInteractiveComponentSize()` 仅 17 处/6 文件（含 Shape.kt 注释）。已有零散断言：`DrawerBrandRowTest` 齿轮 ≥47.5dp、`ComposerNarrowLayoutTest` 麦克风 48dp、`ChatTopBarTest` 48dp、`ComposerNarrowLayoutTest:438,479`；但没有对全部可交互节点的系统化 ≥48dp 语义边界测试。
- **标签/语义**：生产 UI `contentDescription` 333 处、`semantics` 420 处；`Icon(...)` 177 个调用中约 129 个传 `contentDescription = null`（多数在带文字按钮内可作装饰，但需逐屏核对其父级是否提供了标签）。`Modifier.clickable` 90 处，其中带 `role` 67 处、`onClickLabel` 15 处；`pointerInput` 19 处（自绘手势）；Canvas 自绘进度/仪表（`ContextMeter`、`PullToRefresh`、Quota 条等）有成体系的风险，只有 `UsageCard.kt:163` 等少数补了 `progressBarRangeInfo`/contentDescription。
- **对比度**：`AccentDerivationTest`/`CaptionContrastTest` 针对 accent 与 caption 做 WCAG AA 断言（≥4.5/3.0，`AccentDerivation.kt:21-25`、CaptionContrastTest），浅色/暗色/AMOLED caption 有测试；但没有覆盖全部前景/背景角色组合（如 error/success/warn/onAccent/自定义 accent 与 nested surfaces、图片覆盖文字、禁用态），也没有 MD3 的 tone/contrast-level 验证。
- **字体缩放**：`DshTheme` 把 `Density.fontScale` 乘以 `FontSizeOption.scale`（0.92/1/1.08/1.16，`Appearance.kt:162-170`、`Theme.kt:341-342`）；已有 2× 字号测试（`DrawerBrandRowTest`、`DrawerTitleRowTest`、`ComposerNarrowLayoutTest:473`、`CompactWorkspaceSectionTest:102`）；但大量固定 `height()`/`size()` 和 1,489 个硬编码 `.dp` 存在大字号裁切风险（行高被 `maxLines=1` + 固定高度限制，如 DsButton `height(height)` + `maxLines=1`，`DsButton.kt:129,168`）。未对 Settings/Models/Runtime/HarnessSettings 等整页做 200% 字号与 system fontScale 测试。
- **焦点/键盘**：`docs/ADAPTIVE.md` 键盘表覆盖 Tab/Shift+Tab/箭头/Ctrl 快捷键/Esc；`FocusRing.kt` 给 foundation clickable 画 2dp accent focus ring；`DsButton`/`DsIconButton`/`DsIconMenu` 等走 `rememberFocusBorder`；`AppIndicationTest`、`DesktopInputTest`、`AppShortcutsTest` 覆盖部分行为。缺口：M3 Surface 组件自带 ripple/焦点样式与自研 indication 并存；没有 TalkBack 自动化与全应用焦点顺序遍历测试；PredictiveBackHandler 仅 Details 面板（`MainScreen.kt:534`），抽屉依赖 M3，其余弹层/根路由无统一预测性返回。
- **RTL/混合文字**：全应用 start/end 与 auto-mirror 图标较完整，`technicalDisplay` 做 bidi 隔离；有 RTL 场景测试（`SystemLineTranscriptTest`、`UsageCardTest`、`AdaptiveShellTest`、`DrawerBrandRowTest` 等）。仍缺阿拉伯语/乌尔都语整页截图回归与 11 locale 文案膨胀测试。
- **标题/地标/直播区域**：`contentDescription`/`semantics` 很多但分散；有 `liveRegion=Polite`（ChatTopBar.kt:487 等）；没有全应用 heading 层级/地标语义规范；长文本/富文本/工具卡的可读顺序没有系统审计。

### 2.8 响应式（平板/折叠/横屏/IME/insets）

- **已有优势（保留）**：`ShellPlan` 使用 M3 WindowSizeClass 阈值（compact<600、medium<840、expanded≥840；height compact<480/medium<900）和 `FoldingFeature` 折叠几何；支持 Book 垂直铰链、Tabletop 水平铰链上下分区、landscape <480dp 限制三栏、可隐藏/拖宽列表、reading width 780dp，`movableContentOf` 跨重排保状态（`docs/ADAPTIVE.md`、`ShellPlan.kt:26-284`、`AdaptiveShell.kt:105-342`）。`MainActivity` 吸收 `orientation|screenSize|smallestScreenSize|screenLayout|keyboard|keyboardHidden|navigation` 变更，声明 `resizeableActivity` 和无固定方向，支持 ChromeOS 自由窗口（`docs/ADAPTIVE.md` ChromeOS 节）。
- **不是 MD3 自适应组件**：没有 NavigationRail/expanded NavigationDrawer/PermanentDrawer；`BoxWithConstraints` 21 处/18 文件做手写断点，而 WindowSizeClass 只出现在 `ShellPlan.kt`；M3 `Scaffold` 0 处，insets/IME 处理分散在 DsBottomSheet、DsFullScreen、FormPane、各页 `safeDrawingPadding`（生产 common UI 中 safeDrawing 仅 6 处/2 文件、imePadding 1 处、navigationBarsPadding 2 处、statusBarsPadding 2 处；其余在 androidMain 的 DsFullScreen 等）。
- **屏幕差异**：Settings/Pair/Connect 在 `AppRoot.kt:179-190` 用 `FormPane` 限宽居中；Models/HarnessSettings/Plugins/Runtime 用自研 `FeaturePage`/`LazyFeaturePage` 或自定义头部，这些页面是否有 tablet 分栏/最大阅读宽度、横屏和折叠适配未成体系（`docs/ADAPTIVE.md` 验证只覆盖主壳/抽屉/聊天，不覆盖设置/模型/运行时/插件）。
- **IME**：`DsBottomSheet` 把 systemBars 与 ime union 进 `contentWindowInsets`（`DsBottomSheet.kt:146-149`），`DsWindow` 传 ime insets、`QuestionComposer`/TextField 依赖系统 resize/insets；但没有统一的 `imePadding`/`consumeWindowInsets` 策略，输入类页面（Models/HarnessSettings/Connect/Pair/Runtime 表单）在 IME + 折叠/横屏组合下缺少测试证据。
- **触控/鼠标/键盘混合**：桌面模式有 hover tooltip、FocusRing、快捷键；M3 组件切换后需要保持 handCursor/hover/键盘焦点和 ChromeOS 断点行为不回归。

### 2.9 动效

- 自研 `DsAnimations` 有完整品牌词汇，但**未采用 M3 MotionScheme**（standard/expressive 的 spatial/effects、short/medium/long durations、emphasized curves）；自定义曲线含 overshoot `cubic-bezier(.3,1.5,.5,1)`、`.97` 缩放、`screenEnter` 从 0.985 放大进入（`Animation.kt:127-133`），属于 Ink 语言。
- 使用广泛：生产 UI 约 101 处 `animate*AsState`（统计口径含工具统计时）、87 处 `AnimatedVisibility`，以及大量自定义 `AnimatedContent`/`Animatable`；Compose 默认尊重系统动画比例（`Animation.kt:35-37` 注释和实现依赖系统），但非 Compose 的 `graphicsLayer`/自绘动画（如 SplashProgress 无限循环 `AppRoot.kt:241-247`、`PullToRefresh` 环）需要自查动画缩放。
- 无障碍“减少动态效果”没有独立开关；`LocalThemeCustomization` 无 motion 设置。M3 的容器变换/共享轴/预测性返回动效未使用。

### 2.10 性能

**正面实践**
- 主题对象静态（`DsColors` 静态 val；`LocalDsColors` staticCompositionLocalOf）；`DsType` 为 plain 对象。
- `PullToRefresh` 在 placement 阶段读 offset，避免重组（`PullToRefresh.kt:89-97,149-153`）；抽屉 `derivedStateOf` 控制 `drawerOverChat`（`MainScreen.kt:297-306`）。
- `collectAsStateWithLifecycle` 使用广泛；`LazyColumn` 45 处（生产），其中带显式 key 的 items/itemsIndexed 25 处（部分列表不需要 key，但对状态敏感处需逐一确认）。
- `R8` 在 release 被关闭（`app/build.gradle.kts:74-80` 注释：minify 暂关），不是 UI 问题但影响包体/启动。

**风险点**
- **超大型 Composable 文件**：`DetailsPanel.kt` 1,819 行、`ConnectContent.kt` 1,500、`Composer.kt` 1,463、`SettingsScreen.kt` 1,227、`SessionDrawer.kt` 1,161、`PluginManagerScreen.kt` 1,141、`RuntimeControlPage.kt` 1,076、`ChatNodeItem.kt` 980、`ChatScreen.kt` 950、`QrScanSheet.kt` 915、`Markdown.kt` 868；大范围状态读取 + 手写 remember（生产 693 处 `remember`）容易扩大重组范围；`derivedStateOf` 仅 14 处/6 文件；UI 类型 `@Immutable` 仅 8 处、`@Stable` 18 处，依赖 Compose 自动推断，缺少 Compose compiler metrics/报告。
- **模糊效果**：打开 Details 面板时对整块聊天应用 `Box(Modifier.fillMaxSize().blur((6 * progress).dp))`（`MainScreen.kt:499-502`），Android 12+ RenderEffect 对整棵聊天内容做模糊，低端机滚动/打字时可能掉帧；原注释仅说明 API31+ 生效。
- **图片/WebView**：图片走自研 `AttachmentImages` LruCache+BitmapFactory（无 Coil/AsyncImage，无统一占位/渐进/内存策略）；Add-ons 是完整 WebView 覆盖层，字符串自述约 250MB 内存（shared `ua_switch_hint`）；Desktop VNC 大位图；PDF/Notebook/Markdown 自绘解析。迁移组件时不能破坏这些自绘内容（它们不属于 M3 组件库）。
- **Lazy list key/state**：45 处 LazyColumn 仅 25 处带显式 `items(key=...)`；`SessionDrawer`/`ChatTranscript` 对 reorder/session key 有测试保护，其余 sheet/插件/命令列表迁移时需补 key，防止状态错位。
- **无性能基准**：仓库没有 macrobenchmark/baseline profile/Compose metrics 测试（搜索 `*benchmark*`/`*baseline*` 为空）。

### 2.11 测试覆盖

| Source set | 文件数 | `@Test` 数 | 说明 |
|---|---:|---:|---|
| `app/src/androidTest` | 42 | 267 | Compose UI 行为/布局/输入/桌面（GitHub）等；CI 仅编译 Kotlin（`ci.yml:39-40`） |
| `sharedUi/src/commonTest` | 88 | 946 | 跨平台纯逻辑、theme（AccentDerivation/Appearance/CaptionContrast）、adaptive、chat model；CI 在 iOS 模拟器也跑（要求 ≥110） |
| `sharedUi/src/androidUnitTest` | 5 | 15 | OneDecimal/FileSize/Countdown 等 |
| `app/src/test` | 94 | 911 | 单元 + 资源/源码守卫（WindowRules、SharedResources、HarnessSettingsStrings 等） |
| `app/src/testGithub` | 47 | 509 | runtime/updater/desktop 等 GitHub-only 逻辑 |
| `app/src/testPlay` | 2 | 12 | Play 启动/TipJar |
| **合计** | **278** | **2,660** | 仅 @Test 注解统计 |

- **UI 测试覆盖集中**：Main 抽屉/标题/NeedsYou、Composer 窄屏/口述、ChatTopBar、Transcript 分页/跳转、AdaptiveShell/WindowFold、DsBottomSheet/Dialog/FullScreen、DsCard 按压、AppIndication、Desktop 输入/键盘；**没有** SettingsScreen、ConnectScreen、PairScreen、ModelsScreen、HarnessSettingsScreen、UiAddonsScreen、PluginManagerScreen、RuntimeSetup/ControlPage 的 androidTest（这些页面主要靠纯逻辑测试和人工真机验证）。
- **视觉回归缺失**：`SheetScreenshotTest`/`UsageCardTest`/`CompactWorkspaceSectionTest`/`DrawerTitleRowTest`/`DsCardPressTest`/`AppIndicationTest`/`DesktopInputTest` 用 `captureToImage()` 做像素采样断言或把 PNG 写到应用外部目录供人工 adb pull；无 golden/reference image 比较，无 Paparazzi/Roborazzi；CI iOS 只验证指定截图文件存在（`ci.yml:286-359`）。
- **无障碍/Font/RTL 覆盖零散**：仅有局部 48dp 断言（DrawerBrandRow gear、Composer mic、ChatTopBar height）、Caption 对比度、AccentDerivation 对比度、部分 2× fontScale 和 RTL 组件测试（`AdaptiveShellTest`、`UsageCardTest`、`CompactWorkspaceSectionTest`、`DrawerBrandRowTest`、`DrawerTitleRowTest`、`SystemLineTranscriptTest`）；没有整页 200% 字体、无 TalkBack、无全页焦点遍历、无全应用截图套件。
- **字符串/源码守卫**：`WindowRulesTest`（禁止手写 Dialog/AlertDialog/Popup/ModalBottomSheet，特定文件例外 + Allowlist 自检）；`SharedResourcesTest`（11 locale 共享 key/占位符/字体字节/吉祥物一致）；`HarnessSettingsStringsTest`/`UiAddonsStringsTest`/`AccountStringsTest`（各自文件 11 locale key/参数/无破折号）；`SharedUiHasNoKtorOnTheAndroidPathTest`；`DsIconsMatchMaterialTest`/`DsIconsTest`/`FeatherIconsTest`（图标路径/清单）；`BalanceCurrencyLocaleParityTest`/`UsageLocaleParityTest` 等。

## 3. App-wide 信息架构审计与目标 IA 方案

### 3.1 所有页面与导航入口全量清单（基线 7e5d3fc）

| 层级/页面 | 入口与组成 | 现有位置（证据） | 备注/Flavor |
|---|---|---|---|
| 根路由 | Connect / Main / Settings / Pair；Splash 720ms 过渡 | `RootRoute.kt:6,20-26`、`AppRoot.kt:150-207` | 全部；Android 与 iOS 共用 `rootRouteOf`（iOS 无 Settings，`RootRoute.kt:18`） |
| 连接页 Connect | 模式 Segmented（This phone/Local network/Relay）、Recent、Discovered、Manual 地址/粘贴、Auto-connect、底部主操作、SignInSheet、Built-in/Termux 卡、Models hint、settings 齿轮 | `sharedUi/.../connect/ConnectContent.kt:186-1500`、`app/src/main/java/.../ui/screens/connect/ConnectScreen.kt:29-72`、`ThisPhoneCard.kt:65-220` | 全部；loopback/Relay 受 features/flavor 影响（Play 无内置 runtime） |
| 配对 Pair | QR 扫描（相机）+ 手动 8 位码 + URL、名称、配对进度/错误 | `AppRoot.kt:179-180`、`PairScreen.kt:17-32`、`QrScanSheet.kt:141-915`、`PairContent.kt`/`PairController.kt` | 全部（Relay 模式进入） |
| 主壳 Main | AdaptiveShell：Compact 抽屉 / ListDocked / ThreePane；`movableContentOf` 隐藏面板 | `MainScreen.kt:86-396`、`AdaptiveShell.kt:105-342`、`ShellPlan.kt:26-284` | 全部；三栏/折叠/横屏/桌面窗口 |
| 抽屉（会话列表） | 品牌行（Mascot/DSH、Harness pill→Settings、Pin、Settings 齿轮）；标题行（Sessions、搜索、排序、More 菜单）；筛选 chips（All/Running/Needs you/Archived）；NeedsYou 卡；搜索框/结果；工作区分组/日期分组/会话行/拖动重排；StartTaskBar | `DrawerBrandRow.kt:92-157`、`SessionDrawer.kt:194-1093`、`DrawerHeader.kt:121-161,263-337,366-453`、`DrawerFooter.kt:36-80`、`DrawerNeedsYou.kt:64-145`、`app/.../main/ChatListDrawer.kt:40-114` | 全部；`ChatListDrawer` 为 Android 宿主，`SessionDrawer` 共享 |
| 抽屉 More 菜单 | New session、New workspace、Workspaces、Projects on this phone（仅内置 Harness）、Automations、Refresh、Sort×3（窄时）、Disconnect | `DrawerHeader.kt:366-399`、`SessionDrawer.kt:579-591` | 最多 10 项；Projects 双入口同名不同物 |
| 抽屉对话框 | NewSessionDialog、NewWorkspaceDialog、WorkspacesDialog、项目新建/克隆/导入/导出/升级/JobDialog；会话 rename/archive/confirm/fork | `DrawerDialogs.kt:61-143`、`distribution/DrawerProjects.kt:39-140`、`runtime/ProjectDialogs.kt:121-592`、`ChatDialogs.kt:48-116` | GitHub 有手机项目起手式 |
| 聊天 Chat | ChatTopBar（抽屉/列表切换、标题+模型块→Models sheet、历史→History sheet、Details 按钮、状态行、agent preset chip→Presets、Team chip→Team、Subagent count→Subagents、Chat/Trajectory/Files tabs、Workspace 按钮、桌面按钮 GitHub）；Transcript/ChatNodeItem/ToolCards/ToolGroups/ThinkingPanel；Docks；Composer；审批/问题/计划卡；BuiltInChatNotice/SandboxRefusal/ModelSetupNotice | `ChatTopBar.kt:91-330,552-607`、`ChatScreen.kt:79-885`、`Composer.kt`、`ChatTranscript.kt`、`ChatNodeItem.kt`、`ChatContent.kt`、`InteractionPanels.kt`、`QuestionComposer.kt` | 全部；桌面按钮仅 GitHub（`ChatSeams.kt:48-50`） |
| 聊天 Sheets | Commands(`/`)、Models(模型/effort + 设置入口)、History、Presets(+PresetCompositionPage)、Subagents、AgentTeam、Permission、JobOutput、TrajectorySheet；WorkspacePanels（Files/Preview/Terminal/Browser）、ReferencePicker、PopupSelectSheet、SlashMenu、FeedbackDialog、OutputViewerDialog、RawJsonDialog、SelectTextDialog、HoldMenu | `ChatScreen.kt:786-882`、`Sheet*.kt`、`WorkspacePanels.kt`、`TrajectoryTab.kt`/`TrajectoryInspector.kt`、`BrowserTab.kt`、`TerminalPanel.kt`、`Preview*`、`Hold.kt` | 全部；Preview 支持 PDF/Notebook/CSV/JSON/图片/音视频/zip 等 |
| 会话详情 Details | Header、Session 卡（rename/fork/archive/export/copy ID）、ContextCard、ModelPermissionCard（模型/权限/预设快捷入口）、Activity(Goal/PlanMode/Jobs/Subagents/Queue/Workflow)、HostCard、AutomationsCard、UiAddonsHereCard；子对话框 fence/fork/rename/archive/job；JobOutputSheet | `DetailsPanel.kt:155-1819`、`MainScreen.kt:258-281` | 手机/medium 为右侧 overlay，expanded 为可停靠面板；Android 实现 |
| 设置 Settings | 顶部标题+返回；`Settings`/`Archived` 两段 tab；设置卡片 12 个 + 内置 runtime/Termux 扩展卡；子页面/弹层：AccentPickerSheet、HapticsPanel、BalanceCurrencySheet、WorkStepDisplayPicker、Dictation rows、PluginsSheet/PluginManagerScreen、HarnessSettingsScreen、UiAddonsScreen、disconnect/forget/clear 确认框 | `SettingsScreen.kt:139-491,537-1223`、`AppRoot.kt:179`、`AppRoot.kt:141,150` | Android only（iOS 当前无 Settings，`RootRoute.kt:18`） |
| 设置-归档 tab | ArchivedSessions 列表/恢复 | `SettingsScreen.kt:228-244,1227`、`ArchivedSessions.kt:64` | 与 Drawer 的 Archived 筛选重复 |
| 设置-外观 | 主题 light/dark/system、7 个 accent swatch + Custom→AccentPickerSheet、True black、Text size×4、Haptic feedback+强度/试听/滚轮、Reset appearance | `SettingsScreen.kt:934-1100`、`AccentPickerSheet.kt:133`、`HapticsPanel.kt:78`、`strings_ink_theme.xml`、`strings_haptics.xml` | 全部 |
| 设置-聊天/语音 | Follow streaming、默认发送模式 Queue/Steer、Work steps、Auto-translate thought process、Dictation button/language | `SettingsScreen.kt:260-297`、`WorkStepDisplayPicker.kt`、`AutoTranslateReasoningRow.kt`、`DictationSettingsRows.kt`、`strings_voice_input.xml` | 全部 |
| 设置-连接/主机 | 连接状态/主机/Disconnect 确认；auto last/LAN/loopback；host home+只读提示 | `SettingsScreen.kt:299-313,406-421,814-860` | 全部 |
| 设置-模型/Harness 设置 | Models row→ModelsScreen；Harness settings row→HarnessSettingsScreen（FeaturePage；页面：Account、Web search、Shell、Subagents、Agent loop、Session log、Generic；`SettingsControls` 文本/数字/开关/选择/字符串列表/只读字段+校验、radio/checkbox、Reset） | `SettingsScreen.kt:318-329`、`HarnessSettingsScreen.kt:91-395`、`HarnessSettingsPages.kt:74-414`、`SettingsControls.kt:98-619`、`core/.../settings/SettingsPages.kt:36-57`、`strings_harness_settings.xml`、`strings_account.xml` | 仅连接后显示（`connectionState.phase == CONNECTED`）；Account 依赖 harness capabilities |
| 设置-内置运行时/Termux | 内置 Harness 卡（状态/Set up/Start/Stop/Manage）→RuntimeSetupPage/RuntimeControlPage（Status/Options/Commands/Projects/Storage/Log/Update）；Termux 卡（状态/start/stop/open Termux/auto start） | `SettingsScreen.kt:331-381,728-795`、`distribution/SettingsSections.kt:44-84`、`BuiltInSettingsEntry.kt:47-155`、`RuntimeSetupPage.kt:93-494`、`RuntimeControlPage.kt:115-1076` | 内置仅 GitHub；Termux 仅已安装 Termux 的手机 |
| 设置-通知/后台 | 通知 turn/goal/action + keepConnectedInBackground | `SettingsScreen.kt:383-404` | 全部 |
| 设置-Add-ons（UI 扩展） | showUiAddons 开关 + 管理→UiAddonsScreen（每一项的 Phone/Desktop/Both/Off 目标、AddonTargetPicker、发现/刷新），聊天内 hold 菜单也可打开同一页 | `SettingsScreen.kt:425-433`、`UiAddonsScreen.kt:143-476`、`AddonTargetPicker.kt:63`、`UiAddonsLayer.kt:270-330`、`strings_ui_addons.xml` | 仅在 harness ui-addons 可用时显示；网页覆盖层约 250MB |
| 设置-Plugins | Manage plugins/PluginsSheet→PluginManagerScreen（Installed/Discover tabs、搜索/过滤、插件 bundle row、BundleDetailPage、MarketEntryPage、MarketSourcesPage、安装/批准/检查/卸载/启用开关）；管理 capability 不支持时退回只读 PluginsSheet | `SettingsScreen.kt:435-447,493-496,623-725`、`PluginManagerScreen.kt:54-1141`、`PluginMarketView.kt:337-569`、`strings_plugin_market.xml`、`strings_ux_a.xml` | 全部（市场取决于 harness 是否装 plugin market） |
| 设置-数据/关于 | Data：Forget hosts/clear last session；About：version/protocol、UpdateSettingsRows(GitHub: check/notify/check now/update panel/dialog)、SupportSettingsRows(GitHub Sponsor / Play TipSheet) | `SettingsScreen.kt:449-484`、`distribution/SettingsSections.kt:86-148`、`distribution/SupportSettingsRows.kt`（GitHub/Play 两个实现）、`app/src/github/.../ui/update/*` | 更新/小费按 flavor 不同 |
| 自动化 | AutomationScreen（FeaturePage 列表/创建/编辑/启停/删除/时间表/时区/cron、运行记录） | `MainScreen.kt:395`、`HarnessFeatures.kt:327`、`Automation*.kt`、`strings_ux_a.xml` | 入口：抽屉 More、Details 的 AutomationsCard；依赖 automation capability |
| 模型设置 Models | 全屏 ModelsScreen：Your providers/Add a provider、搜索、ProviderCard 展开编辑（API key 显隐/粘贴/保存/校验/移除、Base URL、Check address、Remove provider、cleartext 确认、conflict）；全局 overlay host 保持跨路由 | `AppRoot.kt:215`、`ModelSetupEntries.kt:256-341`、`ModelsScreen.kt:120-699`、`strings_models.xml` | 入口：Settings Models row、聊天模型 sheet 的 setup 入口、Chat/BuiltIn 模型未就绪提示、HarnessSettings subagents 无模型提示 |
| 运行时设置/控制/项目（GitHub） | RuntimeSetupPage（Intro/Working/NoSpace/Failed/Done，variant Minimal/Desktop，metered/cancel 确认）；RuntimeControlPage（Status/Options(auto start/wake lock/fast start/chroot/desktop runtime)/Commands/Projects/Storage/Log/Update/notify/auto-update/go back/remove/delete all）；ProjectsPage（项目列表、新建/克隆/导入/分享/保存副本/重命名/删除/打开 Files/Start session）；BuiltInHarnessCard、BuiltInChatNotice、SandboxNotice、Overlays | `app/src/github/.../runtime/*`、`RuntimeControlPage.kt:115-1076`、`ProjectsPage.kt:76-384`、`ProjectDialogs.kt:121-592`、`BuiltInOverlay.kt:176-357`、`distribution/BuiltInConnectImpl.kt:111-124` | 仅 GitHub flavor；入口：Connect This phone 卡、Settings 内置卡、更新通知 overlay、chat notice、抽屉 More/新会话（项目） |
| 桌面 Desktop（GitHub） | DesktopMonitorButton（chat 顶栏末尾）→ DesktopOverlayHost → DesktopContent（安装 LXQt/TigerVNC、启动/停止/重试/legacy 升级提示）→ DesktopViewer（VNC 画面、工具栏 Tab/文本/剪贴板/右键/停止、缩放/重连） | `distribution/ChatSeams.kt:48-50`、`distribution/BuiltInOverlays.kt:18`、`DesktopUi.kt:110-818`、`strings_desktop.xml` | 仅 GitHub；唯一入口是聊天顶栏按钮（无 Settings 入口） |
| 更新/小费/关于 | 自动检查更新（GitHub 回前台检查 + 每日 WorkManager）；UpdateDialog/UpdatedDialog 全局 overlay；Settings About 的 UpdateRows；Support 行（GitHub sponsor 链接 / Play TipSheet）；版本与协议信息 | `distribution/UpdatesHost.kt:57+`、`ui/update/UpdateDialogs.kt:37-120`、`ui/update/UpdateUi.kt:101`、`SettingsSections.kt:86-148`、`SupportSettingsRows.kt`、`SettingsScreen.kt:470-484` | GitHub 更新 UI 仅在 `app/src/github/.../ui/update`；Play 仅小费/无更新；`tools/play/check-play-apk.sh` 禁止更新类 dex |
| 全局 overlay | ModelsScreenHost、BuiltInOverlays(Runtime + Desktop)、UpdatesHost(更新对话框)、UiAddonsLayer(聊天覆盖层 + hold menu + Add-ons 页)、DsToastHost；Splash | `AppRoot.kt:161-216`、`UiAddonsLayer.kt:270-330` | 与页面内 Sheet/Dialog 是两套叠加层级 |

### 3.2 当前 IA 问题（重复、层级、命名、零散）

| 问题 | 事实/证据 | 影响 |
|---|---|---|
| Settings 单页过长、无导航分类 | `SettingsScreen.kt` 1,227 行；最多 12 个 SettingsCard + 2 个外部卡片（`BuiltInSettingsSection`/`TermuxCard`）在一个 `verticalScroll`；没有搜索；卡片顺序 General→Appearance→Chat→Connection→Models→Harness Settings→内置/Termux→Notifications→Harness→Add-ons→Plugins→Data→About | 找设置靠滚动；相关项相隔很远（语言 vs 外观；通知 vs 后台连接；更新在 About 里） |
| 设置项分组混杂 | General=语言+余额；Chat=流式跟随+发送模式+工作步骤+自动翻译+听写；Notifications=通知+后台保持连接；Harness=主机信息+只读提示；About=版本+应用更新+赞助/小费（`SettingsScreen.kt:250-484`） | 用户很难按任务（连接、外观、语音、扩展）预测位置 |
| 自动连接/自动启动分散且不完整 | Settings Connection 只有 auto last/LAN/loopback（`:299-313`）；Connect Auto-connect 有 last/LAN/loopback + loopback 启动 + built-in 启动 + Relay（`ConnectContent.kt:1122-1195`）；Termux 自动启动在 Settings Termux 卡（`:785-790`）；内置自动启动在 Settings runtime 卡（`distribution/SettingsSections.kt:53-56`）与 RuntimeControlPage options（`:224-228`） | 同一组偏好有三个编辑地；Settings 缺 autoConnectRelay / autoStartBuiltInHarness；Connect 与 Settings 值可能让用户困惑 |
| “Projects” 同名两物 | `ink_chat_workspaces` 英文值为 “Projects”（harness 工作区；`DrawerHeader.kt:385`、`DrawerDialogs.kt:143`）；`projects_title` = “Projects on this phone”（内置 Harness 项目文件夹；`DrawerHeader.kt:386`、`ProjectsPage.kt:110`） | More 菜单相邻两项都叫 Projects；文档/翻译易混 |
| 归档两处入口、层级不一致 | Drawer 第 4 个筛选 chip（`DrawerHeader.kt:445-449`，`SessionDrawer.kt:779`）；Settings 顶部与标题并列的 `Archived` tab（`SettingsScreen.kt:228-244`） | Archived 既像会话筛选又像设置页签；用户不知道哪处是“管理归档会话” |
| Models 入口多且语义不同 | Settings Models 行→ModelsScreen（`SettingsScreen.kt:318-320`）；聊天标题/模型块→ModelsSheet（只切当前会话模型，`ChatTopBar.kt:239`）；Details ModelPermissionCard→ModelsSheet（`DetailsPanel.kt:1039`）；ModelsSheet 内“设置模型”→ModelsScreen（`SheetModels.kt:109`/`ModelSetupEntries.kt:287`）；Connect/BuiltIn/聊天提示/Need-key notice→ModelsScreen（`BuiltInHarnessCard.kt:188`、`ChatScreen.kt:613`、`ModelSetupEntries.kt:104`、`HarnessSettingsPages.kt:315`） | 同一个“选模型”与“管理 API key”概念混在两个层面；入口分散但并非所有页面都能到 ModelsScreen |
| Plugins / Add-ons / Markets 命名层级混乱 | Settings 有 Plugins 卡（`settings_plugins`）与 Add-ons 卡（`ua_title` = “Add-ons/Extras”）；PluginManager 内又有 Installed/Discover（market）、Bundle detail、Market entry、Markets sources；Add-ons 另有聊天 hold 菜单入口（`UiAddonsLayer.kt:281-330`）；管理能力不足时 Plugins 卡直接变只读 PluginsSheet（`SettingsScreen.kt:493-495`） | 用户分不清“插件/扩展/市场/Add-ons”；同一卡行为随能力变化页面不同 |
| Runtime 入口与命名不统一 | Settings 内置 Harness 卡用 `settings_termux` 作 section 标题（`BuiltInSettingsEntry.kt:69`）但实际是内置 runtime；Termux 卡在有内置时用 `runtime_termux_heading`（`SettingsScreen.kt:351-354`）；Connect 的 This phone 卡同时有内置/Termux；更新通知弹 RuntimeControlPage overlay；ProjectsPage 从 Drawer More / 新会话对话框 / RuntimeControl 三处；Desktop 只在 chat 顶栏 | “Harness on this phone / Built-in harness / Harness in Termux / This phone”四个近义名；用户难以找到桌面和项目 |
| Host pill 去向不直观 | 抽屉 Harness pill 点击打开 Settings（`DrawerHeader.kt:112-119,677`），不是切主机/连接页；Connect 头部也有设置齿轮（`ConnectContent.kt:569-575`）；Ctrl+, 打开 Settings（`docs/ADAPTIVE.md`） | 齿轮/pill/快捷入口都到 Settings，但 Settings 没有“连接/主机切换”的清晰入口；断开/重连埋在 Connection 卡 |
| 设置与更新/支持交错 | 应用更新在 About 卡内（`SettingsScreen.kt:480-483`）；支持/小费也在 About；版本号、更新开关、GitHub 发布检查、赞助行一起滚动；GitHub 自动更新弹窗又在全局出现 | 更新不是独立分类；Play 下 About 内更新行消失，只剩小费，层级不稳定 |
| 页面内 overlay 与全局 overlay 混用 | 设置子页（Models/HarnessSettings/Plugins/Addons/RuntimeSetup/Control/Projects）多以 boolean state 在页面内覆盖；Models 是全局 host 跨路由；Runtime overlay 全局；Add-ons 既可从设置内打开也可从聊天 hold 菜单内打开；`UiAddonsLayer` 内会再 `UiAddonsScreen` | 同一子页不同入口的返回/关闭/状态保持行为可能不同；新增入口成本高 |
| 无统一返回/导航模型 | 所有子页用 `if (open) XScreen(onClose = { open = false })` 和 `rememberSaveable`（`SettingsScreen.kt:493-504`、`MainScreen.kt:395` 等）；没有 back stack/route id | 无法从通知/外部深链到具体设置/页面；系统 back 行为依赖各页自处理；测试/文档难以索引页面 |

### 3.3 目标 IA：主壳与抽屉分组

保留 4 个根路由（Connect/Main/Settings/Pair）与现有所有入口；主抽屉从“会话列表 + 操作大杂烩”整理为 5 个清晰区：

1. **顶部主机栏**：Mascot/DSH 品牌 + Harness 状态 pill（显示当前主机/连接阶段）；pill 点击进入 **设置 → 连接与主机**（保留齿轮直达设置；在宽屏可直接弹主机切换 sheet 作为增强）；Pin（仅可停靠列表）+ Settings 齿轮。保留 `contentDescription="Settings"` 与现有 testTag/尺寸行为。
2. **主操作**：底部 StartTaskBar 保留（新任务）；More 菜单只保留创建/列表操作：New session、New workspace、Sort×3（窄时折叠）、Refresh、Disconnect；**把管理型入口移出 More 菜单**（详见第 4 节）。
3. **会话区**：标题 “Sessions” + 搜索按钮/搜索框；筛选 chips 保留 **All / Running / Needs you** 三枚（加计数）；**Archived 从 chips 移除**，归档会话改由 Overflow 或“会话数据”子页进入（Drawer 里可保留一个“Archived”次级项，但不与筛选并列成第 4 个 chip）；NeedsYou 卡固定在列表上方（短抽屉折叠成 NeedsYouStrip 的行为保留）；按工作区/日期分组的会话列表与拖动排序保留。
4. **工具/管理区（新增分组标题，可折叠）**：`Workspaces`（harness 工作区管理；原 ink_chat_workspaces 文案改为 “Workspaces/工作区”，key 保留）；`Automations`（原 harness_automations）；`Projects on this phone`（仅内置 Harness；projects_title）；`Archived`（归档会话管理）；`Desktop`（仅 GitHub，入口从 chat 顶栏提升到次级导航，同时保留顶栏按钮作为快捷入口）；`Add-ons`/`Plugins` 留在 Settings 的扩展与工具分类，抽屉不重复放，避免再次膨胀。
5. **底部**：StartTaskBar（“Start a task on <host>…” + 发送箭头）。

**保留与改道**
- 保留：抽屉齿轮、Harness pill、Ctrl+,、Connect 齿轮 → 都落到 Settings（行为不变）；New session 仍可从 More/StartTaskBar/Ctrl+N 打开。
- 改道：More 中的 Workspaces/Automations/Projects on this phone/Archived 进入工具区；Connect 的 auto-connect 详细选项收敛到 Settings → 连接与主机 → 自动连接（Connect 页保留当前模式的快捷摘要/跳转，去除重复编辑）；Desktop 新增 Settings 入口，保留聊天顶栏按钮。
- 文案：保留 key `ink_chat_workspaces`，把 11 个 locale 的值改为 “Workspaces/工作区” 类词；`projects_title` 保持 “Projects on this phone/手机上的项目”；新增工具区 group heading 的 shared key（见 3.7）。

### 3.4 目标 IA：设置页标准分类（7 类 + 内部小节）

将 Settings 改为 **分类首页 + 子页**（M3 列表：ListItem 带 leading icon/chevron；顶部大标题 TopAppBar；分类页内每类为 section header + ListItem/Switch/segmented）。建议固定 7 个一级分类：

| # | 分类（建议英文名） | 小节 / 内容（全量映射见 3.5） | 入口与条件 |
|---|---|---|---|
| 1 | **连接与主机** Connection & hosts | 当前主机（状态/connected to/host home/协议/只读提示/Disconnect）；自动连接（auto last/LAN/loopback/relay；自动启动内置 Harness；Termux 自动启动）；后台与通知（keepConnectedInBackground + 通知 turn/goal/action）；Harness 设置入口（→ HarnessSettingsScreen：Web search/Shell/Subagents/Agent loop/Session log/Generic） | 始终显示；自动启动内置/相关行在 GitHub 或 Termux 安装时显示；Disconnect 仅连接时；Harness 设置仅 connected 且可用 |
| 2 | **外观与交互** Appearance & interaction | 主题与颜色（light/dark/system、7 accent + Custom picker、True black、Reset appearance）；文字与触感（Text size、Haptic feedback + 强度/试听面板）；语言（Language）；聊天显示（Follow streaming、默认发送模式、Work steps） | 始终；AMOLED 仅暗色有效；haptics 依赖设备能力（现有 HapticsPanel 提示） |
| 3 | **模型与语音** Models & voice | 模型与 API 密钥（→ ModelsScreen：providers/key/base URL/检验/移除等全量）；DeepSeek 账号（→ AccountPageScreen：登录/退出/余额，来自原 Harness 设置 Account 页）；余额显示（BalanceCurrencyRow → BalanceCurrencySheet）；翻译与听写（Auto-translate thought process、Dictation button、Dictation 语言） | Models/Account 依赖 connected（保持现条件）；Account 依赖 harness account capability；Dictation 依赖语音服务能力（沿用现有可用性提示）；余额始终可在本机设置 |
| 4 | **扩展与工具** Extensions & tools | 插件与市场（Plugins → PluginManagerScreen：Installed/Discover/Bundle detail/Market entry/Markets sources/安装确认；无 pluginManagement 时仍走只读 PluginsSheet）；Add-ons/界面扩展（showUiAddons + UiAddonsScreen 管理目标）；自动化（→ AutomationScreen 的入口，抽屉/Details 也保留快捷入口） | Plugins 依赖 capability；Add-ons 依赖 ui-addons 发现；Automations 依赖 automation capability（不支持时沿用现有 toast/隐藏） |
| 5 | **内置运行时** Built-in runtime | 内置 Harness（BuiltInSettingsSection：状态/Set up/Start/Stop/Manage → RuntimeSetupPage/RuntimeControlPage 全部选项、更新、存储、日志）；手机项目（→ ProjectsPage：empty/clone/import/export/save/rename/delete/open Files/Start session）；桌面（→ DesktopOverlay/DesktopContent：安装/启动/停止/查看器）；其他运行方式（Termux 卡：连接/启停/Open Termux/自动启动） | GitHub 显示内置/项目/桌面/运行时更新；Play 只显示 Termux（若安装）并在需要时显示说明；不能引用 github-only 类，沿用 distribution seam |
| 6 | **数据与更新** Data & updates | 会话与主机数据（Archived sessions → 独立归档页；Forget remembered harnesses；Forget which session to open，保留全部确认框与提示）；应用更新（仅 GitHub：Check for updates/Notify/Check now/状态/UpdatePanel/安装流程；从 About 移入） | Archived 数据始终；更新行仅 GitHub；Play 此小节只保留数据操作 |
| 7 | **关于与支持** About & support | 版本与协议（version + protocol baseline）；支持（GitHub “Project on GitHub” sponsor 行 / Play “Leave a tip” → TipSheet） | 始终；Support 行按 flavor 不同（现有 SupportSettingsRows seam）；不凭空新增功能 |

说明：分类名按用户给的建议做微调（“模型与语音”合并了账号/翻译/听写，“扩展与工具”涵盖 Plugins/Add-ons/Automations）；所有原有 `SettingsCard` 内部条目都在表中有归属，没有删功能。Archived 不再作为 Settings 顶部的平级 tab，而是 数据与更新 下的独立页（旧入口保留重定向，见 3.6）。

### 3.5 现有功能项全量迁移映射

#### 3.5.1 设置卡片/设置项 -> 目标

| 现有项（string key） | 现位置 | 目标分类/小节 | 迁移动作 |
|---|---|---|---|
| `settings_language`（LanguageRow，11 locale 选择） | General | 外观与交互 → 语言 | 移动；保留 key |
| `balance_currency_title`（BalanceCurrencyRow/Sheet + 汇率来源） | General | 模型与语音 → 余额显示 | 移动；保留 key |
| `settings_appearance`（主题+accent+AMOLED+字号+haptics+reset 全部） | Appearance 卡 | 外观与交互 → 主题与颜色 / 文字与触感 | 拆分小节但保留同一页组件；AccentPickerSheet/HapticsPanel 复用；保留所有 key |
| `settings_chat` 下 `followStreamingReply`、默认发送模式、`settings_work_steps` | Chat | 外观与交互 → 聊天显示 | 移动；保留 key |
| `settings_auto_translate_reasoning` | Chat | 模型与语音 → 翻译与听写 | 移动；保留 key 与可用性提示 |
| `voice_setting_title`、`voice_language_title`（Dictation） | Chat | 模型与语音 → 翻译与听写 | 移动；保留语音说明与语言 sheet |
| `settings_connection`（状态/host/disconnect + 确认框） | Connection | 连接与主机 → 当前主机 | 移动；保留确认框与状态语义 |
| `connect_auto_last`、`connect_auto_lan`、`connect_auto_loopback` | Settings Connection + Connect Auto | 连接与主机 → 自动连接 | **合并重复编辑**：以 Settings 为唯一编辑处；Connect 保留模式内摘要/速控并共享同一状态与文案 key；保留现有 key；`connect_auto_relay`（Connect only）并入 |
| `connect_auto_relay` | Connect Auto（Settings 无） | 连接与主机 → 自动连接 | 新增到 Settings（复用 key） |
| `connect_auto_start_loopback`（Termux 自动启动） | Connect Auto + Settings Termux | 连接与主机 → 自动连接（Termux 小节） | 去重；保留 key，仅 Termux 安装/模式相关时显示 |
| `runtime_switch_auto_start`（autoStartBuiltInHarness） | Connect Auto + Settings runtime 卡 + RuntimeControl options | 连接与主机 → 自动连接 / 内置运行时 → Options | 单值同源；保留开关在自动连接与 RuntimeControlPage 均可调（或 RuntimeControl 只读链接）并明确唯一主入口，避免漂移 |
| `settings_notifications_*`（turn/goal/action） | Notifications | 连接与主机 → 后台与通知 | 移动；保留 key |
| `settings_background`（keepConnectedInBackground） | Notifications | 连接与主机 → 后台与通知 | 移动（从通知卡解耦）；保留 key 与提示 |
| `models_title`（ModelsSettingsRow） | Models 卡 | 模型与语音 → 模型与 API 密钥 | 保留子页与行；ModelsScreen 全量功能不变 |
| `hs_title`（HarnessSettingsRow） | Harness settings 卡 | 连接与主机 → Harness 设置 | 保留子页；Web search/Shell/Subagents/Agent loop/Session log/Generic 页全保留 |
| HarnessSettings Account 页（`acct_*`） | HarnessSettings pages 列表 | 模型与语音 → DeepSeek 账号 | 提升为独立行/子页；若 HarnessSettingsScreen 仍被访问，保留路由/别名并在原列表隐藏 Account 或标注已移动（避免双入口） |
| `settings_termux`/`runtime_card_title`（内置卡 + Termux 卡） | Runtime 两张卡 | 内置运行时（GitHub）/ 其他运行方式（Termux） | 拆成两个命名清晰的小节；内置卡用 `runtime_card_title`，Termux 用 `runtime_termux_heading`；旧 `settings_termux` key 保留兼容 |
| `ua_title`（Add-ons 设置卡 + UiAddonsScreen） | Add-ons 卡 | 扩展与工具 → Add-ons | 移动；保留开关、目标 picker、发现/刷新 |
| `settings_plugins`/`ux_a_manage_plugins`/PluginsSheet | Plugins 卡 | 扩展与工具 → 插件与市场 | 移动；保留 PluginManagerScreen 全量，及低能力 PluginsSheet |
| `harness_automations`（AutomationScreen） | Drawer More + Details | 扩展与工具 → 自动化 | 增加设置入口；抽屉/Details 快捷入口保留，不丢 |
| `settings_data` 下 forget hosts/clear last sessions | Data | 数据与更新 → 会话与主机数据 | 移动；保留两个确认框与 toast |
| `settings_about_version` | About | 关于与支持 → 版本与协议 | 保留 |
| `settings_update_*`/UpdatePanel/UpdateDialog/UpdatedDialog | About（GitHub） | 数据与更新 → 应用更新 | 移动；更新逻辑/通知/弹窗不变；Play 无此项 |
| `support_sponsor_row` / `support_tip_row` + TipSheet | About（按 flavor） | 关于与支持 → 支持 | 移动；保留链接/TipSheet |
| Settings 顶部 `Archived` tab | Settings 页签 | 数据与更新 → 已归档会话 | 提取为独立子页；移除顶部 tab；旧 `PAGE_ARCHIVED`/入口重定向（见 3.6）；Drawer Archived 筛选保留可用 |

#### 3.5.2 AppSettings 32 个持久化字段的全量核对（保证不丢设置）

`app/src/main/java/com/labteto/dshmobile/connection/AppSettings.kt:10-130` 共 32 个字段；每个字段现有编辑入口与目标分类如下：

| 字段 | 现有编辑入口 | 目标分类 |
|---|---|---|
| `autoConnectLast` | Settings Connection + Connect Auto | 连接与主机 → 自动连接 |
| `autoConnectLan` | Settings Connection + Connect Auto | 连接与主机 → 自动连接 |
| `autoConnectLoopback` | Settings Connection + Connect Auto | 连接与主机 → 自动连接 |
| `autoConnectRelay` | Connect Auto（Settings 无） | 连接与主机 → 自动连接 |
| `autoStartLoopbackHarness` | Connect Auto + Settings TermuxCard | 连接与主机 → 自动连接 / 内置运行时 → Termux |
| `autoStartBuiltInHarness` | Connect Auto + Settings runtime 卡 + RuntimeControlPage options | 连接与主机 → 自动连接 / 内置运行时 → Options |
| `connectMode` | Connect 模式 Segmented | Connect（保留，不搬到 Settings；Connect 页内） |
| `keepConnectedInBackground` | Settings Notifications | 连接与主机 → 后台与通知 |
| `notifyTurnComplete` | Settings Notifications | 连接与主机 → 后台与通知 |
| `notifyGoal` | Settings Notifications | 连接与主机 → 后台与通知 |
| `notifyNeedsAction` | Settings Notifications | 连接与主机 → 后台与通知 |
| `themePreference` | Settings Appearance | 外观与交互 → 主题与颜色 |
| `themeAccent` | Settings Appearance（swatches + AccentPickerSheet） | 外观与交互 → 主题与颜色 |
| `themeCustomAccent` | AccentPickerSheet | 外观与交互 → 主题与颜色 |
| `amoledBlack` | Settings Appearance | 外观与交互 → 主题与颜色 |
| `fontSize` | Settings Appearance | 外观与交互 → 文字与触感 |
| `hapticsEnabled` | Settings Appearance / HapticsPanel | 外观与交互 → 文字与触感 |
| `hapticStrength` | HapticsPanel | 外观与交互 → 文字与触感 |
| `localeOverride` | Settings General LanguageRow | 外观与交互 → 语言 |
| `knownPorts` | 非用户直接编辑（连接端口记忆/loopback 端口） | 不移动；属于连接数据 |
| `updateCheckEnabled` | Settings About UpdateSettingsRows（GitHub） | 数据与更新 → 应用更新 |
| `updateNotifyEnabled` | Settings About UpdateSettingsRows（GitHub） | 数据与更新 → 应用更新 |
| `dismissedUpdate` | 内部状态（用户 Later 记录） | 不移动；内部 |
| `followStreamingReply` | Settings Chat | 外观与交互 → 聊天显示 |
| `defaultDeliveryMode` | Settings Chat | 外观与交互 → 聊天显示 |
| `workStepDisplay` | Settings Chat WorkStepDisplayPicker | 外观与交互 → 聊天显示 |
| `autoTranslateReasoning` | Settings Chat | 模型与语音 → 翻译与听写 |
| `showUiAddons` | Settings Add-ons | 扩展与工具 → Add-ons |
| `dictationEnabled` | Settings Chat DictationSettingsRows | 模型与语音 → 翻译与听写 |
| `dictationLanguage` | Settings Chat + 聊天内 DictationLanguageSheet | 模型与语音 → 翻译与听写（chat sheet 保留） |
| `dictationNoticeSeen` | 内部一次性提示状态 | 不移动；内部 |
| `balanceCurrency` | Settings General BalanceCurrencyRow/Sheet | 模型与语音 → 余额显示 |

说明：32 个字段全部有归属；`connectMode`、`knownPorts`、`dismissedUpdate`、`dictationNoticeSeen` 保持原有行为位置，其余只在分类上移动，不改存储 key 和语义。

#### 3.5.3 非设置页面与入口归属

| 现有入口/页面 | 目标归属 | 保留/改道 |
|---|---|---|
| Drawer More：New session/New workspace/Sort/Refresh/Disconnect | 会话区/抽屉主操作 | 保留 |
| Drawer More：Workspaces/Automations/Projects on this phone | 抽屉“工具/管理”区（+ Automations 也保留 Details 入口） | 提级；保留原对话框/页面 |
| Drawer More：Projects on this phone（内置） | 工具区 + Settings 内置运行时 → 手机项目；新会话对话框里的项目起手式保留 | 保留 key/流程 |
| Drawer filter Archived / Settings Archived tab | 抽屉保留轻量归档筛选（上下文筛选）；Settings Archived 改为 数据与更新 → 已归档会话子页 | Settings tab 迁移；旧入口重定向 |
| Connect This phone 卡（内置 + Termux）/ 设置内置卡 / Termux 卡 / 更新通知 overlay / chat notice | Settings → 内置运行时（统一管理入口）；Connect 保留运行状态与快捷 Start/Stop/Set up（核心任务流） | 重复管理页收敛到 runtime hub，快捷操作保留 |
| Desktop（chat 顶栏 monitor 按钮） | Settings → 内置运行时 → 桌面；chat 顶栏按钮保留为快捷入口 | 新增可发现入口（GitHub） |
| ModelsScreen（全局 overlay，Settings/提示/聊天 sheet 内入口） | Settings → 模型与语音 → 模型与 API 密钥；聊天/Details 模型切 sheet 不改；模型未就绪提示保留 deep link | 保留全局 host 与所有上下文入口 |
| HarnessSettingsScreen（Settings 行） | Settings → 连接与主机 → Harness 设置；Account 页提升到 模型与语音（原 Harness 设置列表可保留兼容别名） | 保留全部页面与校验控件 |
| PluginManagerScreen（Settings Plugins） | Settings → 扩展与工具 → 插件与市场；Installed/Discover/Bundle detail/Market entry/Markets sources 不变 | 保留低能力 PluginsSheet |
| UiAddonsScreen（Settings + 聊天 hold 菜单） | Settings → 扩展与工具 → Add-ons；hold 菜单入口保留 | 保留 |
| Pair 页与 QR 扫描 | Connect → Relay 模式（原路径不变） | 不移动 |
| 更新通知/UpdateDialog/UpdatedDialog（全局） | 数据与更新 → 应用更新；全局弹窗保留（GitHub） | 保留 |
| 小费/Sponsor | 关于与支持 → 支持（GitHub/Play 各自实现） | 保留 |
| 连接页 header 设置齿轮 / 抽屉 gear / pill / Ctrl+, | 全部仍进入 Settings；pill 进入“连接与主机”或 Settings 首页（见 3.3，行为需写测试） | 保留入口，明确目的地 |

### 3.6 重定向 / 保留入口策略

当前应用没有 URL/deep link 路由（全为内存 state），因此“重定向”主要是**保留旧入口并映射到新目的地**，以及升级/进程恢复时的状态兼容：

1. **不改根路由**：`RootRoute { Connect, Main, Settings, Pair }` 保持；`rootRouteOf` 行为不变；AppRoot 的 `showSettings/showPair`、ModelsScreenHost、BuiltInOverlays、UpdatesHost 继续挂在全局。
2. **旧入口全部保留并对齐**：抽屉 gear/pill、Connect 齿轮、Ctrl+,、聊天模型 chip、Details Models/Permissions/Presets、聊天 toolbar workspace/desktop、聊天 hold 菜单 Add-ons、Drawer Archived 筛选、Harness 设置旧页面、Play 的旧 PluginsSheet 等继续可用；不改任何现有 `testTag`、`contentDescription` 或按钮语义（见 3.8）。
3. **设置内部旧路径兼容**：把 Settings 页签拆为分类首页后，若旧状态（例如 `PAGE_ARCHIVED` 的 rememberSaveable 值、设置子页参数）仍可能进入，做 key 映射：`archived -> 数据与更新/已归档`；`models -> 模型与语音/模型与 API 密钥`；`harnessSettings -> 连接与主机/Harness 设置`；`plugins`/`addons`/`runtime` 同理。在新 Settings 中保留 `SettingsDestination` enum + 旧字符串解析函数并用单测锁定映射。
4. **相等功能不重复编辑**：auto-connect 的多个编辑点收敛到 Settings（Connect 保留同源摘要/跳转或只保留当前模式相关操作）；Archived 不再同时是 Settings 顶部 tab；Account 从 Harness 设置列表迁出后不在两个地方重复编辑（可保留“旧链接”内部跳转到新页）。
5. **确认/关闭行为不变**：所有返回、关闭、Back、Esc、Predictive Back、sheet hide 动画（`LocalDsSheetHide`/`ds-sheet-close`）在改版中保留同等行为；子页面关闭回到进入它的地方（现有 `onClose` 语义保留）。
6. **迁移可回退**：先在新 Settings 中保留旧 `SettingsScreen` 入口/开关（开发期）并逐步切默认；每一类迁移后跑对应字符串与 UI 测试。最终删除旧卡片布局时，保留旧文案 key 与字符串资源，不做破坏性删除（避免破坏译文与测试）。

### 3.7 字符串 key 与 11 locale 影响

**现状**
- App：11 个 locale（`values` 基 + `ar/bn/es/fr/hi/pt/ru/th/ur/zh-rCN`），34 个 `strings*.xml`/locale，共 **1,569 key**（其中 3 个 `translatable="false"`：`app_name`、`appearance_custom_hex_placeholder`、`team_task_state_line`；每 locale 实际译文 1,566 key）。
- sharedUi：`sharedUi/src/commonMain/composeResources/values*/strings.xml` 11 份，每份 **667 key**，由 `tools/shared-strings/sync.mjs` 从共享代码 `Res.string.*` 引用推导并保持与 App 对应文案一致；`SharedResourcesTest` 校验 11 locale 的 key 精确集合、占位符 `%1$s` 形式、Android/shared 两份副本完全一致、字体与吉祥物字节一致。
- 构建约束：`app/build.gradle.kts:131-143` 把 `MissingTranslation`、`ImpliedQuantity` 设为 lint error；`HarnessSettingsStringsTest`/`UiAddonsStringsTest`/`AccountStringsTest` 校验其各自文件在 11 locale 的 key 全等、参数一致、无 em/en dash（其中 UiAddons 还检查无 ` - `）；`docs/IOS.md` 约定共享 key 更新流程。

**建议新增的 key（App 模块，适用于设置首页 7 分类；11 locale 全部补齐）**

| 建议 key | 英文草案 | 用途 |
|---|---|---|
| `settings_category_connection` | Connection and hosts | 分类 1 标题 |
| `settings_category_appearance` | Appearance and interaction | 分类 2 标题 |
| `settings_category_models_voice` | Models and voice | 分类 3 标题 |
| `settings_category_extensions` | Extensions and tools | 分类 4 标题 |
| `settings_category_runtime` | Built-in runtime | 分类 5 标题 |
| `settings_category_data_updates` | Data and updates | 分类 6 标题 |
| `settings_category_about_support` | About and support | 分类 7 标题 |
| `settings_section_auto_connect` | Auto-connect | 分类 1 小节 |
| `settings_section_background` | Background and notifications | 分类 1 小节 |
| `settings_section_theme` | Theme and color | 分类 2 小节 |
| `settings_section_text_touch` | Text and touch | 分类 2 小节 |
| `settings_section_chat_display` | Chat display | 分类 2 小节 |
| `settings_section_account_voice` | Account, translation and dictation | 分类 3 小节 |
| `settings_section_extension_manage` | Manage plugins and add-ons | 分类 4 小节 |
| `settings_section_runtime_manage` | Runtime and projects | 分类 5 小节 |
| `settings_section_termux` | Other ways to run (Termux) | 分类 5 小节；可直接复用 `runtime_termux_heading` |
| `settings_section_session_data` | Sessions and hosts | 分类 6 小节 |
| `settings_section_app_updates` | App updates | 分类 6 小节（仅 GitHub 使用） |
| `settings_section_support` | Support | 分类 7 小节；可复用 `support_*` |
| `settings_category_summary_*`（可选，7 个） | 每类一句话说明 | 设置首页可读性；非必需，避免 churn 可暂缓 |
| `settings_archived_page_title`（可选） | Archived sessions | 归档子页标题；可复用 `chatlist_archived` |

**建议新增的 sharedUi key（主抽屉工具区；需 11 locale + `node tools/shared-strings/sync.mjs`）**

| 建议 key | 英文草案 | 说明 |
|---|---|---|
| `chatlist_tools` / `chatlist_manage` | Tools / Manage | 工具/管理分组标题（二选一，团队定稿） |
| `chatlist_desktop`（可选，复用 `desktop_title`） | Desktop | 工具区 Desktop 入口可复用 `desktop_title`（已有 shared key） |
| `chatlist_archived_manage`（可选） | Archived sessions | 工具区归档入口可复用 `chatlist_archived`，加新 key 仅当需要与筛选 chip 区分 |

**修改现有 key 的取值（不改 key 名）**
- `ink_chat_workspaces`：共享英文值现为 `Projects`（`sharedUi/.../values/strings.xml`），建议 11 locale 统一改为 “Workspaces/工作区/…”，与 `projects_title`（“Projects on this phone/手机上的项目”）区分；这是 shared key，需同步 sharedUi 11 份并跑 `SharedResourcesTest`，同时更新使用该文案的测试预期（当前测试硬编码 “Settings”“Sessions” 而非 Projects，影响小但需 grep 检查）。
- `settings_termux`：现同时用于内置 runtime 卡标题（`BuiltInSettingsEntry.kt:69`）和 Termux 卡（`SettingsScreen.kt:353` fallback）；迁移后内置卡用既有 `runtime_card_title`，Termux 用既有 `runtime_termux_heading`，`settings_termux` 可保留为兼容 key。
- `settings_general`/`settings_chat`/`settings_connection`/`settings_notifications`/`settings_harness`/`settings_data`/`settings_about`：作为旧卡片标题的 key 保留（新分类可复用或降级为子节），不删除，防止译文/测试/外部引用断裂；若新分类不复用，保留成本低。

**影响面与流程**
1. 新 key 在 App 的 11 个 `values*/strings*.xml` 中同时加入（建议放在 `strings.xml` 或新建 `strings_settings_ia.xml` 并同样复制到 11 目录；不要放进 `strings_harness_settings.xml`/`strings_ui_addons.xml`/`strings_account.xml`，因为对应测试要求该文件所有 key 必须分别以 `hs_`/`ua_`/`acct_` 开头）。
2. 共享 UI 需要的新 key：先补 App 11 locale 英文源/译文，再在 sharedUi 代码中使用 `Res.string.<key>`，运行 `node tools/shared-strings/sync.mjs` 写入 shared 11 份；不要往 shared 文件留未使用 key（`SharedResourcesTest` 的 exact-set 断言会失败）。
3. lint `MissingTranslation`/`ImpliedQuantity` 必须过；所有占位符用 `%1$s/%2$d` 形式；检查英文/译文 no em/en dash 规则（现有只在 hs/ua/acct 测试中强制，建议新增设置字符串同类测试）。
4. RTL（ar/ur）与泰语/印地语/孟加拉语长文案在分类标题/子标题/列表项需走截断与换行测试；新分类名要避免超长挤压 trailing chevron/开关。
5. 不改/不删已有 key 的 300+ 处引用；若要重命名 key，先新增 alias 与临时映射，迁完调用点与测试后再清旧 key。

### 3.8 风险与约束（含 sharedUi / Play / 测试守卫）

| 风险 | 具体事实 | 缓解 |
|---|---|---|
| **sharedUi 同时影响 Android 与 iOS** | `sharedUi/src/commonMain` 被 Android App 与 iOS `DshApp` 链接（`sharedUi/build.gradle.kts:5-37`、`docs/IOS.md`）；共享内容含 theme/components/main shell/connect/pair；`commonMain` 不能引入 androidx material-icons（当前 0 导入）或 Android API；iOS 已有自己的 `DshApp`、`IosMainPage`/`IosChatPane` 与模拟器截图脚本。`SharedUiHasNoKtorOnTheAndroidPathTest` 禁止共享代码碰 Ktor。 | P0/P1 动 sharedUi 前确认 iOS 构建（macOS CI）：`-Pdsh.iosOnly=true :sharedUi:compileKotlinIosArm64 :sharedUi:compileKotlinIosSimulatorArm64` 与 `:sharedUi:iosSimulatorArm64Test`；Material3 for CMP 1.9.0 的 API 子集要先验证（与 Android Material3 1.4.0 同源）；避免 iOS 也吃不到的动态取色直接放 commonMain（用 expect/actual 或平台注入 theme）；iOS 暂无 Settings，Settings IA 重写放 app 模块即可不影响 iOS。 |
| **Play / GitHub 两个 flavor** | `app/build.gradle.kts:46-68` 用 source set 切分；runtime/desktop/更新 UI 仅在 `src/github`；Play 有 `src/play` 替身（`SettingsSections.kt`、`SupportSettingsRows.kt`、`ChatSeams.kt`、`BuiltInOverlays.kt`、`BuiltInConnectImpl.kt`）；`tools/play/check-play-apk.sh` 会检查 Play APK 不含 `ui/update/`、runtime/proot/updater 类与权限。 | 新设置分类必须通过现有 distribution seam 判断显示，不在 main 直接 import github 类；新增桌面/运行时入口只放 github seam；每次跑 `:app:assemblePlayDebug` + `check-play-apk.sh` + `:app:testPlayDebugUnitTest`；`lintGithubDebug`/`lintPlayDebug` 都要绿。 |
| **testTag / contentDescription / 字符串不可破坏** | 现有测试硬编码英文 “Settings”（`DrawerBrandRowTest`）、`Sessions`（`DrawerTitleRowTest`）、`Skills (10)`（`SheetScreenshotTest`）等；生产 testTag 常量：`ds-sheet-close`、`HOLD_MENU_TAG`、`list-open-hint`、`list-resize-handle`、`workspace-more-$key`/`workspace-collapse-$key`、`DESKTOP_*`、`usage-*`/`quota-*`、`account-*`、`balance-currency-*`、`settings-balance-currency`、`UI_ADDONS_HERE_TAG`、`DROP_HIGHLIGHT_TAG` 等 26 处生产调用（测试另有 66+ 调用）。 | 组件替换时把 testTag 放回 outermost semantics 节点并跑全部 androidTest；保持 “Settings”“Sessions” 等关键标签/文案或同步更新测试；旧 strings key 保留；`WindowRulesTest` 若改 DsDialog→M3 AlertDialog 需同步改规则/自检；`DsIconsMatchMaterialTest`/`DsIconsTest`/`FeatherIconsTest` 约束图标不可随意删；不要删除 `SharedResourcesTest` 要求的字体/吉祥物副本。 |
| **导航/状态回归** | 手写路由 + 无 back stack；`rememberSaveable` 状态分布广；全局 overlay（Models/runtime/desktop/updates）叠在根切换之上；Drawer 与 Details 手势/返回/PredictiveBack（`MainScreen.kt:443-542`）；AdaptiveShell 可在折叠/旋转时重排并保持状态（`AdaptiveShell.kt:105-342`）。 | 改动前记录路由/返回矩阵；保留 `RootRoute`/`rootRouteOf` 单测（`RootRouteTest.kt`）；新 Settings 分类用稳定的 destination enum；用 `rememberSaveable`/状态提升避免切页丢输入；在各形态（compact/medium/expanded/tabletop）跑 AdaptiveShell/导航测试。 |
| **可访问性与字体回归** | 当前有 2dp focus ring、liveRegion、48dp 局部测试、WCAG accent/caption 测试，但没有全量覆盖；大字号/长语言 + 固定高度/`maxLines=1` 易裁切（`DsButton` 固定 `height`）；M3 组件默认触达 48dp 但也可能被自定义 `height`/`clip` 覆盖。 | 在设计 token 层固定最小高度/触达；用 UI 测试对模板/关键行断言 semantics bounds ≥48dp；保留并扩展现有 RTL/2× fontScale 测试到新 Settings/Models/Runtime；保留 `FocusRing`/焦点行为或替换为 M3 统一 ripple+focusIndicator 后测试键盘。 |
| **视觉/文案/截图工作量** | `README.md`/多语言 README 与 `docs/images`（Ink 截图 1080×2340、旧图 498×1080、releases/on-device 多套）需重拍/更新；`docs/images/ink/story-*.html` 等设计故事文件引用旧系统；iOS 模拟器场景截图在 CI 校验存在；无截图 baseline diff 工具。 | 先建立 before 截图基线（key screens×light/dark×compact/expanded×RTL/2x）；按 P0→P1→P2 分阶段更新 docs/images 和 README UI 文案（“Ink design” 等描述）；把 screenshots 纳入新回归工具（见 5.4）。 |
| **依赖/版本约束** | `libs.versions.toml` 注释：Compose BOM 2026.05.01（Compose 1.11.2 / Material3 1.4.0）、CMP 1.11.1（Material3 1.9.0）、compileSdk 35、AGP 8.7.3、Kotlin 2.3.21；CMP 版本限制不能随意升 Material3（1.12 需更高 compileSdk/AGP）。 | P0 以现有版本可用的 M3 能力为准（Material3 1.4.0/CMP 1.9.0）；如必须用新版 M3 Expressive/MotionScheme API 或 dynamic color，需要单列升级评估（compileSdk/AGP/iOS CI 全量验证），不混入纯 UI 重构。 |

## 4. 优先级计划

### P0：主题与组件底座（先做，决定后续自动收益）

**P0.1 主题重构（`sharedUi/src/commonMain/kotlin/com/labteto/dshmobile/ui/theme/`）**
- 文件：`Color.kt`、`Theme.kt`、`Type.kt`、`Shape.kt`、`Spacing.kt`、`Animation.kt`、`Appearance.kt`、`AccentDerivation.kt` + 平台 `Type.android.kt`/`Type.ios.kt`。
- 目标：
  1. 建立完整 M3 `ColorScheme`（所有角色显式赋值，补全目前缺失的 tonal roles；提供 `success`/`warn` 扩展 token，或映射到 MD3 的 error/tertiary 容器体系，避免默认色泄漏）；从现有 Ink/Paper 与 accent 预设生成 seed/tonal 映射；Android 12+ 可选动态色（通过平台注入，iOS 回退品牌 seed）；继续支持 AMOLED、用户自定义 accent、字号、触感、浅/深/系统设置迁移（保留存储 key）。
  2. 保留 `DsColors` 作为兼容层（字段映射到 M3 roles + app 扩展角色），让 569 处 `DsTheme.colors` 在组件迁移前仍可编译运行；同时把 `DsType/Spacing/Shapes` 映射为 M3 值，清理 `ContextMeter.kt`/`DetailsPanel.kt` 对 `Ds.` 原始调色板的 8 处直读。
  3. `DsTypography` 补全 15 个 M3 角色（保留 Geist/Geist Mono），`DsMaterialShapes` 改为 M3 标准或明确的双层 map（M3 默认 + 品牌覆盖），采用 M3 MotionScheme（或至少 M3 curve/duration tokens）替代自研 overshoot/0.97 按压（触感保留为独立层）。
  4. `DshTheme` 增补 M3 `LocalRippleConfiguration`/state layer/indication 的统一策略；明确是否保留 `rememberAppIndication`（推荐统一走 M3 ripple + focus indicator，或保留自研 ring 同时让 M3 Surface 也生效，消除两套按压反馈）；确保 `Density.fontScale` 叠加与 11 locale fallback 行高不回归。
  5. 输出「M3 token 映射表」（Color/Typography/Shape/Elevation/State/Motion 对应关系），并用单测锁定（全 role 覆盖、对比度、shape/type 映射）。

**P0.2 组件封装换成 M3 组件（`sharedUi/.../ui/components/`）**
- 优先改 wrapper 而不是全量手改调用点：`DsButton`→M3 Button/FilledTonalButton/OutlinedButton/TextButton（变体名保持，内部映射；移除 0.97 缩放或改为 M3 交互），`DsIconButton`→IconButton，`DsCard`→Card/OutlinedCard，`DsFilterChip`/`DsPill`→FilterChip/AssistChip/InputChip/Badge，`DsSegmented`→SingleChoiceSegmentedButtonRow，`DsTextField`/`DsSearchField`/`InkField`→TextField/OutlinedTextField/SearchBar，`DsBottomSheet`→ModalBottomSheet（保留 `LocalDsSheetHide`/`ds-sheet-close`/返回语义，开启 M3 drag handle/部分展开），`DsDialog`→BasicAlertDialog/AlertDialog（`WindowRulesTest` 更新白名单并保留窗口 insets 修复），`DsToastHost`→SnackbarHost，`ToggleRow/DsSwitch`→M3 Switch，`DsProgress`→Linear/CircularProgressIndicator，`PullToRefresh`→PullToRefreshBox 方案评估，`DsTopBar`→TopAppBar，`DsRowItem`→ListItem，`DsMenu`→DropdownMenu/Menu，`DsSegmented` Role.Tab 场景→TabRow/PrimaryTabRow，`DsIconMenu`/tooltip 对齐 M3，`DsIcons`/`FeatherIcons` 与 Material Symbols 统一（至少补齐 MD3 icon size/optical 规范，iOS 共享侧通过拷贝/资源维持）。
- 所有 wrapper 保留现有 testTag/contentDescription/semantics 与 48dp 触达断言；把 `WindowRulesTest`/`DsIconsMatchMaterialTest`/`SharedResourcesTest` 更新纳入同一提交。
- **自动受益**：所有通过 `DsTheme.colors`/`DsType`/`DsSpacing`/`DsShapes` 着色的页面会随 token 重新着色/排版；M3 组件默认行为（ripple、focus、touch target、无障碍角色、insets、dialog/sheet 返回）通过 wrapper 自动覆盖所有调用点；`DsDialog`/`DsBottomSheet`/`DsButton` 等 wrapper 内部改造后，大多数调用点无需改动即可获得 M3 外观。
- **必须逐屏重写**：仍直接使用 `Modifier.clickable`/自绘 Row 的位置（约 90 处 clickable 中 23 处无 role、手写行/菜单/卡片）、`ChatTopBar`/`SettingsScreen`/`Connect` 等手写头部和布局、所有自绘 Canvas/图形（ContextMeter、PullToRefresh 指示器、Splash、二维码、VNC 等）、自研信息架构（导航/抽屉/设置分类）以及所有硬编码尺寸/形状的页面级装饰。

**P0.3 验证底座**
- 主题矩阵单测（M3 全 color roles 赋值、默认 ColorScheme 差异、浅/深/AMOLED 对比度、11 locale 占位符）；Android/iOS 构建；记录当前 Ink 基线截图（light/dark/AMOLED、compact/expanded、RTL、2× fontScale），作为后续逐屏对比输入。

### P1：主壳 / 聊天 / 设置 / 运行时 / Connect 核心屏幕

| 范围 | 具体文件（基线路径） | 工作内容 | 自动/重写分类 |
|---|---|---|---|
| 主壳与抽屉 | `app/src/main/java/.../ui/AppRoot.kt`、`screens/main/MainScreen.kt`、`ChatListDrawer.kt`、`sharedUi/.../adaptive/AdaptiveShell.kt`、`ShellPlan.kt`、`screens/main/SessionDrawer.kt`、`DrawerHeader.kt`、`DrawerBrandRow.kt`、`DrawerFooter.kt`、`DrawerNeedsYou.kt`、`DrawerSessionRow.kt`、`DrawerWorkspaceGroup.kt`、`WorkspaceSessionSection.kt`、`DrawerDialogs.kt`、`SessionSearch.kt`、`SessionReorder.kt` | 换 M3 NavigationDrawer/NavigationRail/Pane 结构（保留折叠/三栏/可调宽/状态保持）；抽屉 IA 重排（工具区、归档下沉、Projects 命名）；More 菜单减负；保留 gear/pill/Ctrl+/返回手势；M3 DrawerItem/ListItem/TopBar/搜索框 | 底座自动：颜色/字体/按钮/抽屉表面；**必须重写**：抽屉布局/分组/排序菜单/手写行/insets |
| 聊天顶栏/记录/输入 | `ChatTopBar.kt`、`ChatScreen.kt`、`ChatTranscript.kt`、`ChatNodeItem.kt`、`ChatContent.kt`、`ChatToolViews.kt`、`ToolCards.kt`、`ChatToolCards.kt`、`ToolGroups.kt`、`ThinkingPanel.kt`、`Composer.kt`、`ComposerDelivery.kt`、`ComposerDictation.kt`、`PendingAttachment.kt`、`Docks.kt`、`InteractionPanels.kt`、`QuestionComposer.kt`、`Markdown.kt`、`CodeBlocks.kt`、`OutputViewer.kt`、`Sheet*.kt`、`Hold*.kt` | TopAppBar + PrimaryTabRow；Model/Preset/Subagent/Team 入口对齐 M3 chip/list；所有 Sheet 换新 DsBottomSheet（自动获得 M3 sheet）；Dialog 换 M3；Composer 输入框/附件 tray/按钮/进度换 M3；Markdown/代码/工具卡保留自研渲染但按钮/行/chips 用 M3 | 底座自动：按钮/sheet/dialog/颜色/字阶；**必须逐屏重写**：ChatTopBar 布局、tab、模型块、composer 卡片、附件/sheet 行、审批卡布局 |
| 详情面板 | `app/src/main/java/.../screens/main/DetailsPanel.kt`（1,819 行）、`UsageCard.kt`、`JobOutputSheet.kt`、`ChangedFiles.kt`、`SessionFilesTab`、`Trajectory*`、`WorkspacePanels.kt`、`TerminalPanel.kt`、`BrowserTab.kt`、`Preview*` | 分区改为 M3 ListItem/SectionHeader；模型/权限/预设行、Jobs/Subagents/Goal/Queue 行、按钮、Switch 统一 M3；Trajectory/Files/Preview/Terminal 页面头部/按钮/进度/空态统一；保留自绘内容 | 底座自动：卡片/按钮/chips/对话框；**必须逐屏**：详情各卡行布局、Activity 手风琴、UsageCard、文件/预览工具条 |
| 设置与 IA | `app/src/main/java/.../screens/settings/SettingsScreen.kt`、`AccentPickerSheet.kt`、`HapticsPanel.kt`、`BalanceCurrencyPicker.kt`、`WorkStepDisplayPicker.kt`、`DictationSettingsRows.kt`、`AutoTranslateReasoningRow.kt`、`HarnessSettings*`、`ModelsScreen.kt`、`ModelSetupEntries.kt`、`PluginManagerScreen.kt`、`PluginMarket*.kt`、`UiAddons*.kt`、`HarnessFeatures.kt`、`ArchivedSessions.kt`、`AppRoot.kt`、`distribution/SettingsSections.kt`、`SupportSettingsRows.kt`、Android/Play 两个实现 | 按第 3 节拆成 7 类首页 + 子页（Models/HarnessSettings/Account/Plugins/Add-ons/Runtime/Projects/Desktop/Archived/Updates/Support）；M3 ListItem/Switch/Segmented/TopAppBar/Scaffold；更新 11 locale 新 key；迁移映射与重定向；保留全部 32 字段与旧入口 | 底座自动：控件/配色/字阶/对话框；**必须重写**：Settings 整体信息架构、页面路由/分类页、归档子页、Models/Plugins 等自研 FeaturePage 头部与表单行（`SettingsControls` 大量手写字段） |
| Connect / Pair | `sharedUi/.../screens/connect/ConnectContent.kt`（1,500 行）、`ConnectSurfaces.kt`、`InkField.kt`、`ConnectScreen.kt`、`ThisPhoneCard.kt`、`pair/PairContent.kt`、`QrScanSheet.kt`、`app/.../screens/connect/ConnectScreen.kt` | Mode Segmented→M3 SegmentedButton；输入/卡片/按钮/进度/Notice 行 M3 化；SignInSheet 用 M3 sheet；QR 扫描保留相机/ZXing 但页面按钮/对话框/进度 M3；auto-connect 与 Settings 合并（见 IA） | 底座自动：组件外观；**必须逐屏**：Connect 表单布局、Recent/Discovered 卡、Hero/模式切换、Pair/QR 页面 |
| Models / HarnessSettings / Account | `ModelsScreen.kt`、`ModelSetupEntries.kt`、`HarnessSettingsScreen.kt`、`HarnessSettingsPages.kt`、`SettingsControls.kt`、`SecretControl.kt`、`AccountPage.kt` | FeaturePage/TopBar→M3 TopAppBar/Scaffold；文本/数字/选择/列表字段→M3 TextField/ListItem/Radio/Checkbox/Switch；SectionHeader/Notice/对话框统一；NoModels 跳转保留 | 底座自动：controls；**必须逐屏**：页面壳、字段布局/校验/Section 列表、Account 余额/登录状态 |
| Runtime / Desktop（GitHub） | `app/src/github/.../runtime/BuiltInOverlay.kt`、`RuntimeSetupPage.kt`、`RuntimeControlPage.kt`、`ProjectsPage.kt`、`ProjectDialogs.kt`、`BuiltInHarnessCard.kt`、`BuiltInSettingsEntry.kt`、`RuntimeWidgets.kt`、`RuntimeSystem.kt`、`SandboxNotice.kt`、`desktop/DesktopUi.kt`、`distribution/BuiltInOverlays.kt`、`BuiltInConnectImpl.kt`、`ChatSeams.kt` | 全页面 M3 化：TopAppBar、Card、ListItem、TextButton/Button、Switch、ProgressIndicator、Dialog（metered/cancel/remove/delete/go back 等）、Projects 列表/菜单；Desktop 顶部按钮/对话框/工具栏图标与触控；保留 VNC 视图与所有状态机 | 底座自动：控件/颜色/对话框；**必须逐屏**：Setup/Control/Projects/Desktop 的布局、Section/InfoRow、进度与日志、VNC 覆盖工具栏 |
| Extensions（Plugins/Add-ons/Automations） | `PluginManagerScreen.kt`、`PluginMarketBrowser.kt`、`PluginMarketView.kt`、`PluginPresentation.kt`、`UiAddonsScreen.kt`、`AddonTargetPicker.kt`、`UiAddonsLayer.kt`、`UiAddonsHere.kt`、`HarnessFeatures.kt`、`ArchivedSessions.kt` | 统一 FeaturePage 壳与 M3 组件；插件/市场卡片、过滤器、安装确认、权限/错误提示；Add-ons 目标选择器；设置入口归类到 扩展与工具；Play 低能力兜底保留 | 底座自动：控件；**必须逐屏**：PluginManager 页面/列表/详情、Market 卡片、Addons 目标行、Automations 表单 |

**P1 中必须保留的行为**：Connect/Pair 全部连接与配对状态、Models 密钥校验/清除、Harness 设置字段校验/重置/读写保护、运行时安装/更新/回滚/日志、Desktop VNC 输入、聊天 transcript/工具卡/审批/问题/计划评审、抽屉拖动排序/折叠/搜索/NeedsYou、AdaptiveShell 各形态状态保持。

### P2：其余屏幕与细节

- **剩余弹层与二级页面**：`DrawerDialogs.kt`、`ChatDialogs.kt`、`FeedbackDialog.kt`、`ReferencePicker.kt`、`PresetCompositionPage.kt`、`SlashMenu.kt`、`PopupSelectSheet.kt`、`JobOutputSheet.kt`、`TrajectoryInspector.kt`、`SelectTextDialog`/`OutputViewerDialog`、`HoldMenu`、`Image viewer`、`DropdownMenu`/`Tooltip` 全量切换到 M3 包装。
- **自绘内容细节**：`Markdown.kt` 内标题/链接/列表/表格/代码块的排版与 M3 文本角色对齐（保持 GitHub 风格渲染）；`CodeBlocks`/`ToolCards` 内按钮/chip/进度/对话框；`EmptyHero`/`Shimmer`/`StateDot`/`MascotMark` 按 M3 颜色/形状扩展 token 调整；`ContextMeter` 改用 M3 role/semantic 标注；`PullToRefresh` 决定保留品牌指示器还是采用 M3 `PullToRefreshBox` 默认指示器（需产品决策）。
- **设置细节**：AccentPickerSheet/色彩选择器（保留 HSV/Hex，外观与 M3 控件统一）、HapticsPanel 试听按钮、BalanceCurrencySheet、WorkStepDisplayPicker、Dictation rows、时间/区域选择、所有确认/移除对话框、所有 toast 改为 SnackbarHost（或保留品牌但统一 insets/无障碍）。
- **低层清理**：移除/弃用 `DsButton` 等旧组件的自定义实现（或仅保留薄 wrapper）；清理 1,489 处硬编码 `.dp` 中可 token 化的值；清理重复的 `InkField` 与 DsTextField；统一图标资产，删除不再使用的 Feather/DsIcons 条目（先更新图标测试）。
- **文档与截图**：更新 `README.md`/`README.*.md` 的 UI 描述（“Ink design” 等）、`docs/ARCHITECTURE.md` 主题段、`docs/ADAPTIVE.md` 样式引用、`docs/images`（重拍 Ink→MD3；新增 light/dark/AMOLED/compact/tablet/RTL/2x 截图）；iOS 模拟器场景截图预期更新。

### 文件清单汇总（按优先级）

- **P0 主题/基础**：`sharedUi/src/commonMain/kotlin/com/labteto/dshmobile/ui/theme/{Color,Theme,Type,Shape,Spacing,Animation,Appearance,AccentDerivation}.kt`、`sharedUi/src/androidMain/.../theme/Type.android.kt`、`sharedUi/src/iosMain/.../theme/Type.ios.kt`、`sharedUi/src/commonMain/.../ui/components/Ds{Button,Card,BottomSheet,IconButton,IconMenu,FilterChip,Pill,Segmented,SearchField,Scaffold,Window,FullScreenPage,Icons}.kt`、`Overlays.kt`、`ToggleRow.kt`、`InteractionPanels.kt`、`PullToRefresh.kt`、`Pointer.kt`、`Hold.kt`、`ContextMeter.kt`、`app/src/main/.../ui/input/FocusRing.kt`、`distribution/BuiltInOverlays.kt`（seam 保持）。
- **P1 核心屏幕**：`app/src/main/.../ui/AppRoot.kt`、`screens/main/{MainScreen,ChatScreen,ChatListDrawer,DetailsPanel,...}.kt`、`screens/settings/*`、`screens/models/*`、`screens/harnesssettings/*`、`screens/pair/*`、`screens/addons/*`、`screens/connect/ConnectScreen.kt`、`sharedUi/.../screens/main/{SessionDrawer,ChatTopBar,Composer,...}.kt`、`sharedUi/.../screens/connect/*`、`sharedUi/.../screens/pair/*`、`sharedUi/.../adaptive/*`、`app/src/github/.../ui/screens/runtime/*`、`desktop/DesktopUi.kt`、`app/src/github/.../distribution/{SettingsSections,SupportSettingsRows,ChatSeams,BuiltInOverlays,BuiltInConnectImpl}.kt` 与 `app/src/play/.../distribution/*` 对应替身、`PluginManagerScreen.kt`/`PluginMarket*.kt`。
- **P2 其余**：`app/src/main/.../ui/screens/main/{browser,preview,commands}/*`、`Trajectory*`、`WorkspacePanels.kt`、`TerminalPanel.kt`、`ReferencePicker.kt`、`PresetCompositionPage.kt`、`FeedbackDialog.kt`、`JobOutputSheet.kt`、`DrawerDialogs.kt`、`ChatDialogs.kt`、`Sheet*.kt`、`sharedUi/.../components/{Markdown,CodeBlocks,ToolCards,ChatToolCards,OutputViewer,QuestionComposer,...}.kt`、`docs/images/**`、`README*.md`。
- **字符串**：`app/src/main/res/values*/strings*.xml`（11 locale）、`sharedUi/src/commonMain/composeResources/values*/strings.xml`（11 locale，运行 `tools/shared-strings/sync.mjs`）。
- 共享模块/Play flavor/测试守卫风险见 3.8（改动前必读）。

## 5. 完成标准与验证建议

### 5.1 完成标准（Definition of Done）

1. **MD3 主题合规**：`MaterialTheme.colorScheme` 所有角色显式映射、无常量漏出默认基线；`MaterialTheme.typography` 15 角色完整且使用 Geist 品牌字体；`MaterialTheme.shapes` 采用 M3 标准或记录清晰的品牌覆盖；M3 motion/state layer 统一；`DsTheme.colors` 兼容层命中 0 处 M3 默认色泄漏；生产代码 `Color(0x…)` 仍仅存在于主题文件；新增 token/对比度单测通过。
2. **组件合规**：Button/IconButton/Card/Chip/SegmentedButton/TextField/Switch/BottomSheet/Dialog/TopAppBar/NavigationDrawer/ListItem/Progress/Snackbar/Tabs/Menu 等均使用 M3 组件（或仅做无视觉差异的薄 wrapper）；不再有两套按压/开关/进度体系；`Ds.` 原始色板直读仅限主题定义（当前 `ContextMeter.kt` 6 处、`DetailsPanel.kt` 2 处清零）；`WindowRulesTest`/图标/资源守卫更新且通过。
3. **IA 完成**：主抽屉按 3.3 分组且无功能丢失；Settings 7 分类、每个分类有明确小节/子页；第 3.5 节 32 个 `AppSettings` 字段与全部页面/入口均有归属，旧入口保留或映射；Archived 不再是 Settings 顶部平级 tab；重复编辑项收敛（auto-connect/自动启动/Account 不双编辑）；命名冲突解决（Workspaces vs Projects on this phone、Built-in harness vs Termux、Plugins/Add-ons/Markets）；字符串 11 locale 完整。
4. **无障碍**：全应用可交互节点（按钮/图标按钮/行/开关/chip/tab/menu 项）语义边界 ≥48×48dp（新增自动化断言）；可交互图标具有 contentDescription/合并语义；键盘 Tab 焦点顺序与焦点环不回归；200% 字体缩放与 RTL（ar/ur）关键页面无裁切/重叠；对比度通过（含自定义 accent、error/success/warn、AMOLED）；TalkBack 人工走查核心流（连接、抽屉、聊天、设置、Models、Runtime）。
5. **响应式**：compact/medium/expanded、折叠态（book/tabletop）、横屏/竖屏分屏、平板/ChromeOS 自由窗口 320×360dp 下限、IME 弹出不遮输入/主按钮，均无布局破版；`ShellPlan`/AdaptiveShell 既有测试与新增页面测试通过。
6. **质量门禁**：core/shared/UI 单测、lint（两个 flavor）、assembleGithubDebug/PlayDebug、compileGithubDebugAndroidTest、Play APK 检查、shared strings 同步检查、iOS 编译/模拟器测试与截图检查全部通过；真机/模拟器核心流程与截图对比验收。

### 5.2 构建与测试命令（按现有 CI 与新增门禁）

```bash
# 1) 单元测试（CI 基线命令）
./gradlew :core:jvmTest :mock-harness:test :sharedUi:testDebugUnitTest :app:testGithubDebugUnitTest :app:testPlayDebugUnitTest --stacktrace

# 2) iOS 共享模块（macOS 上；Linux 会跳过 Native 任务）
./gradlew -Pdsh.iosOnly=true :core:compileKotlinIosArm64 :core:compileKotlinIosSimulatorArm64 :sharedUi:compileKotlinIosArm64 :sharedUi:compileKotlinIosSimulatorArm64 --stacktrace
./gradlew -Pdsh.iosOnly=true -Pdsh.iosSimulator=<SIM_UDID> :core:iosSimulatorArm64Test :sharedUi:iosSimulatorArm64Test --continue --stacktrace

# 3) Lint + 双发行构建（CI 基线）
./gradlew :app:lintGithubDebug :app:lintPlayDebug --stacktrace
./gradlew :app:assembleGithubDebug :app:assemblePlayDebug --stacktrace

# 4) AndroidTest 编译与（真机/模拟器上）connected 执行
./gradlew :app:compileGithubDebugAndroidTestKotlin --stacktrace
./gradlew :app:connectedGithubDebugAndroidTest --stacktrace   # 需设备/模拟器；基线 CI 未跑

# 5) Play APK 合规检查（防更新/内置 runtime 类漏进 Play）
tools/play/check-play-apk.sh app/build/outputs/apk/play/debug/app-play-debug.apk

# 6) 共享字符串同步检查（新增 shared key 后）
node tools/shared-strings/sync.mjs --check
```

补充：`MissingTranslation`/`ImpliedQuantity` 已绑定 lint error；`SharedResourcesTest` 在 `:app:testGithubDebugUnitTest` 中执行；建议 CI 增加 `node tools/shared-strings/sync.mjs --check` 与截图/对比任务（见 5.4）。

### 5.3 真机 / 模拟器矩阵与截图对比

- **设备矩阵**：
  - 手机 compact（~360–412dp 宽，API 35/Android 15 edge-to-edge，IME 弹出场景）；
  - 平板/三栏（≥840dp 宽，`pixel_tablet` 或等价 AVD）；
  - 折叠屏 book/tabletop（`pixel_fold`/`6.7in Foldable`，参考 `docs/ADAPTIVE.md` 的 `adb emu posture/fold/unfold` 与 `cmd window user-rotation`）；
  - 横屏手机 / 分屏 / ChromeOS freeform（320×360dp 下限、900×700dp 默认窗口）；
  - 触控 + 实体键盘 + 鼠标（ChromeOS/dock，Tab 焦点、Ctrl 快捷键、hover tooltip、hand cursor）。
- **外观矩阵**：浅色/深色/系统、AMOLED 纯黑、3 个 accent 预设 + 自定义 accent、字号 Compact/Default/Large/Larger、系统字体缩放 200%、RTL 阿拉伯语/乌尔都语、泰语/印地语/孟加拉语长文本。
- **Flavor 矩阵**：GitHub debug（runtime/desktop/update/项目/内置模型提示）与 Play debug（无 runtime/desktop/update，只有 Termux（若安装）/插件/小费）。
- **流程矩阵**：首次启动 Splash→Connect（LAN/Relay/This phone）；配对 QR+手动码；连接断开/重连；抽屉搜索/排序/折叠/NeedsYou 批准；聊天流式/停止/附件/命令/模型切换/权限/提问/计划评审/子代理/详情各卡/终端/文件/预览/轨迹；Settings 7 类全部子页（Models 增删 key、Harness 设置校验与重置、Plugins 安装/更新、Add-ons 目标、Runtime Setup/Update/Rollback/Remove/Delete all、Projects clone/import/export/delete、Desktop VNC 输入/剪贴板/右键）；Updates 弹窗；Play 小费/无更新；iOS 共享 Connect/Chat/Pair 主干。
- **截图对比建议**：
  1. 在 P0 开始前用现有 `captureToImage`/`adb exec-out screencap -p` 为每个矩阵项建立 **before 基线**（固定分辨率 1080×2340 与平板分辨率、固定 locale/theme/fontScale），保存到仓库外或专门的测试 artifacts（不要把大量二进制塞进主包）。
  2. 迁移每个 P1 屏幕后，同一流程重拍 **after**，按屏幕做人工/像素 diff；重点检查：文字截断/换行、触控目标、对比度、圆角/阴影、间距、RTL 镜像、IME/insets、空态/错误态/加载态。
  3. 建议新增自动化截图测试（Roborazzi/Paparazzi 或 Compose `captureToImage` + golden）覆盖代表屏幕的 light/dark/RTL/2x；CI 把差异作为 artifact 与 threshold gate，至少对新主题和主要屏幕生效。
  4. CI iOS 场景截图（`iosApp/scripts/simulator-check.sh` + `.github/workflows/ci.yml:286-359`）需随共享 UI 改动更新并在 PR 中人工对比。

### 5.4 建议新增的自动化守护（防止回退）

1. **主题角色/对比度守护**：断言 filled `ColorScheme` 全 role 非默认、浅/深/AMOLED/自定义 accent 关键前景/背景对比度、`DsColors`→M3 映射完整性；禁止生产 UI 出现 `Color(0x…)`（仅 theme 白名单）与 `Ds.` 原始调色板直读（仅 Color/Theme）。
2. **组件使用守护**：类似 `WindowRulesTest` 的源码扫描，限制直接 `Modifier.clickable` 用于整行控件（应走 ListItem/wrapper）、禁止旧自研 Dialog/`ModalBottomSheet`/`AlertDialog` 规则随迁移更新；限制 `DsButton` 新用法或检查最终清零。
3. **触控目标/语义守护**：在 Compose UI 测试中对可交互节点收集 semantics bounds 断言 ≥48dp；在主要页检查每个 clickable 有 role/contentDescription/onClickLabel；对 `Icon` 检查非装饰性用法。
4. **IA/字符串守护**：Settings 分类/子页路由表单测；`AppSettings` 32 字段都可从新 UI 到达的映射测试（纯逻辑）；新增字符串测试校验 11 locale key/占位符/无破折号；`sync.mjs --check` 进 CI。
5. **构建/分发守护**：CI 增加 Play flavor 的 androidTest 兼容检查（至少 `compilePlayDebugAndroidTestKotlin` 若可）、`check-play-apk.sh`、iOS 编译/tests、以及关键屏幕截图 diff。

## 6. 实施结果（2026-12-17）

- **主题底座**：删除旧 Ink/Paper 色板、Geist 字体映射、`DsColors/DsType/DsShapes/DsSpacing/DsAnimations/DsDark/DsLight/AccentPalette/AccentDerivation`；`DshTheme` 现在只使用标准 Material 3 baseline `lightColorScheme()/darkColorScheme()`、`Typography()`、`Shapes()`，保留主题明暗/跟随系统、字号缩放与触觉设置。旧自定义强调色选择器、AccentPicker、AMOLED 纯黑、节日输入框等旧视觉专属 UI 已移除；`AppSettings` 旧字段保持数据兼容但不再参与视觉映射。
- **页面重写**（全部直接使用 `MaterialTheme` + M3 原生组件，无旧 token 映射）：
  - 主壳/抽屉/AdaptiveShell/SessionDrawer/Drawer*，ChatTopBar、Composer、ComposerDictation；
  - ChatTranscript、ChatNodeItem、ChatToolViews、工具组/权限/问题/Dock；
  - Markdown、CodeBlocks、ToolCards、ChatComponents、ChatToolCards、ContextMeter、OutputViewer 等内容组件；
  - Settings 按 7 类重排（连接与主机 / 外观与交互 / 模型与语音 / 扩展与工具 / 内置运行时 / 数据与更新 / 关于与支持）；
  - Connect/Pair/Models/Add-ons/Plugins 市场/HarnessSettings；
  - RuntimeSetup/Control/Projects/ProjectDialogs/UpdateUi/UpdateDialogs/DesktopUi；
  - DetailsPanel、Trajectory、Terminal、Browser、preview/**、自动化、WorkSpace 面板、各类 Sheet、归档/用量/余额等。
- **删除/替换**：旧 `FocusRing`/自研 indication 改为标准 M3 ripple；删除无引用旧组件（InkField/DsFilterChip/ToggleRow/DsSegmented 等）；`DsFullScreenDialog/Page` 改为 `FullScreenDialog/Page`；更新 `WindowRulesTest` 白名单以允许重写页面直接使用 M3 `AlertDialog/ModalBottomSheet`；更新 `ChatTopBarTest/AdaptiveShellTest/AppIndicationTest/DesktopInputTest/GutterLinesTest/CaptionContrastTest/AppearanceTest/TrajectoryPresentationTest`。
- **验证（提交 `f890f3a`）**：
  - `:app:testGithubDebugUnitTest`（1463 tests，4 skipped）与 `:app:assembleGithubDebug` 通过；
  - `:app:compilePlayDebugKotlin`、`:app:testPlayDebugUnitTest`、`:app:compileGithubDebugAndroidTestKotlin` 通过；
  - 真机安装验证 Connect 页、Settings 7 分类页（截图存于 `/sdcard/Download/DSH-Go/m3-r3-home.png`、`m3-r3-settings.png`）；
  - 旧设计 token 全仓生产/示例引用清零（仅剩 AppSettings 注释与静态测试禁用名单）。
- **交付 APK**：`/sdcard/Download/DSH-Go/dsh-mobile-0.25.0-github-debug-f890f3a-md3.apk`。
- **仍需外部环境确认**：iOS 在 Linux 无法编译，共享 `iosMain` 改动已做静态 grep/括号检查，应由 macOS CI 复核；真机全流程（聊天/终端/预览/桌面）可继续做 UI 自动化 smoke。

## 7. Material 3 Expressive（M3E）与 Compose 最新版升级（仅 Android）

- **版本矩阵**：Gradle 9.9.4、AGP 9.5.3、Kotlin 2.5.0、KSP 2.3.16、Hilt 2.61；Compose BOM 2026.12.00（Compose UI 1.13.1、Material3 1.5.0），Compose Multiplatform 1.13.0。`sharedUi` 改用 AGP 的 `com.android.kotlin.multiplatform.library` 插件并移除 iOS 目标，只保留 Android；`compileSdk = 37`（minor 2），minSdk 26。
- **M3E 主题**：`DshTheme` 的 `MaterialTheme` 现在显式使用 `MotionScheme.expressive()`，并继续使用标准 M3 baseline 浅/深色、`Typography()`（含 Emphasized 字阶）和 M3 1.5 的形状体系（含 `largeIncreased/extraLargeIncreased/extraExtraLarge`）。
- **M3E 组件落地**：
  - Connect、Settings（含归档子页）、Models、Runtime Setup/Control/Projects、Desktop 页面改用 `MediumFlexibleTopAppBar`；
  - Connect 顶栏与 EmptyHero 使用 `MaterialShapes.Cookie9Sided.toShape()` 的 Material Shape 容器；
  - 启动页与 FeatureProgress 使用 `LinearWavyProgressIndicator`；
  - Settings 分类/小节标题、Connect 顶栏与 EmptyHero 使用 `titleLargeEmphasized/titleSmallEmphasized/headlineMediumEmphasized`。
- **验证**：`:app:testGithubDebugUnitTest` 与 `:app:assembleGithubDebug` 通过；`:app:compilePlayDebugKotlin`、`:app:testPlayDebugUnitTest`、`:app:compileGithubDebugAndroidTestKotlin` 通过；依赖解析确认 Compose UI 1.13.1、Material3 1.5.0；真机安装启动验证 Connect 新 M3E 顶栏（截图 `/sdcard/Download/DSH-Go/m3e-connect.png`）。
- **APK**：`/sdcard/Download/DSH-Go/dsh-mobile-0.25.0-github-debug-331a4b1-m3e.apk`（sha256 `ff4a153786e59bc10dff95ac1580ec96780ae6715f7c5b00d18b279ad3f7b423`）。
- **说明**：不再构建 iOS 目标；`sharedUi/src/iosMain` 保留但不在 Android 构建范围内。

## 8. Settings 视觉统一与二级页面重构（2026-12-17）

- **导航层级**：Settings 由单页 7 分类长列表改为 `Settings home → 7 个分类二级页面`，并增加「触觉反馈」独立详情页与既有归档页、Plugins/Models/Harness/Add-ons/Automations 页面入口；统一 `SettingsScaffold`（TopAppBar + SnackbarHost + 背景/标题/返回键规范），BackHandler 逐级返回。
- **Home 页**：7 个分类卡片（`SettingsCategoryCard`）采用统一大圆角 Surface 卡片、40dp 圆角图标容器（primaryContainer/onPrimaryContainer）、标题/摘要/方向自适应 chevron；摘要由分类下直接可见 section 标题生成（隐藏藏在 Harness 子页的 DeepSeek 账号，避免误导）。
- **Category 页**：每个 section 使用统一 `SettingsSectionCard`（圆角描边 surfaceContainerLow + `titleSmallEmphasized` 小节标题）；所有开关/跳转/选择行统一为 `SettingsSwitchRow / SettingsActionRow / SettingsInfoRow / SettingsNoteRow`；移除旧的巨型紫色分类标题、内联分段按钮、内联单选长列表与混杂大按钮。
- **统一选择弹层**：`SettingsOptionSheet` 统一主题、字号、语言、发送方式、工作步骤、记账币种、听写语言、触觉强度；所有选择入口均为「标题 + 当前值 + chevron」行，点开统一 M3 BottomSheet RadioButton 列表，保留既有 testTag（`settings-balance-currency`、`balance-currency-*`、`balances-rates-credit`、`settings-language`、`settings-work-steps` 等）。
- **二级/详情页**：触觉反馈的强度/试听/滚轮从设置长列表移入独立详情页；Termux 状态/操作、归档会话、Harness/Models/Plugins/Add-ons/Automations 仍可达；SessionData 改为统一 action rows（归档/忘记主机/清空最后会话），确认弹窗与行为不变。
- **验证**：更新 `SettingsScreenStructureTest`（新增二级页面、统一卡片/弹层、全部 section 分支与设置项 wiring 守护）与 `WindowRulesTest`（SettingsComponents 的 M3 ModalBottomSheet 放行）；`:app:testGithubDebugUnitTest`、`:app:assembleGithubDebug`、`:app:compilePlayDebugKotlin`、`:app:testPlayDebugUnitTest`、`:app:compileGithubDebugAndroidTestKotlin` 全部通过；真机截图 `settings-home.png`（7 分类卡片）、`settings-category.png`（分类二级页统一卡片）、`settings-sheet.png`（统一选项弹层）。
- **说明**：未新增字符串 key，继续复用 11 locale 既有文案；设置数据字段、持久化 key、Play 兼容与全部功能回调保持不变。
- **颜色统一（反馈修正）**：设置首页/分类页 Scaffold 背景改为 `surface`，分类卡片、section 卡片、PluginsSheet、统一选项 Sheet 全部使用 `surfaceContainerLowest`（纯白）与描边，去掉原先 surfaceContainerLow 造成的灰蒙感；BuiltInRuntime 卡片同步白底，页面与二级 Sheet 视觉一致。真机截图 `settings-white-home.png`、`settings-white-category.png`。

## 9. M3E 定位与默认色板校正（2026-12-17 第二轮反馈）

- **目标确认**：本项目要求是标准 **M3E（Material 3 Expressive）**，不是普通 MD3；主题继续使用 Material 3 1.5 的 `MotionScheme.expressive()`、Emphasized 字阶、M3E flexible/wavy/shape 组件，不改默认颜色。
- **撤销自定义色板**：第 8 节中为修正“灰蒙”而加的纯白 `appLightColorScheme` 覆盖已撤销；`DshTheme` 恢复标准 `lightColorScheme()` / `darkColorScheme()` 默认基线色，不回退到旧 Ink/Paper，也不做白底/自定义强调色。换肤/主题功能后续单独实现。
- **设置一级页合并大卡片**：7 个分类由独立卡片合并为一张 `SettingsCard` 大卡片（`SettingsCategoryGroup`），分类行为 `SettingsCategoryRow`（标准 primaryContainer 图标、标题、摘要、RTL 自适应箭头），行间使用 inset `HorizontalDivider`；标准 M3 默认 role 颜色（`surfaceContainerLow` 卡片、`outlineVariant` 描边、`primaryContainer` 图标）。
- **验证**：`SettingsScreenStructureTest` 更新为校验单个分类大卡片与主题源使用标准 `lightColorScheme()`/`darkColorScheme()` + `MotionScheme.expressive()`、且不存在自定义 `appLightColorScheme`；`testGithubDebugUnitTest`、`assembleGithubDebug`、`compilePlayDebugKotlin`、`testPlayDebugUnitTest`、`compileGithubDebugAndroidTestKotlin` 通过。

## 10. 设置卡片与弹层统一为白色 surface（2026-12-17 第三轮反馈）

- 用户明确要「弹出卡片那种白色」：设置页卡片、分组、顶部栏/Settings 页面背景、统一选项 Sheet、PluginsSheet、确认 Dialog 及 Built-in runtime 卡片统一使用 `MaterialTheme.colorScheme.surfaceContainerLowest`（M3 的纯白容器 role），不再使用偏灰的 `surfaceContainerLow`。
- **不改主题默认色板**：`DshTheme` 仍为标准 `lightColorScheme()` / `darkColorScheme()` + `MotionScheme.expressive()`，没有 `appLightColorScheme`、旧 Ink/Paper 或自定义强调色；换肤后续单独做。
- **精简一级页**：设置首页 7 分类合并的单张大卡片内去掉分类摘要副描述和行间分割线，仅保留图标、标题、右箭头；分类二级页的 section 结构、所有 setter 接线、11 语言与功能不变。
- 验证与 APK 见最终汇报。

## 11. 参考系统设置收紧一级页布局（2026-12-17 第四轮反馈）

- 参考系统「设置」的分组白卡视觉：设置页面/顶栏背景改用 `surfaceContainerLow`（浅灰底），单张分类卡片使用 `surfaceContainerLowest`（纯白）、`MaterialTheme.shapes.extraLarge` 大圆角、无描边；与白色底部 Sheet / Dialog 统一。
- 分类行改为紧凑系统设置行（自绘 Row）：36dp 圆角图标 + 标题 + 细箭头，行高约 56dp，去掉摘要副描述与分割线；不再使用偏高的默认 ListItem。
- 仍不改主题默认色板：标准 `lightColorScheme()` / `darkColorScheme()` + `MotionScheme.expressive()`，无自定义色或遗留主题；图标使用标准 `primaryContainer` / `onPrimaryContainer` role。

## 12. AviumUI 16.2 卡片风格与设置分类拆分（2026-12-17 第五轮反馈）

- **视觉参考**：按 AviumUI `avium-16.2` 的 Settings 风格实现（`avium_card_background` 10dp 圆角、`avium_device_info_card` 24dp padding、13sp 小标题、12sp 次级标签 + 18sp 中等值；M3 中落为 10dp 圆角纯白卡、24dp 横向内边距、`titleSmall` 分组标题、`labelMedium` 标签 + `titleMedium` 值）。页面/顶栏 `surfaceContainerLow` 浅底，圆形 `FilledTonalIconButton` 返回，首页分类为彩色圆形图标 + 右侧当前状态值（连接状态/主题/版本）+ 箭头，无分割线。颜色全部使用默认 M3 scheme role，不新增自定义色板；`DshTheme` 仍为标准 `lightColorScheme()`/`darkColorScheme()` + `MotionScheme.expressive()`。
- **分类拆分（7 类/23 节 → 10 类/27 节）**：
  - 连接与主机：当前主机、自动连接
  - 通知与后台：后台运行、通知（由原 BackgroundNotifications 拆出）
  - 外观：主题、文字大小、触感反馈、工作步骤（由原 TextTouch/ChatDisplay 拆出）
  - 通用：语言、聊天显示（仅流式跟随/默认发送方式）
  - 模型与账号：模型与 API 密钥、DeepSeek 账号（隐藏，仍在 Harness 设置内）、Harness 设置（由连接移入）、余额显示
  - 语音与翻译：自动翻译、听写（由原 TranslationDictation 拆出）
  - 扩展与工具：插件与市场、界面扩展、自动化
  - 内置运行时：内置 harness、本机项目、桌面、Termux
  - 数据与更新：会话与主机数据、应用更新
  - 关于与支持：关于与版本、支持
- 所有 32 个持久化字段归属、旧入口重定向、27 个 section 渲染分支、10 类分类标题及 11 语言 `strings_settings_ia.xml` 同步更新；`SettingsCategoryTest`、`SettingsIaStringsTest`、`SettingsScreenStructureTest` 全通过。
- **功能缺口清单（待确认，不擅自新增）**：设置搜索；使用帮助/社区/诊断/反馈页；权限总览页；隐私与分享/备份导出页；手机操控授权；图像与视频生成设置；个性化；界面风格（原生/网页）；语音播报 TTS；性能/缓存细项；首页账号&本机引擎状态卡；Agent/联网搜索/子代理/Shell 限制/会话日志直达入口；主题/强调色/AMOLED（已有持久化字段，按用户要求后续主题阶段再做）。

## 13. 圆角、行分隔线与按压 ripple 修复（2026-12-17 第六轮反馈）

- 卡片圆角从 10dp 调回明显的 `24dp`（`SettingsCardShape`）；卡片维持纯白、浅底页面。
- 同卡片内条目之间增加 0.5dp `SettingsRowDivider`（`outlineVariant` 55% 透明度）：首页按图标+间距缩进 54dp 从文字起始线开始，分类页多行 section 在行间插入（当前主机、自动连接、通知、主题、文字大小/触感、聊天显示、会话数据等）。
- 按压/选中阴影变方的原因：可点击行 `clickable/toggleable` 没有裁剪形状，ripple 以整行矩形绘制。现在所有 `SettingsCategoryRow`、`SettingsActionRow`、`SettingsSwitchRow` 先 `.clip(SettingsRowShape)`（16dp 圆角）再 `clickable/toggleable`，按压高亮为圆角 ripple。
- 更新 `SettingsScreenStructureTest` 守护 `SettingsRowDivider` 与 `clip(SettingsRowShape)`；重新构建并验证 unit/Play/androidTest。

## 14. 首页与设置三级页面 M3E 统一（2026-12-17 第七轮反馈）

- **Connect 首页**：页面/顶栏/底栏背景统一 `surfaceContainerLow`；模式提示卡、最近主机/发现主机 OutlinedCard、ThisPhoneCard 改为白色 `surfaceContainerLowest` + 24dp 圆角，顶栏保持 M3E `MediumFlexibleTopAppBar`，底栏去掉 tonal elevation 3dp。
- **设置三级页面外壳**：`SettingsPageFrame`（Harness 设置）、`AddonsPageFrame`（界面扩展）、`PluginFormPage/PluginLazyPage`（插件/自动化）统一为浅底 `surfaceContainerLow`、`FilledTonalIconButton` 圆形返回、`titleLargeEmphasized` 标题；Models 页面壳同步；内容卡片由 `surfaceContainerLow` 灰底统一改为白色 `surfaceContainerLowest`（Harness/Plugins/Add-ons/Automation 页面）。
- **内置运行时页面**：`RuntimeSection` 改为白色 24dp 圆角卡 + 24px 有效内边距、`RuntimeSwitchRow` 改为自绘 M3E 行、`RuntimeProgressBar` 使用 `LinearWavyProgressIndicator`；ProjectsPage 与 RuntimeSetupPage/RuntimeControlPage 改用 M3E 紧凑顶栏（圆形返回 + Emphasized 标题）；Projects 开始行改为圆形图标行 + 细分隔线 + 圆角 ripple；RuntimeSetup 的 variant/step/space/hint 卡统一白色 24dp 卡、hero 标题 `headlineMediumEmphasized`；BuiltInSettingsEntry 24dp 白卡。
- 设置首页圆角恢复 24dp、条目间加入 0.5dp 细分隔线（首页按 54dp 缩进对齐文字），所有可点击行先 `clip(16dp)` 再 ripple，按压高亮不再方形。
- 验证：`testGithubDebugUnitTest`、`assembleGithubDebug`、`compilePlayDebugKotlin`、`testPlayDebugUnitTest`、`compileGithubDebugAndroidTestKotlin` 通过；真机截图 `settings-avium-home.png`、`connect-m3e-home.png`。

## 15. 按 SmartSidebar 的 M3E 写法重构设置组件（2026-12-17 第八轮反馈）

- 对照 `AviumUI/android_packages_apps_AviumSmartSidebar` 源码实现：
  - `MaterialExpressiveTheme(colorScheme, motionScheme = MotionScheme.expressive())` 接入主题。
  - `SettingsScaffold` 改为 `LargeTopAppBar` + `exitUntilCollapsedScrollBehavior(defaultSpatialSpec)` + `nestedScroll`，返回按钮使用 `FilledTonalIconButton` 的 `IconButtonDefaults.shapes(smallRoundShape, smallPressedShape)`、`surfaceContainerHighest` 容器/`onSurfaceVariant` 图标。
  - 卡片组采用 SmartSidebar 的 `CardOuterRadius = 22dp`、`CardInnerRadius = 4dp`、`enum SettingsCardPosition`、`animatedCardShape()`（`fastSpatialSpec<Dp>` 动画）；首页 10 类分类改为同一组 2dp 间距的 morph 卡片，以 2dp 间距代替分隔线；分类卡片颜色 `surfaceBright`。
  - 行组件改为独立卡片 Surface（整行 ripple 覆盖、按压 0.985 缩放）：`SettingsCategoryRow`/`SettingsActionRow`；开关使用带 `AnimatedContent` Check/Close 缩略图的自定义 `Switch` 与 `CLOCK_TICK` 触感；状态徽标使用 `primaryContainer` 胶囊；说明文字为 `Info` 图标 footer。
  - `SettingsScreen` 移除全部 `SettingsRowDivider()` 线；section 内容按卡片逐项渲染；外部行（Models/Harness/Add-ons/Updates/Support/Termux 操作区）包 `SettingsCard`。
- 连接首页/内置 harness 卡片：`BuiltInHarnessCard` 改 22dp 白色 `surfaceBright`；Connect 背景/卡片统一为 SmartSidebar 的 `surfaceContainer` 页面 + `surfaceBright` 卡片体系。
- 验证：`testGithubDebugUnitTest`、`assembleGithubDebug`、`compilePlayDebugKotlin`、`testPlayDebugUnitTest`、`compileGithubDebugAndroidTestKotlin` 通过；真机截图 `smart-settings-home2.png`。

## 16. 分类页多行组合并连接（2026-12-17 第九轮反馈）

- 修正分类页多行被当成独立 Single 卡片的问题：引入 `settingsCardPosition(index, total)`，对所有多行 section 传入 SmartSidebar 的 `First / Middle / Last` 位置，使同一组条目共享 22dp 外圆角 + 4dp 内圆角 + 2dp 连接间隙：当前主机、自动连接、通知、主题、触感反馈、聊天显示、会话数据、听写（开关+语言）等。
- 首页同样保持 10 类 First/Middle/Last 连接卡组；不再使用任何显式横线分隔。
- 真机截图：`connect-home-final.png`（Connect 首页内置 harness 白卡）、`settings-connected-appearance.png`（外观页连接卡片组）。

## 17. 对照 dsh-Go 补齐 P0 设置能力（2026-12-17 第 10 轮）

- 设置首页加入圆角搜索框：按分类、section 与常用设置行标题过滤（11 语言），结果可点击进入分类并滚动到对应 section。（后续已按反馈移除多余的「全部设置」平铺列表及对应文案，各入口仍在 10 个分类中。）
- 通用新增「权限与后台」section：通知、麦克风、电池优化、Termux 四项实时状态，点击跳转对应系统设置/应用详情/Termux。
- 数据与更新新增「诊断」section：版本、Android 版本、连接状态、主机、内置运行时状态，一键复制脱敏诊断文本到剪贴板。
- 关于与支持新增「帮助与指南」section：连接、模型与账号、内置运行时、Termux、权限说明卡片与 GitHub 入口；统一复用 M3E 22dp 白卡。
- 通知 section：顶部增加通知权限状态行；把「等待你处理」拆分为「等待授权」和「等待提问」两个开关，保留旧 notify_action 偏好迁移到新键。
- 消息操作栏新增「朗读消息」：Android 系统 TTS 实现，带 TTS_SERVICE 包可见性查询；其他平台未提供 speaker 时不显示该按钮。
- 新增 11 语言字符串：strings_settings_tools.xml、共享 chat_speak_message；更新 SettingsCategoryTest（33 个持久化字段）、SettingsScreenStructureTest、DsIconsMatchMaterialTest。
- 验证通过：testGithubDebugUnitTest、assembleGithubDebug、compilePlayDebugKotlin、testPlayDebugUnitTest、compileGithubDebugAndroidTestKotlin。

## 18. SSH 远程主机（2026-12-17 目标第 1 轮）

- Android 端新增 SSH 隧道连接：JSch 0.2.21 在本机 127.0.0.1 分配转发端口，连接管理器把普通 HTTP/WebSocket 客户端指向隧道，不改 Harness 协议。
- 设置 → 连接与主机新增「SSH 远程主机」section 与配置页：保存主机名、端口、用户名、密码或私钥（文件选择 + 可选口令）、Harness 主机与端口；支持连接、删除、连接中取消、错误显示。
- 凭据单独保存在 AndroidKeyStore AES-GCM 加密的 SshCredentialStore；SSH 服务端主机密钥使用 TOFU SHA-256 指纹固定，变化时拒绝连接。
- SSH 主机不写入普通 Recent 主机列表；连接断开时关闭隧道；重连沿用已建立的隧道本地端口。
- 派生客户端（模型设置监听等）通过 HarnessClientFactory 自动走当前活动的 SSH 隧道端口；主机密钥 SHA-256 首次信任、变化拒绝。
- 网络切换时 SSH 主机自动重开隧道并重启连接循环；新增 SshHostConfigTest（SSH 配置 JSON、HostConfig 瞬态字段、authority）与 SettingsToolsStringsTest（11 语言键一致）；JSch 0.2.21 已在服务器 OpenSSH 上用密钥认证和本地端口转发实测通过。
- 11 语言新增 settings_section_ssh_hosts 与 SSH 页面文案；设置 IA 测试同步全部 31 个 section。
- 验证通过：testGithubDebugUnitTest、assembleGithubDebug、compilePlayDebugKotlin、testPlayDebugUnitTest、compileGithubDebugAndroidTestKotlin。


## 19. SSH 主机密钥重置（2026-12-17 目标第 3 轮）

- 连接失败时可在 SSH 页面确认后重置该服务器已固定的主机密钥指纹（防止服务器主动换密钥后永久连不上）；删除 SSH 主机时一并清除固定指纹。
- SshHostConfig 提供统一的 hostKeyId()（主机名小写 + 端口），隧道与 UI 共用；新增用例覆盖大小写规范化。
- 11 语言新增重置主机密钥确认/完成文案；WindowRulesTest 允许新的 SSH 设置页使用 Material 3 AlertDialog。
- 验证通过：testGithubDebugUnitTest、assembleGithubDebug、compilePlayDebugKotlin、testPlayDebugUnitTest、compileGithubDebugAndroidTestKotlin。
- 仍受宿主协议限制：会话只有导出接口（无导入/恢复 RPC）；插件管理只有 list/inspect/install/toggle/remove（无本地文件上传/安装和 MCP 配置 RPC），通用设置表单已支持宿主声明的任意设置命名空间。

## 20. 本地插件导入（2026-12-17，对照 dsh-Go 源码补齐）

- 对照 dsh-Go 的 `LocalPluginArchive` / `plugins_screen._importLocal`：仅内置 harness（GitHub flavor）支持本地导入；插件管理页安装区新增「本地导入插件」，选择 `.tgz` 后校验并显示安装确认。
- 暂存到 `${layout.home}/.dsh/profiles/web/.dsh-go-imports/import-<uuid>/package.tgz`，通过 `pluginManager/installBundle` 传入 guest 路径，enabled=true、saveExact=true。
- 32 MB 包 / 128 MB 解压上限；流式校验 gzip+tar：全部条目位于 package/ 下、无链接和路径穿越、仅一个 package/package.json，且 name/version 合法并含 dsh.bundle。
- 取消/离开页面丢弃暂存目录；安装明确失败且无待批准构建时清理；成功安装保留包文件（pnpm file 依赖需要）。Play flavor 返回不支持。
- 新增 11 语言文案、LocalPluginArchiveTest（合法包、缺 bundle、符号链接、路径穿越）。
- 验证通过：testGithubDebugUnitTest、assembleGithubDebug、compilePlayDebugKotlin、testPlayDebugUnitTest、compileGithubDebugAndroidTestKotlin。
- 对照 dsh-Go 源码确认：会话备份/恢复走 DSH Remote `session.transfer.*`（需 RemoteHostSession/DSH Remote 隧道），不是标准 harness HTTP API；MCP 走标准 `mcpManager/*` 与实验性 `connectors/*` RPC。

## 21. MCP 服务器管理（2026-12-17，对照 dsh-Go 源码补齐）

- 设置 → 扩展与工具新增「MCP 服务器」section 与页面；11 语言新增 MCP 文案与状态/表单文案，IA 测试同步。
- 新增 core `McpApi.kt`：标准 `mcpManager/probe`、`mcpManager/restart`，实验性 `connectors/watchServers`、`connectors/saveServer`、`connectors/removeServer`、`connectors/setServerEnabled`，以及 McpManagedServer/CustomMcpServer/McpServerDraft 等 DTO。
- 页面经现有 mux 订阅 `mcpManager/watch` 与 `connectors/watchServers`，能力缺失时显示不支持而不是断连；托管服务器支持探活（显示工具数与耗时）、重启；自定义服务器支持启停、删除，以及 HTTP 或 stdio 的新增表单。
- 验证通过：testGithubDebugUnitTest、assembleGithubDebug、compilePlayDebugKotlin、testPlayDebugUnitTest、compileGithubDebugAndroidTestKotlin。
- 剩余会话备份/恢复：dsh-Go 依赖 DSH Remote 的 session.transfer.* 与 RemoteHostSession；当前 DSH-Mobile 连接协议尚无 DSH Remote 隧道。

## 22. 启动直达聊天与连接页去重（2026-12-17）

- 连接页：内置 harness 卡片已有主操作（设置/启动/连接/重启）时，底部固定栏不再重复显示同一按钮；保留“重新连接上次使用的 harness”开关。
- 启动：此前已保存过连接方式（本机/局域网/中继）的安装，启动时直接进入聊天界面并并行自动连接，不再先显示连接页再跳转；首次读取设置前由启动页遮住路线切换。
- 回退：启动自动连接无法进行（无可连主机/内置 harness 未就绪等）或连接失败时清除乐观聊天状态，退回连接初始页；设置/配对页仍优先于该状态。
- 验证：新增 RootRoute/ConnectController 启动路径测试；Github Debug 单测与构建、Play 编译/单测、Github androidTest 编译通过。

## 23. 补齐剩余 M3E 页面、插件本地化/市场与桌面壁纸修复（2026-12-17）

- **桌面壁纸**：PCManFM 的 QuickExec 配置文件原先只写 `[Behavior]`，通过用户级 `settings.conf` 覆盖了 `/etc/xdg/pcmanfm-qt/lxqt/settings.conf` 的默认 `[Desktop]`，导致系统壁纸（waves-logo.png）丢失变黑。现在合并配置时会补全 `[Desktop]` 默认段（含壁纸、WallpaperMode 等），已有用户壁纸保持不变并有单测覆盖。
- **剩余 M3E 壳层**：Harness 设置、账号、Add-ons、插件（含表单/懒加载页）、Harness 功能页、Workspace 面板、Runtime Setup/Control/Projects、Pair 等页面全部换成 LargeTopAppBar + 滚动折叠、圆形 FilledTonalIconButton、surfaceContainer 页面与 22dp 圆角内容。
- **主界面 M3E**：会话抽屉/头部/筛选/会话行/底栏/空态、ChatTopBar、Composer、聊天空态建议卡、ChatContent 提示与 Details 面板全部按 SmartSidebar 语言统一：22dp surfaceBright 卡片、胶囊标签/筛选、彩色圆角图标徽章、强调字体和圆形 tonal 图标按钮。
- **Harness 设置本地化**：为 0.3.0 新增的 `action-cards`（个性化推荐）与 `connection`（连接）页面增加 11 语言标题/说明与已知字段文案。
- **插件本地化与官方插件**：`PluginBundle`/`PluginBundleRow` 解析宿主返回的 `meta.title/description`（多语言），插件卡片、详情与搜索使用本地化名称/描述，因此宿主支持的官方插件会按当前语言显示（此前因 DTO 丢弃 meta，只显示英文包名和 package.json 描述）。
- **新增应用侧插件市场**：插件页新增「插件市场」标签，不依赖宿主可选 `pluginMarket` bundle；App 直接拉取 DSH Market Pro 索引（含多个镜像，失败回退 dshfind），支持搜索、本地化标题/描述、版本/来源展示，并通过现有 `pluginManager` 确认安装流程安装/更新。离线时也可浏览市场，安装仍需连接主机；新增 5 个 11 语言文案。
- **验证**：Github Debug 单测/构建、Play 编译/单测、Github androidTest 编译通过。

## 24. 全应用 M3E 主题复审（2026-12-17）

- 全局 `DshTheme` 现在提供 SmartSidebar 派生的 Material 3 Expressive `Shapes`（14/16/22/28dp），统一所有默认 Material 3 组件（卡片、输入框、Chip、弹窗、BottomSheet、菜单）的圆角语言。
- 共享组件统一：`DsCard` 改亮色无描边 22dp 卡片，`DsPill` 使用胶囊形状，`DsIconButton` 改为圆形 tonal 按钮，`DsBottomSheet` 标题强调化并使用 tonal 关闭按钮，`DsDialog` 使用 28dp 亮色弹窗与强调标题，全屏页默认背景改为 `surfaceContainer`。
- 补齐遗漏页面：`OutputViewer` 改用 `MediumFlexibleTopAppBar`+圆形按钮，Models 页刷新按钮/页面底色/搜索框/分组标题/卡片统一 M3E，Desktop 页使用 `surfaceContainer`、强调标题和圆形返回按钮。
- 复查页面壳：Settings/Connect/Pair/Plugins/Harness 设置/Add-ons/Harness 功能/Workspace/Runtime/Projects 均使用大标题折叠或柔性顶栏与圆形 tonal 按钮；仅有意的紧凑 ChatTopBar（已按 M3E 着色、按钮和胶囊样式迁移）。
- 验证：Github Debug 单测与构建、Play 编译/单测、Github androidTest 编译通过。
