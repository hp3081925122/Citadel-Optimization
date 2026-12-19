package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.pathjobs.AbstractPathJob;
import java.lang.ref.WeakReference;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读取 AbstractPathJob 的受保护 entity 弱引用字段，用于按实体冷却记录。
 */
@Mixin(value = AbstractPathJob.class, remap = false)
public interface AbstractPathJobAccessor {
    @Accessor("entity")
    WeakReference<LivingEntity> citadelopt$getEntityRef();
}
