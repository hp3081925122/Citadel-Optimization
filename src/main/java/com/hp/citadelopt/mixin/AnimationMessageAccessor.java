package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.server.message.AnimationMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读取 AnimationMessage 的私有 entityID 字段。
 */
@Mixin(value = AnimationMessage.class, remap = false)
public interface AnimationMessageAccessor {
    @Accessor("entityID")
    int citadelopt$getEntityId();
}
