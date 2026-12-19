package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.server.tick.ServerTickRateTracker;
import com.github.alexthe666.citadel.server.world.CitadelServerData;
import com.hp.citadelopt.tick.TickRateCache;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * 在 MinecraftServer 实例上附加 CitadelServerData 与 ServerTickRateTracker 缓存字段。
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerCacheMixin implements TickRateCache.ServerCache {
    @Unique
    private CitadelServerData citadelopt$cachedData;

    @Unique
    private ServerTickRateTracker citadelopt$cachedTracker;

    @Override
    public CitadelServerData citadelopt$getCachedServerData() {
        return this.citadelopt$cachedData;
    }

    @Override
    public void citadelopt$setCachedServerData(CitadelServerData data) {
        this.citadelopt$cachedData = data;
    }

    @Override
    public ServerTickRateTracker citadelopt$getCachedTracker() {
        return this.citadelopt$cachedTracker;
    }

    @Override
    public void citadelopt$setCachedTracker(ServerTickRateTracker tracker) {
        this.citadelopt$cachedTracker = tracker;
    }
}
