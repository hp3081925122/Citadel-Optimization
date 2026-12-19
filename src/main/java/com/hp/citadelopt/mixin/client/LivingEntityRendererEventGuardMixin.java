package com.hp.citadelopt.mixin.client;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 锚点 Mixin（优先级 2000，排在 Citadel 之后）：
 * 配合 CitadelOptMixinPlugin.postApply 为 Citadel 注入到 LivingEntityRenderer 的四个事件处理器添加无监听器守卫。
 */
@Mixin(value = LivingEntityRenderer.class, priority = 2000)
public abstract class LivingEntityRendererEventGuardMixin {
}
