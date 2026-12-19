package com.hp.citadelopt.mixin.client;

import com.github.alexthe666.citadel.client.model.AdvancedModelBox;
import com.github.alexthe666.citadel.client.model.TabulaModelRenderUtils;
import com.github.alexthe666.citadel.client.model.basic.BasicModelPart;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.client.ModelRenderFast;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import it.unimi.dsi.fastutil.objects.ObjectList;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * 优化 AdvancedModelBox 渲染热路径（采用 @Overwrite 彻底消除递归渲染时的每骨骼 CallbackInfo 分配）：
 * 1. 消除每骨骼 Quaternionf、每面 Vector3f、每顶点 Vector4f、每节点 ObjectListIterator 与 CallbackInfo 分配；
 * 2. scale == 1 时跳过冗余正/反向 poseStack.scale()；无子节点时跳过反向缩放；
 * 3. 保留完整 cubeList / childModels 与子类覆写 translateAndRotate 的兼容语义。
 */
@Mixin(value = AdvancedModelBox.class, remap = false)
public abstract class AdvancedModelBoxMixin extends BasicModelPart {
    @Shadow
    public float scaleX;

    @Shadow
    public float scaleY;

    @Shadow
    public float scaleZ;

    @Shadow
    public boolean scaleChildren;

    @Shadow
    public ObjectList<TabulaModelRenderUtils.ModelBox> cubeList;

    @Shadow
    public ObjectList<BasicModelPart> childModels;

    protected AdvancedModelBoxMixin() {
        super(0, 0, 0, 0);
    }

    @Shadow
    private void doRender(PoseStack.Pose pose, VertexConsumer vertexConsumer,
                          int packedLight, int packedOverlay,
                          float red, float green, float blue, float alpha) {
    }

    /**
     * @author citadelopt
     * @reason 消除每骨骼 Quaternionf 分配与 scale=1 冗余矩阵乘，并避免递归调用中的 CallbackInfo 分配
     */
    @Overwrite
    public void translateAndRotate(PoseStack matrixStackIn) {
        if (OptConfig.fastModelRender) {
            ModelRenderFast.translateRotateScale(
                    matrixStackIn,
                    this.rotationPointX, this.rotationPointY, this.rotationPointZ,
                    this.rotateAngleX, this.rotateAngleY, this.rotateAngleZ,
                    this.scaleX, this.scaleY, this.scaleZ, true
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
        matrixStackIn.scale(this.scaleX, this.scaleY, this.scaleZ);
    }

    /**
     * @author citadelopt
     * @reason 零分配索引循环渲染打包顶点并消除每骨骼 CallbackInfo 与迭代器开销
     */
    @Overwrite
    public void render(PoseStack poseStack, VertexConsumer vertexConsumer,
                       int packedLight, int packedOverlay,
                       float red, float green, float blue, float alpha) {
        if (!OptConfig.fastModelRender) {
            this.citadelopt$vanillaRender(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
            return;
        }
        int cubeCount = this.cubeList.size();
        int childCount = this.childModels.size();
        if (this.showModel && (cubeCount != 0 || childCount != 0)) {
            poseStack.pushPose();
            // 非子类直接内联静态变换，子类（如 HideableModelBoxWithChildren）仍走虚分派保持 100% 兼容
            if (((Object) this).getClass() == AdvancedModelBox.class) {
                ModelRenderFast.translateRotateScale(
                        poseStack,
                        this.rotationPointX, this.rotationPointY, this.rotationPointZ,
                        this.rotateAngleX, this.rotateAngleY, this.rotateAngleZ,
                        this.scaleX, this.scaleY, this.scaleZ, true
                );
            } else {
                this.translateAndRotate(poseStack);
            }
            if (cubeCount != 0) {
                PoseStack.Pose pose = poseStack.last();
                Matrix4f mat = pose.pose();
                Matrix3f norm = pose.normal();
                for (int i = 0; i < cubeCount; i++) {
                    ModelRenderFast.Geometry packed = ((ModelRenderFast.PackedModelBox) (Object) this.cubeList.get(i)).citadelopt$packedQuads();
                    ModelRenderFast.emitPackedBox(packed, mat, norm, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
                }
            }
            if (childCount != 0) {
                if (!this.scaleChildren && (this.scaleX != 1.0f || this.scaleY != 1.0f || this.scaleZ != 1.0f)) {
                    poseStack.scale(
                            1.0f / Math.max(this.scaleX, 1.0E-4f),
                            1.0f / Math.max(this.scaleY, 1.0E-4f),
                            1.0f / Math.max(this.scaleZ, 1.0E-4f)
                    );
                }
                for (int i = 0; i < childCount; i++) {
                    this.childModels.get(i).render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
                }
            }
            poseStack.popPose();
        }
    }

    @Unique
    private void citadelopt$vanillaRender(PoseStack poseStack, VertexConsumer vertexConsumer,
                                          int packedLight, int packedOverlay,
                                          float red, float green, float blue, float alpha) {
        if (!(!this.showModel || this.cubeList.isEmpty() && this.childModels.isEmpty())) {
            poseStack.pushPose();
            this.translateAndRotate(poseStack);
            this.doRender(poseStack.last(), vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
            ObjectListIterator<BasicModelPart> it = this.childModels.iterator();
            if (!this.scaleChildren) {
                poseStack.scale(1.0f / Math.max(this.scaleX, 1.0E-4f), 1.0f / Math.max(this.scaleY, 1.0E-4f), 1.0f / Math.max(this.scaleZ, 1.0E-4f));
            }
            while (it.hasNext()) {
                it.next().render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
            }
            poseStack.popPose();
        }
    }
}
