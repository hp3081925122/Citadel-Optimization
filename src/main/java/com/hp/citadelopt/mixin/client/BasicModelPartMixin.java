package com.hp.citadelopt.mixin.client;

import com.github.alexthe666.citadel.client.model.basic.BasicModelPart;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.client.ModelRenderFast;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import it.unimi.dsi.fastutil.objects.ObjectList;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 消除 BasicModelPart 渲染热循环中的 Quaternionf、Vector3f、Vector4f、迭代器与 CallbackInfo 分配。
 */
@Mixin(value = BasicModelPart.class, remap = false)
public abstract class BasicModelPartMixin {
    @Shadow
    public float rotationPointX;

    @Shadow
    public float rotationPointY;

    @Shadow
    public float rotationPointZ;

    @Shadow
    public float rotateAngleX;

    @Shadow
    public float rotateAngleY;

    @Shadow
    public float rotateAngleZ;

    @Shadow
    public boolean showModel;

    @Shadow
    @Final
    private ObjectList<BasicModelPart.ModelBox> cubeList;

    @Shadow
    @Final
    private ObjectList<BasicModelPart> childModels;

    @Shadow
    private void doRender(PoseStack.Pose matrixEntryIn, VertexConsumer bufferIn,
                          int packedLightIn, int packedOverlayIn,
                          float red, float green, float blue, float alpha) {
    }

    /**
     * @author citadelopt
     * @reason 消除每骨骼 Quaternionf 分配与 CallbackInfo 开销
     */
    @Overwrite
    public void translateRotate(PoseStack matrixStackIn) {
        if (OptConfig.fastModelRender) {
            ModelRenderFast.translateRotateScale(
                    matrixStackIn,
                    this.rotationPointX, this.rotationPointY, this.rotationPointZ,
                    this.rotateAngleX, this.rotateAngleY, this.rotateAngleZ,
                    1.0f, 1.0f, 1.0f, false
            );
            return;
        }
        matrixStackIn.translate(this.rotationPointX / 16.0f, this.rotationPointY / 16.0f, this.rotationPointZ / 16.0f);
        if (this.rotateAngleZ != 0.0f) {
            matrixStackIn.mulPose(Axis.ZP.rotation(this.rotateAngleZ));
        }
        if (this.rotateAngleY != 0.0f) {
            matrixStackIn.mulPose(Axis.YP.rotation(this.rotateAngleY));
        }
        if (this.rotateAngleX != 0.0f) {
            matrixStackIn.mulPose(Axis.XP.rotation(this.rotateAngleX));
        }
    }

    /**
     * @author citadelopt
     * @reason 零分配渲染打包顶点并消除每骨骼 CallbackInfo 与迭代器开销
     */
    @Overwrite
    public void render(PoseStack matrixStackIn, VertexConsumer bufferIn,
                       int packedLightIn, int packedOverlayIn,
                       float red, float green, float blue, float alpha) {
        if (!OptConfig.fastModelRender) {
            if (!(!this.showModel || this.cubeList.isEmpty() && this.childModels.isEmpty())) {
                matrixStackIn.pushPose();
                this.translateRotate(matrixStackIn);
                this.doRender(matrixStackIn.last(), bufferIn, packedLightIn, packedOverlayIn, red, green, blue, alpha);
                for (BasicModelPart child : this.childModels) {
                    child.render(matrixStackIn, bufferIn, packedLightIn, packedOverlayIn, red, green, blue, alpha);
                }
                matrixStackIn.popPose();
            }
            return;
        }
        int cubeCount = this.cubeList.size();
        int childCount = this.childModels.size();
        if (this.showModel && (cubeCount != 0 || childCount != 0)) {
            matrixStackIn.pushPose();
            if (((Object) this).getClass() == BasicModelPart.class) {
                ModelRenderFast.translateRotateScale(
                        matrixStackIn,
                        this.rotationPointX, this.rotationPointY, this.rotationPointZ,
                        this.rotateAngleX, this.rotateAngleY, this.rotateAngleZ,
                        1.0f, 1.0f, 1.0f, false
                );
            } else {
                this.translateRotate(matrixStackIn);
            }
            if (cubeCount != 0) {
                PoseStack.Pose pose = matrixStackIn.last();
                Matrix4f mat = pose.pose();
                Matrix3f norm = pose.normal();
                for (int i = 0; i < cubeCount; i++) {
                    ModelRenderFast.Geometry packed = ((ModelRenderFast.PackedModelBox) (Object) this.cubeList.get(i)).citadelopt$packedQuads();
                    ModelRenderFast.emitPackedBox(packed, mat, norm, bufferIn, packedLightIn, packedOverlayIn, red, green, blue, alpha);
                }
            }
            for (int i = 0; i < childCount; i++) {
                this.childModels.get(i).render(matrixStackIn, bufferIn, packedLightIn, packedOverlayIn, red, green, blue, alpha);
            }
            matrixStackIn.popPose();
        }
    }
}
