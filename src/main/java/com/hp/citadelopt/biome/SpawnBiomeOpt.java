package com.hp.citadelopt.biome;

import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

/**
 * 管理 SpawnBiomeData 群系判定缓存的标签重载版本号。
 */
public final class SpawnBiomeOpt {
    public static volatile int tagEpoch = 0;

    private SpawnBiomeOpt() {
    }

    // 将版本与表放在同一份快照中，旧查询只能写回它自己拿到的那张表。
    public record Cache(int epoch, ConcurrentHashMap<Holder<Biome>, Boolean> results) {
        public Cache(int epoch) {
            this(epoch, new ConcurrentHashMap<>(32));
        }
    }

    public static synchronized void onTagsUpdated() {
        tagEpoch++;
    }
}
