package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.server.entity.pathfinding.raycoms.SurfaceType;
import com.hp.citadelopt.OptConfig;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BambooSaplingBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 优化 Citadel 寻路工作线程核心热点 SurfaceType（基线 Spark 占比约 78%）：
 * 1. 空气方块直接返回 DROPABLE，跳过 10 次 instanceof、getShape 与流体查询；
 * 2. 改用 blockState.getFluidState() 取代 world.getFluidState(pos)，消除二次 ChunkCache/PalettedContainer 查询；
 * 3. 对常规完整实心方块（Shapes.block() 且无流体）直接返回 WALKABLE，跳过全部 VoxelShape 边界计算。
 */
@Mixin(value = SurfaceType.class, remap = false)
public abstract class SurfaceTypeMixin {
    @Inject(method = "getSurfaceType", at = @At("HEAD"), cancellable = true)
    private static void citadelopt$fastGetSurfaceType(BlockGetter world, BlockState blockState, BlockPos pos,
                                                      CallbackInfoReturnable<SurfaceType> cir) {
        if (!OptConfig.fastPathfindingSearch) {
            return;
        }
        if (blockState.isAir()) {
            cir.setReturnValue(SurfaceType.DROPABLE);
            return;
        }
        Block block = blockState.getBlock();
        if (block instanceof FenceBlock || block instanceof FenceGateBlock || block instanceof WallBlock
                || block instanceof FireBlock || block instanceof CampfireBlock
                || block instanceof BambooStalkBlock || block instanceof BambooSaplingBlock
                || block instanceof DoorBlock || block instanceof MagmaBlock || block instanceof PowderSnowBlock) {
            cir.setReturnValue(SurfaceType.NOT_PASSABLE);
            return;
        }
        if (block instanceof TrapDoorBlock && !blockState.getValue(TrapDoorBlock.OPEN)) {
            cir.setReturnValue(SurfaceType.WALKABLE);
            return;
        }
        FluidState fluid = blockState.getFluidState();
        VoxelShape shape = blockState.getShape(world, pos);
        if (shape == Shapes.block() && fluid.isEmpty() && blockState.isSolid()) {
            cir.setReturnValue(SurfaceType.WALKABLE);
            return;
        }
        if (shape.max(Direction.Axis.Y) > 1.0) {
            cir.setReturnValue(SurfaceType.NOT_PASSABLE);
            return;
        }
        if (block == Blocks.LAVA || (!fluid.isEmpty() && (fluid.getType() == Fluids.LAVA || fluid.getType() == Fluids.FLOWING_LAVA))) {
            cir.setReturnValue(SurfaceType.NOT_PASSABLE);
            return;
        }
        if (SurfaceType.isWater(world, pos, blockState, fluid)) {
            cir.setReturnValue(SurfaceType.WALKABLE);
            return;
        }
        if (block instanceof SignBlock || block instanceof VineBlock) {
            cir.setReturnValue(SurfaceType.DROPABLE);
            return;
        }
        if ((blockState.isSolid()
                && shape.max(Direction.Axis.X) - shape.min(Direction.Axis.X) > 0.75
                && shape.max(Direction.Axis.Z) - shape.min(Direction.Axis.Z) > 0.75)
                || (block == Blocks.SNOW && blockState.getValue(SnowLayerBlock.LAYERS) > 1)
                || block instanceof CarpetBlock) {
            cir.setReturnValue(SurfaceType.WALKABLE);
            return;
        }
        cir.setReturnValue(SurfaceType.DROPABLE);
    }

    @Inject(method = "isWater(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)Z", at = @At("HEAD"), cancellable = true)
    private static void citadelopt$fastIsWater(BlockGetter world, BlockPos pos, @Nullable BlockState pState,
                                               @Nullable FluidState pFluidState, CallbackInfoReturnable<Boolean> cir) {
        if (!OptConfig.fastPathfindingSearch) {
            return;
        }
        BlockState state = pState != null ? pState : world.getBlockState(pos);
        if (state.canOcclude()) {
            cir.setReturnValue(false);
            return;
        }
        Block block = state.getBlock();
        if (block == Blocks.WATER) {
            cir.setReturnValue(true);
            return;
        }
        FluidState fluidState = pFluidState != null ? pFluidState : state.getFluidState();
        if (fluidState.isEmpty()) {
            cir.setReturnValue(false);
            return;
        }
        if ((block instanceof TrapDoorBlock || block instanceof HorizontalDirectionalBlock)
                && state.hasProperty(TrapDoorBlock.OPEN) && !state.getValue(TrapDoorBlock.OPEN)
                && state.hasProperty(TrapDoorBlock.HALF) && state.getValue(TrapDoorBlock.HALF) == Half.TOP) {
            cir.setReturnValue(false);
            return;
        }
        Fluid fluid = fluidState.getType();
        cir.setReturnValue(fluid == Fluids.WATER || fluid == Fluids.FLOWING_WATER);
    }
}
