package com.hp.citadelopt.surface;

import com.github.alexthe666.citadel.server.generation.CitadelSurfaceRuleWrapper;
import com.hp.citadelopt.mixin.BiomeConditionSourceAccessor;
import com.hp.citadelopt.mixin.BiomeManagerAccessor;
import com.hp.citadelopt.mixin.SurfaceRulesContextAccessor;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.jetbrains.annotations.Nullable;

/**
 * CitadelSurfaceRuleWrapper 区块级跳过与 O(1) 群系派发优化（仅在未安装 alexscavesopt 时生效）。
 * 1. 分析 citadelRules 中是否全部为顶层 BiomeConditionSource 门控规则；
 * 2. 若区块及其 3x3 邻域（覆盖 Voronoi 最大 2 格采样偏移）内不含任何注册群系，则直接解包返回 vanillaRules，
 *    彻底避免 Citadel 在普通地底石头上强制触发 BiomeManager.getBiome；
 * 3. 若命中候选群系区块，按当前方块群系 O(1) 查表直达对应规则，不再逐个遍历全部群系条件。
 */
public final class SurfaceRuleOpt {
    public interface WrapperCache {
        @Nullable
        CompiledBiomeRules citadelopt$getCompiled();
    }

    private SurfaceRuleOpt() {
    }

    /** 尝试将 Citadel 规则编译为按群系索引的结构；若包含非群系门控规则则返回 null 以保底走原逻辑。 */
    @Nullable
    public static CompiledBiomeRules tryCompile(@Nullable SurfaceRules.RuleSource citadelRules) {
        if (citadelRules == null) {
            return null;
        }
        Map<ResourceKey<Biome>, List<SurfaceRules.RuleSource>> byBiome = new Reference2ObjectOpenHashMap<>();
        if (!collectBiomeRules(citadelRules, byBiome) || byBiome.isEmpty()) {
            return null;
        }
        ReferenceOpenHashSet<ResourceKey<Biome>> keySet = new ReferenceOpenHashSet<>(byBiome.keySet());
        Map<ResourceKey<Biome>, SurfaceRules.RuleSource> merged = new Reference2ObjectOpenHashMap<>(byBiome.size());
        for (Map.Entry<ResourceKey<Biome>, List<SurfaceRules.RuleSource>> entry : byBiome.entrySet()) {
            List<SurfaceRules.RuleSource> list = entry.getValue();
            if (list.size() == 1) {
                merged.put(entry.getKey(), list.get(0));
            } else {
                merged.put(entry.getKey(), SurfaceRules.sequence(list.toArray(SurfaceRules.RuleSource[]::new)));
            }
        }
        return new CompiledBiomeRules(keySet, merged);
    }

    private static boolean collectBiomeRules(SurfaceRules.RuleSource source,
                                             Map<ResourceKey<Biome>, List<SurfaceRules.RuleSource>> out) {
        if (source instanceof SurfaceRules.SequenceRuleSource seq) {
            for (SurfaceRules.RuleSource child : seq.sequence()) {
                if (!collectBiomeRules(child, out)) {
                    return false;
                }
            }
            return true;
        }
        if (source instanceof SurfaceRules.TestRuleSource test) {
            SurfaceRules.ConditionSource cond = test.ifTrue();
            if (cond instanceof BiomeConditionSourceAccessor biomeAcc) {
                List<ResourceKey<Biome>> biomes = biomeAcc.citadelopt$getBiomes();
                if (biomes == null || biomes.isEmpty()) {
                    return true;
                }
                SurfaceRules.RuleSource thenRun = test.thenRun();
                for (ResourceKey<Biome> key : biomes) {
                    out.computeIfAbsent(key, k -> new ArrayList<>(2)).add(thenRun);
                }
                return true;
            }
        }
        return false;
    }

