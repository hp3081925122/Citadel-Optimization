package com.hp.citadelopt.mixin.client;

import com.github.alexthe666.citadel.client.tick.ClientTickRateTracker;
import com.github.alexthe666.citadel.server.tick.TickRateTracker;
import com.hp.citadelopt.OptConfig;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 优化客户端刻速率追踪器：
 * 1. 单例缓存 ClientTickRateTracker，避免每实体每 tick 与每个音效都做 HashMap.containsKey + get；
 * 2. 无刻速率修改器时 O(1) 返回默认 50.0f / 1.0f。
 */
@Mixin(value = ClientTickRateTracker.class, remap = false)
public abstract class ClientTickRateTrackerMixin extends TickRateTracker {
    @Shadow
    @Final
    private static Map<Minecraft, ClientTickRateTracker> dataMap;

    @Unique
    private static Minecraft citadelopt$cachedMc;

    @Unique
    private static ClientTickRateTracker citadelopt$cachedTracker;

    @Inject(method = "getForClient", at = @At("HEAD"), cancellable = true)
    private static void citadelopt$fastGetForClient(Minecraft minecraft,
                                                    CallbackInfoReturnable<ClientTickRateTracker> cir) {
        if (!OptConfig.fastTickRateGuard) {
            return;
        }
        if (minecraft == citadelopt$cachedMc && citadelopt$cachedTracker != null) {
            cir.setReturnValue(citadelopt$cachedTracker);
            return;
        }
        ClientTickRateTracker tracker = dataMap.get(minecraft);
        if (tracker == null) {
            tracker = new ClientTickRateTracker(minecraft);
            dataMap.put(minecraft, tracker);
        }
        citadelopt$cachedMc = minecraft;
        citadelopt$cachedTracker = tracker;
        cir.setReturnValue(tracker);
    }

    @Inject(method = "getClientTickRate", at = @At("HEAD"), cancellable = true)
    private void citadelopt$fastGetClientTickRate(CallbackInfoReturnable<Float> cir) {
        if (OptConfig.fastTickRateGuard && this.tickRateModifierList.isEmpty()) {
            cir.setReturnValue(50.0f);
        }
    }

    @Inject(method = "modifySoundPitch", at = @At("HEAD"), cancellable = true)
    private void citadelopt$fastModifySoundPitch(SoundInstance soundInstance, CallbackInfoReturnable<Float> cir) {
        if (OptConfig.fastTickRateGuard && this.tickRateModifierList.isEmpty()) {
            cir.setReturnValue(1.0f);
        }
    }
}
