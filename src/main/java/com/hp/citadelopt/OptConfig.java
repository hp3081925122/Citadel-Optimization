package com.hp.citadelopt;

import com.hp.citadelopt.pathfinding.PathfindingOpt;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/**
 * Citadel Optimization 全部优化项的独立开关与参数配置（config/citadelopt-common.toml）。
 * 热路径直接读取下面的静态字段，配置加载或重载时刷新。
 */
public final class OptConfig {
    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.BooleanValue FAST_TICK_RATE_GUARD;
    private static final ForgeConfigSpec.BooleanValue SKIP_UNUSED_FORGE_EVENTS;
    private static final ForgeConfigSpec.BooleanValue SAFE_PATHFINDING_CHUNK_CACHE;
    private static final ForgeConfigSpec.IntValue MAX_CHUNK_CACHE_RADIUS;
    private static final ForgeConfigSpec.BooleanValue IMPROVED_PATHFINDING_POOL;
    private static final ForgeConfigSpec.IntValue PATHFINDING_QUEUE_SIZE;
    private static final ForgeConfigSpec.IntValue PATHFINDING_REJECTION_COOLDOWN_MS;
    private static final ForgeConfigSpec.BooleanValue FAST_PATHFINDING_SEARCH;
    private static final ForgeConfigSpec.BooleanValue NARROW_NETWORK_BROADCASTS;
    private static final ForgeConfigSpec.BooleanValue ASYNC_PATREON_FETCH;
    private static final ForgeConfigSpec.BooleanValue LOCAL_PATRON_LIST_ONLY;
    private static final ForgeConfigSpec.BooleanValue FAST_SPAWN_BIOME_DATA;
    private static final ForgeConfigSpec.BooleanValue SKIP_EMPTY_ENTITY_NBT;
    private static final ForgeConfigSpec.BooleanValue FAST_LEG_SOLVER;
    private static final ForgeConfigSpec.BooleanValue FAST_MODEL_RENDER;
    private static final ForgeConfigSpec.BooleanValue FAST_MODEL_ANIMATOR;
    private static final ForgeConfigSpec.BooleanValue CACHE_TABULA_PARTS;
    private static final ForgeConfigSpec.BooleanValue FAST_POST_EFFECTS;
    private static final ForgeConfigSpec.BooleanValue FIX_CLIENT_LEAKS_AND_CACHE;
    private static final ForgeConfigSpec.BooleanValue SURFACE_RULE_SKIP;

    public static volatile boolean fastTickRateGuard = true;
    public static volatile boolean skipUnusedForgeEvents = true;
    public static volatile boolean safePathfindingChunkCache = true;
    public static volatile int maxChunkCacheRadius = 128;
    public static volatile boolean improvedPathfindingPool = true;
    public static volatile int pathfindingQueueSize = 256;
    public static volatile int pathfindingRejectionCooldownMs = 1000;
    public static volatile boolean fastPathfindingSearch = true;
    public static volatile boolean narrowNetworkBroadcasts = true;
    public static volatile boolean asyncPatreonFetch = true;
    public static volatile boolean localPatronListOnly;
    public static volatile boolean fastSpawnBiomeData = true;
    public static volatile boolean skipEmptyEntityNbt = true;
    public static volatile boolean fastLegSolver = true;
    public static volatile boolean fastModelRender = true;
    public static volatile boolean fastModelAnimator = true;
    public static volatile boolean cacheTabulaParts = true;
    public static volatile boolean fastPostEffects = true;
    public static volatile boolean fixClientLeaksAndCache = true;
    public static volatile boolean surfaceRuleSkip = true;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("Tick rate & entity tick hooks / 实体 tick 守卫与刻速率追踪").push("tickRate");
        FAST_TICK_RATE_GUARD = b.comment(
                "Cache Citadel ServerTickRateTracker/ClientTickRateTracker, avoid dirtying SavedData every entity tick, and fast-path when no tick-rate modifiers exist.",
                "缓存 Citadel 的刻速率追踪器，避免每个实体每 tick 都查 DimensionDataStorage 并重复标记 SavedData 脏写，无刻速率修改器时 O(1) 快速放行。")
                .define("fastTickRateGuard", true);
        b.pop();

        b.comment("Forge EventBus dispatch / Forge 事件派发优化").push("events");
        SKIP_UNUSED_FORGE_EVENTS = b.comment(
                "Skip allocating and posting Citadel Forge events on hot paths when zero listeners are registered on MinecraftForge.EVENT_BUS (dynamically checked via ListenerList). Also removes Citadel's empty LivingTickEvent handler.",
                "通过 ListenerList 零分配实时检测：当 Citadel 高频事件在 Forge 事件总线上无任何监听器时，跳过事件对象分配与派发；同时消除 Citadel 空体 LivingTickEvent 监听开销。")
                .define("skipUnusedForgeEvents", true);
        b.pop();

