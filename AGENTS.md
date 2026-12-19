# Java 模组模板开发约定

在 mindustry1216 工作区内，先读 `../AGENTS.md` 和 `../MINDUSTRY_JAVA_MOD_DEV_SPEC.md`，使用 `$mindustry-java-mod`。独立使用本仓库时按 `README.md` 的构建步骤与以下约定工作。

- `mod.json` 管理模组标识、最低游戏版本、入口和可见性。发布后的内部名应保持稳定。
- `src/main/java` 独立针对原版 API 编译。`src/xCompat/java` 仅存放 MindustryX 入口与可选增强。两端共用同一套内容注册、存档和网络约定。
- 客户端行为在 `Vars.headless` 守卫之后安装。使用 `ClientLoadEvent` 添加设置，构建界面的回调只负责 UI。对高频路径限制刷新频率，切图时丢弃过期的世界状态。
- 执行 `./gradlew clean build smokeTest` 验证桌面包和双端入口。Windows 上使用 `.\gradlew.bat`。涉及 Android 时再执行 `deploy` 并核对 dex。记录实际测试环境及缺口。
