package com.hp.citadelopt.mixin.client;

import com.github.alexthe666.citadel.animation.Animation;
import com.github.alexthe666.citadel.animation.IAnimatedEntity;
import com.github.alexthe666.citadel.client.model.AdvancedModelBox;
import com.github.alexthe666.citadel.client.model.ModelAnimator;
import com.github.alexthe666.citadel.client.model.container.Transform;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.client.FastKeyframeBuffer;
import java.util.HashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * 优化 Citadel ModelAnimator（采用 @Overwrite 彻底消除高频调用的 CallbackInfo 分配）：
 * 1. 使用扁平数组双缓冲 FastKeyframeBuffer，彻底消除 HashMap$Node、Transform 与迭代器分配；
 * 2. 关键帧切换直接交换双缓冲引用；
 * 3. 跳过已超过当前 animationTick 的后续死关键帧；
 * 4. 关闭 fastModelAnimator 配置时完整回退原版逻辑。
 */
@Mixin(value = ModelAnimator.class, remap = false)
public abstract class ModelAnimatorMixin {
    @Shadow
    private int tempTick;

    @Shadow
    private int prevTempTick;

    @Shadow
    private boolean correctAnimation;

    @Shadow
    private IAnimatedEntity entity;

    @Shadow
    @Final
    private HashMap<AdvancedModelBox, Transform> transformMap;

    @Shadow
    @Final
    private HashMap<AdvancedModelBox, Transform> prevTransformMap;

    @Unique
    private FastKeyframeBuffer citadelopt$currBuf = new FastKeyframeBuffer();

    @Unique
    private FastKeyframeBuffer citadelopt$prevBuf = new FastKeyframeBuffer();

    @Unique
    private boolean citadelopt$skipRemaining;

    /**
     * @author citadelopt
     * @reason 消除每帧 update 的 CallbackInfo 与 HashMap 清理开销
     */
    @Overwrite
    public void update(IAnimatedEntity entity) {
        this.prevTempTick = 0;
        this.tempTick = 0;
        this.correctAnimation = false;
        this.citadelopt$skipRemaining = false;
        this.entity = entity;
        if (OptConfig.fastModelAnimator) {
            this.citadelopt$currBuf.clear();
            this.citadelopt$prevBuf.clear();
        } else {
            this.transformMap.clear();
            this.prevTransformMap.clear();
        }
    }

    /**
     * @author citadelopt
     * @reason 重置死关键帧跳过标志并避免 CallbackInfoReturnable 分配
     */
    @Overwrite
    public boolean setAnimation(Animation animation) {
        this.prevTempTick = 0;
        this.tempTick = 0;
        this.citadelopt$skipRemaining = false;
        this.correctAnimation = this.entity.getAnimation() == animation;
        return this.correctAnimation;
    }

    /**
     * @author citadelopt
     * @reason 跳过已超出 animationTick 的后续死关键帧并消除 CallbackInfo 分配
     */
    @Overwrite
    public void startKeyframe(int duration) {
        if (!this.correctAnimation) {
            return;
        }
        this.prevTempTick = this.tempTick;
        this.tempTick += duration;
        if (OptConfig.fastModelAnimator) {
            if (duration < 0) {
                this.citadelopt$skipRemaining = false;
            } else if (this.entity != null && this.entity.getAnimationTick() < this.prevTempTick) {
                this.citadelopt$skipRemaining = true;
            }
        }
    }

    /**
     * @author citadelopt
     * @reason 使用零分配扁平关键帧缓冲记录旋转
     */
    @Overwrite
    public void rotate(AdvancedModelBox box, float x, float y, float z) {
        if (!this.correctAnimation) {
            return;
        }
        if (OptConfig.fastModelAnimator) {
            if (!this.citadelopt$skipRemaining) {
                this.citadelopt$currBuf.addRotation(box, x, y, z);
            }
            return;
        }
        this.transformMap.computeIfAbsent(box, b -> new Transform()).addRotation(x, y, z);
    }

