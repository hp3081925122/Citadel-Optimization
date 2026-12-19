package com.hp.citadelopt.mixin;

import com.hp.citadelopt.OptConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在 Citadel 写入 CitadelData NBT 后（高优先级 1500 确保排在 Citadel 之后），
 * 若 CitadelData 为空复合标签则将其移除，避免全服所有生物存档都携带无意义的空 CitadelData:{}。
 */
@Mixin(value = LivingEntity.class, priority = 1500)
public abstract class LivingEntityNbtMixin {
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void citadelopt$stripEmptyCitadelData(CompoundTag tag, CallbackInfo ci) {
        if (!OptConfig.skipEmptyEntityNbt) {
            return;
        }
        if (tag.contains("CitadelData", Tag.TAG_COMPOUND) && tag.getCompound("CitadelData").isEmpty()) {
            tag.remove("CitadelData");
        }
    }
}
