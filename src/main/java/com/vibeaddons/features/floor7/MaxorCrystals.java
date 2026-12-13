package com.vibeaddons.features.floor7;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.Bubble;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.F7;
import com.vibeaddons.core.util.PacketHooks;
import com.vibeaddons.core.util.Skyblock;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;

/**
 * Maxor crystal helpers ported from NoammAddons (https://github.com/Noamm9/NoammAddons, CC0): spawn countdown after
 * Maxor is stunned, placement time with a personal best, and a reminder while you're holding a crystal.
 */
public final class MaxorCrystals extends Feature {
   public static final MaxorCrystals INSTANCE = new MaxorCrystals();
   private static final Pattern PICKED = Pattern.compile("^(\\w{1,16}) picked up an Energy Crystal!$");
   private final Bubble bubble = new Bubble("✦", () -> c().bubble, () -> c().bubblePos);
   private int spawnTicks = -1;
   private long pickedAt = -1;
   private long lastRemind;

   private MaxorCrystals() {
      super("maxorcrystals", "Maxor Crystals", "F7 crystal spawn timer, placement time with PB and a place reminder", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "✦";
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

   @Override
   public void init() {
      Config.get();
      this.bubble.register("Crystal Alerts", "maxorcrystals_bubble", this::isEnabled, () -> c().save(), "§d§lPLACE CRYSTAL", "§fYou're holding an Energy Crystal", new HudPos(0.40F, 0.30F));
      TextHud.register("Crystal Spawn Timer", "maxorcrystals_spawn", () -> c().timerPos, new HudPos(0.47F, 0.40F),
         () -> this.isEnabled() && c().spawnTimer, () -> c().save(), () -> c().timerBox, () -> c().opacity, preview -> {
            int t = preview ? 22 : this.spawnTicks;
            if (t < 0) {
               return List.of();
            }
            return List.of("§dCrystals: " + F7Util.byLeft(t, 34) + F7Util.secs(t) + "s");
         });
      F7.SERVER_TICK.add(() -> {
         if (this.spawnTicks >= 0) {
            this.spawnTicks--;
         }
      });
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.isEnabled() || !F7.inBoss()) {
            return;
         }
         String s = F7Util.text(msg);
         if (s.equals("[BOSS] Maxor: THAT BEAM! IT HURTS! IT HURTS!!") || s.equals("[BOSS] Maxor: YOU TRICKED ME!")) {
            this.spawnTicks = 34;
         }
         Matcher m = PICKED.matcher(s);
         if (m.matches() && m.group(1).equals(F7Util.self())) {
            this.pickedAt = F7.serverTicks();
         }
      });
      PacketHooks.register(packet -> {
         if (this.pickedAt >= 0 && packet instanceof ClientboundAddEntityPacket p && p.getType() == EntityTypes.END_CRYSTAL && Math.abs(p.getY() - 224.0) < 1.0) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.player.distanceToSqr(p.getX(), p.getY(), p.getZ()) <= 25.0) {
               long ticks = F7.serverTicks() - this.pickedAt;
               this.pickedAt = -1;
               mc.execute(() -> this.placed(ticks));
            }
         }
         return false;
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.player == null) {
            return;
         }
         if (!F7.inBoss() || mc.player.getY() < 160) {
            this.pickedAt = -1;
            return;
         }
         if (!c().remind) {
            return;
         }
         boolean holding = false;
         for (int i = 0; i < 9; i++) {
            ItemStack st = mc.player.getInventory().getItem(i);
            if (!st.isEmpty() && Skyblock.strip(st.getHoverName().getString()).contains("Energy Crystal")) {
               holding = true;
            }
         }
         if (holding && System.currentTimeMillis() - this.lastRemind > 2500L) {
            this.lastRemind = System.currentTimeMillis();
            this.bubble.show("§d§lPLACE CRYSTAL", "§fYou're holding an Energy Crystal");
            if (c().sound) {
               F7Util.sound(SoundEvents.NOTE_BLOCK_PLING.value(), 1.5F, 0.6F);
            }
         }
      });
   }

   private void placed(long ticks) {
      Config c = c();
      if (!c.placeTime) {
         return;
      }
      boolean pb = c.pbTicks <= 0 || ticks < c.pbTicks;
      String sub = pb ? "§d§lNew PB!" + (c.pbTicks > 0 ? " §7(was " + F7Util.secs(c.pbTicks) + "s)" : "") : "§7PB " + F7Util.secs(c.pbTicks) + "s";
      if (pb) {
         c.pbTicks = ticks;
         c.save();
      }
      this.bubble.show("§aCrystal placed in §e" + F7Util.secs(ticks) + "s", sub);
   }

   public static final class Config {
      private static Config instance;
      public boolean spawnTimer = true;
      public boolean timerBox = true;
      public int opacity = 60;
      public HudPos timerPos = new HudPos(0.47F, 0.40F);
      public boolean placeTime = true;
      public long pbTicks;
      public boolean remind = true;
      public boolean sound = true;
      public Bubble.Style bubble = new Bubble.Style();
      public HudPos bubblePos = new HudPos(0.40F, 0.30F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("maxorcrystals", Config.class, Config::new);
            Config d = new Config();
            if (instance.bubble == null) instance.bubble = d.bubble;
            if (instance.bubblePos == null) instance.bubblePos = d.bubblePos;
            if (instance.timerPos == null) instance.timerPos = d.timerPos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("maxorcrystals", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Maxor Crystals", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Spawn timer", () -> c.spawnTimer, v -> c.spawnTimer = v));
         this.rows.add(new Toggle("Timer background", () -> c.timerBox, v -> c.timerBox = v));
         this.rows.add(new Slider("Timer box opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Placement time + PB", () -> c.placeTime, v -> c.placeTime = v));
         this.rows.add(new Toggle("Place reminder", () -> c.remind, v -> c.remind = v));
         this.rows.add(new Toggle("Reminder sound", () -> c.sound, v -> c.sound = v));
         Bubble.rows(this, this.rows, c.bubble);
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
