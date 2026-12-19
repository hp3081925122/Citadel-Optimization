package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.server.tick.ServerTickRateTracker;
import com.github.alexthe666.citadel.server.tick.TickRateTracker;
import com.github.alexthe666.citadel.server.tick.modifier.TickRateModifier;
import com.github.alexthe666.citadel.server.world.CitadelServerData;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.tick.TickRateCache;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 缓存 ServerTickRateTracker，无全局修改器时 O(1) 返回默认 50ms，并在实际修改刻速率状态时才标记 SavedData 脏写。
 */
@Mixin(value = ServerTickRateTracker.class, remap = false)
public abstract class ServerTickRateTrackerMixin extends TickRateTracker {
    @Shadow
    public MinecraftServer server;

    @Inject(method = "getForServer", at = @At("HEAD"), cancellable = true)
    private static void citadelopt$getForServerCached(MinecraftServer server, CallbackInfoReturnable<ServerTickRateTracker> cir) {
        if (!OptConfig.fastTickRateGuard || server == null) {
            return;
        }
        ServerTickRateTracker cached = TickRateCache.getCachedTracker(server);
        if (cached != null) {
            cir.setReturnValue(cached);
            return;
        }
        ServerTickRateTracker created = CitadelServerData.get(server).getOrCreateTickRateTracker();
        TickRateCache.setCachedTracker(server, created);
        cir.setReturnValue(created);
    }

    @Inject(method = "getServerTickLengthMs", at = @At("HEAD"), cancellable = true)
    private void citadelopt$fastTickLength(CallbackInfoReturnable<Integer> cir) {
        if (OptConfig.fastTickRateGuard && this.tickRateModifierList.isEmpty()) {
            cir.setReturnValue(50);
        }
    }

    @Inject(method = "addTickRateModifier", at = @At("TAIL"))
    private void citadelopt$markDirtyOnAdd(TickRateModifier modifier, CallbackInfo ci) {
        if (OptConfig.fastTickRateGuard && this.server != null) {
            CitadelServerData data = TickRateCache.getCachedData(this.server);
            if (data != null) {
                data.setDirty();
            }
        }
    }

    @Inject(method = "sync", at = @At("TAIL"))
    private void citadelopt$markDirtyOnSync(CallbackInfo ci) {
        if (OptConfig.fastTickRateGuard && this.server != null) {
            CitadelServerData data = TickRateCache.getCachedData(this.server);
            if (data != null) {
                data.setDirty();
            }
        }
    }
}
