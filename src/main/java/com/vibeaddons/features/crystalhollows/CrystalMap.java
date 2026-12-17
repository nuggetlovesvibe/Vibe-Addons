package com.vibeaddons.features.crystalhollows;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.util.Skyblock;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.Vec3;

/** Crystal Hollows map: a small map of the four zones with you and your marked places on it. */
public final class CrystalMap extends Feature {
   public static final CrystalMap INSTANCE = new CrystalMap();
   private static final int SIZE = 80;
   /** The Hollows run from 202 to 823 on x and z; the zones meet at 513. */
   private static final double MIN = 202, MAX = 823;

   public static final class Cfg {
      private static Cfg instance;
      public HudPos pos = new HudPos(0.88F, 0.05F);

      static Cfg get() {
         if (instance == null) instance = com.vibeaddons.core.JsonConfig.load("crystalmap", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         com.vibeaddons.core.JsonConfig.save("crystalmap", this);
      }
   }

   private CrystalMap() {
      super("crystalmap", "Crystal Hollows Map", "A small map of the Crystal Hollows zones with you and your marked places", Category.MINING, false);
   }

   @Override
   public String icon() {
      return "▦";
   }

   @Override
   public void init() {
      HudLayout.register(new PosElement("Crystal Hollows Map", () -> Cfg.get().pos, new HudPos(0.88F, 0.05F), () -> SIZE, () -> SIZE,
         g -> this.draw(g, true), () -> Cfg.get().save(), this::isEnabled));
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("crystalmap"), (g, d) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen || !Skyblock.area().contains("Crystal Hollows")) return;
         HudPos p = Cfg.get().pos;
         int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(p.x(w), p.y(h));
         g.pose().scale(p.scale, p.scale);
         this.draw(g, false);
         g.pose().popMatrix();
      });
   }

   private static int px(double v) {
      return (int) Math.round((Math.max(MIN, Math.min(MAX, v)) - MIN) / (MAX - MIN) * SIZE);
   }

   private void draw(GuiGraphicsExtractor g, boolean preview) {
      int half = SIZE / 2;
      g.fill(0, 0, half, half, 0xA0228B22);          // Jungle (north-west)
      g.fill(half, 0, SIZE, half, 0xA0228B8B);       // Mithril Deposits (north-east)
      g.fill(0, half, half, SIZE, 0xA0B8860B);       // Goblin Holdout (south-west)
      g.fill(half, half, SIZE, SIZE, 0xA0708090);    // Precursor Remnants (south-east)
      int mid = px(MIN + (MAX - MIN) / 2);
      g.fill(mid - 6, mid - 6, mid + 6, mid + 6, 0xC0FF4500); // Magma Fields (centre, below)
      Minecraft mc = Minecraft.getInstance();
      synchronized (CrystalWaypoints.INSTANCE.found()) {
         for (Map.Entry<String, Vec3> e : CrystalWaypoints.INSTANCE.found().entrySet()) {
            int x = px(e.getValue().x), z = px(e.getValue().z);
            g.fill(x - 1, z - 1, x + 2, z + 2, 0xFFFFFF55);
         }
      }
      int x = preview || mc.player == null ? half : px(mc.player.getX());
      int z = preview || mc.player == null ? half : px(mc.player.getZ());
      g.fill(x - 2, z - 2, x + 2, z + 2, 0xFFFFFFFF);
      g.fill(0, 0, SIZE, 1, 0xFF000000);
      g.fill(0, SIZE - 1, SIZE, SIZE, 0xFF000000);
      g.fill(0, 0, 1, SIZE, 0xFF000000);
      g.fill(SIZE - 1, 0, SIZE, SIZE, 0xFF000000);
   }
}
