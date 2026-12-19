package com.hp.citadelopt.client;

import com.github.alexthe666.citadel.client.model.TabulaModelRenderUtils;
import com.github.alexthe666.citadel.client.model.basic.BasicModelPart;
import com.hp.citadelopt.mixin.client.ModelVertexAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.reflect.Field;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 常驻几何只缓存面、法线和顶点数组的引用，变换直接读取当前坐标。 */
@OnlyIn(Dist.CLIENT)
public final class ModelRenderFast {
    private static final ThreadLocal<Quaternionf> REUSABLE_QUAT = ThreadLocal.withInitial(Quaternionf::new);
    private static final Layout BASIC = new Layout(BasicModelPart.ModelBox.class);
    private static final Layout TABULA = new Layout(TabulaModelRenderUtils.ModelBox.class);

    private ModelRenderFast() {
    }

    public interface PackedModelBox {
        Geometry citadelopt$packedQuads();
    }

    public static Geometry packBasicBox(Object box) {
        return new Geometry(box, BASIC);
    }

    public static Geometry packTabulaBox(Object box) {
        return new Geometry(box, TABULA);
    }

    private static final class Layout {
        final Field quads;
        final Field normal;
        final Field vertices;

        Layout(Class<?> type) {
            try {
                quads = type.getDeclaredField("quads");
                Class<?> face = quads.getType().getComponentType();
                normal = face.getDeclaredField("normal");
                vertices = face.getDeclaredField("vertexPositions");
                quads.setAccessible(true);
                normal.setAccessible(true);
                vertices.setAccessible(true);
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException("Cannot resolve Citadel model layout", ex);
            }
        }
    }

    public static final class Geometry {
        private final Layout layout;
        private final Object[] faces;
        private final Object[] bound;
        private final Vector3f[] normals;
        private final Object[][] vertices;

        private Geometry(Object box, Layout layout) {
            this.layout = layout;
            try {
                faces = (Object[]) layout.quads.get(box);
            } catch (IllegalAccessException ex) {
                throw new IllegalStateException("Cannot read model faces", ex);
            }
            bound = new Object[faces.length];
            normals = new Vector3f[faces.length];
            vertices = new Object[faces.length][];
            for (int i = 0; i < faces.length; i++) {
                bind(i);
            }
        }

        // 仅首次使用或整个面被替换时反射，单独替换顶点或修改向量不需要重建。
        private void bind(int i) {
            Object face = faces[i];
            try {
                normals[i] = (Vector3f) layout.normal.get(face);
                vertices[i] = (Object[]) layout.vertices.get(face);
                bound[i] = face;
            } catch (IllegalAccessException ex) {
                throw new IllegalStateException("Cannot read model face", ex);
            }
        }
    }

    public static void emitPackedBox(Geometry data, Matrix4f m, Matrix3f n, VertexConsumer vc,
                                     int light, int overlay, float r, float g, float b, float a) {
        // 把模型单位到方块单位的比例合入矩阵，每个模型盒只计算一次。
        float m00 = m.m00() * 0.0625f, m10 = m.m10() * 0.0625f, m20 = m.m20() * 0.0625f, m30 = m.m30();
        float m01 = m.m01() * 0.0625f, m11 = m.m11() * 0.0625f, m21 = m.m21() * 0.0625f, m31 = m.m31();
        float m02 = m.m02() * 0.0625f, m12 = m.m12() * 0.0625f, m22 = m.m22() * 0.0625f, m32 = m.m32();
        float n00 = n.m00(), n10 = n.m10(), n20 = n.m20();
        float n01 = n.m01(), n11 = n.m11(), n21 = n.m21();
        float n02 = n.m02(), n12 = n.m12(), n22 = n.m22();

        for (int i = 0; i < data.faces.length; i++) {
            if (data.faces[i] != data.bound[i]) {
                data.bind(i);
            }
            Vector3f normal = data.normals[i];
            float nx = normal.x(), ny = normal.y(), nz = normal.z();
            float tnx = Math.fma(n00, nx, Math.fma(n10, ny, n20 * nz));
            float tny = Math.fma(n01, nx, Math.fma(n11, ny, n21 * nz));
            float tnz = Math.fma(n02, nx, Math.fma(n12, ny, n22 * nz));

            Object[] vertices = data.vertices[i];
            for (int v = 0; v < 4; v++) {
                ModelVertexAccessor vertex = (ModelVertexAccessor) vertices[v];
                Vector3f pos = vertex.citadelopt$getPosition();
                float x = pos.x(), y = pos.y(), z = pos.z();
                float vx = Math.fma(m00, x, Math.fma(m10, y, Math.fma(m20, z, m30)));
                float vy = Math.fma(m01, x, Math.fma(m11, y, Math.fma(m21, z, m31)));
                float vz = Math.fma(m02, x, Math.fma(m12, y, Math.fma(m22, z, m32)));
                vc.vertex(vx, vy, vz, r, g, b, a, vertex.citadelopt$getU(), vertex.citadelopt$getV(),
                        overlay, light, tnx, tny, tnz);
            }
        }
    }

    /** 零分配应用骨骼平移、Z-Y-X 合并四元数旋转及可选缩放，避免逐轴创建 Quaternionf 与重复三角函数计算。 */
    public static void translateRotateScale(PoseStack stack, float px, float py, float pz,
                                            float rx, float ry, float rz,
                                            float sx, float sy, float sz, boolean applyScale) {
        PoseStack.Pose last = stack.last();
        Matrix4f pose = last.pose();
        if (px != 0.0f || py != 0.0f || pz != 0.0f) {
            pose.translate(px * 0.0625f, py * 0.0625f, pz * 0.0625f);
        }
        if (rx != 0.0f || ry != 0.0f || rz != 0.0f) {
            Quaternionf q = REUSABLE_QUAT.get();
            if (rz == 0.0f && ry == 0.0f) {
                q.rotationX(rx);
            } else if (rz == 0.0f && rx == 0.0f) {
                q.rotationY(ry);
            } else if (ry == 0.0f && rx == 0.0f) {
                q.rotationZ(rz);
            } else {
                q.rotationZYX(rz, ry, rx);
            }
            pose.rotate(q);
            last.normal().rotate(q);
        }
        if (applyScale && (sx != 1.0f || sy != 1.0f || sz != 1.0f)) {
            stack.scale(sx, sy, sz);
        }
    }

}
