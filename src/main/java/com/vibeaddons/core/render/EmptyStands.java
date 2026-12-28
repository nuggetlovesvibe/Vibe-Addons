package com.vibeaddons.core.render;

import com.vibeaddons.features.dungeons.HideDungeonTags;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * Armor stands with nothing to see: invisible, holding and wearing nothing, and with no name shown (or one that Hide
 * Dungeon Tags hides). Hypixel uses them for every damage number and mob tag, and the game does nearly all the work of
 * drawing each one before finding out that nothing is left to draw.
 */
public final class EmptyStands {
   private static final EquipmentSlot[] SLOTS = EquipmentSlot.values();

   private EmptyStands() {
   }

   /** True when drawing this entity would put nothing on the screen. */
   public static boolean nothingToDraw(Entity e) {
      if (!(e instanceof ArmorStand stand) || !stand.isInvisible() || stand.isCustomNameVisible() && !HideDungeonTags.hide(stand)) {
         return false;
      }
      for (EquipmentSlot slot : SLOTS) {
         if (!stand.getItemBySlot(slot).isEmpty()) {
            return false;
         }
      }
      Minecraft mc = Minecraft.getInstance();
      // Spectators and teammates can see invisible stands faintly.
      return mc.player != null && stand.isInvisibleTo(mc.player) && !stand.displayFireAnimation() && !mc.shouldEntityAppearGlowing(stand);
   }
}
