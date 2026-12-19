package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.server.generation.CitadelSurfaceRuleWrapper;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.surface.SurfaceRuleOpt;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 缓存编译后的 Citadel 群系地表规则并在候选区块内使用 O(1) 群系派发（已安装 alexscavesopt 时自动禁用）。
 */
@Mixin(value = CitadelSurfaceRuleWrapper.class, remap = false)
public abstract class CitadelSurfaceRuleWrapperMixin implements SurfaceRuleOpt.WrapperCache {
    @Shadow
    @Final
    private SurfaceRules.RuleSource vanillaRules;

    @Shadow
    @Final
    private SurfaceRules.RuleSource citadelRules;

    @Unique
    private volatile boolean citadelopt$compiledInit;

    @Unique
    private volatile SurfaceRuleOpt.CompiledBiomeRules citadelopt$compiled;

    @Nullable
    @Override
    public SurfaceRuleOpt.CompiledBiomeRules citadelopt$getCompiled() {
        if (!this.citadelopt$compiledInit) {
            this.citadelopt$compiled = SurfaceRuleOpt.tryCompile(this.citadelRules);
            this.citadelopt$compiledInit = true;
        }
        return this.citadelopt$compiled;
    }

    @Inject(method = "apply(Lnet/minecraft/world/level/levelgen/SurfaceRules$Context;)Lnet/minecraft/world/level/levelgen/SurfaceRules$SurfaceRule;", at = @At("HEAD"), cancellable = true)
    private void citadelopt$fastApply(SurfaceRules.Context context, CallbackInfoReturnable<SurfaceRules.SurfaceRule> cir) {
        if (!OptConfig.surfaceRuleSkip || this.vanillaRules == null || this.citadelRules == null) {
            return;
        }
        SurfaceRuleOpt.CompiledBiomeRules compiled = this.citadelopt$getCompiled();
        if (compiled != null) {
            cir.setReturnValue(compiled.apply(context, this.vanillaRules.apply(context)));
        }
    }
}
