package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.animation.Animation;
import com.github.alexthe666.citadel.animation.AnimationEvent;
import com.github.alexthe666.citadel.animation.AnimationHandler;
import com.github.alexthe666.citadel.animation.IAnimatedEntity;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.event.CitadelEventGuards;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.common.MinecraftForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 当 Forge 总线上无 AnimationEvent.Start / AnimationEvent.Tick 监听器时，跳过事件对象分配与派发。
 */
@Mixin(value = AnimationHandler.class, remap = false)
public abstract class AnimationHandlerMixin {
    @Shadow
    public abstract <T extends Entity & IAnimatedEntity> void sendAnimationMessage(T entity, Animation animation);

    @Inject(method = "updateAnimations", at = @At("HEAD"), cancellable = true)
    private <T extends Entity & IAnimatedEntity> void citadelopt$fastUpdateAnimations(T entity, CallbackInfo ci) {
        if (!OptConfig.skipUnusedForgeEvents) {
            return;
        }
        Animation anim = entity.getAnimation();
        if (anim == null) {
            entity.setAnimation(IAnimatedEntity.NO_ANIMATION);
            ci.cancel();
            return;
        }
        if (anim != IAnimatedEntity.NO_ANIMATION) {
            int tick = entity.getAnimationTick();
            if (tick == 0) {
                if (CitadelEventGuards.hasAnimationStartListeners()) {
                    AnimationEvent.Start<T> event = new AnimationEvent.Start<>(entity, anim);
                    if (!MinecraftForge.EVENT_BUS.post(event)) {
                        this.sendAnimationMessage(entity, event.getAnimation());
                    }
                    anim = entity.getAnimation();
                    tick = entity.getAnimationTick();
                } else {
                    this.sendAnimationMessage(entity, anim);
                }
            }
            int duration = anim.getDuration();
            if (tick < duration) {
                tick++;
                entity.setAnimationTick(tick);
                if (CitadelEventGuards.hasAnimationTickListeners()) {
                    MinecraftForge.EVENT_BUS.post(new AnimationEvent.Tick<>(entity, anim, tick));
                }
            }
            if (entity.getAnimationTick() == entity.getAnimation().getDuration()) {
                entity.setAnimationTick(0);
                entity.setAnimation(IAnimatedEntity.NO_ANIMATION);
            }
        }
        ci.cancel();
    }
}