    /**
     * @author citadelopt
     * @reason 使用零分配扁平关键帧缓冲记录位移
     */
    @Overwrite
    public void move(AdvancedModelBox box, float x, float y, float z) {
        if (!this.correctAnimation) {
            return;
        }
        if (OptConfig.fastModelAnimator) {
            if (!this.citadelopt$skipRemaining) {
                this.citadelopt$currBuf.addOffset(box, x, y, z);
            }
            return;
        }
        this.transformMap.computeIfAbsent(box, b -> new Transform()).addOffset(x, y, z);
    }

    /**
     * @author citadelopt
     * @reason 零分配双缓冲交换与连续数组插值计算
     */
    @Overwrite
    private void endKeyframe(boolean stationary) {
        if (!this.correctAnimation) {
            return;
        }
        if (OptConfig.fastModelAnimator) {
            if (this.citadelopt$skipRemaining) {
                return;
            }
            int animationTick = this.entity.getAnimationTick();
            if (animationTick >= this.prevTempTick && animationTick < this.tempTick) {
                if (stationary) {
                    this.citadelopt$prevBuf.applyStationary();
                } else {
                    Minecraft mc = Minecraft.getInstance();
                    float frameTime = mc.isPaused() ? 0.0f : mc.getFrameTime();
                    float tick = ((float) (animationTick - this.prevTempTick) + frameTime) / (float) (this.tempTick - this.prevTempTick);
                    float inc = Mth.sin((float) ((double) tick * Math.PI / 2.0));
                    float dec = 1.0f - inc;
                    this.citadelopt$prevBuf.applyScaled(dec);
                    this.citadelopt$currBuf.applyScaled(inc);
                }
            }
            if (!stationary) {
                this.citadelopt$prevBuf.clear();
                FastKeyframeBuffer tmp = this.citadelopt$prevBuf;
                this.citadelopt$prevBuf = this.citadelopt$currBuf;
                this.citadelopt$currBuf = tmp;
            }
            return;
        }
        int animationTick = this.entity.getAnimationTick();
        if (animationTick >= this.prevTempTick && animationTick < this.tempTick) {
            if (stationary) {
                for (AdvancedModelBox box : this.prevTransformMap.keySet()) {
                    Transform transform = this.prevTransformMap.get(box);
                    box.rotateAngleX += transform.getRotationX();
                    box.rotateAngleY += transform.getRotationY();
                    box.rotateAngleZ += transform.getRotationZ();
                    box.rotationPointX += transform.getOffsetX();
                    box.rotationPointY += transform.getOffsetY();
                    box.rotationPointZ += transform.getOffsetZ();
                }
            } else {
                Minecraft mc = Minecraft.getInstance();
                float frameTime = mc.isPaused() ? 0.0f : mc.getFrameTime();
                float tick = ((float) (animationTick - this.prevTempTick) + frameTime) / (float) (this.tempTick - this.prevTempTick);
                float inc = Mth.sin((float) ((double) tick * Math.PI / 2.0));
                float dec = 1.0f - inc;
                for (AdvancedModelBox box : this.prevTransformMap.keySet()) {
                    Transform transform = this.prevTransformMap.get(box);
                    box.rotateAngleX += dec * transform.getRotationX();
                    box.rotateAngleY += dec * transform.getRotationY();
                    box.rotateAngleZ += dec * transform.getRotationZ();
                    box.rotationPointX += dec * transform.getOffsetX();
                    box.rotationPointY += dec * transform.getOffsetY();
                    box.rotationPointZ += dec * transform.getOffsetZ();
                }
                for (AdvancedModelBox box : this.transformMap.keySet()) {
                    Transform transform = this.transformMap.get(box);
                    box.rotateAngleX += inc * transform.getRotationX();
                    box.rotateAngleY += inc * transform.getRotationY();
                    box.rotateAngleZ += inc * transform.getRotationZ();
                    box.rotationPointX += inc * transform.getOffsetX();
                    box.rotationPointY += inc * transform.getOffsetY();
                    box.rotationPointZ += inc * transform.getOffsetZ();
                }
            }
        }
        if (!stationary) {
            this.prevTransformMap.clear();
            this.prevTransformMap.putAll(this.transformMap);
            this.transformMap.clear();
        }
    }
}
