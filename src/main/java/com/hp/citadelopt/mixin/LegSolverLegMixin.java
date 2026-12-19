package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.animation.LegSolver;
import com.hp.citadelopt.OptConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 复用 MutableBlockPos 并移除从未使用的 new Vec3，消除 LegSolver.Leg.settle 每条腿每 tick 的对象分配。
 */
@Mixin(value = LegSolver.Leg.class, remap = false)
public abstract class LegSolverLegMixin {
    @Unique
    private final BlockPos.MutableBlockPos citadelopt$pos = new BlockPos.MutableBlockPos();

    @Shadow
    protected abstract float getFallSpeed();

    @Shadow
    protected abstract float getRiseSpeed();

    @Inject(method = "settle", at = @At("HEAD"), cancellable = true)
    private void citadelopt$fastSettle(LivingEntity entity, double x, double y, double z, float height,
                                       CallbackInfoReturnable<Float> cir) {
        if (!OptConfig.fastLegSolver) {
            return;
        }
        Level level = entity.level();
        int bx = (int) Math.floor(x);
        int by = (int) Math.floor(y + 0.001);
        int bz = (int) Math.floor(z);
        BlockPos.MutableBlockPos pos = this.citadelopt$pos.set(bx, by, bz);
        float dist = citadelopt$getDistance(level, pos);
        if ((double) (1.0f - dist) < 0.001) {
            pos.setY(by - 1);
            dist = citadelopt$getDistance(level, pos) + ((float) y % 1.0f);
        } else {
            dist = (float) ((double) dist - (1.0 - (y % 1.0)));
        }
        if (entity.onGround() && height <= dist) {
            cir.setReturnValue(height == dist ? height : Math.min(height + this.getFallSpeed(), dist));
        } else if (height > 0.0f) {
            cir.setReturnValue(height == dist ? height : Math.max(height - this.getRiseSpeed(), dist));
        } else {
            cir.setReturnValue(height);
        }
    }

    @Unique
    private static float citadelopt$getDistance(Level world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.isAir()) {
            return 1.0f;
        }
        VoxelShape shape = state.getCollisionShape(world, pos);
        return shape.isEmpty() ? 1.0f : 1.0f - (float) shape.max(Direction.Axis.Y);
    }
}
