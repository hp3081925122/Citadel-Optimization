package com.hp.citadelopt.mixin.client;

import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 直接访问两套顶点的实时坐标和纹理，不为每个顶点分配临时向量。 */
@Mixin(targets = {
        "com.github.alexthe666.citadel.client.model.basic.BasicModelPart$PositionTextureVertex",
        "com.github.alexthe666.citadel.client.model.TabulaModelRenderUtils$PositionTextureVertex"
}, remap = false)
public interface ModelVertexAccessor {
    @Accessor("position")
    Vector3f citadelopt$getPosition();

    @Accessor("textureU")
    float citadelopt$getU();

    @Accessor("textureV")
    float citadelopt$getV();
}
