# Mindustry Java Mod 双端模板

用一份 Java 代码维护原版 Mindustry 与 MindustryX 模组。原版加载 `main`，支持双入口的 MindustryX 加载 `mainX`。两个入口共用一个 JAR。默认目标为 Mindustry `v160.8` 和 MindustryX `v2026.12.X39`。

模板提供可关闭的性能采样示例、中文和英文资源、双端启动测试、Android 合包及 GitHub Actions。项目可以独立克隆和构建。

## 快速开始

安装 **JDK 17**。在项目根目录执行以下命令。仓库自带 Gradle 8.12 Wrapper，首次运行会下载 Gradle 和游戏依赖。

Windows PowerShell

```powershell
.\gradlew.bat clean build smokeTest
```

Linux / macOS

```sh
./gradlew clean build smokeTest
```

桌面包位于 `build/libs/dual-mod-template-1.0.0-desktop.jar`。在游戏里选择「模组 → 导入模组」，导入后重启。原版和 MindustryX 使用同一份文件。

打开「设置 → Dual Mod Template → 记录性能耗时」并进入对局。开关默认关闭。开启后，游戏运行时约每秒打印一次渲染和实体更新的窗口均值，单位为毫秒。X 入口还会输出上一次逻辑更新的耗时，单位为纳秒。暂停或退回主菜单后停止采样。

## 开始自己的模组

1. 修改 [mod.json](mod.json) 的 `name`、`displayName`、`author`、`description` 和 `version`。用稳定的小写连字符内部名。`name` 和 `version` 决定成品文件名，`minGameVersion` 同时指定原版编译与测试版本。
2. 用 IDE 重构两个源集中的 `example.dual` 包名与入口类，更新 `main` 和 `mainX` 的全限定名。保持入口公开且具备无参构造器。
3. 在 [TemplateMod.java](src/main/java/example/dual/TemplateMod.java) 添加公共功能。在 [XTemplateMod.java](src/xCompat/java/example/dual/XTemplateMod.java) 添加可选增强。若替换性能示例，同步调整两端的 `logTimings`、`installClient` 和 [语言资源](assets/bundles)。
4. 把资源放到 `assets/`，构建会将其中的文件放到 JAR 根目录。可选图标放在项目根的 `icon.png`。语言文件中的 `@modId@` 会替换为内部名，便于隔离设置和内容键。
5. 重新运行 `build smokeTest`。测试用 `init()` 中的 `Loaded @ via @` 日志核对实际入口。调整该日志时同步修改 [构建脚本](build.gradle.kts) 的 `serverTest`。

### 工具与优化模组

默认 `hidden: true`，适合客户端统计、绘制优化或允许对端缺席的工具。只在图形客户端安装设置和事件，服务端保留启动日志。注册常驻监听器一次，限制高频查询和日志输出。测量优化效果时固定存档、视角、游戏速度和画质，分别比较原版和 X 环境的开关状态。

### 内容模组

将 `hidden` 改为 `false`，在公共入口中覆盖 `loadContent()`。例如，添加一个新物品可以在 `TemplateMod` 内写入以下方法。

```java
@Override
public void loadContent() {
    new mindustry.type.Item("alloy", arc.graphics.Color.valueOf("74b8da"));
}
```

添加贴图 `assets/sprites/alloy.png`，在 `assets/bundles/bundle.properties` 中写入 `item.@modId@-alloy.name = Alloy`，在 `bundle_zh_CN.properties` 中添加对应中文。将内容注册放在公共入口，两端按相同顺序创建。联机时安装匹配的模组版本。隐藏模组的 Java 内容回调会被跳过。

### MindustryX 适配

`src/main/java` 只针对原版编译。`src/xCompat/java` 能访问公共输出及 X 的 API。X 的入口继承公共入口，只覆盖需要增强的方法。示例将 `DebugUtil` 隔离在延迟加载的 `XMetrics` 中，缺失该 API 时记录一次原因并继续公共采样。

支持 `mainX` 的 X 会优先实例化该入口，保证它随成品一起打包。如果只使用原版 API，可以删除 `mainX` 字段和对应的 X 源文件，两端将共用 `main`。宿主 API 使用 `compileOnly`，发布包只携带模组自己的类与资源。

## 构建与验证

| Gradle 任务 | 用途 |
| --- | --- |
| `jar` | 生成桌面 JAR |
| `build` | 生成桌面包并执行 `verifyMod`，检查入口、元数据、宿主类泄漏及隐藏模组的内容目录 |
| `smokeVanilla` / `smokeX` | 在 `build/tmp/` 下分别创建新目录，启动对应无界面服务器，检查入口并退出 |
| `smokeTest` | 对同一份桌面包运行两种启动测试 |
| `jarAndroid` | 使用 D8 生成含 `classes.dex` 的中间文件 |
| `deploy` | 合并桌面类、资源和 Android dex，生成可同时在桌面及 Android 导入的 JAR |

默认的启动测试应分别出现 `Loaded dual-mod-template via example.dual.TemplateMod` 和 `Loaded dual-mod-template via example.dual.XTemplateMod`。图形界面、Loader、Android 和多人联机需在目标环境实际检查。

### Android 合包

需要 Android SDK。默认安装 `platforms;android-35` 与 `build-tools;35.0.1`，版本在 [gradle.properties](gradle.properties) 中配置。支持 `ANDROID_HOME`、`ANDROID_SDK_ROOT`，也可以用 `-PandroidSdk` 指定 SDK 根目录。

```powershell
.\gradlew.bat deploy "-PandroidSdk=C:\Android\Sdk"
```

```sh
./gradlew deploy
```

默认合包路径为 `build/libs/dual-mod-template-1.0.0.jar`。发布时可直接选用这个文件。每个游戏实例只需导入一个版本。

### 依赖与离线构建

Gradle 优先读取本地 `libs/`，随后从两个上游的 GitHub Releases 下载。可预先把下列官方文件放在 `libs/`，该目录已加入 Git 忽略规则。

| 文件 | 用途 |
| --- | --- |
| [dependencies.jar](https://github.com/Anuken/Mindustry/releases/download/v160.8/dependencies.jar) | 原版 Java API |
| [server-release.jar](https://github.com/Anuken/Mindustry/releases/download/v160.8/server-release.jar) | 原版服务器启动测试 |
| [server-2026.12.X39.jar](https://github.com/TinyLake/MindustryX/releases/download/v2026.12.X39/server-2026.12.X39.jar) | X 源集编译、启动测试和 D8 类路径 |

Gradle 发行包已缓存且游戏依赖已缓存或备齐后，可执行 `./gradlew --offline clean build smokeTest`。核对依赖使用 [SHA-256 校验清单](gradle/verification-metadata.xml)。升级时联动更新 `mod.json` 的 `minGameVersion` 与 `gradle.properties` 的 `mindustryXVersion`，移走过期的本地 JAR，按发布页摘要核验后更新清单，再跑两端测试。

## 在 GitHub 上使用

仓库内的 [构建工作流](.github/workflows/build.yml) 在推送、拉取请求和手动触发时运行。成功后可从该次 Actions 的 `mod-jars` 下载桌面包和合包。发布版本时将合包作为 Release 附件上传。

若要让其他人通过 **Use this template** 创建项目，在 GitHub 仓库的 **Settings → General** 中启用 **Template repository**。公开分发前填写实际作者和仓库信息，并按项目需要选择许可证。
