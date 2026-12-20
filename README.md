# advanced-mapEdit

[工程树与开发入口](工程树.md) · [开发规范](docs/MINDUSTRY_JAVA_MOD_DEV_SPEC.md) · [工程约定](AGENTS.md)

在 Mindustry 和 MindustryX 主菜单增加「高级地图编辑器」。像素工具和原版工具共用一张地图、一份撤销记录和原版的 `.msav` 保存流程。只使用原版素材制作的地图可以直接在未安装本模组的游戏里打开。

## 开发理念

地图制作优先。画笔、选区、吸管等工具沿用像素绘图的操作习惯。遇到概念冲突，以 Mindustry 原版的地块规则为准。每格只有一块地板，可以更换材质，不能擦除。石头是新地图的初始地板。目标图层只决定工具读写哪些地块内容，不会为地图增加图层、标签或模组依赖。

## 构建与使用

用 JDK 17 打开本目录的 Gradle 工程。仓库自带 Gradle 8.12 Wrapper，首次构建会下载依赖并校验 SHA-256。原版基线为 `v160.8`，X 基线为 `v2026.12.X39`。

```powershell
.\gradlew.bat clean build smokeTest
```

在 Linux 或 macOS 上运行 `./gradlew clean build smokeTest`。`build` 检查 JAR 的入口、元数据和依赖，`smokeTest` 用同一份桌面包在两个隔离的无界面服务器上启动并核对入口。构建产物位于 `build/libs/`。

| 文件 | 用途 |
| --- | --- |
| `advanced-mapEdit-1.1-desktop.jar` | 桌面测试，GitHub 发行包名为 `advanced-mapEdit-desktop-1.1.jar` |
| `advanced-mapEdit-1.1.jar` | 执行 `deploy` 后生成，包含桌面类和 Android dex |

1. 在游戏的「模组 → 导入模组」中选择一个适用的 JAR，重启游戏。从改名前的版本升级时，请先停用或移除旧包，避免同时出现两个编辑器入口。新版使用独立的设置键，如需地图尺寸提示，请重新开启。
2. 从主菜单「高级地图编辑器」新建地图，或单击已有地图直接打开。右侧默认选中染色地板，可用色板或「颜色」按钮选色。滚轮或顶部「−」「+」缩放，中键或空格拖动平移，点击缩放百分比回到全图。
3. 右上角的画笔和材质按钮可分别收起两侧面板。点击「原版编辑器」可在同一张图上使用喷枪等原版功能。画布下方的「返回像素工具」切回绘图界面，原版工具页新选的材质会带回来。
4. 左上角菜单沿用原版的地图信息、尺寸、生成、导入导出、试玩和退出流程。用内置地图作底图时，先在「地图信息」里改名再保存。退出后回到高级地图列表，点击「返回」回主菜单。主菜单原有的「地图编辑器」依然直接进入原版流程。

## 目标图层与建筑

右栏顶部可以切换「全图层」「地板层」「方块层」。第二行显示当前层的编辑目标，切换时保留选区。比如在「地板层 → 主地板」用魔棒选中一片沙地，再切到「覆盖层」，选铜矿并按 `F`，就只在这片沙地上铺矿。

制作水下地形时，先用「主地板」铺浅水或深水，再从「覆盖层」列表的「水下地板」分组中选择沙子、黑沙或其他材质。搜索框也能直接查找这些材质。鼠标指向水下地形时，底栏显示主地板和覆盖物。矿物和水下地板共用一个位置，换成水下地板会替换原有覆盖物。普通矿石遵循原版放置规则，需要先铺矿再覆水。

