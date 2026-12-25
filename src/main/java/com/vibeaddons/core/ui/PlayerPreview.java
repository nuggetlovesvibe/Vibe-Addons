package com.vibeaddons.core.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Your own character inside a settings screen, with everything the cosmetics add. */
public final class PlayerPreview {
   private PlayerPreview() {
   }

   /** Draws the player in the box, turned by spin degrees (0 = seen from behind). */
   public static void draw(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, float spin) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer p = mc.player;
      if (p == null) {
         return;
      }
      try {
         EntityRenderState st = mc.getEntityRenderDispatcher().getRenderer(p).createRenderState(p, 1.0F);
         st.nameTag = null;
         if (st instanceof LivingEntityRenderState l) {
            l.bodyRot = spin;
            l.yRot = 0.0F;
            l.xRot = 0.0F;
         }
         float size = (y1 - y0) * 0.4F;
         Vector3f offset = new Vector3f(0.0F, p.getBbHeight() / 2.0F + 0.0625F * p.getScale(), 0.0F);
         Quaternionf cam = new Quaternionf().rotateX(8.0F * (float)(Math.PI / 180.0));
         Quaternionf rot = new Quaternionf().rotateZ((float)Math.PI).mul(cam);
         g.entity(st, size / p.getScale(), offset, rot, cam, x0, y0, x1, y1);
      } catch (Throwable ignored) {
      }
   }
}
