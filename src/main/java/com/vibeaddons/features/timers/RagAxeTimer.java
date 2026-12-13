package com.vibeaddons.features.timers;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.Bubble;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.InteractionResult;

/**
 * Ragnarock Axe timer: the cast, how long the Strength buff lasts, and the ability cooldown, with bubbles when the
 * buff starts, ends or gets cancelled.
 */
public final class RagAxeTimer extends Feature {
   public static final RagAxeTimer INSTANCE = new RagAxeTimer();
   private final Bubble bubble = new Bubble("⚔", () -> c().bubble, () -> c().bubblePos);
   private long castAt;
   private boolean buffShown;
   private boolean endShown;

   private RagAxeTimer() {
      super("ragaxetimer", "Rag Axe Timer", "Ragnarock Axe cast, buff and cooldown timer with cancel alerts", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "⚔";
   }

   @Override
   public int iconColor() {
      return 0xFFFF922B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   private static String s(long ms) {
      return String.format(Locale.ROOT, "%.1fs", ms / 1000.0);
   }

   @Override
   public void init() {
      Config.get();
      this.bubble.register("Rag Axe Alerts", "ragaxe_bubble", this::isEnabled, () -> c().save(), "§6§lRAG ACTIVE", "§fStrength buff for 10s", new HudPos(0.40F, 0.12F));
      TextHud.register("Rag Axe Timer", "ragaxe_hud", () -> c().pos, new HudPos(0.47F, 0.66F), () -> this.isEnabled() && c().hud, () -> c().save(),
         () -> c().box, () -> c().opacity, preview -> {
            if (preview) {
               return List.of("§6Rag: §a7.4s");
            }
            if (this.castAt <= 0) {
               return List.of();
            }
            Config c = c();
            long t = System.currentTimeMillis() - this.castAt;
            long cast = Math.round(c.castSecs * 1000);
            long buff = cast + Math.round(c.buffSecs * 1000);
            long cd = Math.round(c.cooldownSecs * 1000);
            if (t < cast) {
               return List.of("§6Rag: §eCasting " + s(cast - t));
            }
            if (t < buff) {
               return List.of("§6Rag: §a" + s(buff - t));
            }
            if (c.showCooldown && t < cd) {
               return List.of("§6Rag: §cCooldown " + s(cd - t));
            }
            return List.of();
         });
      UseItemCallback.EVENT.register((player, level, hand) -> {
         if (this.isEnabled() && level.isClientSide() && ItemData.id(player.getItemInHand(hand)).equals("RAGNAROCK_AXE")) {
            long now = System.currentTimeMillis();
            if (now - this.castAt > Math.round(c().cooldownSecs * 1000)) {
               this.castAt = now;
               this.buffShown = false;
               this.endShown = false;
            }
         }
         return InteractionResult.PASS;
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || this.castAt <= 0) {
            return;
         }
         Config c = c();
         long t = System.currentTimeMillis() - this.castAt;
         long cast = Math.round(c.castSecs * 1000);
         if (!this.buffShown && t >= cast) {
            this.buffShown = true;
            if (c.startBubble) {
               this.bubble.show("§6§lRAG ACTIVE", "§fStrength buff for " + Math.round(c.buffSecs) + "s");
            }
         }
         if (!this.endShown && t >= cast + Math.round(c.buffSecs * 1000)) {
            this.endShown = true;
            if (c.endBubble) {
               this.bubble.show("§c§lRAG ENDED", "§fBuff is gone");
            }
         }
         if (t > Math.max(cast + c.buffSecs * 1000, c.cooldownSecs * 1000) + 500) {
            this.castAt = 0;
         }
      });
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.isEnabled()) {
            return;
         }
         String s = Skyblock.strip(msg.getString()).trim();
         if (s.startsWith("Ragnarock was cancelled due to")) {
            this.castAt = 0;
            if (c().cancelBubble) {
               this.bubble.show("§c§lRAG CANCELLED!", "§f" + s.replace("Ragnarock was cancelled due to ", "").replace("!", ""));
            }
         }
      });
   }

   public static final class Config {
      private static Config instance;
      public boolean hud = true;
      public boolean showCooldown = true;
      public double castSecs = 3.0;
      public double buffSecs = 10.0;
      public double cooldownSecs = 20.0;
      public boolean startBubble = true;
      public boolean endBubble = true;
      public boolean cancelBubble = true;
      public boolean box = true;
      public int opacity = 60;
      public HudPos pos = new HudPos(0.47F, 0.66F);
      public Bubble.Style bubble = new Bubble.Style();
      public HudPos bubblePos = new HudPos(0.40F, 0.12F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("ragaxetimer", Config.class, Config::new);
            Config d = new Config();
            if (instance.pos == null) instance.pos = d.pos;
            if (instance.bubble == null) instance.bubble = d.bubble;
            if (instance.bubblePos == null) instance.bubblePos = d.bubblePos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("ragaxetimer", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Rag Axe Timer", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Show HUD", () -> c.hud, v -> c.hud = v));
         this.rows.add(new Toggle("Show cooldown", () -> c.showCooldown, v -> c.showCooldown = v));
         this.rows.add(new Slider("Cast time", 0, 5, 0.5, () -> c.castSecs, v -> c.castSecs = v, v -> String.format("%.1fs", v)));
         this.rows.add(new Slider("Buff length", 1, 30, 0.5, () -> c.buffSecs, v -> c.buffSecs = v, v -> String.format("%.1fs", v)));
         this.rows.add(new Slider("Cooldown", 1, 60, 1, () -> c.cooldownSecs, v -> c.cooldownSecs = v, v -> Math.round(v) + "s"));
         this.rows.add(new Toggle("Background box", () -> c.box, v -> c.box = v));
         this.rows.add(new Slider("Box opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Header("Alerts"));
         this.rows.add(new Toggle("Buff started", () -> c.startBubble, v -> c.startBubble = v));
         this.rows.add(new Toggle("Buff ended", () -> c.endBubble, v -> c.endBubble = v));
         this.rows.add(new Toggle("Cast cancelled", () -> c.cancelBubble, v -> c.cancelBubble = v));
         Bubble.rows(this, this.rows, c.bubble);
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
