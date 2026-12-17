package com.vibeaddons.features.galaxyhand;

import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.HudMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public final class GalaxyWhitelist {
   private GalaxyWhitelist() {
   }

   public static String idOf(ItemStack stack) {
      if (stack != null && !stack.isEmpty()) {
         try {
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            if (data != null) {
               String id = data.tag.getStringOr("id", "");
               if (!id.isEmpty()) {
                  return id;
               }
            }
         } catch (Throwable var3) {
         }

         return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
      } else {
         return null;
      }
   }

   public static boolean isWhitelisted(ItemStack stack) {
      String id = idOf(stack);
      return id != null && GalaxySettings.get().whitelist.contains(id);
   }

   public static void toggleHeldItem() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         ItemStack stack = mc.player.getMainHandItem();
         String id = idOf(stack);
         if (id == null) {
            HudMessage.show((Draw.title("§dGalaxy Hand: §7hold an item to whitelist it")));
         } else {
            GalaxySettings s = GalaxySettings.get();
            String name = stack.getHoverName().getString();
            int i = s.whitelist.indexOf(id);
            if (i >= 0) {
               s.whitelist.remove(i);
               if (i < s.whitelistNames.size()) {
                  s.whitelistNames.remove(i);
               }

               HudMessage.show((Draw.title("§dGalaxy Hand: §fremoved §r" + name + " §ffrom the whitelist (galaxy on)")));
            } else {
               s.whitelist.add(id);
               s.whitelistNames.add(name);
               HudMessage.show((Draw.title("§dGalaxy Hand: §fadded §r" + name + " §fto the whitelist (galaxy off)")));
            }

            s.save();
         }
      }
   }

   public static void remove(int index) {
      GalaxySettings s = GalaxySettings.get();
      if (index >= 0 && index < s.whitelist.size()) {
         s.whitelist.remove(index);
         if (index < s.whitelistNames.size()) {
            s.whitelistNames.remove(index);
         }

         s.save();
      }
   }
}