    /**
     * 检查当前区块及其 3x3 邻域的群系调色板是否完全不包含任何 Citadel 注册群系。
     * 若全部邻域均在 WorldGenRegion 内且无一命中，返回 true，可数学严格保证跳过 Citadel 地表规则。
     */
    public static boolean canSkipForChunk(BiomeManager biomeManager, ChunkAccess chunk, CompiledBiomeRules compiled) {
        BiomeManager.NoiseBiomeSource source = ((BiomeManagerAccessor) biomeManager).citadelopt$getNoiseBiomeSource();
        if (!(source instanceof WorldGenRegion region)) {
            return false;
        }
        ChunkPos pos = chunk.getPos();
        int cx = pos.x;
        int cz = pos.z;
        Predicate<Holder<Biome>> pred = compiled.holderPredicate;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int nx = cx + dx;
                int nz = cz + dz;
                if (!region.hasChunk(nx, nz)) {
                    return false;
                }
                ChunkAccess neighbor = (dx == 0 && dz == 0) ? chunk : region.getChunk(nx, nz);
                LevelChunkSection[] sections = neighbor.getSections();
                for (int i = 0; i < sections.length; i++) {
                    if (sections[i].getBiomes().maybeHas(pred)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** 在 buildSurface 入口尝试直接解包 CitadelSurfaceRuleWrapper。 */
    public static SurfaceRules.RuleSource maybeUnwrap(BiomeManager biomeManager, ChunkAccess chunk,
                                                      SurfaceRules.RuleSource ruleSource) {
        if (!(ruleSource instanceof CitadelSurfaceRuleWrapper wrapper)) {
            return ruleSource;
        }
        SurfaceRules.RuleSource vanilla = wrapper.vanillaRules();
        if (vanilla == null) {
            return ruleSource;
        }
        CompiledBiomeRules compiled = ((WrapperCache) (Object) wrapper).citadelopt$getCompiled();
        if (compiled == null) {
            return ruleSource;
        }
        if (canSkipForChunk(biomeManager, chunk, compiled)) {
            return vanilla;
        }
        return ruleSource;
    }

    /** 编译后的群系规则索引表。 */
    public static final class CompiledBiomeRules {
        final Set<ResourceKey<Biome>> candidateBiomes;
        final Map<ResourceKey<Biome>, SurfaceRules.RuleSource> byBiome;
        final Predicate<Holder<Biome>> holderPredicate;

        CompiledBiomeRules(Set<ResourceKey<Biome>> candidateBiomes,
                           Map<ResourceKey<Biome>, SurfaceRules.RuleSource> byBiome) {
            this.candidateBiomes = candidateBiomes;
            this.byBiome = byBiome;
            this.holderPredicate = holder -> {
                ResourceKey<Biome> key = holder.unwrapKey().orElse(null);
                return key != null && this.candidateBiomes.contains(key);
            };
        }

        public SurfaceRules.SurfaceRule apply(SurfaceRules.Context context, SurfaceRules.SurfaceRule vanillaRule) {
            Reference2ObjectOpenHashMap<ResourceKey<Biome>, SurfaceRules.SurfaceRule> applied =
                    new Reference2ObjectOpenHashMap<>(this.byBiome.size());
            for (Map.Entry<ResourceKey<Biome>, SurfaceRules.RuleSource> e : this.byBiome.entrySet()) {
                applied.put(e.getKey(), e.getValue().apply(context));
            }
            return new FastCitadelSurfaceRule(context, vanillaRule, applied);
        }
    }

    /** 候选区块内使用的 O(1) 群系分派地表规则。 */
    private static final class FastCitadelSurfaceRule implements SurfaceRules.SurfaceRule {
        private final SurfaceRulesContextAccessor ctx;
        private final SurfaceRules.SurfaceRule vanillaRule;
        private final Reference2ObjectOpenHashMap<ResourceKey<Biome>, SurfaceRules.SurfaceRule> byBiome;
        private long lastYUpdate = Long.MIN_VALUE;
        @Nullable
        private SurfaceRules.SurfaceRule lastMatchedRule;

        FastCitadelSurfaceRule(SurfaceRules.Context context, SurfaceRules.SurfaceRule vanillaRule,
                               Reference2ObjectOpenHashMap<ResourceKey<Biome>, SurfaceRules.SurfaceRule> byBiome) {
            this.ctx = (SurfaceRulesContextAccessor) (Object) context;
            this.vanillaRule = vanillaRule;
            this.byBiome = byBiome;
        }

        @Nullable
        @Override
        public BlockState tryApply(int x, int y, int z) {
            long updateY = this.ctx.citadelopt$getLastUpdateY();
            SurfaceRules.SurfaceRule rule;
            if (updateY == this.lastYUpdate) {
                rule = this.lastMatchedRule;
            } else {
                this.lastYUpdate = updateY;
                Supplier<Holder<Biome>> supplier = this.ctx.citadelopt$getBiome();
                Holder<Biome> holder = supplier == null ? null : supplier.get();
                ResourceKey<Biome> key = holder == null ? null : holder.unwrapKey().orElse(null);
                rule = key == null ? null : this.byBiome.get(key);
                this.lastMatchedRule = rule;
            }
            if (rule != null) {
                BlockState state = rule.tryApply(x, y, z);
                if (state != null) {
                    return state;
                }
            }
            return this.vanillaRule.tryApply(x, y, z);
        }
    }
}
