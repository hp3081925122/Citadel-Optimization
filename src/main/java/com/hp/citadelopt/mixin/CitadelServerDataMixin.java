package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.server.world.CitadelServerData;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.tick.TickRateCache;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 缓存 CitadelServerData，避免每次读取都走 DimensionDataStorage.computeIfAbsent 并在只读路径上调用 setDirty()。
 */
@Mixin(value = CitadelServerData.class, remap = false)
public abstract class CitadelServerDataMixin {
    @Inject(method = "get", at = @At("HEAD"), cancellable = true)
    private static void citadelopt$getCached(MinecraftServer server, CallbackInfoReturnable<CitadelServerData> cir) {
        if (!OptConfig.fastTickRateGuard || server == null) {
            return;
        }
        CitadelServerData cached = TickRateCache.getCachedData(server);
        if (cached != null) {
            cir.setReturnValue(cached);
            return;
        }
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        if (overworld == null) {
            return;
        }
        DimensionDataStorage storage = overworld.getDataStorage();
        CitadelServerData data = storage.computeIfAbsent(
                tag -> new CitadelServerData(server, tag),
                () -> new CitadelServerData(server),
                "citadel_world_data"
        );
        TickRateCache.setCachedData(server, data);
        cir.setReturnValue(data);
    }
}
