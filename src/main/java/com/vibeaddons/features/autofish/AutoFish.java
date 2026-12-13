package com.vibeaddons.features.autofish;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;

/**
 * Auto Fish: reels in when the "!!!" bite marker appears over your own bobber, after a random delay, and can cast
 * again. Off in Dungeons and Kuudra. Port of quoi!'s Auto Fish (jcnlk), GPL-3.0: see LICENSE-GPL-3.0.txt.
 */
public final class AutoFish extends Feature {
   public static final AutoFish INSTANCE = new AutoFish();
   private static final Set<String> NOT_RODS = Set.of("GRAPPLING_HOOK", "SOUL_WHIP", "FLAMING_FLAY");

   private int lastBite = -1;
   /** Time to reel in (0 = none), time to recast (0 = none). */
   private long reelAt;
   private long recastAt;
   private int hookId = -1;
   private int slot = -1;

   private AutoFish() {
      super("autofish", "Auto Fish", "Reels in on a bite after a random delay and casts again", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "🎣";
   }

   @Override
   public int iconColor() {
      return 0xFF55AAFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable t) {
            this.reset();
         }
      });
   }

   private void reset() {
      this.reelAt = 0;
      this.recastAt = 0;
      this.hookId = -1;
      this.slot = -1;
   }

   private static long delay(int a, int b) {
      int lo = Math.max(0, Math.min(a, b));
      int hi = Math.max(0, Math.max(a, b));
      if (lo >= hi) {
         return lo;
      }
      // Average of two rolls: most delays land near the middle.
      ThreadLocalRandom r = ThreadLocalRandom.current();
      return (r.nextLong(lo, hi + 1) + r.nextLong(lo, hi + 1)) / 2;
   }

   private boolean canFish(Minecraft mc) {
      LocalPlayer p = mc.player;
      return mc.gui.screen() == null && p.isAlive() && !p.isSpectator() && !p.isUsingItem()
         && p.getMainHandItem().getItem() instanceof FishingRodItem && !NOT_RODS.contains(ItemData.id(p.getMainHandItem()))
         && !Dungeon.inDungeon() && !Skyblock.area().contains("Kuudra");
   }

   private void tick(Minecraft mc) {
      if (!this.isEnabled() || mc.player == null || mc.level == null || mc.gameMode == null) {
         if (this.reelAt != 0 || this.recastAt != 0) {
            this.reset();
         }
         return;
      }
      LocalPlayer p = mc.player;
      long now = System.currentTimeMillis();
      FishingHook hook = p.fishing != null && p.fishing.isAlive() ? p.fishing : null;
      if (this.slot != -1 && (p.getInventory().getSelectedSlot() != this.slot || !this.canFish(mc))) {
         this.reset(); // swapped item, opened a menu...
         return;
      }
      if (this.reelAt != 0) {
         if (now >= this.reelAt) {
            this.reelAt = 0;
            if (hook != null && hook.getId() == this.hookId) {
               mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
               Config c = c();
               this.recastAt = c.recast ? now + delay(c.recastMin, c.recastMax) : 0;
               if (this.recastAt == 0) {
                  this.slot = -1;
               }
            } else {
               this.reset();
            }
         }
         return;
      }
      if (this.recastAt != 0) {
         if (now >= this.recastAt && hook == null) {
            this.recastAt = 0;
            this.slot = -1;
            mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
         }
         return;
      }
      if (hook == null || !this.canFish(mc)) {
         return;
      }
      // The bite marker is an invisible "!!!" armor stand right over the bobber.
      List<ArmorStand> stands = mc.level.getEntitiesOfClass(ArmorStand.class, hook.getBoundingBox().inflate(1.0, 2.0, 1.0),
         s -> s.isInvisible() && s.getCustomName() != null && "!!!".equals(Skyblock.strip(s.getCustomName().getString()).trim()));
      for (ArmorStand s : stands) {
         if (s.getId() == this.lastBite || !this.ownBite(mc, s, hook)) {
            continue;
         }
         this.lastBite = s.getId();
         this.hookId = hook.getId();
         this.slot = p.getInventory().getSelectedSlot();
         Config c = c();
         this.reelAt = now + Math.max(1, delay(c.reelMin, c.reelMax));
         return;
      }
   }

   /** The marker is closer to this bobber than to anyone else's. */
   private boolean ownBite(Minecraft mc, ArmorStand s, FishingHook hook) {
      if (Math.abs(s.getY() - hook.getY()) > 1.0) {
         return false;
      }
      double own = dist2(s, hook);
      if (own > 1.0) {
         return false;
      }
      for (FishingHook o : mc.level.getEntitiesOfClass(FishingHook.class, s.getBoundingBox().inflate(2.0))) {
         if (o != hook && o.isAlive() && Math.abs(s.getY() - o.getY()) <= 1.0 && dist2(s, o) <= own) {
            return false;
         }
      }
      return true;
   }

   private static double dist2(ArmorStand a, FishingHook b) {
      double dx = a.getX() - b.getX();
      double dz = a.getZ() - b.getZ();
      return dx * dx + dz * dz;
   }

   public static final class Config {
      private static Config instance;
      public int reelMin = 120;
      public int reelMax = 250;
      public boolean recast = true;
      public int recastMin = 250;
      public int recastMax = 450;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("autofish", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("autofish", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Auto Fish", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Slider("Reel delay min", 0, 1000, 10, () -> c.reelMin, v -> c.reelMin = (int)Math.round(v), v -> Math.round(v) + "ms"));
         this.rows.add(new Slider("Reel delay max", 0, 1000, 10, () -> c.reelMax, v -> c.reelMax = (int)Math.round(v), v -> Math.round(v) + "ms"));
         this.rows.add(new Toggle("Cast again", () -> c.recast, v -> c.recast = v));
         this.rows.add(new Slider("Recast delay min", 50, 1500, 10, () -> c.recastMin, v -> c.recastMin = (int)Math.round(v), v -> Math.round(v) + "ms"));
         this.rows.add(new Slider("Recast delay max", 50, 1500, 10, () -> c.recastMax, v -> c.recastMax = (int)Math.round(v), v -> Math.round(v) + "ms"));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
