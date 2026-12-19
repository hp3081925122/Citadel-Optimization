package com.hp.citadelopt.pathfinding;

import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.PathFindingStatus;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.PathResult;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.PathfindingConstants;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.pathjobs.AbstractPathJob;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.mixin.AbstractPathJobAccessor;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.RunnableFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.entity.LivingEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Citadel raycoms 寻路优化核心：
 * 1. 修复无界队列锁死单线程问题，真正按 PathfindingConstants.pathfindingThreads 启用多线程并限制队列上限；
 * 2. 队列满时安全取消任务并施加按实体冷却，不再触发 PathResult.threadException 永久瘫痪全服寻路；
 * 3. 提供 ChunkCache 安全半径钳制算法，防止跨千万级坐标（如 VS/航空学船坞）引发 OOM。
 */
public final class PathfindingOpt {
    private static final Logger LOGGER = LoggerFactory.getLogger("citadelopt");
    private static final Object2LongLinkedOpenHashMap<UUID> REJECT_COOLDOWN = new Object2LongLinkedOpenHashMap<>();
    private static volatile boolean hasRejections;
    private static final AtomicInteger THREAD_ID = new AtomicInteger(1);
    private static volatile PathfindingExecutor executor;

    private PathfindingOpt() {
    }

    /** 计算允许的最大 ChunkCache 方块半径（保持常规 range<=64 时与原版 1.5*range 等价，同时严格封顶）。 */
    public static int clampRadius(int range) {
        int maxR = Math.max(32, OptConfig.maxChunkCacheRadius);
        long expanded = (long) Math.max(range, 0) + (Math.max(range, 0) >> 1);
        int eff = (int) Math.min(Math.max(expanded, 64L), maxR);
        return eff;
    }

    /** 将待缓存坐标按中心点与最大半径钳制（long 运算防止加减溢出），防止跨千万格导致超大数组分配。 */
    public static int clampCoord(long coord, int center, int maxRadius) {
        long min = (long) center - maxRadius;
        long max = (long) center + maxRadius;
        if (coord < min) {
            return (int) Math.max(Integer.MIN_VALUE + 64, min);
        }
        if (coord > max) {
            return (int) Math.min(Integer.MAX_VALUE - 64, max);
        }
        return (int) coord;
    }

    // 根据当前任务实际持有的表选择访问方式，配置热切换不影响已排队的旧任务。
    public static Object getVisited(Map<Integer, Object> map, int key) {
        return map instanceof Int2ObjectMap<Object> fast ? fast.get(key) : map.get(key);
    }

    public static Object putVisited(Map<Integer, Object> map, int key, Object node) {
        return map instanceof Int2ObjectMap<Object> fast ? fast.put(key, node) : map.put(key, node);
    }

    public static ThreadPoolExecutor getOrCreateExecutor() {
        PathfindingExecutor exec = executor;
        if (exec != null && !exec.isShutdown()) {
            exec.queue.resize(queueLimit());
            return exec;
        }
        synchronized (PathfindingOpt.class) {
            exec = executor;
            if (exec == null || exec.isShutdown()) {
                int threads = Math.max(1, Math.min(PathfindingConstants.pathfindingThreads, 8));
                exec = new PathfindingExecutor(threads, new PathTaskQueue(queueLimit()));
                executor = exec;
                LOGGER.debug("Created pathfinding pool with {} workers and {} queue slots", threads, queueLimit());
            }
            return exec;
        }
    }

    private static int queueLimit() {
        return Math.max(32, Math.min(4096, OptConfig.pathfindingQueueSize));
    }

    public static void refreshCapacity() {
        PathfindingExecutor exec = executor;
        if (exec != null) {
            exec.queue.resize(queueLimit());
            LOGGER.debug("Pathfinding queue limit updated to {}", queueLimit());
        }
    }

    private static Thread newWorker(Runnable work) {
        Thread t = new Thread(work, "Citadel Pathfinding Worker #" + THREAD_ID.getAndIncrement());
        t.setDaemon(true);
        t.setPriority(Math.max(Thread.MIN_PRIORITY, Thread.NORM_PRIORITY - 1));
        t.setUncaughtExceptionHandler((th, ex) -> LOGGER.error("Uncaught exception in Citadel pathfinding worker", ex));
        return t;
    }

    private static final class PathfindingExecutor extends ThreadPoolExecutor {
        final PathTaskQueue queue;

        PathfindingExecutor(int threads, PathTaskQueue queue) {
            super(threads, threads, 30L, TimeUnit.SECONDS, queue, PathfindingOpt::newWorker, new SafeRejectionHandler());
            this.queue = queue;
            allowCoreThreadTimeOut(true);
        }

