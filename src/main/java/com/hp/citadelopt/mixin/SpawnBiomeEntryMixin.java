package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.Citadel;
import com.github.alexthe666.citadel.config.biome.BiomeEntryType;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.biome.SpawnBiomeEntryInvoker;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 预解析 SpawnBiomeEntry 的 TagKey / ResourceLocation，彻底消除每次判定时的 Stream 分配与 toString() 开销。
 */
@Mixin(targets = "com.github.alexthe666.citadel.config.biome.SpawnBiomeData$SpawnBiomeEntry", remap = false)
public abstract class SpawnBiomeEntryMixin implements SpawnBiomeEntryInvoker {
    @Shadow
    BiomeEntryType type;

    @Shadow
    boolean negate;

    @Shadow
    String value;

    @Shadow
    public abstract boolean matches(Holder<Biome> biomeHolder, ResourceLocation registryName);

    @Unique
    private volatile boolean citadelopt$parsed;

    @Unique
    private TagKey<Biome> citadelopt$tagKey;

    @Unique
    private ResourceLocation citadelopt$rl;

    @Override
    public boolean citadelopt$matches(Holder<Biome> biomeHolder, ResourceLocation registryName) {
        return this.matches(biomeHolder, registryName);
    }

    @Inject(method = "matches", at = @At("HEAD"), cancellable = true)
    private void citadelopt$fastMatches(Holder<Biome> biomeHolder, ResourceLocation registryName,
                                        CallbackInfoReturnable<Boolean> cir) {
        if (!OptConfig.fastSpawnBiomeData) {
            return;
        }
        if (this.type.isDepreciated()) {
            Citadel.LOGGER.warn("biome config: BIOME_DICT and BIOME_CATEGORY are no longer valid in 1.19+. Please use BIOME_TAG instead.");
            cir.setReturnValue(false);
            return;
        }
        if (!this.citadelopt$parsed) {
            ResourceLocation parsedRl = this.value != null ? ResourceLocation.tryParse(this.value) : null;
            // 原规则比较完整字符串，不为省略命名空间的输入补 minecraft。
            if (parsedRl != null && !parsedRl.toString().equals(this.value)) {
                parsedRl = null;
            }
            this.citadelopt$rl = parsedRl;
            if (parsedRl != null && this.type == BiomeEntryType.BIOME_TAG) {
                this.citadelopt$tagKey = TagKey.create(Registries.BIOME, parsedRl);
            }
            this.citadelopt$parsed = true;
        }
        boolean hit;
        if (this.type == BiomeEntryType.BIOME_TAG) {
            TagKey<Biome> tag = this.citadelopt$tagKey;
            hit = tag != null && biomeHolder != null && biomeHolder.is(tag);
        } else {
            ResourceLocation rl = this.citadelopt$rl;
            hit = rl != null && rl.equals(registryName);
        }
        cir.setReturnValue(hit != this.negate);
    }
}
