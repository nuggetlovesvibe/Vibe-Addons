package com.vibeaddons.features.kuudra;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Kuudra: marks dropped supply crates (held by giants) and the spots to bring them to, with tracer lines. */
public final class KuudraWaypoints extends Feature {
   public static final KuudraWaypoints INSTANCE = new KuudraWaypoints();
   private volatile List<Vec3> supplies = List.of();
   private volatile List<Vec3> dropSpots = List.of();
   private boolean tracers = true;

   private KuudraWaypoints() {
      super("kuudrawaypoints", "Kuudra Waypoints", "Marks supply crates and where to drop them in Kuudra, with tracer lines", Category.COMBAT, false);
   }

   @Override
   public String icon() {
      return "⚑";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new VibeScreen("Kuudra Waypoints", parent) {
         @Override
         protected void buildRows() {
            this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
            this.rows.add(new Toggle("Tracer lines", () -> INSTANCE.tracers, v -> INSTANCE.tracers = v));
         }

         @Override
         protected void save() {
         }
      };
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.level == null || mc.player == null || mc.player.tickCount % 5 != 0) return;
         List<Vec3> sup = new ArrayList<>(), drop = new ArrayList<>();
         AABB area = mc.player.getBoundingBox().inflate(160);
         for (Entity e : mc.level.getEntities(mc.player, area, x -> true)) {
            if (e instanceof net.minecraft.world.entity.monster.Giant) {
               // the crate sits in the giant's raised hand, about 3.7 blocks to its side
               double yaw = Math.toRadians(e.getYRot() + 130);
               sup.add(new Vec3(e.getX() + 3.7 * Math.cos(yaw), 75, e.getZ() + 3.7 * Math.sin(yaw)));
            } else if (e.hasCustomName()) {
               String n = Skyblock.strip(e.getCustomName().getString());
               if (n.contains("BRING SUPPLY CHEST HERE") || n.contains("SUPPLIES NEEDED")) drop.add(e.position());
            }
         }
         this.supplies = sup;
         this.dropSpots = drop;
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (!this.isEnabled()) return;
         try {
            Minecraft mc = Minecraft.getInstance();
            Vec3 eye = mc.player == null ? null : mc.player.getEyePosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            for (Vec3 p : this.supplies) this.mark(ctx, p, eye, 0xFFFFFF, "§fSupply");
            for (Vec3 p : this.dropSpots) this.mark(ctx, p, eye, 0x55FF55, "§aDrop here");
         } catch (Throwable ignored) {
         }
      });
   }

   private void mark(net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext ctx, Vec3 p, Vec3 eye, int rgb, String label) {
      AABB box = new AABB(p.x - 0.5, p.y - 0.5, p.z - 0.5, p.x + 0.5, p.y + 0.5, p.z + 0.5);
      WorldBoxes.filled(ctx, box, 0x50000000 | rgb, true);
      WorldBoxes.outline(ctx, box, 0xFF000000 | rgb, 2.0F, true);
      WorldBoxes.text(ctx, p.add(0, 1.2, 0), label, 1.0F, true);
      if (this.tracers && eye != null) WorldBoxes.line(ctx, eye, p, 0xFF000000 | rgb, 1.5F, true);
   }
}
