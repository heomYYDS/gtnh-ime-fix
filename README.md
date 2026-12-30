# GTNH IME Fix（gtnhimefix 1.1.1）

面向 **Minecraft 1.7.10 / GT New Horizons（Forge 10.13.4.1614）** 的客户端输入法修复模组。

作者：heom_yyds · 许可证：MIT

## 下载

- 最新版本：[GitHub Releases](https://github.com/heomYYDS/gtnh-ime-fix/releases/latest)
- v1.1.1 下载：[gtnh-ime-fix-1.1.1.jar](https://github.com/heomYYDS/gtnh-ime-fix/releases/download/v1.1.1/gtnh-ime-fix-1.1.1.jar)（SHA256 `F3EC0CA894C4AA4346F52BB7C9CB08EC66EA9B3B78F9BE41BCD73BB90BE03E80`）
- 源码仓库：[heomYYDS/gtnh-ime-fix](https://github.com/heomYYDS/gtnh-ime-fix)

## 功能

- 正常游戏时（没有打开任何界面）**自动关闭/分离 Windows 输入法**，开着中文输入法也不会再出现 WASD 被输入法吃掉、按键弹出候选框等“卡输入法”现象。
- 打开并**真正聚焦**文本框时自动启用输入法：聊天栏、告示牌、书与笔、铁砧/附魔台名称、创造模式搜索、NEI 搜索/数量框、AE2 终端搜索框及数量/重命名等输入框、ModularUI 1 文本框、ServerUtilities 文本框、Angelica 字体测试框等。
- 与 GTNH 2.9 自带的 **lwjgl3ify** 文本输入系统协同：会读取它的 `TextFieldHandler` 状态，不覆盖它对 BiblioCraft / BetterQuesting / LogisticsPipes / Steve's Factory Manager 等文本框的处理；如果关闭界面后它的状态泄漏，会自动调用 `resetTextInput()` 复位。
- **F11 全屏下输入法可用**：独占全屏（exclusive fullscreen）会让 Windows 输入法候选框无法显示在游戏画面上。模组在初始化时通过反射把 lwjgl3ify 的 `Config.WINDOW_BORDERLESS_REPLACES_FULLSCREEN` 设为 `true`，F11 的“全屏”改为无边框全屏（仍是完整全屏，只是普通窗口置顶式绘制），候选窗即可正常弹出；同时在窗口尺寸变化（F11 切换）后自动重新打开 IME 上下文。可用启动参数 `-Dgtnhimefix.borderlessFullscreen=false` 关闭这一行为。
- 没有任何 Mixin、ASM 核心修改或类转换，不修改任何原版/模组类；因此不会与 Angelica、lwjgl3ify、UniMixins、Hodgepodge 等产生注入冲突。

## 兼容性/安全设计

- 仅客户端生效：`init` 中检查 `FMLCommonHandler.getSide().isClient()`，专用服务器上直接跳过（不注册事件、不加载任何客户端类）；服务端无需安装。
- 纯 Java 8 字节码，适用于 GTNH 的 Java 17~25 运行时。
- Windows IME 控制通过官方 JNA 5.15.0（已内置进 jar）调用 `imm32.dll` / `user32.dll`，无需 Visual C++ 运行库、不需要额外 native 文件。
- 非 Windows 或 JNA 加载失败时，模组只记录一条日志并静默停用，不会崩溃。
- 所有 tick/反射/原生调用均有 `Throwable` 防护；连续失败会自我禁用；反射只检查当前界面的直接字段或少量白名单路径，不做对象图遍历。
- 模组自带输入框识别全部采用“类/字段不存在就忽略”的软兼容方式，不硬依赖任何其它模组。

## 支持的输入框

- 原版：`GuiTextField`（自动扫描当前界面的直接字段，兼容生产环境 `func_146206_l` 与开发名 `isFocused`），以及 GuiChat、GuiEditSign、GuiCommandBlock、GuiCreateWorld、GuiScreenBook、GuiRenameWorld、GuiScreenAddServer、GuiScreenServerList。
- NEI 2.8.171：`LayoutManager.searchField` / `quantity`，`GuiRecipe.searchField`，`codechicken.nei.TextField.focused()`。
- AE2（rv3-beta-1095-GTNH）：终端/合成界面搜索框、LevelEmitter、Renamer、OreFilter、PatternItemRenamer、QuartzKnife、OptimizePatterns、CellRestriction；**有意不自动启用** `GuiCraftAmount` 选择数量界面（避免一打开就弹出输入法）。
- ModularUI 1（1.3.4）：`ModularGui.context.cursor.focused` 为 `BaseTextFieldWidget` / `TextFieldWidget` / `NumericWidget` / `TextEditorWidget` 时启用。
- ServerUtilities 2.4.22：`GuiButtonListBase.searchBox`、`GuiSelectItemStack.searchBox`、`GuiCreateTeam.textBoxId`、`GuiAddRank.textBoxId`、`GuiEditConfigValue.textBox`。
- Angelica 2.2.43：`FontConfigScreen.searchBox` / `testArea`。
- 其它模组使用标准 `GuiTextField` 作为界面直接字段的输入框会被通用扫描自动覆盖；lwjgl3ify 已支持的文本框由它的状态兜底。

## 已知限制

- 仅支持 Windows（x64/x86_64）；Linux/macOS 上模块会静默停用。
- 只负责“输入法开/关”，不改变输入法候选框位置（由系统/输入法决定）；全屏兼容依赖 lwjgl3ify 的无边框全屏模式（本实例 `config/lwjgl3ify.cfg` 的 `B:borderless=true` 也已同步设置）。
- 两个文本框同时存在但都未聚焦时不会启用；若某个模组文本框既不继承 `GuiTextField`、也不在 lwjgl3ify 支持列表、也不在上述白名单里，则不会自动启用输入法（可在 `FocusDetector` 的 `PATH_BINDINGS` 里增加路径）。
- 通过 `-Dgtnhimefix.disable` 启动参数可以完全禁用本模组。

## 安装

把 `gtnh-ime-fix-1.1.1.jar` 放进整合包的 `mods` 目录后重启游戏即可。客户端启动完成后，日志里会出现：

```
[gtnhimefix] Windows IME bridge loaded
[gtnhimefix] IME ACTIVE | screen=... | lwjgl3ify=... | detected=...
```

## 卸载

从 `mods` 目录删除 `gtnh-ime-fix-1.1.1.jar` 即可，无配置文件、无注册表写入。

## 构建

```
powershell -ExecutionPolicy Bypass -File build.ps1
```

依赖：Forge universal 1.7.10-10.13.4.1614、log4j-api/core 2.0-beta9、JNA 5.15.0（放进 `lib/`），JDK 8+ 的 `javac`/`jar`。

`build.ps1` 顶部的 JDK 与游戏库路径默认指向本机环境，克隆后请按自己的环境修改，或在调用时通过 `-ForgeJar`、`-Log4jApi`、`-Log4jCore`、`-JdkHome` 参数传入。

## 验证记录（2026-12-30）

- 单元测试（`test/src`，独立桩类）：**22/22 通过**，覆盖原版 GuiTextField（生产名 `func_146206_l`）、GuiChat、NEI 静态搜索/数量框、NEI GuiRecipe、AE2 终端搜索框、AE2 GuiCraftAmount 排除、ModularUI 1 焦点路径、Angelica 字体测试框、ServerUtilities TextBox、lwjgl3ify 状态同步/复位、JNA Win32 IME 桥接加载与调用。
- 实机启动：HMCL 3.17.3 启动 GTNH 2.9.0（Java 17.0.19 + lwjgl3ify 3.0.42）。FML 成功识别并启用本模组；在 `logs/fml-client-latest.log` 中确认：`[gtnhimefix] Windows IME bridge loaded`、`GTNH IME Fix 1.0.0 initialized`，进入主菜单/存档时 IME 正确保持 disabled，在创造模式物品栏搜索框中聚焦时光标输入被识别并切换为 `IME ACTIVE | screen=...GuiContainerCreative | lwjgl3ify=true | detected=true | bridge=true`。
- v1.1.0（F11 全屏支持）：23/23 单元测试通过（新增 lwjgl3ify borderless 标志测试）；实机启动日志确认 `GTNH IME Fix 1.1.0 initialized (client-side, no Mixin/ASM); borderlessFullscreen=true` 并到达主菜单。F11 实际按键由用户在游戏中验证；`lwjgl3ify.cfg` 的 `borderless=false` 已改为 `true`（旧文件备份为 `config/lwjgl3ify.cfg.bak-gtnhimefix`）。
- v1.1.1（元数据与许可证更新）：功能与 1.1.0 相同；作者元数据改为 heom_yyds，项目采用 MIT 许可证，jar 内附 `LICENSE-GTNH-IME-FIX.txt`。重新构建后 23/23 单元测试通过。
- 说明：首次启动时整合包在初始化阶段崩溃过一次，根因是 GTNH 自带的 `chromatictooltips-1.0.36-GTNH.jar` 与 `chromatictooltipscompat-1.0.40-GTNH.jar` 在 PREINIT 抛错（FML 报错时又被 Log4j/RFB 的 `IResourceManagerReloadListener` 类加载问题掩盖）。把这两个装饰性 tooltip 模组移到 `mods-disabled-20261230/` 后，整合包与本模组均正常启动；与本模组无关。

## 许可/致谢

- 本模组自身代码采用 [MIT License](LICENSE)。
- 开发协助：DeepSeek Harness（DSH，AI 编程助手）。
- 思路参考：[IMBlocker](https://www.mcmod.cn/class/3358.html)、[InputMethodBlocker](https://www.mcmod.cn/class/4006.html) 及 InputMethodBlocker-GTNH。
- 内置 JNA 5.15.0：dual-licensed LGPL-2.1-or-later / Apache-2.0，原始许可文件见 jar 内 `META-INF/LICENSE`、`META-INF/LGPL2.1`、`META-INF/AL2.0`。
- 本模组源码为独立实现，未复制上述模组的代码。
