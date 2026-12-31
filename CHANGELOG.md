## 1.0.2

- Set `misc.localPatronListOnly` to `true` in `config/citadelopt-common.toml` to use the bundled supporter list without a network request. Restart to apply. The default behavior stays the same.

---

- 在 `config/citadelopt-common.toml` 中将 `misc.localPatronListOnly` 设为 `true`，重启后只读取内置赞助名单，跳过联网更新。默认行为保持不变。

## 1.0.1

- Requires Citadel 2.6.2 or later and Forge 47.3.10 or later. Incompatible versions are detected before world generation.
- Cancelled pathfinding requests free their queue slots immediately. Mobs can retry after a failed request, and changing the queue limit preserves pending work.
- Fixed custom biome spawn rules that could match the wrong biome, including negated rules.
- Fixed stale model parts and vertex positions after a model changes. Updated supporter lists now replace the local fallback reliably.

---

## 1.0.1

- 最低要求为 Citadel 2.6.2 和 Forge 47.3.10。旧版本会在进入世界前收到依赖提示，避免生成出生区时崩溃。
- 取消寻路会立即释放排队位置，寻路失败后生物可以重试。调整队列容量时保留已有任务。
- 修复部分自定义生物生成条件匹配错误的问题，包括反向群系规则。
- 修复动态模型替换部件或修改顶点后仍显示旧数据的问题。赞助名单更新时不再混入旧的本地备份。
