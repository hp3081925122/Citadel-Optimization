package com.hp.citadelopt.diag;

import com.github.alexthe666.citadel.Citadel;
import com.github.alexthe666.citadel.animation.AnimationEvent;
import com.github.alexthe666.citadel.config.biome.BiomeEntryType;
import com.github.alexthe666.citadel.config.biome.SpawnBiomeData;
import com.github.alexthe666.citadel.server.entity.CitadelEntityData;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.PathResult;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.Pathfinding;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.PathfindingConstants;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.pathjobs.PathJobMoveToLocation;
import com.github.alexthe666.citadel.server.event.EventChangeEntityTickRate;
import com.github.alexthe666.citadel.server.event.EventMergeStructureSpawns;
import com.github.alexthe666.citadel.server.event.EventReplaceBiome;
import com.github.alexthe666.citadel.server.world.CitadelServerData;
import com.hp.citadelopt.OptConfig;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.EventBus;
import net.minecraftforge.eventbus.ListenerList;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 开发期 Citadel 诊断与压测命令（正式 jar 会排除整个 diag 包）。
 */
public final class DiagCommands {
    private static final Logger LOGGER = LoggerFactory.getLogger("citadelopt-diag");

    private static final String[] MIXED_MOBS = {
            "minecraft:zombie",
            "minecraft:skeleton",
            "minecraft:sheep",
            "alexscaves:tremorsaurus",
            "alexscaves:grottoceratops",
            "alexscaves:relicheirus",
            "alexscaves:subterranodon",
            "alexscaves:trilocaris",
            "alexscaves:ferrouslime",
            "alexscaves:candicorn",
            "alexsmobs:grizzly_bear",
            "alexsmobs:leafcutter_ant",
            "alexsmobs:elephant",
            "alexsmobs:potoo",
            "alexsmobs:raccoon",
            "iceandfire:hippogryph",
            "iceandfire:troll",
            "iceandfire:cockatrice",
            "rats:rat"
    };

