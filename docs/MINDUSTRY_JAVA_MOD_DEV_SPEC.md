# Mindustry Java 模组开发规范 · 原版与 MindustryX

本工作区全部工程共同使用这份规范。开发、迁移和审查 Java 模组时，先确定**哪一端拥有状态、缺少模组时会怎样、性能收益如何复现**。原版提供完整的基础功能，MindustryX（下文简称 X）可以增加观测、展示和可选加速。涉及世界规则、内容注册、存档或协议时，两条入口遵守同一份数据约定。

**阅读路径**　[选型](#scope) · [版本与构建](#build) · [双入口示例](#sample) · [加载与事件](#lifecycle) · [内容与资源](#content) · [存档与设置](#save) · [网络与服务端](#network) · [性能工程](#perf) · [渲染与界面](#render) · [X 能力](#xapi) · [验收](#verify) · [规范同步](#sync)

<a id="scope"></a>
## 1. 按运行位置选入口

| 需求 | 入口与元数据 | 状态与兼容边界 |
| --- | --- | --- |
| 帧耗时、局部统计、绘制裁剪、快捷操作、HUD 或设置面板 | `Mod`，能单端运行时用 `hidden: true` | 在客户端维护派生数据。关闭优化、切图或缺少 X 时，世界结果一致 |
| 服务器诊断、地图统计、命令、存档维护 | `mindustry.mod.Plugin`，加载器自动设为隐藏 | 在服务端执行。原版客户端可以连接，界面扩展另行协商 |
| 新物品、方块、单位、星球，或参与模拟的内容调整 | `Mod`，保留默认 `hidden: false` | 联机双方安装匹配版本。内容名、顺序、字段格式与本地画质、语言和 X 开关无关 |
| 服务端权威计算和可选客户端面板 | 服务端插件加可选客户端工具，或同一包按角色注册 | 用原版命名通道协商功能。对端缺席时保留命令或原有操作 |
| 必须双端同时支持的新协议、实体或世界规则 | 可见 `Mod`，明确最低版本和必需依赖 | 缺少必要能力时明确提示版本要求。仅增强功能可以单独关闭 |

**项目约定**

- 从问题出发选最小入口。统计工具通常只需事件、索引和设置。涉及引擎私有循环的优化，先确认公开 API 能否做到，以及 X 已经在哪些条件下执行了同类工作。
- 将内容定义、权威状态、客户端表现和 X 适配放在职责清楚的类中。一个类能完成的功能无需额外框架。沿用工程已有包名、构建工具和代码风格，新包采用自己的命名空间。
- 让类名体现职责，例如 `ThresholdBlock`、`ThresholdBuild`。区分共享定义和每局实例，字段用可辨认的单位后缀，如 `intervalTicks`、`elapsedNs`、`radiusTiles`。显式管理注册、停用和释放时机，避免用静态初始化启动任务。
- 用具体异常类型和上下文定位错误。可选 API 缺失时关闭对应增强并记录一次原因。内容注册失败、存档格式错误等影响正确性的问题应保留异常链，禁止以空 `catch` 掩盖。
- `Vars.headless` 表示无图形环境。`Vars.net.client()` 表示联网客户端，`Vars.net.server()` 表示活动主机或服务器。单机时两者通常都为假。单机或主机的权威路径常用 `!Vars.net.client()`，另检查游戏状态和回放语义。主机也有 UI。
- `hidden` 控制兼容清单和 Java 内容回调。`Mods.getModStrings()` 只包含启用且可见的 `name:version`，`Mods.getIncompatibility(...)` 比较这份清单。隐藏模组必须允许对端缺席，避免改变全局包编号或内容 ID。
- `Mods.loadContent()` 对隐藏模组跳过 Java `loadContent()`，后续数据文件扫描和 `loadModPatches()` 有各自的循环。发布纯工具时检查成品，移除误带的 `content/`、`patches/` 和意外资源覆盖。

源码定位　`Mindustry/core/src/mindustry/mod/Mods.java` 的 `loadMod`、`loadContent`、`getModStrings`、`getIncompatibility`，以及 `net/Net.java` 的 `server`、`client`。下文原版短路径均相对 `Mindustry/core/src/mindustry/`，`Arc` 的路径相对 `arc-core/src/arc/`。

<a id="build"></a>
## 2. 版本、工程与交付物

### 2.1 这次比对使用的源码

| 对象 | 版本和提交 | 查证入口 |
| --- | --- | --- |
| [Anuken/Mindustry](https://github.com/Anuken/Mindustry/tree/19a0f40d44514f4802a8b79770456e7e32e34da0) | `master` / `v160.8` · `19a0f40d44514f4802a8b79770456e7e32e34da0` | `Mindustry/`，含 `core/`、`server/`、`annotations/`、`build.gradle` |
| [TinyLake/MindustryX](https://github.com/TinyLake/MindustryX/tree/4b7e510ba8671d2ad8ec6c5e8158e6e2ee055c50) | `main` · `4b7e510ba8671d2ad8ec6c5e8158e6e2ee055c50` | `MindustryX/src/`、`assets/`、`buildPlugins/` 和 `patches/` |
| X 引用的上游 | `work` 与上述原版提交相同，`Arc` 为 `2f367c89060e89f743982012fba27c932736b050` | `git -C MindustryX ls-tree HEAD work Arc`。原版本身的 Arc 依赖另查 `Mindustry/gradle.properties` 的 `archash` |
| [X39 发布版](https://github.com/TinyLake/MindustryX/releases/tag/v2026.12.X39) | `v2026.12.X39` · `892b21914c1816f1ec0a77ede014dd429bc89705` | `git -C MindustryX diff --stat v2026.12.X39 HEAD`。`client/0081`、`client/0082`、`arc/0009` 在该版本之后加入 |
| [官方 Java 模板](https://github.com/Anuken/MindustryJavaModTemplate/tree/32898e9270bf986337388353b5ba6fe2f9c1b95b) | `32898e9270bf986337388353b5ba6fe2f9c1b95b` | `build.gradle.kts`、`mod.hjson` 和 `README.md`，用于核对依赖与 D8 流程 |

X 通过补丁维护引擎改动。刚初始化的 `work/` 和 `Arc/` 指向上游基线。阅读 X 的最终行为需将 `patches/arc/` 对应到 Arc，将 `patches/picked/`、`patches/client/` 依次对应到 Mindustry，再看根目录 `src/mindustryX/` 与 `src/arc/`。下文 `client/0074` 等编号对应这次提交的补丁文件名前缀。升级时按类和方法重查，编号可能漂移。涉及 X 本体开发还需阅读 `MindustryX/AGENTS.md` 中的展开、构建和补丁回生流程。

### 2.2 编译与依赖

1. 当前基线采用 **JDK 17，Java 17 字节码**。依据是 `Mindustry/settings.gradle`、`build.gradle` 中的 `--release 17`、官方模板及 X 的 `client/0001`、`client/0002`。旧版本工程按实际游戏和运行环境单独选目标。Java 语言级别、Android 平台 API 和游戏 build 是三项独立条件。
2. 固定最低支持版本的编译依赖，优先采用对应 release 的 [dependencies.jar](https://github.com/Anuken/Mindustry/releases/download/v160.8/dependencies.jar) 或官方模板的 Ivy 下载方式。原版入口和公共代码只用原版编译路径。X 专用源集可对匹配的 X 发布 JAR 或本地构建产物编译，确认需要的类确实在该文件内。
   - 用 `javac` 单独核对片段时显式指定 `-sourcepath src/main/java`。本版 `dependencies.jar` 同时包含宿主源文件，省略源码路径可能让编译器尝试重编宿主并报告缺少引擎注解。
3. Mindustry、Arc、X 及宿主提供的依赖均用 `compileOnly`。成品检查 `mindustry/`、`arc/`、`mindustryX/` 和重复的运行库。`Mods.loadMod` 会检查部分入口的父类加载器。即使通过该检查，重复类仍会导致类型身份和静态状态不一致。
4. 第三方库按实际需要打包、隔离和验证许可证。展开 `runtimeClasspath` 前检查传递依赖。X 的 `InternalMods.load()` 提供 Kotlin 元数据，原版上的 Java 公共层应能在缺少 Kotlin 运行库时独立加载。
5. 桌面 JAR 留下 `.class`。发布 Android 时按官方模板用 D8、对应 SDK 的 `android.jar` 和完整编译类路径生成 `classes.dex`，将 dex 与桌面包合并，并在 Android 实测。官方模板提供 `jar`、`jarAndroid`、`deploy`，第 3 节精简构建只生成桌面包。`Mods.loadMod` 明确拒绝 iOS 的 Java 类模组。

### 2.3 元数据和包布局

- 工程可用 `src/main/java/`、`src/xCompat/java/`、`assets/`、`mod.hjson`。官方模板默认使用 `src/`，已有工程按其源集配置组织。构建时把 `assets/` 的内容展开到包根。
- 加载器按 `mod.json`、`mod.hjson`、`plugin.json`、`plugin.hjson` 识别元数据。项目统一选一个入口文件，显式填写稳定的 `name`、`version`、`main`、`java: true` 和真实的 `minGameVersion`。入口类公开、具备可访问的无参构造器。`mainX` 仅在提供 X 专用入口时填写。
- `name` 经去色、小写、空格转连字符后产生 `internalName`。推荐从第一版就用小写连字符名。展示名用 `displayName`，重命名前评估配置目录、贴图、存档、依赖与联机迁移。`dependencies` 和 `softDependencies` 使用依赖的内部名，软依赖缺失时禁止提前解析其类型。
- `minGameVersion` 写游戏 build，如 `"160.8"`。`Version.isAtLeast` 按 build 和 revision 比较，开发版 `build <= 0` 有放行分支。当前 `Vars.minJavaModGameVersion` 为 `154`，表示普通客户端对 Java 模组声明的最低主版本门槛。`legacyCompatible` 和 headless 的门槛例外仍受入口加载时的 `Version.isAtLeast` 等条件约束。
- 排查未加载时，按 `Mods.loadMod` 检查元数据选择、主类路径或 dex、启用设置、失败后的安全加载、版本、依赖、`skipModCode` 及首个异常。`java: true` 可强制尝试加载，不能补齐缺失的入口文件。

<a id="sample"></a>
## 3. 可运行示例 · 同一 JAR 的性能采样工具

这个示例给客户端增加一个默认关闭的设置。开启后，运行中的世界每隔约一秒输出渲染和实体更新耗时。X 入口额外读取最近已完成的逻辑耗时。两端的无界面服务器只记录实际入口，便于检查同一包的类加载。

### 3.1 工程文件

`mod.hjson`

```hjson
name: frame-meter
displayName: Frame Meter
version: "1.0.0"
minGameVersion: "160.8"
java: true
hidden: true
main: example.meter.MeterMod
mainX: example.meter.XMeterMod
```

`build.gradle.kts`。将原版 `dependencies.jar` 放在 `libs/`，把 X39 的 [server-2026.12.X39.jar](https://github.com/TinyLake/MindustryX/releases/download/v2026.12.X39/server-2026.12.X39.jar) 保存为 `libs/server-x.jar`。示例用到的 `DebugUtil` 在这个产物中。应用到其他工程时，选择覆盖所需 API 的产物。

```kotlin
plugins {
    java
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17))
}

val xCompat by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
}

dependencies {
    compileOnly(files("libs/dependencies.jar"))
    add(xCompat.compileOnlyConfigurationName, files("libs/server-x.jar"))
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(17)
}

tasks.jar {
    archiveFileName.set("frame-meter.jar")
    from(xCompat.output)
    from("mod.hjson")
    from("assets")
}
```

`assets/bundles/bundle.properties`

```properties
frame-meter.title = Frame Meter
setting.frame-meter-log.name = Log frame timings
```

`assets/bundles/bundle_zh_CN.properties`

```properties
frame-meter.title = 帧耗时采样
setting.frame-meter-log.name = 记录帧耗时
```

### 3.2 原版入口

`src/main/java/example/meter/MeterMod.java`

```java
package example.meter;

import arc.Core;
import arc.Events;
import arc.util.Log;
import arc.util.Time;
import mindustry.Vars;
import mindustry.core.PerfCounter;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.game.EventType.Trigger;
import mindustry.mod.Mod;

public class MeterMod extends Mod {
    private static final String logKey = "frame-meter-log";
    private long lastSampleNs;

    @Override
    public void init() {
        Log.info("Frame Meter entry = @", getClass().getSimpleName());
        if (Vars.headless) return;
        Events.on(ClientLoadEvent.class, event -> {
            Vars.ui.settings.addCategory(Core.bundle.get("frame-meter.title"),
                table -> table.checkPref(logKey, false));
            lastSampleNs = Time.nanos();
            Events.run(Trigger.afterGameUpdate, this::sample);
        });
    }

    private void sample() {
        if (!Core.settings.getBool(logKey)) return;
        long now = Time.nanos();
        if (now - lastSampleNs < 1_000_000_000L) return;
        lastSampleNs = now;
        Log.info("Frame Meter render=@ ms, entities=@ ms",
            PerfCounter.render.valueMs(), PerfCounter.entityUpdate.valueMs());
        sampleExtra();
    }

    protected void sampleExtra() {
    }
}
```

### 3.3 X 入口

`src/xCompat/java/example/meter/XMeterMod.java`

```java
package example.meter;

import arc.util.Log;
import mindustryX.features.DebugUtil;

public final class XMeterMod extends MeterMod {
    private boolean extraAvailable = true;

    @Override
    protected void sampleExtra() {
        if (!extraAvailable) return;
        try {
            Log.info("Frame Meter X previous logic=@ ns", XMetrics.logicNanos());
        } catch (LinkageError missingApi) {
            extraAvailable = false;
            Log.warn("Frame Meter X metrics disabled: @", missingApi);
        }
    }

    private static final class XMetrics {
        static long logicNanos() {
            return DebugUtil.logicTime;
        }
    }
}
```

在该示例的工程根执行 `gradle clean jar` 或项目对应的 wrapper 命令。用 `jar tf build/libs/frame-meter.jar` 确认存在两个入口、`XMeterMod$XMetrics.class`、两份 bundle 和根元数据。把同一 JAR 分别放入干净的原版与 X 测试环境。原版日志应显示 `MeterMod`，X 显示 `XMeterMod`。客户端还要实测设置、采样、暂停与重新开局。`DebugUtil.logicTime` 在 X 的 `Logic.update()` 尾部写入，`afterGameUpdate` 读到上一次已完成的值。此示例用于观察趋势，帧时间分位数的采集见第 8 节。

**双入口约束**

- 原版 `Mods.ModMeta` 没有 `mainX`，Arc `Json` 默认忽略未知字段。X 的 `client/0074` 在加载类之前用非空 `mainX` 替换 `main`。X 只实例化选中的入口。示例用继承共享初始化，覆盖 `init()` 或 `loadContent()` 时明确调用公共实现一次。
- X 入口缺失或构造失败时加载器会报错。把可能缺失的类型放进延迟调用的适配类，使入口本身在目标 X 版本上可加载。`Mods.getMod(Class)` 使用精确类匹配，跨入口查询优先 `Vars.mods.getMod("frame-meter")`。
- 没有 X 增强时只提供 `main`。只需探测一个可选方法时，可在初始化期用 `Class.forName(className, false, getClass().getClassLoader())` 和确切签名解析一次，缓存当前实例的结果。区分缺类、缺成员、实际调用失败。避免在每帧、包处理或循环中探测。
- 公共类的父类、接口、字段、方法签名、静态初始化、方法引用和注解处理结果都要检查。只靠 `if` 包住直接调用仍可能在验证或链接时解析可选类型。保留基础功能，缺失增强时只记录一次可定位的原因。

<a id="lifecycle"></a>
## 4. 加载、事件与线程

| 阶段 | 应做的事 | 容易错过的时机 |
| --- | --- | --- |
| 主类构造 | 建立轻量实例状态，确需早期事件时注册一次 | 客户端加载可能涉及异步线程。此时访问 UI、图集或构造内容会依赖未完成的初始化 |
| `loadContent()` | 在当前模组上下文中依次创建 Java 内容 | 服务端也执行。所有可见 Java 内容先于数据内容，隐藏模组跳过此回调 |
| `ModContentLoadEvent` | 读取已解析的跨模组内容，处理必要的后置引用 | `ContentParser.finishParsing()` 和 `UnitStance.loadAfterMods()` 已执行。监听器需要提前安装 |
| `ContentInitEvent` | 读取已执行 `Content.init()`、`postInit()` 的定义 | 图标、客户端资源与数据补丁仍有后续阶段 |
| `Mod.init()` | 注册运行期事件、配置、命名网络通道、存档块 | 早期内容事件已经结束。命令有专用注册回调 |
| `ClientLoadEvent` / `ServerLoadEvent` | 前者添加客户端 UI 和设置，后者启动服务端专属工作 | 客户端在事件发出之后才设 `Vars.clientLoaded = true` |
| `WorldLoadBeginEvent` → `WorldLoadEndEvent` → `WorldLoadEvent` | 开始时废弃旧任务，最后再查邻接和索引 | `WorldLoadEndEvent` 先于邻接更新。完整的实体与自定义存档块还须按实际读入时序处理 |
| `ResetEvent` / `DisposeEvent` | 前者清除本局缓存和会话，后者释放自有资源、停止自建执行器 | 复用工具的全局监听只装一次，防止换图后重复运行 |

原版客户端沿 `ClientLauncher` 追踪 `mods.loadScripts() → content.createModContent() → content.init() → content.load() → mods.loadModPatches() → 各模块 init() → Mod.init() → ClientLoadEvent`。服务端沿 `Mindustry/server/src/mindustry/server/ServerLauncher.java` 追踪脚本、模组内容、`content.init()`、数据补丁、`Mod.init()` 和 `ServerLoadEvent`。X 在 `Vars.init()` 前部调用 `Hooks.beforeInit()`，客户端又将 `Hooks` 加为监听模块。X 服务端通过 `Core.app.addListener` 加入 `Hooks`，X39 的无界面启动实测中 `Hooks.init()` 晚于 `Mod.init()`。`RenderExt` 和 `UIExt` 在 headless 初始化会抛异常，守卫应放在首次访问这些类之前。

- `Events.on(EventClass.class, listener)` 用于事件对象，`Events.run(Trigger.xxx, runnable)` 用于枚举触发器。Arc `Events.fire` 同步调用监听者，执行线程取决于触发方。保留需要注销的 `Cons` 并配对 `Events.remove`。`Events.run` 内部包装回调，常驻触发器用一次注册加启停条件。避免清空全局监听表。
- `Logic.update()` 在游戏状态和暂停判断之前触发 `Trigger.update`。游戏内未暂停的模拟钩子使用 `beforeGameUpdate` 或 `afterGameUpdate`。绘制钩子只处理画面，UI 计时和模拟计时分开。
- `Time.delta` 是按名义每秒 60 个时间单位缩放的步长。`Building.delta()` 叠加时间倍率，`edelta()` 再叠加效率。按业务选择其一。`Time.run` 走游戏调度，清图时有 `Time.clear()` 路径。测真实耗时用 `Time.nanos()` 的差值。
- 只在引擎允许的线程读取或修改活动世界、实体组、UI、图集和 GL。耗时 IO 与纯计算交给有界任务。主线程先复制不可变输入，后台只消费快照，`Core.app.post(...)` 返回时校验世界代次、请求序号和目标仍有效。每个目标限制在途任务，合并重复请求，退图后丢弃过期结果。
- 异步回调禁止长期保存复用的事件对象、`Tmp`、可回收实体和原始网络缓冲区。线程切换前复制确实需要的值。资源创建与释放成对，释放自己拥有的资源，保留宿主共享资源。

源码定位　`ClientLauncher.java`、`core/ContentLoader.java`、`core/Logic.java`、`core/World.java`、`game/EventType.java`、`async/AsyncCore.java`、Arc `Events.java` 与 `util/Time.java`，X `src/mindustryX/Hooks.java`。

<a id="content"></a>
## 5. 内容、方块与资源

### 5.1 内容注册

- 在 `loadContent()` 中显式确定依赖顺序，如物品和液体、方块和单位、最后科技树。构造 `MappableContent` 时原版通过 `ContentLoader.transformName` 自动加 `<internalName>-`。若模组为 `factory-tools`，`new Item("alloy")` 注册为 `factory-tools-alloy`。同一内容类型的注册名必须唯一，跨类型查询用 `Vars.content.getByName(ContentType.item, "factory-tools-alloy")`。
- 构造顺序影响运行期数字 ID。两端以稳定顺序注册，避免按文件系统枚举、哈希表迭代、本机设置或是否安装 X 分支创建。持久化的外部配置用类型和稳定名，改名时提供旧名迁移和缺失资源处理。
- 数据内容目录按 `ctype/ContentType.java` 的 `folderName` 命名，如 `content/blocks/`、`items/`、`units/`、`liquids/`、`statuses/`、`weather/`、`planets/`。`Mods.loadContent` 对每个模组先处理 `contentOrder` 指定的**无扩展名文件名**，再按文件名排序。需提前加载的同名文件会争用同一键。
- `ContentParser` 先查 `ClassMap`，允许类解析且名称含点时再尝试全限定类名和模组加载器。数据补丁和受限加载场景另有 `allowClassResolution`、`allowAssetLoading`、`allowPatching` 边界。避免让普通数据内容直接引用 X 类。
- `UnitType` 选用与移动、载荷等能力匹配的 `constructor`，再配置 `aiController`、能力和显示。自定义实体需核对 `EntityMapping`、读写与网络同步。引擎的 `@EntityDef`、`@Remote`、`@SyncField` 等依赖注解处理和生成链，普通模组优先组合已有实体，避免生成同名宿主类。

### 5.2 方块实例与配置

`Block` 保存共享定义。每格的进度、配置和缓存放在 `Building` 子类中，通过 `buildType` 指定工厂。`Tile.changeBuild` 先看 `Block.hasBuilding()`，其默认条件是 `destructible || update`。只保存配置的普通可破坏方块可设 `destructible = true`。需要逻辑更新的建筑设 `update = true`，实现 `updateTile()` 并沿用父类的消耗和效率约定。配置声明用 `config`、`configClear`，UI 调用 `configure(value)`，`config()` 返回可复制到蓝图的值。`InputHandler.tileConfig` 会做交互权限检查，模组还需要校验取值、目标和玩法限制。蓝图配置、存档字段与运行期增量同步各自有独立入口。

下面是一个独立的配置与存档片段。放到可见内容模组中，在 `loadContent()` 创建 `new ThresholdBlock("threshold")`，按项目需要配置建造材料、解锁、贴图和 UI。假设修订 0 还没有阈值字段，修订 1 才写入。示例直接继承 `Block`，扩展已有建筑时先核对父类使用的修订号。

`src/main/java/example/factory/ThresholdBlock.java`

```java
package example.factory;

import arc.math.Mathf;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.gen.Building;
import mindustry.world.Block;

public final class ThresholdBlock extends Block {
    private static final int defaultThreshold = 50;

    public ThresholdBlock(String name) {
        super(name);
        destructible = true;
        configurable = true;
        buildType = ThresholdBuild::new;
        config(Integer.class, (ThresholdBuild build, Integer value) ->
            build.threshold = Mathf.clamp(value, 0, 100));
        configClear((ThresholdBuild build) -> build.threshold = defaultThreshold);
    }

    public class ThresholdBuild extends Building {
        private int threshold = defaultThreshold;

        @Override
        public Integer config() {
            return threshold;
        }

        @Override
        public byte version() {
            return 1;
        }

        @Override
        public void write(Writes write) {
            super.write(write);
            write.i(threshold);
        }

        @Override
        public void read(Reads read, byte revision) {
            super.read(read, revision);
            threshold = revision >= 1 ? Mathf.clamp(read.i(), 0, 100) : defaultThreshold;
        }
    }
}
```

读写必须同序、同宽，父类读写必须配对。追加字段为旧档填写默认值，删除旧字段仍要按旧格式消费字节。`BuildingComp.writeSync/readSync` 默认委托 `writeAll/readAll`，实际发送取决于同步路径。检查频繁同步字段的字节数。可由世界重建的索引、贴图和界面状态留在内存。

源码定位　`world/Block.java`、`world/Tile.java`、`entities/comp/BuildingComp.java`、`input/InputHandler.java`、`world/blocks/sandbox/ItemSource.java`、`world/blocks/production/GenericCrafter.java`、`type/UnitType.java`、`ctype/MappableContent.java`。

### 5.3 图集与文案

- `sprites/alloy.png` 通常打为 `factory-tools-alloy`。`sprites-override/` 保留原名，专用于有意覆盖。`Mods` 对已经带分类和模组前缀的名称另有处理。图集按区域名访问，避免依赖具体图集页大小、纹理位置或打包顺序。
- 静态资源放在 `assets/` 下，打包后 `sprites/`、`sprites-override/`、`bundles/`、`sounds/`、`shaders/`、`maps/`、`schematics/` 等位于包根。`Mods.buildFiles()` 为特殊目录以外的资源合并文件树。通用文件路径加模组前缀防止冲突。
- 内容显示文案用 `item.factory-tools-alloy.name`、`block.factory-tools-threshold.description` 等属性键。`@` 是部分 UI 的查找语法，属性文件中直接写键。默认 `bundle.properties` 提供回退，翻译按 locale 分文件。动态文本用 `Core.bundle.format` 的整句占位符。
- 客户端在图集可用后缓存 `TextureRegion`。动态贴图按 `Mod.packSprites(MultiPacker)` 和内容 `loadIcon/load/createIcons` 的职责处理。资源重载后重建缓存。X 的 `client/0068` 为部分图标生成异常补充模组上下文，先定位原始异常和具体内容名。
- 属性栏使用 `setStats()`、`setBars()`、`StatValues` 和 `Bar`。X `client/0018` 与 `features/StatExt.java` 调整分类和展示，按语义键或现有 API 扩展，避免按某一行或固定索引插入。

<a id="save"></a>
## 6. 设置、存档与迁移

| 数据归属 | 推荐位置 | 读写和失效 |
| --- | --- | --- |
| 用户偏好、画质、工具开关 | `Core.settings`，键如 `frame-meter-log` | 初始化默认值，支持恢复默认。仅在值变化时写入 |
| 模组的跨局配置或服务端配置 | 在 `init()` 使用 `getConfigFolder()`、`getConfig()` | 目录按 `modDirectory/<meta.name>/` 创建，文件名为 `config.json`。配置有版本，解析失败保留原件，先校验再替换 |
| 单栋建筑状态 | `Building.version/write/read` | 覆盖父类时处理旧修订，验证蓝图复制、拆建、读档及晚加入 |
| 跨建筑、随世界保存的状态 | `SaveVersion.addCustomChunk` | 使用稳定的模组前缀键和自己的格式版本，按需决定是否随联机世界发送 |
| 可推导的查找表、图标缓存、正在处理的任务 | 本局或本资源代次的内存 | 切图、重载、注销、退服时清理。旧档缺失数据时可以重建 |

### 6.1 世界数据块

原版 `io/SaveVersion.java` 提供 `addCustomChunk(String, SaveFileReader.CustomChunk)`。在 `init()` 注册一次，键名如 `factory-tools.ledger`。注册表按名称覆盖，避免与其他模块重名。`shouldWrite()` 默认开启，`writeNet()` 默认也为 `true`。服务端私有数据显式返回 `false`。`net/NetworkIO.java` 在发送世界时调用 `writeCustomChunks(stream, true)`，这只传递当时的快照，持续变化另行同步。

下面的服务端计数器写入一个版本字节和一个非负整数。由所属模组持有实例，用 `SaveVersion.addCustomChunk("factory-tools.ledger", ledger)` 注册。`ResetEvent` 调用 `ledger.reset()`，旧档缺少该块时沿用清零后的状态。

`src/main/java/example/factory/LedgerChunk.java`

```java
package example.factory;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import mindustry.io.SaveFileReader;

public final class LedgerChunk implements SaveFileReader.CustomChunk {
    private int completed;

    public void reset() {
        completed = 0;
    }

    public int completed() {
        return completed;
    }

    public void recordCompletion() {
        if (completed < Integer.MAX_VALUE) completed++;
    }

    @Override
    public boolean writeNet() {
        return false;
    }

    @Override
    public void write(DataOutput output) throws IOException {
        output.writeByte(1);
        output.writeInt(completed);
    }

    @Override
    public void read(DataInput input, int length) throws IOException {
        if (length != 5) throw new IOException("Invalid ledger length " + length);
        read(input);
    }

    @Override
    public void read(DataInput input) throws IOException {
        int format = input.readUnsignedByte();
        if (format != 1) throw new IOException("Unknown ledger format " + format);
        int value = input.readInt();
        if (value < 0) throw new IOException("Negative ledger value");
        completed = value;
    }
}
```

- 找不到注册键时引擎会跳过整个块。找到键后，`SaveFileReader.readChunk` 将长度和原始输入交给读取者。正常返回前应消费完整载荷。可选缓存遇到未知版本可按已验证的长度完整跳过并重建，关键数据应报告明确的版本错误。对变长条目限制总长度、数量和单项大小，先验证后替换状态。
- `SaveVersion.read` 的顺序包含地图、实体、标记、custom。`WorldLoadEvent` 可能在 `readMap` 期间就已触发。依赖 custom 的初始化应在对应块读完后执行，或使用适用的加载完成信号。`SaveIO.load` 的 `SaveLoadEvent` 与 `NetworkIO.loadWorld` 是两条路径，联机加入需单独验证。
- 多局测试至少包含旧档无块、当前档往返、两局连续切换、禁用后再启用、损坏或截断输入。缺少模组时重存可能丢弃未知块，迁移用副本验证。

<a id="network"></a>
## 7. 网络、命令与服务器优化

### 7.1 优先选择已有协议

| 需求 | 发起方 | 处理方 |
| --- | --- | --- |
| 修改建筑配置 | 客户端 `building.configure(value)` | `Call.tileConfig` 走原版流程，`Block.config` 处理允许的类型，`ConfigEvent` 可用于缓存失效 |
| 客户端向服务器发命名消息 | `Call.serverPacketReliable(type, text)` | `Vars.netServer.addPacketHandler(type, (player, text) -> ...)` |
| 服务器给一个玩家回包 | `Call.clientPacketReliable(player.con, type, text)` | `Vars.netClient.addPacketHandler(type, text -> ...)` |
| 二进制或可丢弃的统计样本 | 对应的 `serverBinaryPacketReliable`、`clientBinaryPacketReliable` 或 `Unreliable` 变体 | 二进制用 `addBinaryPacketHandler`。为批次设长度上限，丢包后可从新快照恢复 |
| 服务端控制台、玩家斜杠命令 | `registerServerCommands(CommandHandler)`、`registerClientCommands(CommandHandler)` | 分别由 `ServerControl` 和 `NetServer` 注册。玩家命令仍由服务器处理 |

- 命名通道使用 `<mod>.<feature>.v1`。在 `init()` 按当前可用的 `netServer`、`netClient` 安装处理器。处理器可在主机和客户端模块共存，发送时再判断活动角色。限制消息大小、频率和解析工作量。
- 可选功能可在世界就绪后发送一次版本和能力请求，收到匹配确认才启用。超时回到本地显示或命令路径。按连接保存协商结果，重连、`PlayerLeave`、退出或换服后清空。旧协议还需确认对应原版通道存在。
- 发起方只表达意图。服务器根据实际连接取得玩家，校验权限、队伍、范围、资源与当前状态。对重复请求使用序号或幂等操作。展示类消息丢失可以合并刷新，改变持久状态的操作需要明确成功或失败反馈。

### 7.2 确需自定义 Packet 时

1. `Net.registerPacket(ExamplePacket::new)` 依据全局注册顺序分配编号，并立即构造样本。联机双方在连接前、同一生命周期、同一顺序、只注册一次。构造器保持轻量。隐藏工具和仅 X 生效的分支避免分配新包 ID，以免影响其他模组。
2. `Packet.allow(boolean server)` 表示**接收端**，只允许服务端接收时返回 `server`。`read` 与 `write` 严格对称，长度和计数先校验再分配。`ArcNetProvider` 可在收包线程解码，世界操作放在原版分派后的 `handleServer(NetConnection)` 或 `handleClient()`。只保留独立的数据副本。
3. `priorityLow` 可在客户端尚未加载时丢弃，`priorityNormal` 在该阶段排队，`priorityHigh` 可立即分派。服务器还检查连接状态。优先级与可靠传输是独立维度。限流在生成和序列化之前执行，优先按变化、兴趣范围和连接筛选，再决定合批或可靠性。
4. 通过 `TypeIO.writeBlock/readBlock` 传方块。X `client/0063` 在 `LogicExt.contentsCompatibleMode` 下为 `writeBlock` 和 `writeObject` 的方块分支使用临时映射。当前 `writeContent` 仍写类型和原始 ID。自定义跨版本数据需协商内容集并处理缺失项，必要时使用类型与稳定名。
5. X `ProtocolMap.kt` 在 `mockProtocol < Version.build` 时按 `assets/packets.jsonl` 的历史名称表重映射。新增包可能没有对应 ID，接收侧也可能遇到已删除的类型。只在两端确认支持的协议上启用扩展，缺少映射就关闭该功能，避免靠重复发包和吞异常恢复。`Net.allPacketClasses()` 只用于 X 侧只读诊断。
6. X `client/0054` 可以将客户端部分发送改为可靠，`client/0080` 可在服务端跳过仍在加载的连接的低优先级广播。重连和晚加入需要完整快照。回放中 X 的 `Net.fakeServer` 能影响 `server()`，任何会写世界或对外发送的工具都需验证回放场景。

源码定位　`core/NetClient.java`、`core/NetServer.java`、`net/Net.java`、`net/Packet.java`、`net/ArcNetProvider.java`、`io/TypeIO.java`，X `src/mindustryX/features/ProtocolMap.kt`、`LogicExt.java`、`patches/client/0063*`。`mindustry.gen.Call` 由生成链产生，可用 `javap -classpath libs/dependencies.jar mindustry.gen.Call` 核对发布版签名。

<a id="perf"></a>
## 8. 优化类模组的开发方法

### 8.1 先给热点确定指标

| 表现 | 先观察 | 优化可操作项 | 需要同时检查 |
| --- | --- | --- | --- |
| 大图逻辑掉速 | `stateUpdate`、`entityUpdate`、`buildingUpdate`、`powerUpdate`、`unitUpdate` 和单次查询数量 | 用空间索引、事件失效、批量更新和局部重算 | 模拟结果、响应延迟、同帧是否集中触发 |
| 缩小视角掉帧 | `render`、可见对象数、绘制请求、纹理切换、缓冲区 pass | 视口裁剪、LoD、同层合批、缓存区域、跳过空 pass | 边缘闪烁、状态泄漏、截图及隐藏开关 |
| HUD 或列表卡顿 | `ui`、每秒重建次数、格式化次数、分配率 | 复用控件、差异更新、延迟构建、可见时刷新 | 数据新鲜度、换图后监听数量、语言或布局切换 |
| 周期性卡顿、内存上涨 | p95/p99 帧耗时、GC 停顿、分配栈、跨局存活对象 | 缩短持有期、复用容器、限制缓存、按需池化 | 大图退出后容量、对象引用清空、并发与重入 |
| 首次加载、蓝图或存档慢 | 各阶段冷/热耗时、峰值内存和 IO | 延迟解析、批量读写、有界并发、失败隔离 | 顺序稳定、主线程等待、异常文件、任务取消 |
| 联机或服务端卡顿 | 每 tick 时间、出入字节、分连接消息频率、队列深度 | 合并变化、分批构造快照、过滤范围、限流 | 晚加入、重连、丢包、拥塞后恢复与权限 |

**测量口径**

- 原版 `core/PerfCounter.java` 的 `latestValueNs()` 取最近样本，`rawValueNs()/rawValueMs()` 为窗口均值，`valueMs()` 为带刷新节流的显示值。当前窗口 120 个样本，显示刷新间隔 100 ms。分位数应来自逐次原始耗时。已有计数器存在包含关系，不能把 `entityUpdate` 与它的子项重复相加。
- 自有热点用 `Time.nanos()` 和 `Time.timeSinceNanos(start)`，在 `finally` 里归集耗时。固定容量的基础类型数组记录样本，窗口结束后再排序和输出。直接写入引擎的 `PerfCounter.begin/end` 会干扰宿主统计。服务端优先测自己的 tick 工作、队列和 IO。
- X `features/DebugUtil.kt` 的 `logicTime` 记录一次逻辑耗时，`rendererTime/uiTime` 在 `preDraw` 从原版窗口均值取纳秒。`lastDrawRequests`、`lastVertices`、`lastFlushCount`、`lastSwitchTexture` 由 `MySpriteBatch` 累加，调试面板的 `act` 会重置计数。对比时确认采样窗口和复位点，避免把累计值当单帧值或干扰其他观察者。
- `DebugUtil.traceUpdate` 在 `EntityGroup.update()` 有特定的 `Groups.all` 分支，观测本身会改变成本。需要时短时采样，关闭追踪后复测。测量 GC 或分配可用目标 JVM 支持的 JFR 或分析器核对真实分配栈。

**可复现实验**

1. 固定游戏、模组、JDK、地图存档、波次、视角、分辨率、速度、帧率限制、垂直同步与 X 选项。冷启动单独测，运行时测试先预热。
2. 在原版上比较关闭和开启模组优化，在 X 上重复，并单独切换 X 已有的同类优化。记录各组自己的基线。交替重复多轮，保留每轮样本数、预热时间、采样时长和异常情况。
3. 同时比对结果和代价。统计索引可对照全量参考实现，存档可回读比较，服务端可核对最终世界状态。注明允许的最大陈旧时间或视觉差异。收益小于波动时标记为尚未证实。

| 环境与场景 | 开关组合 | 样本数 | 中位数 / p95 / p99（ms） | 分配、GC 或流量 | 正确性与额外代价 |
| --- | --- | --- | --- | --- | --- |
| 记录版本、地图、硬件 | 原版或 X、模组开关、X 同类开关 | 实测 | 原始样本分位数 | 标明单位和时间窗 | 对照结果、峰值、延迟、回退方式 |

### 8.2 热路径和失效策略

- 在 `Building.updateTile`、实体更新、`Trigger.update/draw`、图形循环、包处理和反复调用的 UI 提供器里，先减少执行次数和遍历范围，再看对象分配。把 IO、反射查找、JSON、文本排版和整个 UI 树重建移出高频回调。
- 按坐标找建筑用 `world.tile`、`world.build` 或 `world.buildWorld`，区分格坐标与世界坐标。附近单位用 `Units.nearby`，建筑用 `Vars.indexer.eachBlock/findTile` 或 `Units.nearbyBuildings`。避免在复用同一临时容器的查询回调中嵌套相同查询。
- 缓存明确写出键、作用域、上限和失效条件。例子是按世界代次、队伍和格坐标记录建筑摘要，`TilePreChangeEvent` 移除旧引用，`TileChangeEvent`、`BuildTeamChangeEvent` 和 `ConfigEvent` 标记相关区域，`WorldLoadEvent` 重建，`ResetEvent` 清空。多格建筑按中心去重，取用时复核位置、类型和有效性。
- 大图全量重建可用游标分批。每次只消费限定条数或时间预算，队列设上限并合并相同位置。新结果完整后再换入，切图使旧游标失效。只允许可延迟的派生数据分帧。涉及生产、资源结算和游戏规则的状态应保持原有步长与确定性。
- 频繁使用的向量和颜色可用自有字段或 `Tmp`，临时对象不能跨回调、嵌套调用和线程保存。复用 `Seq`、`IntSeq`、`IntSet`、`IntIntMap` 等，监控高水位。池化时一次借出、一次归还、清空引用，延迟绘制在消费完成后归还。
- 捕获 lambda 有潜在分配成本，先测量。可把重复的监听或回调绑定到稳定实例。X `client/0032` 的共享临时字段和池化绘制请求依赖具体调用模型，复制为全局可变上下文会引入重入和并发问题。
- `Building` 可用独立的 `timers++` 槽和 `timer(slot, interval)` 节流低优先级工作。大量实例按稳定位置分散相位。使用 `sleep()` 前列出配置、邻接、物品、液体、电力等所有唤醒路径并落实 `noSleep()`。遗漏唤醒会让建筑永久停工。

### 8.3 实例 · 自己队伍附近建筑的 HUD 计数

假设计数允许延迟 15 个模拟时间单位。客户端在 `ClientLoadEvent` 创建一个 `NearbyCount`，调用一次 `install()`。UI 读取 `value()`，文本只在数字改变时重建。面板隐藏时调用 `setActive(false)`，再显示时调用 `setActive(true)`。当前示例按玩家位置和队伍查询，范围采用 `BlockIndexer.eachBlock` 的边界与特权建筑过滤规则。

`src/main/java/example/meter/NearbyCount.java`

```java
package example.meter;

import arc.Events;
import arc.func.Cons;
import arc.util.Time;
import mindustry.Vars;
import mindustry.game.EventType.ResetEvent;
import mindustry.game.EventType.Trigger;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.game.Team;
import mindustry.gen.Building;

public final class NearbyCount {
    private boolean installed;
    private boolean active = true;
    private int count;
    private int pending;
    private float remaining;
    private Team team;
    private final Cons<Building> tally = building -> pending++;

    public void install() {
        if (Vars.headless || installed) return;
        installed = true;
        Events.on(ResetEvent.class, event -> invalidate());
        Events.on(WorldLoadEvent.class, event -> invalidate());
        Events.run(Trigger.afterGameUpdate, this::refresh);
    }

    public void setActive(boolean enabled) {
        active = enabled;
        if (!enabled) invalidate();
    }

    public int value() {
        return count;
    }

    public void invalidate() {
        count = 0;
        remaining = 0f;
        team = null;
    }

    private void refresh() {
        if (!active) return;
        if (Vars.player == null) {
            invalidate();
            return;
        }
        remaining -= Time.delta;
        if (remaining > 0f && team == Vars.player.team()) return;
        team = Vars.player.team();
        pending = 0;
        Vars.indexer.eachBlock(team, Vars.player.x, Vars.player.y,
            20f * Vars.tilesize, building -> true, tally);
        count = pending;
        remaining = 15f;
    }
}
```

此方案把每帧世界扫描变成定时局部查询。测量时记录查询次数和耗时，并在采样点用相同边界、队伍与过滤条件核对值。核对建拆、移动、换队、暂停、重载和连续换图。需要即时一致的玩法判断应在消费时重新验证。X 还可在换队事件中提前让缓存失效，原版保留采样时的队伍检查。

**采样频率核验**　用原版 `160.8` 和 X39 的事件系统各运行一次，在测试中以计数器替代索引查询。固定 `Time.delta = 1`、同一队伍、缓存开启且初始失效，连续触发 600 次 `afterGameUpdate`。两个环境各查询 40 次，关闭后再触发 100 次均新增 0 次。该测试衡量调度次数。真实地图的帧耗时和 GC 需要按第 8.1 节另测。

### 8.4 从 X 借鉴的优化及适用前提

| 原版位置 | X 的变化 | 模组可复用的做法与边界 |
| --- | --- | --- |
| `PowerGraph.addGraph` 已逐对按大小合并 | `client/0048` 在 `BuildingComp.updatePowerGraph` 预选所有相邻图和自身中的最大图，再把其他图合入 | 合并自有集合时优先把小集合并入大集合，减少搬移。拆分、重连和重复边还要测正确性 |
| `Schematics.load` | `client/0051` 并行提交文件读取，再收集结果，`0053` 处理展示开销 | 将文件解析与主线程注册分开，按稳定顺序收敛结果，限制并发和峰值内存 |
| `EntityGroup.update()` | `client/0038` 在 `limitUpdate > 0` 且计数非零时可跳过视口外的 `Position`。计数按 10 次更新循环 | 裁剪本地装饰和诊断。权威计算不能依赖摄像机位置。适配时测试屏内、屏外和再次进入视口 |
| `Effect.shouldCreate`、`BulletType.create` | `client/0025` 与 `0081` 裁剪特效。`0050` 在非 headless 联网客户端开启 `noBulletShow` 时对 `MassDriverBolt` 以外的对应创建路径可返回 `null` | 视觉对象允许缺席。将重要逻辑放在模拟事件，并在取得可选对象后判空 |
| 绘制、字体与天气 | `client/0034`、`0052`、`0056`、`0081` 分别调整批处理、字体、粒子密度和细节裁剪 | 先在原版使用公共绘制接口，再尊重 X 当前画质。避免两层独立降采样造成信息消失 |
| 网络广播 | `client/0080` 对加载中的连接提前过滤低优先级发送 | 在生成大负载前筛选接收方并合并更新，新连接用快照补齐 |

<a id="render"></a>
## 9. 渲染、UI 与图形资源

- `Building.draw/drawSelect`、`Block.drawBase/drawPlace`、`UnitType.draw` 和 `Trigger.draw` 等只承担表现。相机裁剪、缓存绘制、暂停、隐藏实体和无界面运行都会改变调用次数。逻辑结算、发包、缓存必须执行的清理应由模拟或生命周期驱动。
- 原版 `graphics/Lod.java` 已提供 `Lod.l1/l2` 和 `alpha1/alpha2`。`l1` 的显示阈值更高，适合近景细节。`l2` 可留中景提示。仅跳过可选绘制，保留必要轮廓和交互提示。切换缩放时让相应透明度平滑变化。
- `Draw.z(Layer.xxx)` 明确层次。改变状态的代码用 `try/finally` 恢复调用者需要的 z、混合、着色器、裁剪、矩阵及 framebuffer。Arc `Draw.reset()` 主要复位颜色、混色、缩放和线宽。它不会恢复全部图形状态。成对处理 `begin/end`，保持排序和透明叠加语义。
- X `client/0011`、`0024`、`0025` 在 `RenderExt.onGroupDraw` 与 `BlockRenderer` 中筛选绘制。`blockRenderLevel` 为 0 时隐藏建筑，1 时以状态为主，2 时完整绘制。叠加层如需跟随建筑细节开关，X 适配类可在图形初始化后读取 `RenderExt.blockRenderLevel >= 2`。另核对 `unitHide.get()`、玩家例外、`noBulletShow.get()` 和 `Vars.renderer.enableEffects`。
- `Core.batch` 按 `Batch` 抽象使用。X `src/arc/graphics/g2d/MySpriteBatchBase.java` 直接继承 `Batch`。强转 `SpriteBatch` 和改写其私有缓存都有兼容风险。优先合并同层同材质请求，减少无必要的状态切换、临时纹理和嵌套 pass。
- 原版和 X39 使用 `Draw.drawRange(z, range, begin, end)`。X 主分支的 `arc/0009`、`client/0082` 增加 `drawRangeOptional`，自定义 batch 可在开始标记与配对结束回调相邻时跳过两者。只有允许整对省略的纯绘制 pass 适用。若要兼容 X39，先探测该重载或维持公共调用。
- UI 在 `ClientLoadEvent` 后用 `Table`、`BaseDialog`、`Styles` 与 `Vars.ui.settings.addCategory`。常用设置用 `checkPref`、`sliderPref` 等。`setting.<key>.name` 和 `setting.<key>.description` 走 bundle。按父布局和 UI 缩放适配屏幕，避免依赖固定孩子序号。
- 原版设置控件添加时可立即重建，X `client/0022` 在 `SettingsTable.act` 按列表大小变化延后构建，`SettingsCategory.rebuild()` 可能重新执行 builder。builder 只构造 UI，事件、线程和网络处理器放到一次性初始化中。模型保存值，界面重新读取模型。
- X 的 `SettingsV2.CheckPref/SliderPref/ChoosePref` 可用于专属设置，迁移时查 `addFallbackName`，临时值可用 `MemoryStore`。`UIExt.announce(text, duration)` 提供 X 提示，原版保留 `Vars.ui.announce` 等可用路径。正式文案优先 bundle，X 的 `i(...)` 只适用于无变量的简单文本。

<a id="xapi"></a>
## 10. MindustryX 增强接入手册

### 10.1 能力与版本

X 的 `src/mindustryX/MindustryXApi.java` 将 `@MindustryXApi` 和 `@MindustryXApi.Keep` 都声明为 `SOURCE` 保留期。前者帮助查找扩展，后者标记为兼容原版需要保留的接口。运行期通过入口选择和实际类、方法、字段签名判断能力。`mindustryX.features` 中没有稳定约定的实现按版本核验。

- X 专属类可以读 `VarsX.version` 记录版本，`VarsX.isLoader` 识别 Loader，`VarsX.isSdl3` 区分后端。`Version.build` 只反映游戏基线。同一 build 的 X39 与主分支在绘制 API 上已有差别。
- X 独立版由 `InternalMods.load()` 加入内部模组。Loader 模式会重建类加载环境。`Vars.mods.getMod("mindustryx")` 可作线索，不能证明某个方法存在。桌面 Loader 会优先加载部分 `mindustry`、`arc` 类，跨重载重新解析类、方法、事件和资源。
- `client/0020` 改变 `ModClassLoader.getResource` 对 `mod.hjson` 和 `icon.png` 的处理。读取自己的包资源优先从 `LoadedMod.root` 或已合并的资源树定位。Loader 还会核对原版版本，测试时记录启动方式和版本组合。

### 10.2 事件与回退

下列事件均在 `MindustryX/src/mindustryX/events/`，只在 X 专用类中引用。事件对象可能复用，回调只提取所需值。通过原版 `arc.Events.on` 注册。

| 能力 | X 用法和源码依据 | 原版或缺少功能时 |
| --- | --- | --- |
| `PlayerTeamChangedEvent` | `client/0045` 在 `PlayerComp.team(Team)` 设置后触发，读 `previous` 和 `player.team()`。可能设置为同一队伍，先判变化 | 在低频刷新时核对队伍，在切图、断线时清空本地缓存 |
| `HealthChangedEvent` | `client/0065` 在 `HealthComp.healthChanged` 计算上次值减当前值。检查 `amount` 的符号、可空 `source` 与 `isSplash`，事件实例复用，第一次记录可能没有通知 | 用需要的原版事件或定时状态采样。依赖精确变化来源的展示可关闭 |
| `SendPacketEvent` | `client/0007` 覆盖部分 `Net.send/sendExcept` 与连接发送、流发送。`con` 可能为空，`except` 表示排除连接。一次逻辑广播可能多次触发，事件用同一实例 | 在自己的发送点计数和限流。需要取消自有可选消息时才设 `isCancelled = true`，避免监听中递归发送或覆盖已有取消结果 |
| `LogicAssembledEvent` | `client/0009` 在组装完成、`executor.load` 之前提供 `build` 与 `assembler`，空代码路径跳过。`client/0006` 提供 `LogicBlock.running` | 编辑辅助使用原版可读状态。影响模拟的指令扩展需双方明确支持 |
| `StatValues` 增强 | `client/0018` 提供 `abilities(UnitType, Seq)` 和 `stack(UnlockableContent, int, Intp)` 等重载 | 使用原版 `StatValues` 或普通 `Table` 呈现同一数据 |
| 显示与性能 | `client/0033`、`0034` 对应 `DebugUtil`、`MySpriteBatch`，`client/0022` 对应设置 | 采用 `PerfCounter`、`Draw`、`SettingsMenuDialog` 的公共入口 |

**换队失效示例**　将下面类放在 X 源集内。X 入口的客户端初始化阶段为第 8 节同一个 `NearbyCount` 调用一次 `XTeamChanges.listen(cache)`。若支持的旧 X 缺少该事件，按第 3 节在可选边界探测或捕获链接失败，继续使用原版刷新路径。

`src/xCompat/java/example/meter/XTeamChanges.java`

```java
package example.meter;

import arc.Events;
import mindustry.Vars;
import mindustryX.events.PlayerTeamChangedEvent;

public final class XTeamChanges {
    public static void listen(NearbyCount cache) {
        Events.on(PlayerTeamChangedEvent.class, event -> {
            if (event.player == Vars.player && event.previous != event.player.team()) {
                cache.invalidate();
            }
        });
    }
}
```

### 10.3 查证和排错

在工作区根目录运行以下只读命令。升级后重新定位实际方法，先核对发布 JAR，再声明对外支持范围。

```powershell
git -C Mindustry rev-parse HEAD
git -C MindustryX rev-parse HEAD
git -C MindustryX ls-tree HEAD work Arc
git -C MindustryX submodule status
git -C MindustryX diff --stat v2026.12.X39 HEAD
rg -n 'mainX|MindustryXApi|SendPacketEvent|drawRangeOptional' MindustryX/patches MindustryX/src
rg -n 'loadContent|getModStrings|loadModPatches|isSupported' Mindustry/core/src/mindustry/mod/Mods.java
```

| 症状 | 先检查 |
| --- | --- |
| 原版出现 `NoClassDefFoundError`，X 正常 | 在只含原版的类路径重编公共源集，用 `javap -verbose` 查公共类常量池和静态初始化。检查入口类、软依赖和打包的第三方库 |
| 仅 X 加载失败或初始化两次 | 查 `mainX` 选择日志、类文件是否入包、父类初始化次数、目标 X 的成员签名和 Loader 模式 |
| 本地正常，headless 崩溃 | 查静态字段或构造器中是否提前初始化 `Vars.ui`、`Core.scene`、`RenderExt`、`UIExt`、纹理及字体 |
| 旧档错位或进服后状态丢失 | 对照修订号、父类读写、块长度、`writeNet()`、事件次序和连接能力协商 |
| 只在缩放、隐藏或屏外异常 | 对照 `Lod`、`RenderExt`、`limitUpdate` 和效果创建条件，检查是否把必需逻辑放入可跳过回调 |
| X 跨版本出现 unknown / deleted packet | 对照 `mockProtocol`、`packets.jsonl`、双方注册顺序及方块映射，关闭不支持的扩展并记录原始原因 |

<a id="verify"></a>
## 11. 验收与记录

**每个工程的公共检查**

- [ ] 明确模组类型、最低支持 build、运行角色、X 增强和缺失时的行为。以原版依赖独立编译公共代码，确认没有可选类型泄漏。
- [ ] 用工程实际任务干净构建，检查最终 JAR 根目录、入口类、资源、依赖与目标平台。双入口用同一个发布文件分别测试。
- [ ] 在宣称支持的原版和 X 环境加载，确认日志中实际入口、初始化次数和首个异常。只支持某个 X 版本的增强注明能力边界。
- [ ] 复核退出、重载、连续换图与停用时的状态，检查监听、任务、队列、缓存和图形资源的释放。日志使用 `arc.util.Log` 并带模组标识，频繁错误限流。

**按实际功能追加场景**

| 改动类型 | 最小验证场景 | 通过依据 |
| --- | --- | --- |
| 内容和世界状态 | 新局、旧档、保存重读、蓝图复制、重复切图、晚加入 | 实际放置可生成建筑实例，同名内容与字段一致，配置和迁移按约定运行 |
| 客户端工具 | 原版客户端、X 客户端、连接未安装工具的服务器、关闭开关 | 无需服务器安装即可执行约定功能，关闭后停止相关开销 |
| 服务端插件 | 无界面启动、控制台、普通玩家与授权玩家、重连 | 无图形依赖，命令与连接状态按权限生效 |
| 双端协议 | 原版与 X 同版组合、声明支持的混合组合、旧协议、缺少可选端、丢包重发 | 初始快照完整，增量可恢复，不支持的能力有明确处理 |
| 图形和 UI | 远近缩放、低画质、隐藏实体、不同 UI 缩放、面板重复打开、X 独立版或 Loader | 没有残留画面、重复回调、隐藏状态泄漏或无效绘制依赖 |
| 性能 | 按第 8 节做同环境对照，分别核对原版和 X | 给出基线、样本、波动与实际收益，说明额外内存、延迟和精度代价 |
| Android | 构建 dex、检查最终合并包、在目标版本导入与启动 | 同一包能加载目标入口和资源，实际平台 API 可用 |

**可复用的无界面核验**　为每个服务端分别创建临时工作目录，将待测包放入各自的 `config/mods/`，在对应目录执行 `java -jar <服务端文件> "version,mods,exit"`。检查退出码和入口日志。该命令只检查启动和注册，客户端渲染、交互和联机另行验证。项目交付记录应写清测试的提交或发布版、命令、实际结果和未覆盖项。

### 本版示例的核验范围

- JDK 17.0.17、Gradle 8.12，原版 `v160.8` 和 X `v2026.12.X39`。第 3 节同一桌面 JAR 在两个无界面环境分别输出 `MeterMod` 和 `XMeterMod`。单独调用可选指标读取两次时，缺失 X API 的环境仅输出一次降级日志。
- 用第 5、6 节的类在两个服务端生成 12 × 12 测试地图，实际放置方块，设阈值 73，经 `SaveVersion.writeMap/readMap` 回读确认阈值、队伍和索引。另验证修订 0 默认值、配置清除、自定义块往返、网络排除、异常长度、截断与未知版本。
- 第 8、10 节用独立测试验证启停、重复安装、换队、重置和刷新频率。图形客户端、Loader、Android、真实跨端联机和帧率收益仍需在各自目标环境验收。

<a id="sync"></a>
## 12. 项目入口与 Skill 同步

本文件 `MINDUSTRY_JAVA_MOD_DEV_SPEC.md` 是唯一编辑源，采用 UTF-8。项目根 `AGENTS.md` 和各独立工程入口指向它。新建或引入独立仓库时补上相对路径，库内保留原有开发规则。各工程只存指引，避免派生不同版本。

- 备用 Skill 位于 `skills/mindustry-java-mod/`。`SKILL.md` 说明何时使用和如何找章节，`references/spec.md` 是本文的逐字节镜像，`references/spec.sha256` 记录发布时的摘要。离开工作区使用时复制整个 Skill 目录。
- 在工作区根用下列命令同步并检查项目副本和当前 Codex 用户安装。`-Install` 同时处理 `$env:CODEX_HOME/skills/mindustry-java-mod`，缺省为用户目录下的 `.codex/skills/mindustry-java-mod`。省略 `-Install` 只处理脚本所在的 Skill。修改规范、Skill 入口或同步脚本后执行两条命令。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\skills\mindustry-java-mod\scripts\sync-spec.ps1 -Install
powershell -NoProfile -ExecutionPolicy Bypass -File .\skills\mindustry-java-mod\scripts\sync-spec.ps1 -Install -Check
```

- 脚本优先尝试为规范正文建立同卷硬链接，文件系统不支持时复制。原地写入通常立即反映到硬链接。编辑器原子替换文件或跨卷复制时可能断开关联，修改后仍要刷新摘要并校验。镜像只读使用，直接编辑硬链接也会改变源文件。
- `-Check` 仅读取，成功返回 0，镜像、摘要或安装文件不一致返回 1，缺少源文件返回 2。检查发现差异时先核对源文件，再按上面的顺序同步和复查。`-Source <路径>` 可显式指定正文，环境变量 `MINDUSTRY_SPEC_PATH` 支持工作区迁移。离线仅有 Skill 时对照随包摘要使用镜像。
- 更新上游后复核第 2 节的版本、相关源码、补丁、发布包签名及示例，先修订本文再同步。与实际目标 build 冲突时按该 build 的源码和可复现结果更正规范。