        b.comment("Citadel raycoms pathfinding / Citadel 异步寻路与防崩溃").push("pathfinding");
        SAFE_PATHFINDING_CHUNK_CACHE = b.comment(
                "Clamp ChunkCache bounds around start pos to prevent multi-trillion-element LevelChunk[][] OOM and main-thread freeze when targeting ultra-far coordinates (e.g. Valkyrien Skies / Aeronautics shipyards).",
                "以起点为中心钳制 ChunkCache 半径，防止寻路指向千万级超远坐标（如瓦尔基里/航空学船坞）时分配万亿级 LevelChunk[][] 引发 OOM 与主线程卡死。")
                .define("safeChunkCache", true);
        MAX_CHUNK_CACHE_RADIUS = b.comment(
                "Maximum block radius around start position cached by a single Citadel ChunkCache (effective radius = min(max(range + floor(range / 2), 64), this)).",
                "单次 Citadel 寻路 ChunkCache 允许缓存的最大方块半径（实际半径为 min(max(range + 向下取整(range / 2), 64), 配置上限)）。")
                .defineInRange("maxChunkCacheRadius", 128, 32, 512);
        IMPROVED_PATHFINDING_POOL = b.comment(
                "Fix Citadel ThreadPoolExecutor being locked to 1 thread due to unbounded LinkedBlockingDeque, cap queue size, prevent PathResult.threadException from permanently killing pathfinding, and interrupt cancelled path jobs.",
                "修复 Citadel 线程池因无界队列锁死单线程的问题，改用有界队列并真正启用 PathfindingConstants.pathfindingThreads，防止单次异常永久置死全服寻路，并允许取消时中断废弃任务。")
                .define("improvedThreadPool", true);
        PATHFINDING_QUEUE_SIZE = b.comment(
                "Queue capacity. Reducing it lets existing tasks finish before accepting more.",
                "寻路排队容量。调小后保留现有任务，待队列低于新上限时恢复接收。")
                .defineInRange("queueSize", 256, 32, 4096);
        PATHFINDING_REJECTION_COOLDOWN_MS = b.comment(
                "Per-entity cooldown in milliseconds after a pathfinding job is rejected due to a full queue.",
                "寻路队列满被拒绝后，单个实体的重试冷却时间（毫秒）。")
                .defineInRange("rejectionCooldownMs", 1000, 100, 10000);
        FAST_PATHFINDING_SEARCH = b.comment(
                "Use fastutil Int2ObjectOpenHashMap for visited nodes and avoid per-tick HashSet allocations in AdvancedPathNavigate/AbstractPathJob when path debug tracking is inactive.",
                "寻路已访问表改用 fastutil 的整数键存储，减少键对象驻留，非调试模式下避免 AdvancedPathNavigate 与 AbstractPathJob 分配无用 HashSet。")
                .define("fastSearch", true);
        b.pop();

        b.comment("Network broadcast narrowing / 网络包精准分发").push("network");
        NARROW_NETWORK_BROADCASTS = b.comment(
                "Send Citadel AnimationMessage/DanceJukeboxMessage only to tracking players and PropertiesMessage to tracking players + self instead of broadcasting to all players on the server.",
                "将 Citadel 的动画包与唱片机跳舞包改为仅发给追踪该实体的玩家，实体属性包发给追踪玩家与自身，不再向全服所有玩家广播。")
                .define("narrowBroadcasts", true);
        b.pop();

        b.comment("Client rendering & animation / 客户端骨骼渲染与动画").push("clientRendering");
        FAST_MODEL_RENDER = b.comment(
                "Eliminate per-vertex Vector4f, per-quad Vector3f, per-rotation Quaternionf, and redundant scale(1,1,1) overhead in BasicModelPart and AdvancedModelBox while keeping exact VertexConsumer output.",
                "消除 Citadel BasicModelPart 与 AdvancedModelBox 渲染热循环中的逐顶点 Vector4f、逐面 Vector3f、逐旋转 Quaternionf 分配及 scale=1 冗余矩阵运算，输出与原版一致，兼容光影与渲染模组。")
                .define("fastModelRender", true);
        FAST_MODEL_ANIMATOR = b.comment(
                "Pool Transform objects, swap buffers without copying, and skip dead trailing keyframes in Citadel ModelAnimator.",
                "在 Citadel ModelAnimator 中复用 Transform 对象池、交换双缓冲并跳过已超过当前 animationTick 的后续死关键帧。")
                .define("fastModelAnimator", true);
        CACHE_TABULA_PARTS = b.comment(
                "Cache TabulaModel.parts() and getAllParts() lists instead of copying all cubes via ImmutableList.copyOf every frame (big win for Ice and Fire dragons).",
                "缓存 TabulaModel 的 parts() 与 getAllParts() 列表，避免冰火传说龙等模型每帧用 ImmutableList.copyOf 复制上百个骨骼。")
                .define("cacheTabulaParts", true);
        FAST_POST_EFFECTS = b.comment(
                "Skip PostEffectRegistry OpenGL blend/depth state churn and map iteration when no post-processing effect is enabled, and avoid idle LightningRender buffer lookups.",
                "无激活后处理效果时跳过 PostEffectRegistry 每帧的 GL 状态切换与遍历，并跳过空闲 LightningRender 的缓冲区查询。")
                .define("fastPostEffects", true);
        FIX_CLIENT_LEAKS_AND_CACHE = b.comment(
                "Fix ClientProxy.prevMouseOverProgresses ItemStack memory leak and replace O(N) PATREONS list scan per player render frame with O(1) HashSet lookup.",
                "修复 ClientProxy.prevMouseOverProgresses 只增不删导致的 ItemStack 内存泄漏，并将每帧渲染玩家时的 PATREONS 线性扫描改为 O(1) HashSet 查找。")
                .define("fixClientLeaksAndCache", true);
        b.pop();

