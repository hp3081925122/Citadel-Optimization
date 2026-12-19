package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.config.biome.BiomeEntryType;
import com.github.alexthe666.citadel.config.biome.SpawnBiomeData;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.biome.SpawnBiomeEntryInvoker;
import com.hp.citadelopt.biome.SpawnBiomeOpt;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 为 SpawnBiomeData 增加群系 Holder 级别的结果缓存（支持标签重载自动失效）及内层短路退出。
 */
@Mixin(value = SpawnBiomeData.class, remap = false)
public abstract class SpawnBiomeDataMixin {
    @Shadow
    private List<List<?>> biomes;

    @Unique
    private volatile SpawnBiomeOpt.Cache citadelopt$cache;

    @Inject(method = "addBiomeEntry", at = @At("TAIL"))
    private void citadelopt$invalidateOnAdd(BiomeEntryType type, boolean negate, String value, int pool,
                                            CallbackInfoReturnable<SpawnBiomeData> cir) {
        this.citadelopt$cache = null;
    }

    @Inject(method = "matches", at = @At("HEAD"), cancellable = true)
    private void citadelopt$cachedMatches(@Nullable Holder<Biome> biomeHolder, ResourceLocation registryName,
                                          CallbackInfoReturnable<Boolean> cir) {
        // 仅当注册名由此引用唯一确定时，才可只用 Holder 作为键。
        if (!OptConfig.fastSpawnBiomeData || !(biomeHolder instanceof Holder.Reference<Biome> ref)
                || registryName == null || !ref.isBound() || !ref.is(registryName)) {
            return;
        }
        SpawnBiomeOpt.Cache cache = this.citadelopt$cache;
        if (cache == null || cache.epoch() != SpawnBiomeOpt.tagEpoch) {
            synchronized (this) {
                cache = this.citadelopt$cache;
                int epoch = SpawnBiomeOpt.tagEpoch;
                if (cache == null || cache.epoch() != epoch) {
                    this.citadelopt$cache = cache = new SpawnBiomeOpt.Cache(epoch);
                }
            }
        }
        ConcurrentHashMap<Holder<Biome>, Boolean> map = cache.results();
        Boolean cached = map.get(biomeHolder);
        if (cached != null) {
            cir.setReturnValue(cached);
            return;
        }
        boolean matched = false;
        List<List<?>> pools = this.biomes;
        for (int i = 0, n = pools.size(); i < n; i++) {
            List<?> all = pools.get(i);
            boolean overall = true;
            for (int j = 0, m = all.size(); j < m; j++) {
                SpawnBiomeEntryInvoker entry = (SpawnBiomeEntryInvoker) all.get(j);
                if (!entry.citadelopt$matches(biomeHolder, registryName)) {
                    overall = false;
                    break;
                }
            }
            if (overall) {
                matched = true;
                break;
            }
        }
        map.put(biomeHolder, matched);
        cir.setReturnValue(matched);
    }
}
