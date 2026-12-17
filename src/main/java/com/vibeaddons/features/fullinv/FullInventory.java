package com.vibeaddons.features.fullinv;

import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import net.minecraft.client.gui.screens.Screen;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.Skyblock;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Full Inventory Warning: a big "Inventory Full!" and a sound when your last free slot fills up. */
public final class FullInventory extends Feature {
   public static final FullInventory INSTANCE = new FullInventory();
   private boolean full;
   private long shownAt;

   private FullInventory() {
      super("fullinventory", "Full Inventory Warning", "Warns you with a title and a sound when your inventory fills up", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "▣";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.player == null || mc.player.tickCount % 10 != 0 || (Opts.b("fullinventory", "sbonly", true) && !Skyblock.inSkyblock())) return;
         var inv = mc.player.getInventory();
         boolean nowFull = true;
         for (int i = 0; i < 36; i++) {
            if (inv.getItem(i).isEmpty()) {
               nowFull = false;
               break;
            }
         }
         if (nowFull && !this.full) {
            this.shownAt = System.currentTimeMillis();
            if (Opts.b("fullinventory", "sound", true)) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 0.5F, 1.0F));
         }
         this.full = nowFull;
      });
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("fullinventory"), (g, d) -> {
         if (!this.isEnabled() || !this.full || System.currentTimeMillis() - this.shownAt > (long)(Opts.n("fullinventory", "secs", 3) * 1000)) return;
         Minecraft mc = Minecraft.getInstance();
         String s = "§c§lInventory Full!";
         int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(w / 2.0F, h / 3.0F);
         float sc = (float)Opts.n("fullinventory", "scale", 2.5);
         g.pose().scale(sc, sc);
         g.text(mc.font, s, -mc.font.width(s) / 2, 0, 0xFFFFFFFF, true);
         g.pose().popMatrix();
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("sound", "Play sound", true).slider("secs", "Show for", 1, 10, 0.5, 3, v -> v + "s").slider("scale", "Text size", 1, 4, 0.1, 2.5, v -> String.format(java.util.Locale.ROOT, "%.1fx", v)).toggle("sbonly", "SkyBlock only", true));
   }
}