        b.comment("Worldgen & misc / 世界生成与杂项").push("misc");
        ASYNC_PATREON_FETCH = b.comment(
                "Fetch Citadel patreon.txt asynchronously on a daemon thread so startup never stalls waiting for GitHub HTTP timeout, and fix Citadel's broken fallback ClassLoader NPE.",
                "将 Citadel 启动阶段同步请求 GitHub patreon.txt 改为守护线程异步加载，避免启动卡顿数秒，同时修复其兜底加载类加载器空指针错误。")
                .define("asyncPatreonFetch", true);
        LOCAL_PATRON_LIST_ONLY = b.comment("只使用 Citadel 内置赞助名单，保留本地查询，不再请求远端名单。优先于 asyncPatreonFetch，重启生效。")
                .define("localPatronListOnly", false);
        FAST_SPAWN_BIOME_DATA = b.comment(
                "Pre-parse TagKey/ResourceLocation, short-circuit, and cache SpawnBiomeData.matches per biome holder (benefits Alex's Mobs and Ice and Fire).",
                "预解析并按群系缓存 SpawnBiomeData.matches 判定结果，消除 Stream 与字符串转换开销（惠及 Alex 的生物与冰火传说）。")
                .define("fastSpawnBiomeData", true);
        SKIP_EMPTY_ENTITY_NBT = b.comment(
                "Do not serialize empty CitadelData CompoundTag into every LivingEntity's saved NBT.",
                "当实体的 CitadelData 为空时不再向存档 NBT 写入空复合标签，减少全服生物存档体积。")
                .define("skipEmptyEntityNbt", true);
        FAST_LEG_SOLVER = b.comment(
                "Eliminate per-leg per-tick BlockPos and unused Vec3 allocations in Citadel LegSolver.",
                "消除 Citadel LegSolver 每条腿每 tick 分配无用 Vec3 和多个 BlockPos 的开销。")
                .define("fastLegSolver", true);
        SURFACE_RULE_SKIP = b.comment(
                "Skip Citadel surface rules on chunks/blocks that cannot match any registered biome rule (automatically yields to Alex's Caves Optimization if installed).",
                "对不可能命中 Citadel 群系地表规则的区块/方块直接跳过（若已安装 Alex's Caves Optimization 则自动让位，不重复包装）。")
                .define("surfaceRuleSkip", true);
        b.pop();

        SPEC = b.build();
    }

    private OptConfig() {
    }

    public static void onLoad(ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC) {
            return;
        }
        fastTickRateGuard = FAST_TICK_RATE_GUARD.get();
        skipUnusedForgeEvents = SKIP_UNUSED_FORGE_EVENTS.get();
        safePathfindingChunkCache = SAFE_PATHFINDING_CHUNK_CACHE.get();
        maxChunkCacheRadius = MAX_CHUNK_CACHE_RADIUS.get();
        improvedPathfindingPool = IMPROVED_PATHFINDING_POOL.get();
        pathfindingQueueSize = PATHFINDING_QUEUE_SIZE.get();
        pathfindingRejectionCooldownMs = PATHFINDING_REJECTION_COOLDOWN_MS.get();
        fastPathfindingSearch = FAST_PATHFINDING_SEARCH.get();
        narrowNetworkBroadcasts = NARROW_NETWORK_BROADCASTS.get();
        asyncPatreonFetch = ASYNC_PATREON_FETCH.get();
        localPatronListOnly = LOCAL_PATRON_LIST_ONLY.get();
        fastSpawnBiomeData = FAST_SPAWN_BIOME_DATA.get();
        skipEmptyEntityNbt = SKIP_EMPTY_ENTITY_NBT.get();
        fastLegSolver = FAST_LEG_SOLVER.get();
        fastModelRender = FAST_MODEL_RENDER.get();
        fastModelAnimator = FAST_MODEL_ANIMATOR.get();
        cacheTabulaParts = CACHE_TABULA_PARTS.get();
        fastPostEffects = FAST_POST_EFFECTS.get();
        fixClientLeaksAndCache = FIX_CLIENT_LEAKS_AND_CACHE.get();
        surfaceRuleSkip = SURFACE_RULE_SKIP.get();
        PathfindingOpt.refreshCapacity();
    }
}
