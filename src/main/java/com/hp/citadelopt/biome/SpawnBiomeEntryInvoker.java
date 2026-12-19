package com.hp.citadelopt.biome;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;

/**
 * 供 SpawnBiomeDataMixin 调用 package-private 内部类 SpawnBiomeEntry.matches 的鸭子接口。
 */
public interface SpawnBiomeEntryInvoker {
    boolean citadelopt$matches(Holder<Biome> biomeHolder, ResourceLocation registryName);
}