        @Override
        protected <T> RunnableFuture<T> newTaskFor(Callable<T> callable) {
            return new JobFutureTask<>(callable, queue);
        }

        @Override
        protected <T> RunnableFuture<T> newTaskFor(Runnable runnable, T result) {
            return new JobFutureTask<>(runnable, result, queue);
        }
    }

    private static final class JobFutureTask<T> extends FutureTask<T> {
        private final PathTaskQueue queue;
        // 仅拒绝处理需要原任务。完成或取消后立刻释放区块缓存引用。
        private AbstractPathJob job;

        JobFutureTask(Callable<T> callable, PathTaskQueue queue) {
            super(callable);
            this.queue = queue;
            this.job = callable instanceof AbstractPathJob pathJob ? pathJob : null;
        }

        JobFutureTask(Runnable task, T result, PathTaskQueue queue) {
            super(task, result);
            this.queue = queue;
        }

        @Override
        protected void done() {
            job = null;
            if (isCancelled()) {
                queue.unlinkFuture(this);
            }
        }
    }

    public static boolean isCooling(AbstractPathJob job) {
        if (!hasRejections || job == null) {
            return false;
        }
        WeakReference<LivingEntity> ref = ((AbstractPathJobAccessor) job).citadelopt$getEntityRef();
        LivingEntity entity = ref == null ? null : ref.get();
        if (entity == null) {
            return false;
        }
        UUID id = entity.getUUID();
        synchronized (REJECT_COOLDOWN) {
            if (!REJECT_COOLDOWN.containsKey(id)) {
                return false;
            }
            if (System.nanoTime() - REJECT_COOLDOWN.getLong(id) < cooldownNanos()) {
                return true;
            }
            REJECT_COOLDOWN.removeLong(id);
            hasRejections = !REJECT_COOLDOWN.isEmpty();
            return false;
        }
    }

    private static long cooldownNanos() {
        return TimeUnit.MILLISECONDS.toNanos(OptConfig.pathfindingRejectionCooldownMs);
    }

    public static void markRejected(UUID uuid) {
        synchronized (REJECT_COOLDOWN) {
            REJECT_COOLDOWN.putAndMoveToLast(uuid, System.nanoTime());
            hasRejections = true;
        }
    }

    /** 按拒绝时间顺序分批回收，队首还在冷却时即可停止。 */
    public static void expireCooldowns() {
        if (!hasRejections) {
            return;
        }
        synchronized (REJECT_COOLDOWN) {
            long now = System.nanoTime();
            long ttl = cooldownNanos();
            for (int i = 0; i < 256 && !REJECT_COOLDOWN.isEmpty(); i++) {
                if (now - REJECT_COOLDOWN.getLong(REJECT_COOLDOWN.firstKey()) < ttl) {
                    break;
                }
                REJECT_COOLDOWN.removeFirstLong();
            }
            hasRejections = !REJECT_COOLDOWN.isEmpty();
        }
    }

    public static synchronized void stopServer() {
        PathfindingExecutor previous = executor;
        executor = null;
        if (previous != null) {
            for (Runnable pending : previous.shutdownNow()) {
                if (pending instanceof Future<?> future) {
                    future.cancel(false);
                }
            }
            LOGGER.debug("Stopped pathfinding pool and cleared pending jobs");
        }
        synchronized (REJECT_COOLDOWN) {
            REJECT_COOLDOWN.clear();
            hasRejections = false;
        }
    }

    private static final class SafeRejectionHandler implements RejectedExecutionHandler {
        @Override
        public void rejectedExecution(Runnable runnable, ThreadPoolExecutor pool) {
            // cancel 会同步触发 done，先取出任务再取消。
            AbstractPathJob job = runnable instanceof JobFutureTask<?> task ? task.job
                    : runnable instanceof AbstractPathJob pathJob ? pathJob : null;
            if (runnable instanceof Future<?> future) {
                future.cancel(false);
            }
            if (job == null) {
                return;
            }
            PathResult<?> result = job.getResult();
            if (result != null) {
                result.setStatus(PathFindingStatus.CANCELLED);
                result.cancel();
            }
            WeakReference<LivingEntity> ref = ((AbstractPathJobAccessor) job).citadelopt$getEntityRef();
            LivingEntity entity = ref == null ? null : ref.get();
            if (entity != null && !pool.isShutdown()) {
                markRejected(entity.getUUID());
            }
        }
    }
}