| 目标 | 魔棒、油漆桶和替换如何匹配 | 落笔行为 |
| --- | --- | --- |
| 全图层 | 同时比较地板、覆盖物、方块及对应颜色、队伍和方向 | 画笔按材质写入相应位置，吸管优先取上层，擦除保留地板 |
| 地板层 → 主地板 | 同种地板及颜色，忽略上方内容 | 更换材质，禁用橡皮、擦除和剪切 |
| 地板层 → 覆盖层 | 矿物、出生点、文字、水下地板等及其配置 | 只写覆盖位。水下地板只能铺在支持它的液体下，油漆桶遇到陆地就停止 |
| 方块层 → 全部 | 按地形墙或建筑匹配，忽略主地板与覆盖物 | 可一起框选、复制、擦除地形墙和建筑，保留地板和覆盖物 |
| 方块层 → 建筑 | 相同种类、所属队伍和可旋转建筑的朝向 | 以整座建筑为单位放置和移除，不覆盖地形墙 |
| 方块层 → 地形墙 | 相同天然墙、装饰物及颜色 | 只改地形，避开建筑 |
| 建筑配置 → 队伍 | 同队建筑，不区分种类和方向 | 改派所属队伍，保留建筑配置，可按名称或编号搜索队伍 |

- 在「全图层」或方块层的「全部」「建筑」下点分类图标筛选，再点同一个取消。可用本地化名称或内部名搜索。高级入口内的原版工具页也能按这十类筛选建筑。
- 选中建筑后，点色块设置放置队伍。点色块旁的「队伍」可搜索全部队伍，选定后可直接涂改现有建筑的归属，或点「返回建筑放置」继续建造。箭头或 `R` 调整朝向。吸管取建筑时一并取队伍和方向。多格建筑需要完整占地，不能越界、交叠或放到选区外。对空地使用多格建筑的油漆桶或替换时，未划定选区只放一座。
- 原版的撤销记录不保存任意建筑配置。复制、移除或替换会跳过已识别的带配置建筑并提示，复杂配置请使用原版功能。队伍工具不改配置。

## 像素绘图

- `B` 画笔、`I` 吸管、`L` 直线、`U` 矩形、`O` 椭圆。按住 `Alt` 临时取样。在可擦除的目标上按 `E` 切换橡皮，或按住右键临时擦除。`[` 和 `]` 调整笔径，方笔、实心、左右和上下对称可组合。按住 `Shift` 绘制水平或垂直线、正方形和圆。
- `W` 魔棒与 `G` 油漆桶按目标匹配上下左右相连的区域。「替换」在选区或整图内匹配，不要求相连。`M` 框选；框选和魔棒都支持 `Shift` 加选、`Ctrl` 减选。`Ctrl+A` 全选、`Ctrl+I` 反选、`Ctrl+D` 取消选区，`F` 填充选区。
- `Ctrl+C` 复制当前目标，`Delete` 擦除、`Ctrl+X` 剪切可移除的内容。全图层复制会带上地板、非空覆盖物、墙和完整建筑，粘贴时空白部分不清空目标。`Ctrl+V` 预览，单击可重复盖印。超出地图的地形会裁掉，多格建筑整体跳过。粘贴时 `R` 顺时针旋转、`H` 左右翻转、`V` 上下翻转。剪贴内容和选区只在本次编辑中使用。
- 画笔和直线沿拖动方向紧密排列建筑，放不下整座时末端自动收短。画笔转弯或折返会保留已预览的落点。矩形和椭圆按建筑占地对齐，支持空心和实心。笔径显示覆盖的格数，多格建筑每次加粗会向两侧各扩一座。画实心建筑图形时笔径固定为一座，切回空心时恢复之前的笔径。
- 手持多格建筑时，右键临时橡皮沿用当前建筑笔刷的大小和对称设置。切换到橡皮工具可按单格笔径精擦。红框表示当前笔刷范围，淡红色标出实际会移除的内容，碰到多格建筑按整座处理。
- 拖动时预览，松开提交。左键绘制或擦除时按右键，或右键擦除时按左键，都会取消当前整笔。松开鼠标后可重新起笔。`Ctrl+Z` 撤销一笔，`Ctrl+Y` 或 `Ctrl+Shift+Z` 重做，`Ctrl+S` 保存，`Ctrl+G` 切换像素网格。`Esc` 依次取消当前笔迹、粘贴或选区，空闲时打开地图菜单。
- 需要进入编辑器时的尺寸提示，可在「设置 → advanced-mapEdit」中开启。原版使用顶部淡出提示，X 优先使用 `UIExt.announce`。

