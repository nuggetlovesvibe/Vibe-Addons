package com.vibeaddons.mixin.bighitboxes;

import com.vibeaddons.features.dungeons.BigHitboxes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Big Hitboxes: the ray that decides which block you're aiming at. Collision rays are left alone. */
@Mixin(ClipContext.class)
public abstract class ClipContextMixin {
   @Shadow @Final private ClipContext.Block block;
   @Shadow @Final private CollisionContext collisionContext;

   @Inject(method = "getBlockShape", at = @At("RETURN"), cancellable = true)
   private void vibe$bigHitbox(BlockState state, BlockGetter level, BlockPos pos, CallbackInfoReturnable<VoxelShape> cir) {
      if (this.block == ClipContext.Block.OUTLINE) {
         VoxelShape vanilla = cir.getReturnValue();
         VoxelShape shape = BigHitboxes.resize(vanilla, state, level, pos, this.collisionContext);
         if (shape != vanilla) {
            cir.setReturnValue(shape);
         }
      }
   }
}
