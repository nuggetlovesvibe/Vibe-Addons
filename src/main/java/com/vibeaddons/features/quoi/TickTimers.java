package com.vibeaddons.features.quoi;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.F7;
import com.vibeaddons.core.util.Skyblock;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.screens.Screen;

/**
 * Floor 7 server tick timers (Storm pad, Goldor start and death tick), ported from quoi! by jcnlk
 * (https://github.com/jcnlk/quoi, GPL-3.0, see LICENSE-GPL-3.0.txt here).
 */
public final class TickTimers extends Feature {
   public static final TickTimers INSTANCE = new TickTimers();
   private static final int GOLDOR_START = 64;
   private int pad = -1;
   private int goldor = -1;
   private int goldorStart = -1;
   private int death = -1;
   /** Maxor's intro, in server ticks (value from NoammAddons). */
   private static final int MAXOR_START = 83;
   private int maxor = -1;
   private Object level;

   private TickTimers() {
      super("ticktimers", "Tick Timers", "Server tick timers: death tick, Maxor start, Storm pad, Goldor start and Goldor death tick", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "⏱";
   }

   @Override
   public int iconColor() {
      return 0xFF63E6BE;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   private static String fmt(int t, int max) {
      String col = t >= max * 0.66 ? "§a" : t >= max * 0.33 ? "§6" : "§c";
      return col + (c().ticks ? String.valueOf(t) : String.format(Locale.ROOT, "%.2f", t / 20.0));
   }

   private void reset() {
      this.pad = -1;
      this.goldor = -1;
      this.goldorStart = -1;
      this.death = -1;
      this.maxor = -1;
   }

   @Override
   public void init() {
      Config.get();
      TextHud.register("Pad Tick", "ticktimers_pad", () -> c().padPos, new HudPos(0.47F, 0.58F), () -> this.isEnabled() && c().padTimer, () -> c().save(),
         () -> c().box, () -> c().opacity, preview -> preview || this.pad >= 0 ? List.of("§bPad: " + fmt(preview ? 15 : this.pad, 20)) : List.of());
      TextHud.register("Death Tick", "ticktimers_death", () -> c().deathPos, new HudPos(0.47F, 0.54F), () -> this.isEnabled() && c().deathTimer, () -> c().save(),
         () -> c().box, () -> c().opacity, preview -> preview ? List.of("§cDeath: " + fmt(15, 40))
            : this.death >= 0 && com.vibeaddons.core.util.Dungeon.inClear() ? List.of("§cDeath: " + fmt(this.death, 40)) : List.of());
      TextHud.register("Maxor Start", "ticktimers_maxor", () -> c().maxorPos, new HudPos(0.47F, 0.50F), () -> this.isEnabled() && c().maxorTimer, () -> c().save(),
         () -> c().box, () -> c().opacity, preview -> preview || this.maxor >= 0 ? List.of("§5Maxor starts: " + fmt(preview ? 60 : this.maxor, MAXOR_START)) : List.of());
      TextHud.register("Goldor Tick", "ticktimers_goldor", () -> c().goldorPos, new HudPos(0.47F, 0.62F), () -> this.isEnabled() && c().goldorTimer, () -> c().save(),
         () -> c().box, () -> c().opacity, preview -> {
            if (preview) {
               return List.of("§6Goldor: " + fmt(40, 60));
            }
            if (this.goldorStart >= 0 && c().goldorStartTimer) {
               return List.of("§6Goldor starts: " + fmt(this.goldorStart, GOLDOR_START));
            }
            return this.goldor >= 0 ? List.of("§6Goldor: " + fmt(this.goldor, 60)) : List.of();
         });
      F7.SERVER_TICK.add(() -> {
         if (!this.isEnabled()) {
            return;
         }
         if (this.goldorStart >= 0) {
            this.goldorStart--;
            if (this.goldorStart < 0) {
               this.goldor = 60;
            }
         } else if (this.goldor >= 0) {
            this.goldor = this.goldor == 0 ? 60 : this.goldor - 1;
         }
         if (this.death >= 0) {
            this.death = this.death == 0 ? 39 : this.death - 1;
         }
         if (this.maxor >= 0) {
            this.maxor--;
         }
         if (this.pad >= 0) {
            this.pad = this.pad == 0 ? 20 : this.pad - 1;
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.level != this.level) {
            this.level = mc.level;
            this.reset();
         }
      });
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.isEnabled()) {
            return;
         }
         String line = Skyblock.strip(msg.getString()).trim();
         if (line.startsWith("[NPC] Mort: Here, I found this map") && this.death < 0) {
            this.death = 39; // respawns happen on a 2 second (40 tick) cycle from the run start
         }
         if (line.equals("[BOSS] Maxor: WELL! WELL! WELL! LOOK WHO'S HERE!")) {
            this.maxor = MAXOR_START;
         }
         if (!F7.inBoss()) {
            return;
         }
         switch (Skyblock.strip(msg.getString()).trim()) {
            case "[BOSS] Storm: Pathetic Maxor, just like expected." -> this.pad = 20;
            case "[BOSS] Storm: I should have known that I stood no chance." -> {
               this.pad = -1;
               this.goldorStart = GOLDOR_START;
            }
            case "[BOSS] Goldor: Who dares trespass into my domain?" -> {
               if (this.goldor < 0 && this.goldorStart < 0) {
                  this.goldor = 60;
               }
            }
            case "The Core entrance is opening!" -> {
               this.goldor = -1;
               this.goldorStart = -1;
            }
            default -> {
            }
         }
      });
   }

   public static final class Config {
      private static Config instance;
      public boolean ticks = false;
      public boolean padTimer = true;
      public boolean goldorTimer = true;
      public boolean goldorStartTimer = true;
      public boolean deathTimer = true;
      public boolean maxorTimer = true;
      public HudPos maxorPos = new HudPos(0.47F, 0.50F);
      public HudPos deathPos = new HudPos(0.47F, 0.54F);
      public boolean box = true;
      public int opacity = 60;
      public HudPos padPos = new HudPos(0.47F, 0.58F);
      public HudPos goldorPos = new HudPos(0.47F, 0.62F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("ticktimers", Config.class, Config::new);
            Config d = new Config();
            if (instance.padPos == null) instance.padPos = d.padPos;
            if (instance.goldorPos == null) instance.goldorPos = d.goldorPos;
            if (instance.deathPos == null) instance.deathPos = d.deathPos;
            if (instance.maxorPos == null) instance.maxorPos = d.maxorPos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("ticktimers", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Tick Timers", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Show in ticks (not seconds)", () -> c.ticks, v -> c.ticks = v));
         this.rows.add(new Toggle("Death tick (clear)", () -> c.deathTimer, v -> c.deathTimer = v));
         this.rows.add(new Toggle("Maxor start timer", () -> c.maxorTimer, v -> c.maxorTimer = v));
         this.rows.add(new Toggle("Storm pad timer", () -> c.padTimer, v -> c.padTimer = v));
         this.rows.add(new Toggle("Goldor death tick", () -> c.goldorTimer, v -> c.goldorTimer = v));
         this.rows.add(new Toggle("Goldor start timer", () -> c.goldorStartTimer, v -> c.goldorStartTimer = v));
         this.rows.add(new Toggle("Background box", () -> c.box, v -> c.box = v));
         this.rows.add(new Slider("Box opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
