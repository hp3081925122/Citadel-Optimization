package com.hp.citadelopt.mixin;

import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读取 SurfaceRules.Context 的 biome 与 lastUpdateY 字段（仅在未安装 alexscavesopt 时启用）。
 */
@Mixin(SurfaceRules.Context.class)
public interface SurfaceRulesContextAccessor {
    @Accessor("biome")
    Supplier<Holder<Biome>> citadelopt$getBiome();

    @Accessor("lastUpdateY")
    long citadelopt$getLastUpdateY();
}
