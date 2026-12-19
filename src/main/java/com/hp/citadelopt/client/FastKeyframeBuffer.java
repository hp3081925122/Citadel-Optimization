package com.hp.citadelopt.client;

import com.github.alexthe666.citadel.client.model.AdvancedModelBox;
import java.util.Arrays;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 供 ModelAnimator 使用的零分配扁平关键帧变换缓冲。
 * 使用按引用身份哈希的开放定址索引表 + 连续 primitive float[] 存储 (rx, ry, rz, ox, oy, oz)，
 * 清空仅需 O(count) 擦除已占用槽位，彻底消除 HashMap$Node、Transform 对象及迭代器分配。
 */
@OnlyIn(Dist.CLIENT)
public final class FastKeyframeBuffer {
    private static final int STRIDE = 6;
    private AdvancedModelBox[] boxes;
    private float[] values;
    private int count;

    /** 开放定址哈希表：保存 boxes 数组下标 + 1（0 表示空槽）。 */
    private int[] hashTable;
    private int hashMask;
    /** 记录已写入的哈希槽位置，便于 O(count) 极速清空而不必填零整张表。 */
    private int[] usedSlots;

    public FastKeyframeBuffer() {
        this.boxes = new AdvancedModelBox[16];
        this.values = new float[16 * STRIDE];
        this.usedSlots = new int[16];
        this.hashTable = new int[64];
        this.hashMask = 63;
    }

    public boolean isEmpty() {
        return this.count == 0;
    }

    /** O(count) 零分配清空缓冲，同时断开对骨骼对象的强引用以便 GC。 */
    public void clear() {
        int n = this.count;
        if (n == 0) {
            return;
        }
        int[] table = this.hashTable;
        int[] slots = this.usedSlots;
        AdvancedModelBox[] arr = this.boxes;
        for (int i = 0; i < n; i++) {
            table[slots[i]] = 0;
            arr[i] = null;
        }
        this.count = 0;
    }

    public void addRotation(AdvancedModelBox box, float x, float y, float z) {
        int off = findOrAdd(box) * STRIDE;
        float[] v = this.values;
        v[off] += x;
        v[off + 1] += y;
        v[off + 2] += z;
    }

    public void addOffset(AdvancedModelBox box, float x, float y, float z) {
        int off = findOrAdd(box) * STRIDE;
        float[] v = this.values;
        v[off + 3] += x;
        v[off + 4] += y;
        v[off + 5] += z;
    }

    /** 以权重 1.0 叠加到骨骼（用于静止关键帧）。 */
    public void applyStationary() {
        int n = this.count;
        if (n == 0) {
            return;
        }
        AdvancedModelBox[] arr = this.boxes;
        float[] v = this.values;
        for (int i = 0, off = 0; i < n; i++, off += STRIDE) {
            AdvancedModelBox box = arr[i];
            box.rotateAngleX += v[off];
            box.rotateAngleY += v[off + 1];
            box.rotateAngleZ += v[off + 2];
            box.rotationPointX += v[off + 3];
            box.rotationPointY += v[off + 4];
            box.rotationPointZ += v[off + 5];
        }
    }

    /** 以指定插值权重叠加到骨骼。 */
    public void applyScaled(float weight) {
        int n = this.count;
        if (n == 0) {
            return;
        }
        AdvancedModelBox[] arr = this.boxes;
        float[] v = this.values;
        for (int i = 0, off = 0; i < n; i++, off += STRIDE) {
            AdvancedModelBox box = arr[i];
            box.rotateAngleX += weight * v[off];
            box.rotateAngleY += weight * v[off + 1];
            box.rotateAngleZ += weight * v[off + 2];
            box.rotationPointX += weight * v[off + 3];
            box.rotationPointY += weight * v[off + 4];
            box.rotationPointZ += weight * v[off + 5];
        }
    }

    private int findOrAdd(AdvancedModelBox box) {
        int[] table = this.hashTable;
        int mask = this.hashMask;
        AdvancedModelBox[] arr = this.boxes;
        int slot = mixHash(System.identityHashCode(box)) & mask;
        while (true) {
            int entry = table[slot];
            if (entry == 0) {
                break;
            }
            int idx = entry - 1;
            if (arr[idx] == box) {
                return idx;
            }
            slot = (slot + 1) & mask;
        }
        int idx = this.count;
        if (idx == arr.length) {
            growArrays();
            arr = this.boxes;
        }
        // 负载因子超过 0.5 时扩容哈希表并重建索引
        if ((idx + 1) * 2 >= table.length) {
            rehash(table.length * 2);
            table = this.hashTable;
            mask = this.hashMask;
            slot = mixHash(System.identityHashCode(box)) & mask;
            while (table[slot] != 0) {
                slot = (slot + 1) & mask;
            }
        }
        arr[idx] = box;
        int off = idx * STRIDE;
        float[] v = this.values;
        v[off] = 0.0f;
        v[off + 1] = 0.0f;
        v[off + 2] = 0.0f;
        v[off + 3] = 0.0f;
        v[off + 4] = 0.0f;
        v[off + 5] = 0.0f;
        table[slot] = idx + 1;
        this.usedSlots[idx] = slot;
        this.count = idx + 1;
        return idx;
    }

    private void growArrays() {
        int next = this.boxes.length * 2;
        this.boxes = Arrays.copyOf(this.boxes, next);
        this.values = Arrays.copyOf(this.values, next * STRIDE);
        this.usedSlots = Arrays.copyOf(this.usedSlots, next);
    }

    private void rehash(int newCap) {
        int[] newTable = new int[newCap];
        int newMask = newCap - 1;
        AdvancedModelBox[] arr = this.boxes;
        int[] slots = this.usedSlots;
        for (int i = 0, n = this.count; i < n; i++) {
            int slot = mixHash(System.identityHashCode(arr[i])) & newMask;
            while (newTable[slot] != 0) {
                slot = (slot + 1) & newMask;
            }
            newTable[slot] = i + 1;
            slots[i] = slot;
        }
        this.hashTable = newTable;
        this.hashMask = newMask;
    }

    private static int mixHash(int h) {
        h ^= (h >>> 16);
        return h;
    }
}
