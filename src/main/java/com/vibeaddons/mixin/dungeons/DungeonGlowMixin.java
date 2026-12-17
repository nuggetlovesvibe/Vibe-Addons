package com.vibeaddons.mixin.dungeons;

import com.vibeaddons.features.dungeons.StarMobHighlight;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Glow outline for Star Mob Highlight. */
@Mixin({Entity.class})
public class DungeonGlowMixin {
   @Inject(method = {"isCurrentlyGlowing"}, at = {@At("HEAD")}, cancellable = true)
   private void vibe$dungeonGlow(CallbackInfoReturnable<Boolean> cir) {
      if (StarMobHighlight.glowColor((Entity)(Object)this) != -1
         || com.vibeaddons.features.mobhighlight.MobHighlight.glowColor((Entity)(Object)this) != -1) {
         cir.setReturnValue(true);
      }
   }

   @Inject(method = {"getTeamColor"}, at = {@At("HEAD")}, cancellable = true)
   private void vibe$dungeonGlowColor(CallbackInfoReturnable<Integer> cir) {
      int c = StarMobHighlight.glowColor((Entity)(Object)this);
      if (c == -1) {
         c = com.vibeaddons.features.mobhighlight.MobHighlight.glowColor((Entity)(Object)this);
      }
      if (c != -1) {
         cir.setReturnValue(c);
      }
   }
}
