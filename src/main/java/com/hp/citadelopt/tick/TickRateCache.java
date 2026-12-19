package com.hp.citadelopt.tick;

import com.github.alexthe666.citadel.server.tick.ServerTickRateTracker;
import com.github.alexthe666.citadel.server.world.CitadelServerData;
import net.minecraft.server.MinecraftServer;

/**
 * 在 MinecraftServer 上缓存 CitadelServerData 与 ServerTickRateTracker，
 * 避免每个实体每 tick 都通过 Overworld.getDataStorage().computeIfAbsent(...) 查询并触发 setDirty()。
 */
public final class TickRateCache {
    public interface ServerCache {
        CitadelServerData citadelopt$getCachedServerData();

        void citadelopt$setCachedServerData(CitadelServerData data);

        ServerTickRateTracker citadelopt$getCachedTracker();

        void citadelopt$setCachedTracker(ServerTickRateTracker tracker);
    }

    private TickRateCache() {
    }

    public static CitadelServerData getCachedData(MinecraftServer server) {
        return ((ServerCache) server).citadelopt$getCachedServerData();
    }

    public static void setCachedData(MinecraftServer server, CitadelServerData data) {
        ((ServerCache) server).citadelopt$setCachedServerData(data);
    }

    public static ServerTickRateTracker getCachedTracker(MinecraftServer server) {
        return ((ServerCache) server).citadelopt$getCachedTracker();
    }

    public static void setCachedTracker(MinecraftServer server, ServerTickRateTracker tracker) {
        ((ServerCache) server).citadelopt$setCachedTracker(tracker);
    }
}
