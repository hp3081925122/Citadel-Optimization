package com.hp.citadelopt.mixin.client;

import com.github.alexthe666.citadel.client.shader.PostEffectRegistry;
import com.hp.citadelopt.OptConfig;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 追踪当前帧是否存在已启用的 Citadel 后处理效果；
 * 空闲帧直接 O(1) 返回，消除 blitEffects 每帧无意义的 OpenGL Blend/Depth 状态切换与遍历。
 */
@Mixin(value = PostEffectRegistry.class, remap = false)
public abstract class PostEffectRegistryMixin {
    @Shadow
    @Final
    private static Map<ResourceLocation, ?> postEffects;

    @Unique
    private static boolean citadelopt$anyEnabled;

    @Inject(method = "clear", at = @At("TAIL"))
    private static void citadelopt$resetOnClear(CallbackInfo ci) {
        citadelopt$anyEnabled = false;
    }

    @Inject(method = "renderEffectForNextTick", at = @At("TAIL"))
    private static void citadelopt$markEnabled(ResourceLocation resourceLocation, CallbackInfo ci) {
        if (postEffects.containsKey(resourceLocation)) {
            citadelopt$anyEnabled = true;
        }
    }

    @Inject(method = "clearAndBindWrite", at = @At("HEAD"), cancellable = true)
    private static void citadelopt$skipIdleClear(RenderTarget mainTarget, CallbackInfo ci) {
        if (OptConfig.fastPostEffects && !citadelopt$anyEnabled) {
            ci.cancel();
        }
    }

    @Inject(method = "processEffects", at = @At("HEAD"), cancellable = true)
    private static void citadelopt$skipIdleProcess(RenderTarget mainTarget, float f, CallbackInfo ci) {
        if (OptConfig.fastPostEffects && !citadelopt$anyEnabled) {
            ci.cancel();
        }
    }

    @Inject(method = "blitEffects", at = @At("HEAD"), cancellable = true)
    private static void citadelopt$skipIdleBlit(CallbackInfo ci) {
        if (OptConfig.fastPostEffects && !citadelopt$anyEnabled) {
            ci.cancel();
        }
    }

    @Inject(method = "blitEffects", at = @At("TAIL"))
    private static void citadelopt$resetAfterBlit(CallbackInfo ci) {
        citadelopt$anyEnabled = false;
    }
}
