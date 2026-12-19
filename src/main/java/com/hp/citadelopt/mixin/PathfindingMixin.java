package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.Pathfinding;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.pathfinding.PathfindingOpt;
import java.util.concurrent.ThreadPoolExecutor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 替换 Citadel 锁死单线程且无界队列的寻路线程池为有界多线程线程池。
 * 采用 HEAD 注入而非 @Redirect，与外部优化模组保持最大兼容。
 */
@Mixin(value = Pathfinding.class, remap = false)
public abstract class PathfindingMixin {
    @Inject(method = "getExecutor", at = @At("HEAD"), cancellable = true)
    private static void citadelopt$getImprovedExecutor(CallbackInfoReturnable<ThreadPoolExecutor> cir) {
        if (OptConfig.improvedPathfindingPool) {
            cir.setReturnValue(PathfindingOpt.getOrCreateExecutor());
        }
    }
}
