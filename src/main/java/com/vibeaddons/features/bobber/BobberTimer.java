package com.vibeaddons.features.bobber;

import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import net.minecraft.client.gui.screens.Screen;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.util.Skyblock;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.Vec3;

/** Bobber Timer: shows how long your bobber has been out above it, and turns red with "!!!" when a fish bites. */
public final class BobberTimer extends Feature {
   public static final BobberTimer INSTANCE = new BobberTimer();
   private int hookId = -1;
   private long castAt;

   private BobberTimer() {
      super("bobbertimer", "Bobber Timer", "Shows how long your fishing bobber has been out, and when a fish bites", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "⚓";
   }

   @Override
   public void init() {
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.level == null) return;
         FishingHook hook = mc.player.fishing;
         if (hook == null) {
            this.hookId = -1;
            return;
         }
         if (hook.getId() != this.hookId) {
            this.hookId = hook.getId();
            this.castAt = System.currentTimeMillis();
         }
         try {
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            Vec3 p = hook.getPosition(pt);
            boolean bite = false;
            for (Entity e : mc.level.getEntities(hook, hook.getBoundingBox().inflate(1.5, 3, 1.5), x -> x.hasCustomName())) {
               if (Skyblock.strip(e.getCustomName().getString()).contains("!!!")) {
                  bite = true;
                  break;
               }
            }
            double secs = (System.currentTimeMillis() - this.castAt) / 1000.0;
            String t = bite ? "§c§l!!! §c" : "§e";
            if (!Opts.b("bobbertimer", "timer", true) && !bite) return;
            String body = Opts.b("bobbertimer", "timer", true) ? String.format(Locale.ROOT, "%.1fs", secs) : "";
            WorldBoxes.text(ctx, p.add(0, 0.9, 0), t + body, (float)Opts.n("bobbertimer", "scale", 1.2), true);
         } catch (Throwable ignored) {
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("timer", "Show seconds (off = bite alert only)", true).slider("scale", "Text size", 0.5, 3, 0.1, 1.2, v -> String.format(java.util.Locale.ROOT, "%.1fx", v)));
   }
}
