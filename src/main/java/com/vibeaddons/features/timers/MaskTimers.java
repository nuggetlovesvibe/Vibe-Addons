package com.vibeaddons.features.timers;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.Bubble;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Cooldowns for the life-saving items (Bonzo's Mask, Spirit Mask, Phoenix pet), in the spirit of wabisabi's mask
 * timers. Written from scratch: starts each timer from the item's "saved your life" message.
 */
public final class MaskTimers extends Feature {
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_BONZO_SAVED = java.util.regex.Pattern.compile("^Your (?:⚚ )?Bonzo's Mask saved your life!$");
   public static final MaskTimers INSTANCE = new MaskTimers();
   private final Bubble bubble = new Bubble("☃", () -> c().bubble, () -> c().bubblePos);
   /** Ready-at times in ms: Bonzo, Spirit, Phoenix. */
   private final long[] readyAt = new long[3];
   private final long[] invulnUntil = new long[3];
   private final boolean[] used = new boolean[3];
   private static final String[] NAMES = {"Bonzo", "Spirit", "Phoenix"};
   private static final String[] COLORS = {"§9", "§5", "§c"};

   private MaskTimers() {
      super("masktimers", "Mask Timers", "Cooldown timers for Bonzo's Mask, Spirit Mask and Phoenix, with ready alerts", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "☃";
   }

   @Override
   public int iconColor() {
      return 0xFFB197FC;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   private void proc(int i, int cooldownSecs, int invulnSecs) {
      long now = System.currentTimeMillis();
      this.readyAt[i] = now + cooldownSecs * 1000L;
      this.invulnUntil[i] = now + invulnSecs * 1000L;
      this.used[i] = true;
      if (c().procBubble) {
         this.bubble.show(COLORS[i] + "§l" + NAMES[i] + " Procced!", "§fBack in " + cooldownSecs + "s");
      }
   }

   private boolean shown(int i) {
      Config c = c();
      return i == 0 ? c.bonzo : i == 1 ? c.spirit : c.phoenix;
   }

   @Override
   public void init() {
      Config.get();
      this.bubble.register("Mask Alerts", "masktimers_bubble", this::isEnabled, () -> c().save(), "§9§lBonzo Procced!", "§fBack in 180s", new HudPos(0.40F, 0.15F));
      TextHud.register("Mask Timers", "masktimers_hud", () -> c().pos, new HudPos(0.01F, 0.60F), () -> this.isEnabled() && c().hud, () -> c().save(),
         () -> c().box, () -> c().opacity, preview -> {
            List<String> out = new ArrayList<>();
            long now = System.currentTimeMillis();
            for (int i = 0; i < 3; i++) {
               if (!this.shown(i)) {
                  continue;
               }
               long left = preview ? (i == 0 ? 0 : i == 1 ? 12000 : 41000) : this.readyAt[i] - now;
               if (!preview && !this.used[i] && c().hideUnused) {
                  continue;
               }
               boolean inv = !preview && this.invulnUntil[i] > now;
               String v = inv ? "§e§lINVULN " + String.format(Locale.ROOT, "%.1fs", (this.invulnUntil[i] - now) / 1000.0)
                  : left <= 0 ? "§aReady" : "§c" + String.format(Locale.ROOT, "%.1fs", left / 1000.0);
               out.add(COLORS[i] + NAMES[i] + ": " + v);
            }
            return out;
         });
      net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled()) {
            return;
         }
         long now = System.currentTimeMillis();
         for (int i = 0; i < 3; i++) {
            if (this.used[i] && this.readyAt[i] > 0 && now >= this.readyAt[i]) {
               this.readyAt[i] = 0;
               if (c().readyBubble && this.shown(i)) {
                  this.bubble.show(COLORS[i] + "§l" + NAMES[i] + " Ready", "§fYou're covered again");
               }
            }
         }
      });
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.isEnabled()) {
            return;
         }
         String s = Skyblock.strip(msg.getString()).trim();
         if (RX_BONZO_SAVED.matcher(s).matches()) {
            this.proc(0, s.contains("⚚") ? c().bonzoStarCd : c().bonzoCd, 3);
         } else if (s.equals("Second Wind Activated! Your Spirit Mask saved your life!")) {
            this.proc(1, 30, 3);
         } else if (s.equals("Your Phoenix Pet saved you from certain death!")) {
            this.proc(2, 60, 4);
         }
      });
      net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(new java.util.function.Consumer<Minecraft>() {
         private Object level;

         @Override
         public void accept(Minecraft mc) {
            if (mc.level != this.level && mc.level != null && this.level != null && c().resetOnWorld) {
               java.util.Arrays.fill(MaskTimers.this.used, false);
               java.util.Arrays.fill(MaskTimers.this.readyAt, 0);
            }
            this.level = mc.level;
         }
      }::accept);
   }

   public static final class Config {
      private static Config instance;
      public boolean hud = true;
      public boolean bonzo = true;
      public boolean spirit = true;
      public boolean phoenix = true;
      public boolean hideUnused = false;
      public int bonzoCd = 360;
      public int bonzoStarCd = 180;
      public boolean procBubble = true;
      public boolean readyBubble = true;
      public boolean resetOnWorld = false;
      public boolean box = true;
      public int opacity = 60;
      public HudPos pos = new HudPos(0.01F, 0.60F);
      public Bubble.Style bubble = new Bubble.Style();
      public HudPos bubblePos = new HudPos(0.40F, 0.15F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("masktimers", Config.class, Config::new);
            Config d = new Config();
            if (instance.pos == null) instance.pos = d.pos;
            if (instance.bubble == null) instance.bubble = d.bubble;
            if (instance.bubblePos == null) instance.bubblePos = d.bubblePos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("masktimers", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Mask Timers", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Show HUD", () -> c.hud, v -> c.hud = v));
         this.rows.add(new Toggle("Bonzo's Mask", () -> c.bonzo, v -> c.bonzo = v));
         this.rows.add(new Toggle("Spirit Mask", () -> c.spirit, v -> c.spirit = v));
         this.rows.add(new Toggle("Phoenix", () -> c.phoenix, v -> c.phoenix = v));
         this.rows.add(new Toggle("Hide until first proc", () -> c.hideUnused, v -> c.hideUnused = v));
         this.rows.add(new Slider("Bonzo cooldown", 60, 360, 10, () -> c.bonzoCd, v -> c.bonzoCd = (int)Math.round(v), v -> Math.round(v) + "s"));
         this.rows.add(new Slider("⚚ Bonzo cooldown", 60, 360, 10, () -> c.bonzoStarCd, v -> c.bonzoStarCd = (int)Math.round(v), v -> Math.round(v) + "s"));
         this.rows.add(new Toggle("Reset when changing world", () -> c.resetOnWorld, v -> c.resetOnWorld = v));
         this.rows.add(new Toggle("Background box", () -> c.box, v -> c.box = v));
         this.rows.add(new Slider("Box opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Header("Alerts"));
         this.rows.add(new Toggle("Proc bubble", () -> c.procBubble, v -> c.procBubble = v));
         this.rows.add(new Toggle("Ready bubble", () -> c.readyBubble, v -> c.readyBubble = v));
         Bubble.rows(this, this.rows, c.bubble);
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
