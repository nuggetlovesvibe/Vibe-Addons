package com.vibeaddons.features.carnival;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.tunnelmaps.Area;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/** Carnival helpers: Zombie Shootout targets coloured by the points they give. */
public final class Carnival extends Feature {
   public static final Carnival INSTANCE = new Carnival();

   private Carnival() {
      super("carnivalhelper", "Carnival Helper", "Zombie Shootout: outlines zombies by helmet tier (diamond gives the most points) with the tier above them", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "🎪";
   }

   static boolean atCarnival() {
      if (Skyblock.area().contains("Carnival")) return true;
      for (String l : Area.sidebarLines()) {
         String p = Skyblock.strip(l);
         if (p.contains("Shootout") || p.contains("Carnival")) return true;
      }
      return false;
   }

   @Override
   public void init() {
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (!this.isEnabled() || !Skyblock.inSkyblock() || !atCarnival()) return;
         try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) return;
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            for (Zombie z : mc.level.getEntitiesOfClass(Zombie.class, mc.player.getBoundingBox().inflate(64.0), z -> z.isAlive())) {
               ItemStack head = z.getItemBySlot(EquipmentSlot.HEAD);
               int col;
               String pts;
               if (head.is(Items.DIAMOND_HELMET)) { col = 0x55FFFF; pts = "Diamond"; }
               else if (head.is(Items.GOLDEN_HELMET)) { col = 0xFFAA00; pts = "Gold"; }
               else if (head.is(Items.IRON_HELMET)) { col = 0xDDDDDD; pts = "Iron"; }
               else if (head.is(Items.LEATHER_HELMET)) { col = 0xAA5500; pts = "Leather"; }
               else continue;
               AABB box = z.getBoundingBox().move(z.getPosition(pt).subtract(z.position()));
               WorldBoxes.outline(ctx, box, col | 0xFF000000, 2.0F, true);
               WorldBoxes.text(ctx, z.getPosition(pt).add(0, z.getBbHeight() + 0.6, 0), pts, col, 1.0F, true);
            }
         } catch (Throwable ignored) {
         }
      });
   }
}