    private DiagCommands() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.addListener(DiagCommands::onRegisterCommands);
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("citadeldiag")
                .then(Commands.literal("audit_state").executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    MinecraftServer server = level.getServer();
                    reportAuditState(server, level, msg -> {
                        LOGGER.info("[DIAG] {}", msg);
                        ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
                    });
                    return 1;
                }))
                .then(Commands.literal("spawn_mix")
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 500)).executes(ctx -> {
                            int count = IntegerArgumentType.getInteger(ctx, "count");
                            ServerLevel level = ctx.getSource().getLevel();
                            int spawned = spawnMixedEntities(level, count);
                            String msg = "Spawned " + spawned + " mixed entities across loaded Alex mods & vanilla.";
                            LOGGER.info("[DIAG] {}", msg);
                            ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
                            return spawned;
                        })))
                .then(Commands.literal("bench_guard")
                        .then(Commands.argument("iters", IntegerArgumentType.integer(1000, 2000000)).executes(ctx -> {
                            int iters = IntegerArgumentType.getInteger(ctx, "iters");
                            ServerLevel level = ctx.getSource().getLevel();
                            String msg = benchGuardEntityTick(level, iters);
                            LOGGER.info("[DIAG] {}", msg);
                            ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
                            return 1;
                        })))
                .then(Commands.literal("test_oom")
                        .then(Commands.argument("mode", StringArgumentType.word()).executes(ctx -> {
                            String mode = StringArgumentType.getString(ctx, "mode");
                            ServerLevel level = ctx.getSource().getLevel();
                            String msg = testChunkCacheOom(level, mode);
                            LOGGER.info("[DIAG] {}", msg);
                            ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
                            return 1;
                        })))
                .then(Commands.literal("test_nbt").executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    String msg = testEntityNbt(level);
                    LOGGER.info("[DIAG] {}", msg);
                    ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
                    return 1;
                }))
                .then(Commands.literal("test_pool").executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    String msg = testPoolAndRecovery(level);
                    LOGGER.info("[DIAG] {}", msg);
                    ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
                    return 1;
                }))
                .then(Commands.literal("bench_biome").executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    String msg = benchSpawnBiomeData(level);
                    LOGGER.info("[DIAG] {}", msg);
                    ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
                    return 1;
                })));
    }

    private static void reportAuditState(MinecraftServer server, ServerLevel level, java.util.function.Consumer<String> out) {
        // 1. 线程池配置核查
        ThreadPoolExecutor exec = Pathfinding.getExecutor();
        out.accept(String.format(
                "PathfindingExecutor: core=%d max=%d active=%d poolSize=%d queue=%s(size=%d,remCap=%d) PathfindingConstants.threads=%d maxNodes=%d",
                exec.getCorePoolSize(), exec.getMaximumPoolSize(), exec.getActiveCount(), exec.getPoolSize(),
                exec.getQueue().getClass().getSimpleName(), exec.getQueue().size(), exec.getQueue().remainingCapacity(),
                PathfindingConstants.pathfindingThreads, PathfindingConstants.maxPathingNodes));

        // 2. CitadelServerData 脏标测试：清脏标后调一次 canEntityTickServer，看是否被重新置脏
        CitadelServerData data = CitadelServerData.get(server);
        data.setDirty(false);
        Entity probe = EntityType.PIG.create(level);
        if (probe != null) {
            Citadel.PROXY.canEntityTickServer(level, probe);
        }
        out.accept("CitadelServerData dirty after 1 canEntityTickServer call: " + data.isDirty());

        // 3. PathResult.threadException 状态
        try {
            Field f = PathResult.class.getDeclaredField("threadException");
            f.setAccessible(true);
            out.accept("PathResult.threadException=" + f.getBoolean(null));
        } catch (Throwable t) {
            out.accept("PathResult.threadException read failed: " + t);
        }

        // 4. 核查服务端 Citadel 事件的真实监听器数量
        int busId = getForgeBusId();
        out.accept("ForgeBusID=" + busId + " PATREONS.size=" + Citadel.PATREONS.size() + " PATREONS.type=" + Citadel.PATREONS.getClass().getSimpleName());
        reportListeners(out, busId, "AnimationEvent.Start", AnimationEvent.Start.class);
        reportListeners(out, busId, "AnimationEvent.Tick", AnimationEvent.Tick.class);
        reportListeners(out, busId, "EventMergeStructureSpawns", EventMergeStructureSpawns.class);
        reportListeners(out, busId, "EventChangeEntityTickRate", EventChangeEntityTickRate.class);
        reportListeners(out, busId, "EventReplaceBiome", EventReplaceBiome.class);
    }

    private static int getForgeBusId() {
        try {
            Field f = EventBus.class.getDeclaredField("busID");
            f.setAccessible(true);
            return f.getInt(MinecraftForge.EVENT_BUS);
        } catch (Throwable t) {
            return -1;
        }
    }

    private static void reportListeners(java.util.function.Consumer<String> out, int busId, String name, Class<?> cls) {
        try {
            Field f = cls.getDeclaredField("LISTENER_LIST");
            f.setAccessible(true);
            ListenerList list = (ListenerList) f.get(null);
            int n = busId >= 0 ? list.getListeners(busId).length : -1;
            out.accept("EventListeners[" + name + "]=" + n);
        } catch (Throwable t) {
            out.accept("EventListeners[" + name + "]=ERR(" + t.getClass().getSimpleName() + ")");
        }
    }

    private static String benchGuardEntityTick(ServerLevel level, int iters) {
        Entity probe = EntityType.ZOMBIE.create(level);
        if (probe == null) {
            return "Failed to create probe entity";
        }
        // 预热
        for (int i = 0; i < 10000; i++) {
            Citadel.PROXY.canEntityTickServer(level, probe);
        }
        ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long tid = Thread.currentThread().getId();
        long allocBefore = bean.getThreadAllocatedBytes(tid);
        long t0 = System.nanoTime();
        int ok = 0;
        for (int i = 0; i < iters; i++) {
            if (Citadel.PROXY.canEntityTickServer(level, probe)) {
                ok++;
            }
        }
        long dtNs = System.nanoTime() - t0;
        long allocBytes = bean.getThreadAllocatedBytes(tid) - allocBefore;
        return String.format("benchGuardEntityTick(%d): ok=%d time=%.2fms (%.1fns/call) alloc=%d bytes (%.1f B/call)",
                iters, ok, dtNs / 1_000_000.0, (double) dtNs / iters, allocBytes, (double) allocBytes / iters);
    }

    private static String testChunkCacheOom(ServerLevel level, String mode) {
        BlockPos start = new BlockPos(0, 64, 0);
        BlockPos farEnd = new BlockPos(28_000_000, 64, 28_000_000);
        int range = 64;
        if ("safe".equalsIgnoreCase(mode)) {
            long minCx = (Math.min(start.getX(), farEnd.getX()) - range / 2 - range) >> 4;
            long maxCx = (Math.max(start.getX(), farEnd.getX()) + range / 2 + range) >> 4;
            long minCz = (Math.min(start.getZ(), farEnd.getZ()) - range / 2 - range) >> 4;
            long maxCz = (Math.max(start.getZ(), farEnd.getZ()) + range / 2 + range) >> 4;
            long w = maxCx - minCx + 1;
            long d = maxCz - minCz + 1;
            return String.format("Vanilla ChunkCache for VS shipyard (28M,28M): %d x %d = %d chunk slots (~%.1f TB!)",
                    w, d, w * d, (w * d * 4.0) / (1024.0 * 1024.0 * 1024.0 * 1024.0));
        }
        LivingEntity dummy = EntityType.ZOMBIE.create(level);
        if (dummy == null) {
            return "Failed to create dummy entity";
        }
        dummy.setPos(0, 64, 0);
        long t0 = System.nanoTime();
        PathJobMoveToLocation job = new PathJobMoveToLocation(level, start, farEnd, range, dummy);
        long dtNs = System.nanoTime() - t0;
        return String.format("Real PathJobMoveToLocation(0 -> 28M,28M) succeeded in %.2fms without OOM! job=%s",
                dtNs / 1_000_000.0, job.getClass().getSimpleName());
    }

    private static int spawnMixedEntities(ServerLevel level, int totalCount) {
        List<EntityType<?>> available = new ArrayList<>();
        for (String id : MIXED_MOBS) {
            EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.tryParse(id));
            if (type != null) {
                available.add(type);
            }
        }
        if (available.isEmpty()) {
            return 0;
        }
        int spawned = 0;
        for (int i = 0; i < totalCount; i++) {
            EntityType<?> type = available.get(i % available.size());
            Entity e = type.create(level);
            if (e == null) {
                continue;
            }
            double angle = (i * 2.399963229728653) % (Math.PI * 2.0);
            double dist = 6.0 + (i % 24);
            int x = (int) Math.round(Math.cos(angle) * dist);
            int z = (int) Math.round(Math.sin(angle) * dist);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 1;
            e.setPos(x + 0.5, y, z + 0.5);
            if (e instanceof Mob mob) {
                mob.setPersistenceRequired();
            }
            if (level.addFreshEntity(e)) {
                spawned++;
            }
        }
        return spawned;
    }

    private static String testEntityNbt(ServerLevel level) {
        LivingEntity emptyEnt = EntityType.ZOMBIE.create(level);
        LivingEntity usedEnt = EntityType.ZOMBIE.create(level);
        if (emptyEnt == null || usedEnt == null) {
            return "testEntityNbt: failed to create entities";
        }
        CompoundTag usedData = CitadelEntityData.getOrCreateCitadelTag(usedEnt);
        usedData.putInt("TestKey", 42);
        CitadelEntityData.setCitadelTag(usedEnt, usedData);

        CompoundTag savedEmpty = new CompoundTag();
        emptyEnt.saveWithoutId(savedEmpty);
        CompoundTag savedUsed = new CompoundTag();
        usedEnt.saveWithoutId(savedUsed);

        boolean emptyHasTag = savedEmpty.contains("CitadelData");
        int savedVal = savedUsed.getCompound("CitadelData").getInt("TestKey");
        return String.format("testEntityNbt: emptyHasCitadelData=%s usedSavedVal=%d (expected false, 42)", emptyHasTag, savedVal);
    }

    private static String testPoolAndRecovery(ServerLevel level) {
        LivingEntity dummy = EntityType.ZOMBIE.create(level);
        if (dummy == null) {
            return "testPoolAndRecovery: failed to create dummy";
        }
        BlockPos start = new BlockPos(0, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0) + 1, 0);
        dummy.setPos(start.getX() + 0.5, start.getY(), start.getZ() + 0.5);

        // 1. 测试 RuntimeException 不会导致 threadException 永久置死
        PathJobMoveToLocation errJob = new PathJobMoveToLocation(level, start, start.offset(8, 0, 8), 32, dummy);
        PathResult<?> errRes = errJob.getResult();
        ExecutorService throwingExec = (ExecutorService) java.lang.reflect.Proxy.newProxyInstance(
                ExecutorService.class.getClassLoader(),
                new Class<?>[]{ExecutorService.class},
                (proxy, method, args) -> {
                    if ("submit".equals(method.getName())) {
                        throw new RejectedExecutionException("Simulated rejection");
                    }
                    return null;
                }
        );
        errRes.startJob(throwingExec);
        boolean threadExcAfterErr;
        try {
            Field f = PathResult.class.getDeclaredField("threadException");
            f.setAccessible(true);
            threadExcAfterErr = f.getBoolean(null);
        } catch (Throwable t) {
            return "testPoolAndRecovery: reflection failed: " + t;
        }

        // 2. 向真实线程池并发提交 8 个寻路任务验证多线程扩容与正常完成
        ThreadPoolExecutor exec = Pathfinding.getExecutor();
        List<PathResult<?>> results = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            PathJobMoveToLocation job = new PathJobMoveToLocation(level, start, start.offset(10 + i, 0, 10 - i), 32, dummy);
            PathResult<?> res = job.getResult();
            res.startJob(exec);
            results.add(res);
        }
        int peakPool = exec.getPoolSize();
        long deadline = System.currentTimeMillis() + 3000L;
        while (System.currentTimeMillis() < deadline) {
            peakPool = Math.max(peakPool, exec.getPoolSize());
            boolean allDone = true;
            for (PathResult<?> r : results) {
                if (!r.isFinished()) {
                    allDone = false;
                    break;
                }
            }
            if (allDone) {
                break;
            }
            try {
                Thread.sleep(10L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        int finished = 0;
        for (PathResult<?> r : results) {
            if (r.isFinished()) {
                finished++;
            }
        }
        return String.format("testPoolAndRecovery: threadExceptionAfterErr=%s finished=%d/8 peakPoolSize=%d core=%d max=%d rejectedFinished=%s rejectedCancelled=%s",
                threadExcAfterErr, finished, peakPool, exec.getCorePoolSize(), exec.getMaximumPoolSize(), errRes.isFinished(), errRes.isCancelled());
    }

    private static String benchSpawnBiomeData(ServerLevel level) {
        SpawnBiomeData data = new SpawnBiomeData();
        data.addBiomeEntry(BiomeEntryType.BIOME_TAG, false, "minecraft:is_overworld", 0);
        data.addBiomeEntry(BiomeEntryType.BIOME_TAG, true, "minecraft:is_ocean", 0);
        data.addBiomeEntry(BiomeEntryType.REGISTRY_NAME, false, "minecraft:plains", 1);

        Holder<Biome> biome = level.getBiome(new BlockPos(0, 64, 0));
        ResourceLocation key = biome.unwrapKey().map(k -> k.location()).orElse(ResourceLocation.tryParse("minecraft:plains"));
        int iters = 100_000;
        ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long tid = Thread.currentThread().getId();

        boolean saved = OptConfig.fastSpawnBiomeData;
        try {
            OptConfig.fastSpawnBiomeData = false;
            boolean baseRes = data.matches(biome, key);
            for (int i = 0; i < 2000; i++) {
                data.matches(biome, key);
            }
            long a0 = bean.getThreadAllocatedBytes(tid);
            long t0 = System.nanoTime();
            int baseHits = 0;
            for (int i = 0; i < iters; i++) {
                if (data.matches(biome, key)) {
                    baseHits++;
                }
            }
            long baseNs = System.nanoTime() - t0;
            long baseAlloc = bean.getThreadAllocatedBytes(tid) - a0;

            OptConfig.fastSpawnBiomeData = true;
            boolean optRes = data.matches(biome, key);
            for (int i = 0; i < 2000; i++) {
                data.matches(biome, key);
            }
            long a1 = bean.getThreadAllocatedBytes(tid);
            long t1 = System.nanoTime();
            int optHits = 0;
            for (int i = 0; i < iters; i++) {
                if (data.matches(biome, key)) {
                    optHits++;
                }
            }
            long optNs = System.nanoTime() - t1;
            long optAlloc = bean.getThreadAllocatedBytes(tid) - a1;

            return String.format(
                    "benchSpawnBiomeData(%d, biome=%s): equal=%s(%s/%s) base=%.2fms(%.1fns,%dB) opt=%.2fms(%.1fns,%dB) speedup=%.1fx",
                    iters, key, baseRes == optRes && baseHits == optHits, baseRes, optRes,
                    baseNs / 1_000_000.0, (double) baseNs / iters, baseAlloc,
                    optNs / 1_000_000.0, (double) optNs / iters, optAlloc,
                    (double) baseNs / Math.max(1L, optNs));
        } finally {
            OptConfig.fastSpawnBiomeData = saved;
        }
    }
}
