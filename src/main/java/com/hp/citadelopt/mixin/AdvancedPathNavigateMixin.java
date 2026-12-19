package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.AdvancedPathNavigate;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.PathResult;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.pathjobs.AbstractPathJob;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.pathfinding.PathfindingOpt;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 优化 AdvancedPathNavigate：
 * 1. 实体处于寻路队列拒绝冷却期时，在 setPathJob 入口直接跳过停止与重提；
 * 2. followThePath() 在未开启寻路调试追踪时复用静态空 HashSet，跳过每 tick 的 new HashSet<>() 分配。
 */
@Mixin(AdvancedPathNavigate.class)
public abstract class AdvancedPathNavigateMixin {
    @Shadow(remap = false)
    private PathResult<AbstractPathJob> pathResult;

    @Unique
    private static final HashSet<BlockPos> CITADELOPT_EMPTY_REACHED = new HashSet<>(0);

    @Inject(method = "setPathJob", at = @At("HEAD"), cancellable = true, remap = false)
    private void citadelopt$skipCoolingSetPathJob(AbstractPathJob job, BlockPos dest, double speedFactor,
                                                  boolean safeDestination, CallbackInfoReturnable<PathResult<?>> cir) {
        if (OptConfig.improvedPathfindingPool && PathfindingOpt.isCooling(job)) {
            cir.setReturnValue(null);
        }
    }

    // 不能把被拒绝的结果留给下一次同目标请求，也不能让导航器将它改成已到达。
    @Inject(method = "setPathJob", at = @At("RETURN"), remap = false)
    private void citadelopt$forgetRejectedJob(AbstractPathJob job, BlockPos dest, double speedFactor,
                                               boolean safeDestination, CallbackInfoReturnable<PathResult<?>> cir) {
        if (OptConfig.improvedPathfindingPool && this.pathResult != null
                && this.pathResult == cir.getReturnValue() && this.pathResult.isCancelled()) {
            this.pathResult = null;
        }
    }

    @Redirect(
            method = "followThePath",
            at = @At(value = "NEW", target = "()Ljava/util/HashSet;"),
            remap = true
    )
    private HashSet<BlockPos> citadelopt$skipUnusedReachedSet() {
        if (OptConfig.fastPathfindingSearch && AbstractPathJob.trackingMap.isEmpty()) {
            return CITADELOPT_EMPTY_REACHED;
        }
        return new HashSet<>();
    }
}
