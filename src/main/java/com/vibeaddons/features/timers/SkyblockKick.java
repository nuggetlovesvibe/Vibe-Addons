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
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.sounds.SoundEvents;

/**
 * Skyblock Kick: a countdown until you can rejoin SkyBlock after being kicked back to a lobby, and a Warp Cooldown
 * timer after each /warp. Both are separate HUDs with bubble alerts.
 */
public final class SkyblockKick extends Feature {
   public static final SkyblockKick INSTANCE = new SkyblockKick();
   private static final String[] KICKS = {
      "A kick occurred in your connection, so you were put in the SkyBlock lobby!",
      "A disconnect occurred in your connection, so you were put in the SkyBlock lobby!",
      "You were kicked while joining that server!",
      "There was a problem joining SkyBlock, try again in a moment!",
      "You were spawned in Limbo."
   };
   private final Bubble bubble = new Bubble("⏏", () -> c().bubble, () -> c().bubblePos);
   private long rejoinAt;
   private long warpAt;

   private SkyblockKick() {
      super("skyblockkick", "Skyblock Kick", "Countdown until you can rejoin SkyBlock after a kick, plus a warp cooldown timer", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⏏";
   }

   @Override
   public int iconColor() {
      return 0xFFFF6B6B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   private static String secs(long ms) {
      return String.format(Locale.ROOT, "%.1fs", ms / 1000.0);
   }

   @Override
   public void init() {
      Config.get();
      this.bubble.register("Skyblock Kick Alerts", "sbkick_bubble", this::isEnabled, () -> c().save(), "§a§lYou can rejoin!", "§fRun /play sb", new HudPos(0.40F, 0.10F));
      TextHud.register("Skyblock Kick", "sbkick_hud", () -> c().pos, new HudPos(0.45F, 0.30F), () -> this.isEnabled() && c().kickTimer, () -> c().save(),
         () -> c().box, () -> c().opacity, preview -> {
            long left = preview ? 42000 : this.rejoinAt - System.currentTimeMillis();
            return left > 0 ? List.of("§cRejoin SkyBlock in §f" + secs(left)) : List.of();
         });
      TextHud.register("Warp Cooldown", "sbkick_warp", () -> c().warpPos, new HudPos(0.45F, 0.34F), () -> this.isEnabled() && c().warpTimer, () -> c().save(),
         () -> c().box, () -> c().opacity, preview -> {
            long left = preview ? 2100 : this.warpAt - System.currentTimeMillis();
            return left > 0 ? List.of("§dWarp: §f" + secs(left)) : List.of();
         });
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.isEnabled()) {
            return;
         }
         String s = Skyblock.strip(msg.getString()).trim();
         for (String k : KICKS) {
            if (s.equals(k)) {
               this.rejoinAt = System.currentTimeMillis() + Math.round(c().kickSeconds * 1000);
               if (c().kickBubble) {
                  this.bubble.show("§c§lKicked from SkyBlock", "§fRejoin in " + Math.round(c().kickSeconds) + "s");
               }
               return;
            }
         }
      });
      ClientSendMessageEvents.COMMAND.register(cmd -> {
         String l = cmd.toLowerCase(Locale.ROOT);
         if (this.isEnabled() && (l.startsWith("warp ") || l.equals("warp") || l.equals("hub") || l.equals("is") || l.equals("dh") || l.startsWith("wtp "))) {
            this.warpAt = System.currentTimeMillis() + Math.round(c().warpSeconds * 1000);
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (this.rejoinAt > 0 && System.currentTimeMillis() >= this.rejoinAt) {
            this.rejoinAt = 0;
            if (this.isEnabled() && c().readyBubble) {
               this.bubble.show("§a§lYou can rejoin!", "§fRun /play sb");
               com.vibeaddons.features.floor7.F7Util.sound(SoundEvents.NOTE_BLOCK_PLING.value(), 1.5F, 0.7F);
            }
         }
      });
   }

   public static final class Config {
      private static Config instance;
      public boolean kickTimer = true;
      public double kickSeconds = 60.0;
      public boolean kickBubble = true;
      public boolean readyBubble = true;
      public boolean warpTimer = true;
      public double warpSeconds = 3.0;
      public boolean box = true;
      public int opacity = 60;
      public HudPos pos = new HudPos(0.45F, 0.30F);
      public HudPos warpPos = new HudPos(0.45F, 0.34F);
      public Bubble.Style bubble = new Bubble.Style();
      public HudPos bubblePos = new HudPos(0.40F, 0.10F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("skyblockkick", Config.class, Config::new);
            Config d = new Config();
            if (instance.pos == null) instance.pos = d.pos;
            if (instance.warpPos == null) instance.warpPos = d.warpPos;
            if (instance.bubble == null) instance.bubble = d.bubble;
            if (instance.bubblePos == null) instance.bubblePos = d.bubblePos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("skyblockkick", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Skyblock Kick", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Kick timer"));
         this.rows.add(new Toggle("Rejoin countdown", () -> c.kickTimer, v -> c.kickTimer = v));
         this.rows.add(new Slider("Rejoin wait", 10, 120, 5, () -> c.kickSeconds, v -> c.kickSeconds = v, v -> Math.round(v) + "s"));
         this.rows.add(new Toggle("Bubble when kicked", () -> c.kickBubble, v -> c.kickBubble = v));
         this.rows.add(new Toggle("Bubble when you can rejoin", () -> c.readyBubble, v -> c.readyBubble = v));
         this.rows.add(new Header("Warp cooldown"));
         this.rows.add(new Toggle("Warp cooldown timer", () -> c.warpTimer, v -> c.warpTimer = v));
         this.rows.add(new Slider("Warp cooldown", 1, 10, 0.5, () -> c.warpSeconds, v -> c.warpSeconds = v, v -> String.format("%.1fs", v)));
         this.rows.add(new Header("Look"));
         this.rows.add(new Toggle("Background box", () -> c.box, v -> c.box = v));
         this.rows.add(new Slider("Box opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         Bubble.rows(this, this.rows, c.bubble);
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
