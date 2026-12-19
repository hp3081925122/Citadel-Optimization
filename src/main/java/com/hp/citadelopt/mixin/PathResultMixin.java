package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.PathFindingStatus;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.PathResult;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.pathjobs.AbstractPathJob;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.pathfinding.PathfindingOpt;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import net.minecraft.world.level.pathfinder.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 修复 Citadel PathResult 三项缺陷：
 * 1. 防止单次 RuntimeException 将静态字段 threadException 置 true 永久瘫痪全服寻路；
 * 2. 处于拒绝冷却期的实体直接跳过提交，避免队列满时反复冲击；
 * 3. cancel() 改为 cancel(true) 真正中断后台废弃寻路线程，并妥善清理已被取消的 Future。
 */
@Mixin(value = PathResult.class, remap = false)
public abstract class PathResultMixin<T extends Callable<Path>> {
    @Shadow
    private static boolean threadException;

    @Shadow
    private Future<Path> pathCalculation;

    @Shadow
    private Path path;

    @Shadow
    private T job;

    @Shadow
    private boolean pathingDoneAndProcessed;

    @Shadow
    public abstract void setStatus(PathFindingStatus s);

    @Inject(method = "startJob", at = @At("HEAD"), cancellable = true)
    private void citadelopt$beforeStartJob(ExecutorService executorService, CallbackInfo ci) {
        if (!OptConfig.improvedPathfindingPool) {
            return;
        }
        threadException = false;
        if (this.pathingDoneAndProcessed) {
            this.pathingDoneAndProcessed = false;
            this.path = null;
            this.setStatus(PathFindingStatus.IN_PROGRESS_COMPUTING);
        }
        if (this.job instanceof AbstractPathJob pathJob && PathfindingOpt.isCooling(pathJob)) {
            this.citadelopt$cancelled();
            ci.cancel();
        }
    }

    @Inject(method = "startJob", at = @At("RETURN"))
    private void citadelopt$afterStartJob(ExecutorService executorService, CallbackInfo ci) {
        if (!OptConfig.improvedPathfindingPool) {
            return;
        }
        threadException = false;
        // 原方法会吞掉提交异常，此时没有 Future 可供 isFinished 处理。
        if (this.pathCalculation == null || this.pathCalculation.isCancelled()) {
            if (this.pathCalculation == null) {
                LoggerFactory.getLogger("citadelopt").debug("Path submission returned no future, cancelling result");
            }
            this.citadelopt$cancelled();
        }
    }

    @Inject(method = "cancel", at = @At("HEAD"), cancellable = true)
    private void citadelopt$interruptOnCancel(CallbackInfo ci) {
        if (!OptConfig.improvedPathfindingPool) {
            return;
        }
        Future<Path> submitted = this.pathCalculation;
        this.citadelopt$cancelled();
        if (submitted != null) {
            submitted.cancel(true);
        }
        ci.cancel();
    }

    @Inject(method = "processCalculationResults", at = @At("HEAD"), cancellable = true)
    private void citadelopt$guardCancelledResults(CallbackInfo ci) {
        if (!OptConfig.improvedPathfindingPool) {
            return;
        }
        ci.cancel();
        if (this.pathingDoneAndProcessed) {
            return;
        }
        Future<Path> submitted = this.pathCalculation;
        if (submitted == null || submitted.isCancelled()) {
            this.citadelopt$cancelled();
            return;
        }
        try {
            Path calculated = submitted.get();
            if (this.pathCalculation == submitted) {
                this.path = calculated;
                this.pathCalculation = null;
                this.pathingDoneAndProcessed = true;
                this.setStatus(PathFindingStatus.CALCULATION_COMPLETE);
            }
        } catch (CancellationException ignored) {
            this.citadelopt$cancelled();
        } catch (InterruptedException ex) {
            this.citadelopt$cancelled();
            submitted.cancel(true);
            Thread.currentThread().interrupt();
        } catch (ExecutionException ex) {
            this.citadelopt$cancelled();
            LoggerFactory.getLogger("citadelopt").warn("Path computation failed", ex.getCause());
        }
    }

    @Unique
    private void citadelopt$cancelled() {
        this.pathCalculation = null;
        this.pathingDoneAndProcessed = true;
        this.setStatus(PathFindingStatus.CANCELLED);
    }
}
