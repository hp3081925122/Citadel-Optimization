package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.server.message.PropertiesMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读取 PropertiesMessage 的私有 entityID 字段。
 */
@Mixin(value = PropertiesMessage.class, remap = false)
public interface PropertiesMessageAccessor {
    @Accessor("entityID")
    int citadelopt$getEntityId();
}
