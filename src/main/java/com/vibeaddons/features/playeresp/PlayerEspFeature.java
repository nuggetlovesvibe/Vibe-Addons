package com.vibeaddons.features.playeresp;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.util.PartyTracker;
import com.vibeaddons.core.util.SafeEvents;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class PlayerEspFeature extends Feature {
   public static final PlayerEspFeature INSTANCE = new PlayerEspFeature();

   private PlayerEspFeature() {
      super("player_esp", "Player ESP", "Highlights other players through walls with a glow, model fill and/or box.", Category.VISUAL, true);
   }

   public String icon() {
      return "☺";
   }

   public int iconColor() {
      return 0xFFFF77FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new PlayerEspScreen(parent);
   }

   public void init() {
      PlayerEspConfig.get();
      LivingEntityRenderLayerRegistrationCallback.EVENT.register((LivingEntityRenderLayerRegistrationCallback)(var0, var1, var2, var3) -> {
         if (var1 instanceof AvatarRenderer var4) {
            var2.register(new PlayerEspLayer(var4));
         }
      });
      SafeEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            renderBoxes(ctx);
         } catch (Throwable ignored) {
         }
      });
   }

   private static void renderBoxes(LevelRenderContext ctx) {
      PlayerEspConfig c = PlayerEspConfig.get();
      Minecraft mc = Minecraft.getInstance();
      if (!c.box || !INSTANCE.isEnabled() || mc.level == null) {
         return;
      }
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      long now = System.currentTimeMillis();
      for (Player p : mc.level.players()) {
         if (!shouldOutline(p)) {
            continue;
         }
         Vec3 pos = p.getPosition(pt);
         AABB box = p.getBoundingBox().move(pos.subtract(p.position())).inflate(0.05);
         int rgb = colourAt(now, 0.0);
         if (c.boxFill) {
            WorldBoxes.filled(ctx, box, 0x40000000 | rgb, true);
         }
         WorldBoxes.outline(ctx, box, 0xFF000000 | rgb, c.boxLineWidth, true);
      }
   }

   /** Glow outline (vanilla glowing effect) for this entity. */
   public static boolean shouldGlow(Entity e) {
      return PlayerEspConfig.get().glow && shouldOutline(e);
   }

   public static boolean shouldOutline(Entity var0) {
      try {
         if (var0 instanceof Player && INSTANCE.isEnabled()) {
            Minecraft var1 = Minecraft.getInstance();
            return var1.player != null && var0 != var1.player && var0.getUUID().version() == 4 && !var0.isSpectator() && targeted(var0.getName().getString());
         } else {
            return false;
         }
      } catch (Throwable var2) {
         return false;
      }
   }

   private static String cachedRaw;
   private static Set<String> cachedNames = Set.of();

   private static Set<String> names() {
      String raw = PlayerEspConfig.get().names;
      if (!raw.equals(cachedRaw)) {
         Set<String> set = new HashSet<>();
         for (String n : raw.split("[,\\s]+")) {
            if (!n.isEmpty()) {
               set.add(n.toLowerCase(Locale.ROOT));
            }
         }
         cachedNames = set;
         cachedRaw = raw;
      }
      return cachedNames;
   }

   /** Names typed in the settings, plus party members when Party ESP is on. With neither, every player. */
   private static boolean targeted(String name) {
      PlayerEspConfig c = PlayerEspConfig.get();
      Set<String> names = names();
      if (names.isEmpty() && !c.partyEsp) {
         return true;
      }
      if (names.contains(name.toLowerCase(Locale.ROOT))) {
         return true;
      }
      if (c.partyEsp) {
         for (String m : PartyTracker.MEMBERS) {
            if (m.equalsIgnoreCase(name)) {
               return true;
            }
         }
      }
      return false;
   }

   public static int colour() {
      return colourAt(System.currentTimeMillis(), 0.0);
   }

   /** Player ESP colour from the shared palette (Chroma cycles; var2 shifts its hue). */
   public static int colourAt(long var0, double var2) {
      return Palette.rgb(PlayerEspConfig.get().palette(), (float)var2);
   }
}
