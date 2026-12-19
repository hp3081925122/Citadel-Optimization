package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.server.tick.ServerTickRateTracker;
import com.github.alexthe666.citadel.server.tick.TickRateTracker;
import com.github.alexthe666.citadel.server.tick.modifier.TickRateModifier;
import com.github.alexthe666.citadel.server.world.CitadelServerData;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.tick.TickRateCache;
import java.util.List;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 在无刻速率修改器与受控实体时快速跳过 TickRateTracker 的 lambda 分配与列表扫描。
 */
@Mixin(value = TickRateTracker.class, remap = false)
public abstract class TickRateTrackerMixin {
    @Shadow
    public List<TickRateModifier> tickRateModifierList;

    @Shadow
    public List<Entity> specialTickRateEntities;

    @Shadow
    private long masterTickCount;

    @Inject(method = "masterTick", at = @At("HEAD"), cancellable = true)
    private void citadelopt$fastMasterTick(CallbackInfo ci) {
        if (!OptConfig.fastTickRateGuard) {
            return;
        }
        if (this.specialTickRateEntities.isEmpty() && this.tickRateModifierList.isEmpty()) {
            this.masterTickCount++;
            ci.cancel();
            return;
        }
        // 仅当确实存在生效中的刻速率修改器时才标记脏写，确保中途存盘可持久化剩余时长
        if (!this.tickRateModifierList.isEmpty() && (Object) this instanceof ServerTickRateTracker srv && srv.server != null) {
            CitadelServerData data = TickRateCache.getCachedData(srv.server);
            if (data != null) {
                data.setDirty();
            }
        }
    }

    @Inject(method = "getDayTimeIncrement", at = @At("HEAD"), cancellable = true)
    private void citadelopt$fastDayTimeIncrement(long timeIn, CallbackInfoReturnable<Long> cir) {
        if (OptConfig.fastTickRateGuard && this.tickRateModifierList.isEmpty()) {
            cir.setReturnValue(timeIn);
        }
    }

    @Inject(method = "getEntityTickLengthModifier", at = @At("HEAD"), cancellable = true)
    private void citadelopt$fastEntityModifier(Entity entity, CallbackInfoReturnable<Float> cir) {
        if (OptConfig.fastTickRateGuard && this.tickRateModifierList.isEmpty()) {
            cir.setReturnValue(1.0f);
        }
    }

    @Inject(method = "hasNormalTickRate", at = @At("HEAD"), cancellable = true)
    private void citadelopt$fastHasNormalTickRate(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (OptConfig.fastTickRateGuard && this.tickRateModifierList.isEmpty()) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "isTickingHandled", at = @At("HEAD"), cancellable = true)
    private void citadelopt$fastIsTickingHandled(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (OptConfig.fastTickRateGuard && this.specialTickRateEntities.isEmpty()) {
            cir.setReturnValue(false);
        }
    }
}
