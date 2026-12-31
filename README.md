# Citadel Optimization

A performance and stability add-on for [Citadel](https://www.curseforge.com/minecraft/mc-mods/citadel) by AlexModGuy. It keeps pathfinding work bounded, reduces repeated biome checks, and optimizes skeletal animation and model rendering. Citadel is required and installed separately.

**Minecraft 1.20.1 Forge** · **Java 17** · **Forge 47.3.10+** · **Citadel 2.6.2+**

- Install on the client, the dedicated server, or both. Rendering changes run on the client.
- Edit `config/citadelopt-common.toml` to tune the queue size and other options. Lowering the queue limit lets pending requests finish.
- If Alex’s Caves Optimization is installed, it handles the overlapping surface rules.
- Set `misc.localPatronListOnly` to `true` to use the bundled patron list without contacting GitHub. This overrides `asyncPatreonFetch` after a restart and defaults to `false`.

[Download on CurseForge](https://www.curseforge.com/minecraft/mc-mods/citadel-optimization) · [Release notes](CHANGELOG.md)

---

## 中文

这是 [Citadel](https://www.curseforge.com/minecraft/mc-mods/citadel) 的独立优化附属。它限制异步寻路负载，减少重复群系判断，并优化骨骼动画和模型渲染。请单独安装 Citadel 本体。

**Minecraft 1.20.1 Forge** · **Java 17** · **Forge 47.3.10 及以上** · **Citadel 2.6.2 及以上**

- 可装在客户端、专用服务端或两端。模型渲染相关优化仅在客户端生效。
- 配置位于 `config/citadelopt-common.toml`。调低容量时，已有任务会继续执行，队列低于新上限后恢复接收请求。
- 与 Alex’s Caves Optimization 同时安装时，重叠的地表规则优化由后者处理。
- 将 `misc.localPatronListOnly` 设为 `true` 后只使用内置赞助名单。此项默认关闭，开启时优先于 `asyncPatreonFetch`，重启生效。

## 开发与验证

使用 Java 17 和项目附带的 Gradle Wrapper。编译环境为 Forge 47.4.23、Citadel 2.6.3。

```powershell
.\gradlew.bat compileJava processResources
.\gradlew.bat runServer -PwithAlexMods
```

开发服的 `citadeldiag test_pool` 会主动模拟提交失败，检查失效任务能否结束以及后续寻路能否继续。诊断命令不包含在发布包中。

Citadel Optimization © HP · All Rights Reserved. The bundled [Forge license notice](LICENSE.txt) covers Forge components.
