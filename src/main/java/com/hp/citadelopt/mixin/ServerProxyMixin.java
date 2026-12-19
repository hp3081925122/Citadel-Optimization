package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.ServerProxy;
import com.github.alexthe666.citadel.server.event.EventChangeEntityTickRate;
import com.github.alexthe666.citadel.server.tick.ServerTickRateTracker;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.event.CitadelEventGuards;
import com.hp.citadelopt.tick.TickRateCache;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 优化每个服务端实体每 tick 必经的 ServerProxy.canEntityTickServer：
 * 1. 直接读取缓存的 ServerTickRateTracker，两表皆空时 O(1) 零分配返回 true；
 * 2. 存在刻速率修改器时，若 EventChangeEntityTickRate 无监听器则跳过事件对象分配。
 */
@Mixin(value = ServerProxy.class, remap = false)
public abstract class ServerProxyMixin {
    @Inject(method = "canEntityTickServer", at = @At("HEAD"), cancellable = true)
    private void citadelopt$fastCanEntityTickServer(Level level, Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!OptConfig.fastTickRateGuard) {
            return;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            cir.setReturnValue(true);
            return;
        }
        MinecraftServer server = serverLevel.getServer();
        ServerTickRateTracker tracker = TickRateCache.getCachedTracker(server);
        if (tracker == null) {
            tracker = ServerTickRateTracker.getForServer(server);
        }
        if (tracker.specialTickRateEntities.isEmpty() && tracker.tickRateModifierList.isEmpty()) {
            cir.setReturnValue(true);
            return;
        }
        if (tracker.isTickingHandled(entity)) {
            cir.setReturnValue(false);
            return;
        }
        float mod = tracker.getEntityTickLengthModifier(entity);
        if (mod != 1.0f) {
            if (CitadelEventGuards.hasChangeEntityTickRateListeners()) {
                EventChangeEntityTickRate event = new EventChangeEntityTickRate(entity, mod);
                MinecraftForge.EVENT_BUS.post(event);
                if (event.isCanceled()) {
                    cir.setReturnValue(true);
                    return;
                }
            }
            tracker.addTickBlockedEntity(entity);
            cir.setReturnValue(false);
            return;
        }
        cir.setReturnValue(true);
    }
}
