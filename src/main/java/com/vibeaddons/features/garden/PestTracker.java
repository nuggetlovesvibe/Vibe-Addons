package com.vibeaddons.features.garden;

import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import net.minecraft.client.gui.screens.Screen;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Pest tracker: finds Garden pests (their name tag has the ൠ mark), boxes them and draws a line to each. */
public final class PestTracker extends Feature {
   public static final PestTracker INSTANCE = new PestTracker();
   private volatile List<Integer> pests = List.of();

   private PestTracker() {
      super("pesttracker", "Pest Tracker", "Marks Garden pests through walls with a line to each one", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "ൠ";
   }

   @Override
   public int iconColor() {
      return 0xFF55FF55;
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.level == null || mc.player == null || mc.player.tickCount % 10 != 0) return;
         if (!Skyblock.area().contains("Garden")) {
            this.pests = List.of();
            return;
         }
         List<Integer> found = new ArrayList<>();
         for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(250), x -> x.hasCustomName())) {
            if (e.getCustomName().getString().contains("ൠ")) found.add(e.getId());
         }
         this.pests = found;
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         List<Integer> list = this.pests;
         if (!this.isEnabled() || list.isEmpty()) return;
         try {
            Minecraft mc = Minecraft.getInstance();
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            Vec3 eye = mc.player.getEyePosition(pt);
            for (int id : list) {
               Entity e = mc.level.getEntity(id);
               if (e == null) continue;
               Vec3 p = e.getPosition(pt);
               AABB box = new AABB(p.x - 0.5, p.y - 1.5, p.z - 0.5, p.x + 0.5, p.y - 0.5, p.z + 0.5);
               WorldBoxes.outline(ctx, box, Opts.color("pesttracker", "color", 0xFF55FF55), 2.0F, true);
               if (Opts.b("pesttracker", "lines", true)) WorldBoxes.line(ctx, eye, p.add(0, -1, 0), Opts.color("pesttracker", "color", 0xFF55FF55), 1.5F, true);
            }
         } catch (Throwable ignored) {
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("lines", "Tracer lines", true).color("color", "Color", 0xFF55FF55));
   }
}
