package com.vibeaddons.mixin.packdisabler;

import com.vibeaddons.features.packdisabler.PackDisabler;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.FallbackResourceManager;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Pack Disabler: keeps vanilla (or your pack's) text colours unless "SkyBlock text colours" is on. */
@Mixin(FallbackResourceManager.class)
public abstract class TextShaderMixin {
   @Shadow
   public abstract List<Resource> getResourceStack(Identifier location);

   @Inject(method = "listResources", at = @At("RETURN"), cancellable = true, require = 0)
   private void vibeaddons$textShaders(CallbackInfoReturnable<Map<Identifier, Resource>> cir) {
      if (!PackDisabler.active() || PackDisabler.c().newTextColors) {
         return;
      }
      Map<Identifier, Resource> in = cir.getReturnValue();
      Map<Identifier, Resource> out = null;
      for (Identifier id : in.keySet()) {
         if (!PackDisabler.isTextShader(id)) {
            continue;
         }
         Resource cur = in.get(id);
         if (cur == null || !PackDisabler.PACK_ID.equals(cur.sourcePackId())) {
            continue;
         }
         if (out == null) {
            out = new HashMap<>(in);
         }
         Resource pick = null;
         for (Resource r : this.getResourceStack(id)) {
            if (!PackDisabler.PACK_ID.equals(r.sourcePackId())) {
               pick = r;
            }
         }
         if (pick == null) {
            out.remove(id);
         } else {
            out.put(id, pick);
         }
      }
      if (out != null) {
         cir.setReturnValue(out);
      }
   }
}
