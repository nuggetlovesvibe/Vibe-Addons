package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import net.minecraft.client.gui.screens.Screen;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.util.Dungeon;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Blood Camp helper: while clearing the blood mobs before the Blood Room, highlights the undead and draws a tracer to
 * the nearest one, so you can camp the spawn and kill them fast.
 */
public final class BloodCampHelper extends Feature {
   public static final BloodCampHelper INSTANCE = new BloodCampHelper();
   private final List<Integer> mobs = new ArrayList<>();

   private BloodCampHelper() {
      super("bloodcamp", "Blood Camp Helper", "Highlights the blood mobs and tracers the nearest one while you camp the blood room", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "♨";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
   }

   @Override
   public void init() {
      net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.level == null || mc.player == null || !Dungeon.inDungeon() || mc.player.tickCount % 3 != 0) {
            this.mobs.clear();
            return;
         }
         this.mobs.clear();
         AABB area = mc.player.getBoundingBox().inflate(40);
         for (Entity e : mc.level.getEntities(mc.player, area, x -> x instanceof Zombie && x.isAlive())) {
            // blood mobs are armoured zombies with no name tag
            if (e instanceof LivingEntity && !(e instanceof ArmorStand)) this.mobs.add(e.getId());
         }
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (!this.isEnabled() || this.mobs.isEmpty()) return;
         try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) return;
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            Vec3 eye = mc.player.getEyePosition(pt);
            Entity nearest = null;
            double best = Double.MAX_VALUE;
            for (int id : this.mobs) {
               Entity e = mc.level.getEntity(id);
               if (e == null) continue;
               Vec3 p = e.getPosition(pt);
               AABB box = e.getBoundingBox().move(p.subtract(e.position()));
               WorldBoxes.outline(ctx, box, Opts.color("bloodcamp", "color", 0xFFFF5555), 2.0F, true);
               double d = e.distanceToSqr(mc.player);
               if (d < best) {
                  best = d;
                  nearest = e;
               }
            }
            if (nearest != null) {
               if (Opts.b("bloodcamp", "tracer", true)) WorldBoxes.line(ctx, eye, nearest.getPosition(pt).add(0, nearest.getBbHeight() / 2, 0), Opts.color("bloodcamp", "color", 0xFFFF5555), 1.5F, true);
            }
         } catch (Throwable ignored) {
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("tracer", "Tracer to nearest", true).color("color", "Color", 0xFFFF5555));
   }
}
