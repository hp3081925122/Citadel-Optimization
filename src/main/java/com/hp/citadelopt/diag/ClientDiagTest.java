package com.hp.citadelopt.diag;

import com.github.alexthe666.citadel.ClientProxy;
import com.github.alexthe666.citadel.animation.Animation;
import com.github.alexthe666.citadel.animation.IAnimatedEntity;
import com.github.alexthe666.citadel.client.model.AdvancedEntityModel;
import com.github.alexthe666.citadel.client.model.AdvancedModelBox;
import com.github.alexthe666.citadel.client.model.ModelAnimator;
import com.github.alexthe666.citadel.client.model.TabulaModel;
import com.github.alexthe666.citadel.client.model.basic.BasicEntityModel;
import com.github.alexthe666.citadel.client.model.basic.BasicModelPart;
import com.google.common.collect.ImmutableList;
import com.hp.citadelopt.OptConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 开发期客户端模型与动画正确性+性能基准验证（正式 jar 会排除整个 diag 包）。
 * 通过 -Dcitadelopt.clientdiag=true 触发，在 FMLLoadCompleteEvent 中对
 * AdvancedModelBox / BasicModelPart / ModelAnimator 做原版与优化路径的逐顶点数值比对与分配基准测试。
 */
@OnlyIn(Dist.CLIENT)
public final class ClientDiagTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("citadelopt-clientdiag");

    private ClientDiagTest() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener((FMLLoadCompleteEvent event) -> event.enqueueWork(ClientDiagTest::runAll));
    }

    private static void runAll() {
        try {
            testAdvancedModelBox();
            testBasicModelPart();
            testModelAnimator();
            testTabulaModel();
            LOGGER.info("[CLIENTDIAG] ALL_TESTS_DONE");
            if (Boolean.getBoolean("citadelopt.clientdiag.exit")) {
                Runtime.getRuntime().halt(0);
            }
        } catch (Throwable t) {
            LOGGER.error("[CLIENTDIAG] FAILED", t);
            if (Boolean.getBoolean("citadelopt.clientdiag.exit")) {
                Runtime.getRuntime().halt(1);
            }
        }
    }

    private static void testAdvancedModelBox() {
        DummyAdvModel model = new DummyAdvModel();
        AdvancedModelBox root = new AdvancedModelBox(model, "root");
        root.setPos(2.5f, -4.0f, 1.25f);
        root.addBox(-4.0f, -2.0f, -3.0f, 8.0f, 6.0f, 6.0f, 0.25f, false);
        root.rotateAngleX = 0.37f;
        root.rotateAngleY = -0.61f;
        root.rotateAngleZ = 0.23f;
        root.setScale(1.25f, 0.9f, 1.1f);
        root.setShouldScaleChildren(false);

        // 构造多层子节点，模拟龙/巨兽复杂骨骼树（含镜像与默认 scale=1）
        for (int i = 0; i < 6; i++) {
            AdvancedModelBox limb = new AdvancedModelBox(model, "limb_" + i);
            limb.setPos(i * 1.5f - 3.0f, 2.0f, -1.0f);
            limb.mirror = (i % 2 == 1);
            limb.addBox(-2.0f, 0.0f, -2.0f, 4.0f, 8.0f, 4.0f, 0.0f, limb.mirror);
            limb.rotateAngleX = 0.15f * i;
            limb.rotateAngleY = -0.2f * i;
            limb.rotateAngleZ = 0.08f * i;
            AdvancedModelBox tip = new AdvancedModelBox(model, "tip_" + i);
            tip.setPos(0.0f, 8.0f, 0.0f);
            tip.addBox(-1.5f, 0.0f, -1.5f, 3.0f, 5.0f, 3.0f);
            tip.rotateAngleX = -0.4f;
            limb.addChild(tip);
            root.addChild(limb);
        }

        RecordingVertexConsumer baseVc = new RecordingVertexConsumer(4096);
        RecordingVertexConsumer optVc = new RecordingVertexConsumer(4096);
        boolean saved = OptConfig.fastModelRender;
        try {
            PoseStack pose = new PoseStack();
            pose.translate(1.2, -0.5, 0.8);

            OptConfig.fastModelRender = false;
            root.render(pose, baseVc, 0xF000F0, 655360, 0.9f, 0.8f, 0.7f, 0.95f);

            OptConfig.fastModelRender = true;
            root.render(pose, optVc, 0xF000F0, 655360, 0.9f, 0.8f, 0.7f, 0.95f);

            float maxDiff = baseVc.maxDiff(optVc);
            LOGGER.info("[CLIENTDIAG] AdvancedModelBox equivalence: baseVerts={} optVerts={} maxFloatDiff={}",
                    baseVc.vertCount, optVc.vertCount, String.format("%.8f", maxDiff));

            // 性能与分配基准（先交替充分预热两条分支，防止 C2 单分支去优化偏差；再用多态 VertexConsumer 模拟真实渲染管线）
            int iters = 15_000;
            VertexConsumer[] sinks = new VertexConsumer[]{new NoopVertexConsumer(), new NoopVertexConsumer2()};
            ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
            long tid = Thread.currentThread().getId();

            for (int i = 0; i < 6000; i++) {
                OptConfig.fastModelRender = (i & 1) == 0;
                root.render(pose, sinks[i & 1], 0xF000F0, 655360, 1f, 1f, 1f, 1f);
            }

            OptConfig.fastModelRender = false;
            long a0 = bean.getThreadAllocatedBytes(tid);
            long t0 = System.nanoTime();
            for (int i = 0; i < iters; i++) {
                root.render(pose, sinks[i & 1], 0xF000F0, 655360, 1f, 1f, 1f, 1f);
            }
            long baseNs = System.nanoTime() - t0;
            long baseAlloc = bean.getThreadAllocatedBytes(tid) - a0;

            OptConfig.fastModelRender = true;
            long a1 = bean.getThreadAllocatedBytes(tid);
            long t1 = System.nanoTime();
            for (int i = 0; i < iters; i++) {
                root.render(pose, sinks[i & 1], 0xF000F0, 655360, 1f, 1f, 1f, 1f);
            }
            long optNs = System.nanoTime() - t1;
            long optAlloc = bean.getThreadAllocatedBytes(tid) - a1;

            LOGGER.info("[CLIENTDIAG] AdvancedModelBox bench({} renders, 13 boxes): base={}ms ({} B/render) opt={}ms ({} B/render) speedup={}x allocDrop={}%",
                    iters,
                    String.format("%.2f", baseNs / 1_000_000.0), baseAlloc / iters,
                    String.format("%.2f", optNs / 1_000_000.0), optAlloc / iters,
                    String.format("%.2f", (double) baseNs / Math.max(1L, optNs)),
                    String.format("%.1f", baseAlloc > 0 ? (1.0 - (double) optAlloc / baseAlloc) * 100.0 : 0.0));
        } finally {
            OptConfig.fastModelRender = saved;
        }
    }

    private static void testBasicModelPart() {
        DummyBasicModel model = new DummyBasicModel();
        BasicModelPart root = new BasicModelPart(model, 0, 0);
        root.setRotationPoint(1.0f, 3.0f, -2.0f);
        root.addBox(-3.0f, -3.0f, -3.0f, 6.0f, 6.0f, 6.0f, 0.0f, true);
        root.rotateAngleX = 0.5f;
        root.rotateAngleY = -0.3f;
        root.rotateAngleZ = 0.1f;

        RecordingVertexConsumer baseVc = new RecordingVertexConsumer(512);
        RecordingVertexConsumer optVc = new RecordingVertexConsumer(512);
        boolean saved = OptConfig.fastModelRender;
        try {
            PoseStack pose = new PoseStack();
            OptConfig.fastModelRender = false;
            root.render(pose, baseVc, 0xF000F0, 655360, 1f, 1f, 1f, 1f);
            OptConfig.fastModelRender = true;
            root.render(pose, optVc, 0xF000F0, 655360, 1f, 1f, 1f, 1f);
            float maxDiff = baseVc.maxDiff(optVc);
            LOGGER.info("[CLIENTDIAG] BasicModelPart equivalence: baseVerts={} optVerts={} maxFloatDiff={}",
                    baseVc.vertCount, optVc.vertCount, String.format("%.8f", maxDiff));
        } finally {
            OptConfig.fastModelRender = saved;
        }
    }

    private static void testModelAnimator() {
        DummyAdvModel model = new DummyAdvModel();
        AdvancedModelBox[] bones = new AdvancedModelBox[12];
        for (int i = 0; i < bones.length; i++) {
            bones[i] = new AdvancedModelBox(model, "b" + i);
            bones[i].setPos(i, 0, 0);
            bones[i].updateDefaultPose();
        }
        Animation testAnim = Animation.create(20);
        DummyAnimated animated = new DummyAnimated(testAnim);
        ModelAnimator animator = ModelAnimator.create();

        boolean saved = OptConfig.fastModelAnimator;
        try {
            // 逐 tick 校验 0..19 每一帧结果完全一致
            float maxDiff = 0.0f;
            for (int tick = 0; tick < 20; tick++) {
                animated.tick = tick;
                float[] baseVals = evalAnimator(animator, animated, testAnim, bones, false);
                float[] optVals = evalAnimator(animator, animated, testAnim, bones, true);
                for (int i = 0; i < baseVals.length; i++) {
                    maxDiff = Math.max(maxDiff, Math.abs(baseVals[i] - optVals[i]));
                }
            }
            LOGGER.info("[CLIENTDIAG] ModelAnimator equivalence (ticks 0..19, 12 bones, 4 keyframes): maxFloatDiff={}",
                    String.format("%.8f", maxDiff));

            int iters = 20_000;
            ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
            long tid = Thread.currentThread().getId();
            animated.tick = 4;

            OptConfig.fastModelAnimator = false;
            for (int i = 0; i < 2000; i++) {
                runAnimFrame(animator, animated, testAnim, bones);
            }
            long a0 = bean.getThreadAllocatedBytes(tid);
            long t0 = System.nanoTime();
            for (int i = 0; i < iters; i++) {
                runAnimFrame(animator, animated, testAnim, bones);
            }
            long baseNs = System.nanoTime() - t0;
            long baseAlloc = bean.getThreadAllocatedBytes(tid) - a0;

            OptConfig.fastModelAnimator = true;
            for (int i = 0; i < 2000; i++) {
                runAnimFrame(animator, animated, testAnim, bones);
            }
            long a1 = bean.getThreadAllocatedBytes(tid);
            long t1 = System.nanoTime();
            for (int i = 0; i < iters; i++) {
                runAnimFrame(animator, animated, testAnim, bones);
            }
            long optNs = System.nanoTime() - t1;
            long optAlloc = bean.getThreadAllocatedBytes(tid) - a1;

            LOGGER.info("[CLIENTDIAG] ModelAnimator bench({} frames): base={}ms ({} B/frame) opt={}ms ({} B/frame) speedup={}x allocDrop={}%",
                    iters,
                    String.format("%.2f", baseNs / 1_000_000.0), baseAlloc / iters,
                    String.format("%.2f", optNs / 1_000_000.0), optAlloc / iters,
                    String.format("%.2f", (double) baseNs / Math.max(1L, optNs)),
                    String.format("%.1f", baseAlloc > 0 ? (1.0 - (double) optAlloc / baseAlloc) * 100.0 : 0.0));
        } finally {
            OptConfig.fastModelAnimator = saved;
        }
    }

    private static void testTabulaModel() {
        TabulaModel model = ClientProxy.CITADEL_MODEL;
        if (model == null) {
            LOGGER.warn("[CLIENTDIAG] ClientProxy.CITADEL_MODEL is null, skipping TabulaModel test");
            return;
        }
        boolean saved = OptConfig.cacheTabulaParts;
        try {
            int iters = 50_000;
            ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
            long tid = Thread.currentThread().getId();

            OptConfig.cacheTabulaParts = false;
            long a0 = bean.getThreadAllocatedBytes(tid);
            long t0 = System.nanoTime();
            int sink0 = 0;
            for (int i = 0; i < iters; i++) {
                sink0 += ((java.util.Collection<?>) model.getAllParts()).size();
            }
            long baseNs = System.nanoTime() - t0;
            long baseAlloc = bean.getThreadAllocatedBytes(tid) - a0;

            OptConfig.cacheTabulaParts = true;
            Iterable<AdvancedModelBox> first = model.getAllParts();
            Iterable<AdvancedModelBox> second = model.getAllParts();
            boolean sameRef = (first == second);
            long a1 = bean.getThreadAllocatedBytes(tid);
            long t1 = System.nanoTime();
            int sink1 = 0;
            for (int i = 0; i < iters; i++) {
                sink1 += ((java.util.Collection<?>) model.getAllParts()).size();
            }
            long optNs = System.nanoTime() - t1;
            long optAlloc = bean.getThreadAllocatedBytes(tid) - a1;

            LOGGER.info("[CLIENTDIAG] TabulaModel.getAllParts({}) sameRef={} eqSize={} base={}ms ({} B) opt={}ms ({} B)",
                    iters, sameRef, sink0 == sink1,
                    String.format("%.2f", baseNs / 1_000_000.0), baseAlloc,
                    String.format("%.2f", optNs / 1_000_000.0), optAlloc);
        } finally {
            OptConfig.cacheTabulaParts = saved;
        }
    }

    private static float[] evalAnimator(ModelAnimator animator, DummyAnimated animated, Animation anim,
                                        AdvancedModelBox[] bones, boolean fast) {
        OptConfig.fastModelAnimator = fast;
        runAnimFrame(animator, animated, anim, bones);
        float[] out = new float[bones.length * 6];
        int o = 0;
        for (AdvancedModelBox b : bones) {
            out[o++] = b.rotateAngleX;
            out[o++] = b.rotateAngleY;
            out[o++] = b.rotateAngleZ;
            out[o++] = b.rotationPointX;
            out[o++] = b.rotationPointY;
            out[o++] = b.rotationPointZ;
        }
        return out;
    }

    private static void runAnimFrame(ModelAnimator animator, DummyAnimated animated, Animation anim,
                                     AdvancedModelBox[] bones) {
        for (AdvancedModelBox b : bones) {
            b.resetToDefaultPose();
        }
        animator.update(animated);
        if (animator.setAnimation(anim)) {
            animator.startKeyframe(5);
            for (int i = 0; i < bones.length; i++) {
                animator.rotate(bones[i], 0.2f * i, -0.1f, 0.05f);
                animator.move(bones[i], 0.5f, -0.25f, 0.1f);
            }
            animator.endKeyframe();
            animator.setStaticKeyframe(5);
            animator.startKeyframe(5);
            for (int i = 0; i < bones.length; i++) {
                animator.rotate(bones[i], -0.15f * i, 0.25f, -0.1f);
            }
            animator.endKeyframe();
            animator.resetKeyframe(5);
        }
    }

    private static final class DummyAdvModel extends AdvancedEntityModel<Entity> {
        DummyAdvModel() {
            this.texWidth = 64;
            this.texHeight = 64;
        }

        @Override
        public Iterable<BasicModelPart> parts() {
            return ImmutableList.of();
        }

        @Override
        public Iterable<AdvancedModelBox> getAllParts() {
            return ImmutableList.of();
        }

        @Override
        public void setupAnim(Entity entity, float a, float b, float c, float d, float e) {
        }
    }

    private static final class DummyBasicModel extends BasicEntityModel<Entity> {
        DummyBasicModel() {
            this.textureWidth = 64;
            this.textureHeight = 64;
        }

        @Override
        public Iterable<BasicModelPart> parts() {
            return ImmutableList.of();
        }

        @Override
        public void setupAnim(Entity entity, float a, float b, float c, float d, float e) {
        }
    }

    private static final class DummyAnimated implements IAnimatedEntity {
        private Animation anim;
        int tick;

        DummyAnimated(Animation anim) {
            this.anim = anim;
        }

        @Override
        public int getAnimationTick() {
            return this.tick;
        }

        @Override
        public void setAnimationTick(int tick) {
            this.tick = tick;
        }

        @Override
        public Animation getAnimation() {
            return this.anim;
        }

        @Override
        public void setAnimation(Animation animation) {
            this.anim = animation;
        }

        @Override
        public Animation[] getAnimations() {
            return new Animation[]{this.anim};
        }
    }

    private static final class RecordingVertexConsumer implements VertexConsumer {
        float[] floats;
        int idx;
        int vertCount;

        RecordingVertexConsumer(int capVerts) {
            this.floats = new float[capVerts * 12];
        }

        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a,
                           float u, float v, int overlay, int light, float nx, float ny, float nz) {
            if (this.idx + 12 > this.floats.length) {
                this.floats = Arrays.copyOf(this.floats, this.floats.length * 2);
            }
            this.floats[this.idx++] = x;
            this.floats[this.idx++] = y;
            this.floats[this.idx++] = z;
            this.floats[this.idx++] = r;
            this.floats[this.idx++] = g;
            this.floats[this.idx++] = b;
            this.floats[this.idx++] = a;
            this.floats[this.idx++] = u;
            this.floats[this.idx++] = v;
            this.floats[this.idx++] = nx;
            this.floats[this.idx++] = ny;
            this.floats[this.idx++] = nz;
            this.vertCount++;
        }

        float maxDiff(RecordingVertexConsumer other) {
            if (this.idx != other.idx) {
                return Float.POSITIVE_INFINITY;
            }
            float max = 0.0f;
            for (int i = 0; i < this.idx; i++) {
                max = Math.max(max, Math.abs(this.floats[i] - other.floats[i]));
            }
            return max;
        }

        @Override public VertexConsumer vertex(double x, double y, double z) { return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer uv(float u, float v) { return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        @Override public void endVertex() {}
        @Override public void defaultColor(int r, int g, int b, int a) {}
        @Override public void unsetDefaultColor() {}
    }

    private static final class NoopVertexConsumer implements VertexConsumer {
        float sink;

        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a,
                           float u, float v, int overlay, int light, float nx, float ny, float nz) {
            this.sink += x + y + z + nx + ny + nz;
        }

        @Override public VertexConsumer vertex(double x, double y, double z) { return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer uv(float u, float v) { return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        @Override public void endVertex() {}
        @Override public void defaultColor(int r, int g, int b, int a) {}
        @Override public void unsetDefaultColor() {}
    }

    private static final class NoopVertexConsumer2 implements VertexConsumer {
        float sink;

        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a,
                           float u, float v, int overlay, int light, float nx, float ny, float nz) {
            this.sink -= x + y + z + nx + ny + nz;
        }

        @Override public VertexConsumer vertex(double x, double y, double z) { return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer uv(float u, float v) { return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        @Override public void endVertex() {}
        @Override public void defaultColor(int r, int g, int b, int a) {}
        @Override public void unsetDefaultColor() {}
    }
}
