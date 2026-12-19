package com.hp.citadelopt.mixin.client;

import com.github.alexthe666.citadel.client.model.TabulaModelRenderUtils;
import com.hp.citadelopt.client.ModelRenderFast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** 仅在首次使用时建立模型盒的面与顶点引用。 */
@Mixin(value = TabulaModelRenderUtils.ModelBox.class, remap = false)
public abstract class TabulaBoxMixin implements ModelRenderFast.PackedModelBox {
    @Unique
    private ModelRenderFast.Geometry citadelopt$packed;

    @Override
    public ModelRenderFast.Geometry citadelopt$packedQuads() {
        ModelRenderFast.Geometry data = this.citadelopt$packed;
        if (data == null) {
            data = ModelRenderFast.packTabulaBox(this);
            this.citadelopt$packed = data;
        }
        return data;
    }
}
