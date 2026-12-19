package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.Citadel;
import com.github.alexthe666.citadel.server.message.AnimationMessage;
import com.github.alexthe666.citadel.server.message.DanceJukeboxMessage;
import com.github.alexthe666.citadel.server.message.PropertiesMessage;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.network.BroadcastNarrower;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 将 Citadel.sendMSGToAll 中携带实体 ID 的高频网络包收窄到仅发给追踪该实体的玩家。
 * PropertiesMessage 可能以玩家为目标（Alex 模组用于同步玩家数据），因此额外包含玩家自身。
 */
@Mixin(value = Citadel.class, remap = false)
public abstract class CitadelMixin {
    @Inject(method = "sendMSGToAll", at = @At("HEAD"), cancellable = true)
    private static <MSG> void citadelopt$narrowEntityBroadcast(MSG message, CallbackInfo ci) {
        if (!OptConfig.narrowNetworkBroadcasts || message == null) {
            return;
        }
        if (message instanceof AnimationMessage animMsg) {
            int entityId = ((AnimationMessageAccessor) animMsg).citadelopt$getEntityId();
            if (BroadcastNarrower.sendTracking(message, entityId, false)) {
                ci.cancel();
            }
        } else if (message instanceof DanceJukeboxMessage danceMsg) {
            if (BroadcastNarrower.sendTracking(message, danceMsg.entityID, false)) {
                ci.cancel();
            }
        } else if (message instanceof PropertiesMessage propMsg) {
            int entityId = ((PropertiesMessageAccessor) propMsg).citadelopt$getEntityId();
            if (BroadcastNarrower.sendTracking(message, entityId, true)) {
                ci.cancel();
            }
        }
    }
}
