package com.hp.citadelopt.mixin.client;

import com.github.alexthe666.citadel.client.model.AdvancedModelBox;
import com.github.alexthe666.citadel.client.model.TabulaModel;
import com.github.alexthe666.citadel.client.model.basic.BasicModelPart;
import com.google.common.collect.ImmutableList;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.client.TabulaParts;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TabulaModel.class, remap = false)
public abstract class TabulaModelMixin {
    @Shadow
    protected List<AdvancedModelBox> rootBoxes;

    @Shadow
    protected Map<String, AdvancedModelBox> cubes;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void citadelopt$trackParts(CallbackInfo ci) {
        // 不替换第三方自定义集合。重载开启缓存时也能追踪之前发生的修改。
        if (this.rootBoxes.getClass() == ArrayList.class) {
            this.rootBoxes = new TabulaParts.Roots(this.rootBoxes);
        }
        if (this.cubes.getClass() == HashMap.class) {
            this.cubes = new TabulaParts.Cubes(this.cubes);
        }
    }

    /**
     * @author citadelopt
     * @reason 根部件变更时才重建不可变快照。
     */
    @Overwrite
    public Iterable<BasicModelPart> parts() {
        if (OptConfig.cacheTabulaParts && this.rootBoxes instanceof TabulaParts.Roots roots) {
            return roots.snapshot();
        }
        return ImmutableList.copyOf(this.rootBoxes);
    }

    /**
     * @author citadelopt
     * @reason 支持同名部件替换以及通过集合视图进行的修改。
     */
    @Overwrite
    public Iterable<AdvancedModelBox> getAllParts() {
        if (OptConfig.cacheTabulaParts && this.cubes instanceof TabulaParts.Cubes tracked) {
            return tracked.snapshot();
        }
        return ImmutableList.copyOf(this.cubes.values());
    }
}
