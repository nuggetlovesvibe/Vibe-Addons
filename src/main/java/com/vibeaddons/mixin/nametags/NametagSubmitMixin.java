package com.vibeaddons.mixin.nametags;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vibeaddons.features.nametags.NametagTweaks;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({SubmitNodeCollection.class})
public class NametagSubmitMixin {
   @Inject(method = {"submitNameTag"}, at = {@At("HEAD")})
   private void vibe$tagStart(PoseStack pose, Vec3 pos, int y, Component name, boolean seeThrough, int light, CameraRenderState cam, CallbackInfo ci) {
      NametagTweaks.drawingTag = true;
   }

   @Inject(method = {"submitNameTag"}, at = {@At("RETURN")})
   private void vibe$tagEnd(PoseStack pose, Vec3 pos, int y, Component name, boolean seeThrough, int light, CameraRenderState cam, CallbackInfo ci) {
      NametagTweaks.drawingTag = false;
   }
}
