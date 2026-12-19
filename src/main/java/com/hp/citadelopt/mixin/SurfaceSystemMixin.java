package com.hp.citadelopt.mixin;

import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.surface.SurfaceRuleOpt;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 在 SurfaceSystem.buildSurface 中检测当前区块及 3x3 邻域是否含 Citadel 注册群系；
 * 若完全不含，则直接解包 CitadelSurfaceRuleWrapper 还原原版规则，避免地底石头强制触发 BiomeManager.getBiome。
 * （已安装 alexscavesopt 时由 CitadelOptMixinPlugin 自动禁用）
 */
@Mixin(SurfaceSystem.class)
public abstract class SurfaceSystemMixin {
    @Redirect(
            method = "buildSurface",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/levelgen/SurfaceRules$RuleSource;apply(Ljava/lang/Object;)Ljava/lang/Object;",
                    remap = false
            )
    )
    private Object citadelopt$applyOrUnwrapRule(
            SurfaceRules.RuleSource ruleSource,
            Object contextObj,
            RandomState randomState,
            BiomeManager biomeManager,
            Registry<Biome> biomeRegistry,
            boolean useLegacyRandomSource,
            WorldGenerationContext worldGenContext,
            ChunkAccess chunk,
            NoiseChunk noiseChunk,
            SurfaceRules.RuleSource origRuleSource) {
        SurfaceRules.RuleSource effective = OptConfig.surfaceRuleSkip
                ? SurfaceRuleOpt.maybeUnwrap(biomeManager, chunk, ruleSource)
                : ruleSource;
        return effective.apply((SurfaceRules.Context) contextObj);
    }
}
