// Minecraft 26.3 version: shader sources are read with Resource.readAllAsString() in ShaderManager.loadShader
// (the GLSL preprocessor step is gone), so the Galaxy Hand patch wraps that read instead.
package com.vibeaddons.mixin.galaxyhand;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.vibeaddons.features.galaxyhand.ShaderPatcher;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ShaderManager.class)
public class ShaderManagerMixin {
   @WrapOperation(method = "loadShader", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/Resource;readAllAsString()Ljava/lang/String;"))
   private static String galaxyhand$patchSource(Resource resource, Operation<String> original, @Local(argsOnly = true) Identifier location) {
      String source = original.call(resource);
      try {
         return ShaderPatcher.patch(location.getPath(), source);
      } catch (Throwable t) {
         return source;
      }
   }

   @WrapOperation(method = "loadInclude", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/Resource;readAllAsString()Ljava/lang/String;"))
   private static String galaxyhand$patchInclude(Resource resource, Operation<String> original, @Local(argsOnly = true) Identifier location) {
      String source = original.call(resource);
      try {
         return ShaderPatcher.patchInclude(location.getPath(), source);
      } catch (Throwable t) {
         return source;
      }
   }
}
