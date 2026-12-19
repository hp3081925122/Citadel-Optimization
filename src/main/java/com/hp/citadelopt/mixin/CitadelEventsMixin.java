package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.server.CitadelEvents;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 锚点 Mixin：配合 CitadelOptMixinPlugin.postApply 安全移除 CitadelEvents 空体 onEntityUpdateDebug 的 @SubscribeEvent。
 */
@Mixin(value = CitadelEvents.class, remap = false)
public abstract class CitadelEventsMixin {
}
