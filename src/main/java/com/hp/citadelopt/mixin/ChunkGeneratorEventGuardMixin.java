package com.hp.citadelopt.mixin;

import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 锚点 Mixin（优先级 2000，排在 Citadel 之后）：
 * 配合 CitadelOptMixinPlugin.postApply 为 Citadel 注入的 citadel_getMobsAt 添加无监听器快路径守卫。
 */
@Mixin(value = ChunkGenerator.class, priority = 2000)
public abstract class ChunkGeneratorEventGuardMixin {
}
