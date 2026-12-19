package com.hp.citadelopt.mixin;

import net.minecraft.world.level.biome.BiomeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读取 BiomeManager 的 noiseBiomeSource 字段以检查 3x3 邻域区块群系调色板（仅在未安装 alexscavesopt 时启用）。
 */
@Mixin(BiomeManager.class)
public interface BiomeManagerAccessor {
    @Accessor("noiseBiomeSource")
    BiomeManager.NoiseBiomeSource citadelopt$getNoiseBiomeSource();
}