## 继续开发

- 保持顶部地图与视图操作、左侧工具和选区、中央画布、右侧目标与素材、底部状态的布局。图层与建筑分类不进弹窗，复杂功能优先用二级菜单。详见[界面开发注意](AGENTS.md#界面开发注意)。
- [EditorTools](src/main/java/io/github/lonelycu/advancedmapedit/editor/EditorTools.java) 管理独立地图列表和返回流程。[AdvancedWorkspace](src/main/java/io/github/lonelycu/advancedmapedit/ui/AdvancedWorkspace.java) 在原版对话框里切换工作区。[PixelSession](src/main/java/io/github/lonelycu/advancedmapedit/editor/PixelSession.java) 维护手势、选区和剪贴内容。[PixelEdits](src/main/java/io/github/lonelycu/advancedmapedit/editor/operations/PixelEdits.java) 将一次操作交给原版编辑器记录。
- [公共入口](src/main/java/io/github/lonelycu/advancedmapedit/AdvancedMapEditMod.java) 在 `ClientLoadEvent` 安装工具。对话框尺寸变化时会重建布局，新增控件优先使用公开接口。设置的 builder 可以执行多次，事件监听放在 builder 外。
- [X 入口](src/xCompat/java/io/github/lonelycu/advancedmapedit/compat/AdvancedMapEditXMod.java) 继承公共逻辑。仅在实际显示时访问 X API，缺失时仅记录一次降级原因。公共源集可用 `.\gradlew.bat compileJava` 单独编译。
- 项目名、显示名和 JAR 前缀保留 `advanced-mapEdit` 的大小写。Mindustry 的运行时 ID 为 `advanced-mapedit`，构建时将[语言资源](assets/bundles)中的 `@modId@` 替换为该 ID，与 UI 控件、设置键和冒烟测试一致。新增文案同时维护默认英文和中文。
- 需要修改地图时，先用副本验证原版编辑器的操作记录。参考 `MapView` 对 `resetSaved()` 与 `flushOp()` 的调用，以及 X `patches/client/0041-C-Editor.patch` 对笔刷、队伍选择和工具布局的调整。

## Android 与离线依赖

在 Android SDK 中安装 `platforms;android-35` 和 `build-tools;35.0.1`。设置 `ANDROID_HOME`、`ANDROID_SDK_ROOT` 或用 `-PandroidSdk` 指向 SDK 根目录。

```powershell
.\gradlew.bat deploy "-PandroidSdk=C:\Android\Sdk"
```

Gradle 发行包已缓存后，可将以下原始文件放在本地 `libs/`，运行 `.\gradlew.bat --offline clean build smokeTest`。使用前核对 [依赖摘要](gradle/verification-metadata.xml)。

- [原版编译依赖 dependencies.jar](https://github.com/Anuken/Mindustry/releases/download/v160.8/dependencies.jar)
- [原版服务端 server-release.jar](https://github.com/Anuken/Mindustry/releases/download/v160.8/server-release.jar)
- [MindustryX 编译与启动依赖 server-2026.12.X39.jar](https://github.com/TinyLake/MindustryX/releases/download/v2026.12.X39/server-2026.12.X39.jar)

工程基于 [MindustryJavaModTemplate 的 b97291c 版本](https://github.com/Lonely-CU/MindustryJavaModTemplate/tree/b97291c0311dd884a76595010869ebfa4c0c0acb)。开发规则见 [工程约定](AGENTS.md) 和 [Java 模组开发规范](docs/MINDUSTRY_JAVA_MOD_DEV_SPEC.md)。
