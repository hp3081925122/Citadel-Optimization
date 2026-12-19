package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.AbstractAdvancedPathNavigate;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.ChunkCache;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.IPassabilityNavigator;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.MNode;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.PathResult;
import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.pathjobs.AbstractPathJob;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.pathfinding.PathfindingOpt;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 优化 AbstractPathJob：
 * 1. 在两个构造方法中以起点为中心钳制 ChunkCache 边界，彻底杜绝超远坐标引发的 LevelChunk[][] OOM；
 * 2. 将 nodesVisited 从 HashMap 替换为 fastutil Int2ObjectOpenHashMap；
 * 3. 非寻路调试模式（trackingMap 为空）时直接跳过 synchToClient；
 * 4. isPassable(BlockPos, MNode) 对空气方块快路径直返 true，减少大量 getBlockSupportShape 开销。
 */
@Mixin(value = AbstractPathJob.class, remap = false)
public abstract class AbstractPathJobMixin {
    @Shadow
    @Final
    public static Map<Player, UUID> trackingMap;

    @Shadow
    @Final
    protected LevelReader world;

    @Shadow
    IPassabilityNavigator passabilityNavigator;

    @Shadow
    @Final
    @Mutable
    private Map<Integer, MNode> nodesVisited;

    @Shadow
    protected abstract boolean isPassable(BlockState block, BlockPos pos, MNode parent);

    @Redirect(
            method = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;ILcom/github/alexthe666/citadel/server/entity/pathfinding/raycoms/PathResult;Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At(value = "NEW", target = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;ILnet/minecraft/world/level/dimension/DimensionType;)Lcom/github/alexthe666/citadel/server/entity/pathfinding/raycoms/ChunkCache;")
    )
    private ChunkCache citadelopt$createSafeChunkCache1(
            Level worldIn, BlockPos posFromIn, BlockPos posToIn, int subIn, DimensionType type,
            Level origWorld, BlockPos start, BlockPos end, int range, PathResult<?> result, LivingEntity entity) {
        return citadelopt$makeSafeChunkCache(worldIn, posFromIn, posToIn, subIn, type, start);
    }

    @Redirect(
            method = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;ILnet/minecraft/core/Vec3i;ZLcom/github/alexthe666/citadel/server/entity/pathfinding/raycoms/PathResult;Lnet/minecraft/world/entity/LivingEntity;Lcom/github/alexthe666/citadel/server/entity/pathfinding/raycoms/AbstractAdvancedPathNavigate$RestrictionType;)V",
            at = @At(value = "NEW", target = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;ILnet/minecraft/world/level/dimension/DimensionType;)Lcom/github/alexthe666/citadel/server/entity/pathfinding/raycoms/ChunkCache;")
    )
    private ChunkCache citadelopt$createSafeChunkCache2(
            Level worldIn, BlockPos posFromIn, BlockPos posToIn, int subIn, DimensionType type,
            Level origWorld, BlockPos start, BlockPos startRestriction, BlockPos endRestriction,
            int range, Vec3i grow, boolean hardRestriction, PathResult<?> result,
            LivingEntity entity, AbstractAdvancedPathNavigate.RestrictionType restrictionType) {
        return citadelopt$makeSafeChunkCache(worldIn, posFromIn, posToIn, subIn, type, start);
    }

    @Unique
    private static ChunkCache citadelopt$makeSafeChunkCache(
            Level worldIn, BlockPos posFromIn, BlockPos posToIn, int subIn, DimensionType type, BlockPos start) {
        if (!OptConfig.safePathfindingChunkCache || start == null) {
            return new ChunkCache(worldIn, posFromIn, posToIn, subIn, type);
        }
        int maxR = PathfindingOpt.clampRadius(subIn);
        int cx = start.getX();
        int cz = start.getZ();
        int fx = PathfindingOpt.clampCoord((long) posFromIn.getX() - subIn, cx, maxR);
        int fz = PathfindingOpt.clampCoord((long) posFromIn.getZ() - subIn, cz, maxR);
        int tx = PathfindingOpt.clampCoord((long) posToIn.getX() + subIn, cx, maxR);
        int tz = PathfindingOpt.clampCoord((long) posToIn.getZ() + subIn, cz, maxR);
        if (fx > tx) {
            int tmp = fx;
            fx = tx;
            tx = tmp;
        }
        if (fz > tz) {
            int tmp = fz;
            fz = tz;
            tz = tmp;
        }
        return new ChunkCache(
                worldIn,
                new BlockPos(fx, posFromIn.getY(), fz),
                new BlockPos(tx, posToIn.getY(), tz),
                0,
                type
        );
    }

    @Inject(
            method = {
                    "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;ILcom/github/alexthe666/citadel/server/entity/pathfinding/raycoms/PathResult;Lnet/minecraft/world/entity/LivingEntity;)V",
                    "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;ILnet/minecraft/core/Vec3i;ZLcom/github/alexthe666/citadel/server/entity/pathfinding/raycoms/PathResult;Lnet/minecraft/world/entity/LivingEntity;Lcom/github/alexthe666/citadel/server/entity/pathfinding/raycoms/AbstractAdvancedPathNavigate$RestrictionType;)V"
            },
            at = @At("TAIL")
    )
    private void citadelopt$useFastVisitedMap(CallbackInfo ci) {
        if (OptConfig.fastPathfindingSearch) {
            this.nodesVisited = new Int2ObjectOpenHashMap<>(256);
        }
    }

    @Inject(method = "synchToClient(Lnet/minecraft/world/entity/LivingEntity;)V", at = @At("HEAD"), cancellable = true)
    private void citadelopt$skipIdleSync(LivingEntity mob, CallbackInfo ci) {
        if (OptConfig.fastPathfindingSearch && trackingMap.isEmpty()) {
            ci.cancel();
        }
    }

    @Inject(method = "isPassable(Lnet/minecraft/core/BlockPos;Lcom/github/alexthe666/citadel/server/entity/pathfinding/raycoms/MNode;)Z", at = @At("HEAD"), cancellable = true)
    private void citadelopt$fastIsPassable(BlockPos pos, MNode parent, CallbackInfoReturnable<Boolean> cir) {
        if (!OptConfig.fastPathfindingSearch) {
            return;
        }
        BlockState state = this.world.getBlockState(pos);
        if (this.passabilityNavigator == null && state.isAir()) {
            cir.setReturnValue(true);
            return;
        }
        if (this.passabilityNavigator != null && this.passabilityNavigator.isBlockExplicitlyNotPassable(state, pos, pos)) {
            cir.setReturnValue(false);
            return;
        }
        VoxelShape shape = state.getBlockSupportShape(this.world, pos);
        if (shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.1) {
            if (this.passabilityNavigator != null && this.passabilityNavigator.isBlockExplicitlyPassable(state, pos, pos)) {
                cir.setReturnValue(this.isPassable(state, pos, parent));
                return;
            }
            cir.setReturnValue(true);
            return;
        }
        cir.setReturnValue(this.isPassable(state, pos, parent));
    }
}
