package com.vibeaddons.mixin.galaxyhand;

import com.vibeaddons.features.galaxyhand.GalaxyHandFeature;
import com.vibeaddons.features.galaxyhand.GalaxySettings;
import com.vibeaddons.features.galaxyhand.GalaxySync;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Armor render types use the NO_OVERLAY shader variant, which can't read the galaxy settings texture,
 * so galaxy armor fell back to the default style. While a galaxy body can be on screen, draw armor
 * with the equivalent entity render types (entityCutout is no-cull in 26.2), which do read it.
 */
@Mixin(RenderTypes.class)
public class ArmorRenderTypeMixin {
   private static boolean vibe$galaxyBodies() {
      return GalaxyHandFeature.INSTANCE.isEnabled() && GalaxySettings.get().wholeBody || GalaxySync.anyOthers();
   }

   @Inject(method = "armorCutoutNoCull", at = @At("HEAD"), cancellable = true, require = 0)
   private static void vibe$galaxyArmor(Identifier tex, CallbackInfoReturnable<RenderType> cir) {
      if (vibe$galaxyBodies()) {
         cir.setReturnValue(RenderTypes.entityCutout(tex));
      }
   }

   // 26.3 has no armorTranslucent render type, so this injector exists on 26.2 only.
   //#if MC < 26.3
   @Inject(method = "armorTranslucent", at = @At("HEAD"), cancellable = true, require = 0)
   private static void vibe$galaxyArmorTranslucent(Identifier tex, CallbackInfoReturnable<RenderType> cir) {
      if (vibe$galaxyBodies()) {
         cir.setReturnValue(RenderTypes.entityTranslucent(tex));
      }
   }
   //#endif
}
