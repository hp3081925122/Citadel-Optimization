package com.hp.citadelopt.mixin.client;

import com.github.alexthe666.citadel.client.render.LightningRender;
import com.hp.citadelopt.OptConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 当 LightningRender 中无活跃闪电时直接返回，跳过 RenderType.lightning() 缓冲查询与时间戳分配。
 */
@Mixin(value = LightningRender.class, remap = false)
public abstract class LightningRenderMixin {
    @Shadow
    @Final
    private Map<Object, ?> boltOwners;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void citadelopt$skipEmptyLightning(float partialTicks, PoseStack poseStack,
                                               MultiBufferSource bufferIn, CallbackInfo ci) {
        if (OptConfig.fastPostEffects && this.boltOwners.isEmpty()) {
            ci.cancel();
        }
    }
}
