package com.hp.citadelopt.network;

import com.github.alexthe666.citadel.Citadel;
import com.hp.citadelopt.OptConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * 将 Citadel 实体级网络包从全服广播收窄为仅发给追踪该实体的玩家（及玩家自身）。
 */
public final class BroadcastNarrower {
    private BroadcastNarrower() {
    }

    /** 仅发给追踪实体的玩家；实体已移除或找不到时返回 false，由调用方安全回退。 */
    public static boolean sendTracking(Object msg, int entityId, boolean includeSelf) {
        if (!OptConfig.narrowNetworkBroadcasts) {
            return false;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return false;
        }
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(entityId);
            if (entity != null) {
                PacketDistributor.PacketTarget target = includeSelf
                        ? PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity)
                        : PacketDistributor.TRACKING_ENTITY.with(() -> entity);
                Citadel.NETWORK_WRAPPER.send(target, msg);
                return true;
            }
        }
        return false;
    }
}
