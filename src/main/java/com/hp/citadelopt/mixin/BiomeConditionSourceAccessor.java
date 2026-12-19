package com.hp.citadelopt.mixin;

import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读取 SurfaceRules$BiomeConditionSource 的 biomes 字段（仅在未安装 alexscavesopt 时启用）。
 */
@Mixin(targets = "net.minecraft.world.level.levelgen.SurfaceRules$BiomeConditionSource")
public interface BiomeConditionSourceAccessor {
    @Accessor("biomes")
    List<ResourceKey<Biome>> citadelopt$getBiomes();
}
