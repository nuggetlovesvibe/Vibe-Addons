package com.vibeaddons.features.catcosmetics;

import com.vibeaddons.core.CosmeticFlags;
import com.vibeaddons.core.ui.Palette;
import net.minecraft.client.Minecraft;

/**
 * Cat Ears / Cat Tail bits in the shared cosmetic flags, so other Vibe Addons users see them.
 * Bit 10 = ears on, bits 11-19 = ear colour; bit 20 = tail on, bits 21-29 = tail colour.
 * Colours travel as 9-bit RGB (3 bits a channel); size and inner/tip colours stay local.
 */
public final class CatSync {
   public static final int EARS = 1 << 10;
   public static final int TAIL = 1 << 20;

   private CatSync() {
   }

   static int pack9(int rgb) {
      return (rgb >> 21 & 7) << 6 | (rgb >> 13 & 7) << 3 | (rgb >> 5 & 7);
   }

   static int unpack9(int c) {
      return ch(c >> 6 & 7) << 16 | ch(c >> 3 & 7) << 8 | ch(c & 7);
   }

   private static int ch(int v) {
      return v * 255 / 7;
   }

   /** Your bits for the shared flags. */
   public static int flags() {
      CatConfig c = CatConfig.get();
      int f = 0;
      if (CatEars.INSTANCE.isEnabled()) {
         f |= EARS | pack9(Palette.rgb(c.earColor)) << 11;
      }
      if (CatTail.INSTANCE.isEnabled()) {
         f |= TAIL | pack9(Palette.rgb(c.tailColor)) << 21;
      }
      return f;
   }

   static boolean self(int entityId) {
      Minecraft mc = Minecraft.getInstance();
      return mc.player != null && mc.player.getId() == entityId;
   }

   /** Ear colour (RGB) for a rendered player, or -1 for no ears. */
   static int earColor(int entityId) {
      if (self(entityId)) {
         return CatEars.INSTANCE.isEnabled() ? Palette.rgb(CatConfig.get().earColor) : -1;
      }
      if (!CatConfig.get().earShowOthers) {
         return -1;
      }
      int f = CosmeticFlags.of(entityId);
      return (f & EARS) == 0 ? -1 : unpack9(f >> 11 & 511);
   }

   /** Tail colour (RGB) for a rendered player, or -1 for no tail. */
   static int tailColor(int entityId) {
      if (self(entityId)) {
         return CatTail.INSTANCE.isEnabled() ? Palette.rgb(CatConfig.get().tailColor) : -1;
      }
      if (!CatConfig.get().tailShowOthers) {
         return -1;
      }
      int f = CosmeticFlags.of(entityId);
      return (f & TAIL) == 0 ? -1 : unpack9(f >> 21 & 511);
   }
}
