package com.vibeaddons.features.floor7;

import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.util.Skyblock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;

/** Small shared helpers for the Floor 7 features. */
public final class F7Util {
   private F7Util() {
   }

   /** A palette colour with an opacity in percent. */
   public static int argb(int palette, int alphaPct) {
      int a = Math.round(Math.max(0, Math.min(100, alphaPct)) * 2.55F);
      return a << 24 | Palette.rgb(palette, (System.currentTimeMillis() % 4000L) / 4000.0F);
   }

   public static String text(Component c) {
      return Skyblock.strip(c.getString()).trim();
   }

   public static void sound(SoundEvent s, float pitch, float volume) {
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
   }

   public static String self() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player == null ? "" : mc.player.getName().getString();
   }

   public static String secs(double ticks) {
      return String.format(java.util.Locale.ROOT, "%.2f", ticks / 20.0);
   }

   /** §a / §6 / §c by how much of max is left. */
   public static String byLeft(double v, double max) {
      return v >= max * 0.66 ? "§a" : v >= max * 0.33 ? "§6" : "§c";
   }
}
