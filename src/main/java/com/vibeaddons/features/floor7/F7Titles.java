package com.vibeaddons.features.floor7;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.Bubble;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.F7;
import com.vibeaddons.core.util.PacketHooks;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.sounds.SoundEvents;

/**
 * Floor 7 boss titles as bubble notifications, ported from NoammAddons (https://github.com/Noamm9/NoammAddons, CC0):
 * crystals, wither stuns and deaths, Storm's lightning, and terminal / device / lever progress in Goldor.
 */
public final class F7Titles extends Feature {
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_DIGIT = java.util.regex.Pattern.compile("\\d");
   public static final F7Titles INSTANCE = new F7Titles();
   private static final Pattern CRYSTAL = Pattern.compile("^(\\d)/(\\d) Energy Crystals are now active!$");
   private static final Pattern ENRAGED = Pattern.compile("^⚠ (\\w+) is enraged! ⚠$");
   private static final Pattern TERMINAL = Pattern.compile("(.+) (?:activated|completed) a (terminal|device|lever)! \\((\\d)/(\\d)\\)");
   private final Bubble bubble = new Bubble("☠", () -> c().bubble, () -> c().bubblePos);
   private final Bubble terms = new Bubble("▣", () -> c().termBubble, () -> c().termPos);
   private long lightningEnd;

   private F7Titles() {
      super("f7titles", "F7 Titles", "F7 boss titles as bubbles: crystals, wither stuns and deaths, lightning and terminal progress", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "☠";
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

   @Override
   public void init() {
      Config.get();
      this.bubble.register("F7 Boss Titles", "f7titles_bubble", this::isEnabled, () -> c().save(), "§d§lMaxor Stunned!", "§fBeam hit", new HudPos(0.40F, 0.22F));
      this.terms.register("F7 Terminal Titles", "f7titles_terms", this::isEnabled, () -> c().save(), "§bYou §5Terminal", "§e5§8/§a7", new HudPos(0.40F, 0.33F));
      TextHud.register("Lightning Timer", "f7titles_lightning", () -> c().lightningPos, new HudPos(0.48F, 0.42F),
         () -> this.isEnabled() && c().lightning, () -> c().save(), () -> c().lightningBox, () -> c().opacity, preview -> {
            long left = preview ? 108 : this.lightningEnd - F7.serverTicks();
            if (!preview && (this.lightningEnd <= 0 || left < 0)) {
               return List.of();
            }
            return List.of("§bLightning: §c§l" + F7Util.secs(left) + "s");
         });
      F7.SERVER_TICK.add(() -> {
         if (this.lightningEnd > 0 && F7.serverTicks() >= this.lightningEnd) {
            this.lightningEnd = 0;
            if (this.isEnabled() && c().lightning) {
               Minecraft.getInstance().execute(() -> this.boss("§a§lLightning Ended!", "§fStorm can be hit again"));
            }
         }
      });
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.isEnabled() || !c().wither || !F7.inBoss()) {
            return;
         }
         switch (F7Util.text(msg)) {
            case "[BOSS] Maxor: YOU TRICKED ME!", "[BOSS] Maxor: THAT BEAM! IT HURTS! IT HURTS!!" -> this.boss("§d§lMaxor Stunned!", "§fBeam hit");
            case "[BOSS] Storm: Pathetic Maxor, just like expected." -> this.boss("§d§lMaxor Dead!", "§fStorm is next");
            case "[BOSS] Storm: Oof", "[BOSS] Storm: Ouch, that hurt!" -> this.boss("§b§lStorm Crushed!", "§fPillar dropped");
            case "[BOSS] Storm: I should have known that I stood no chance." -> this.boss("§b§lStorm Dead!", "§fGoldor is next");
            case "[BOSS] Necron: You went further than any human before, congratulations." -> this.boss("§6§lGoldor Dead!", "§fNecron is next");
            case "[BOSS] Necron: All this, for nothing..." -> this.boss("§c§lNecron Dead!", Dungeon.master() ? "§fWither King is next" : "§fRun complete");
            default -> {
            }
         }
      });
      PacketHooks.register(packet -> {
         if (!this.isEnabled() || !F7.inBoss()) {
            return false;
         }
         if (packet instanceof ClientboundSetSubtitleTextPacket p) {
            String t = F7Util.text(p.text());
            return !t.isBlank() && this.subtitle(t);
         }
         if (packet instanceof ClientboundSetTitleTextPacket p && c().lightning) {
            String t = F7Util.text(p.text());
            if (t.equals("4") || t.equals("6")) {
               if (this.lightningEnd <= 0) {
                  this.lightningEnd = F7.serverTicks() + Math.round(Integer.parseInt(t) * 1.35 * 20.0);
               }
               return true;
            }
            return RX_DIGIT.matcher(t).matches();
         }
         return false;
      });
   }

   private boolean subtitle(String t) {
      Config c = c();
      if (c.crystals) {
         if (t.equals("The Energy Laser is charging up!")) {
            return true;
         }
         Matcher m = CRYSTAL.matcher(t);
         if (m.find()) {
            String cur = m.group(1);
            String max = m.group(2);
            this.show(this.bubble, "§3§lCrystal " + (cur.equals(max) ? "§b" : "§c") + cur + "§7/§b" + max, cur.equals(max) ? "§fLaser is ready" : "§fPlace the other one", false);
            return true;
         }
      }
      if (c.wither) {
         Matcher m = ENRAGED.matcher(t);
         if (m.find()) {
            String b = m.group(1);
            this.boss((b.equals("Storm") ? "§b§l" : b.equals("Maxor") ? "§5§l" : "§c§l") + b + " Enraged!", "§fCareful");
            return true;
         }
      }
      if (!c.terminals || F7.phase() != 3) {
         return false;
      }
      if (c.gates && t.equals("The gate has been destroyed!")) {
         this.show(this.terms, "§c§lGate Destroyed!", "§fMove up", false);
         return true;
      }
      if (c.gates && t.equals("The gate will open in 5 seconds!")) {
         this.show(this.terms, "§c§lGATE!", "§fOpening in 5s", false);
         return true;
      }
      Matcher m = TERMINAL.matcher(t);
      if (!m.find()) {
         return false;
      }
      String name = m.group(1);
      String type = m.group(2);
      int cur = Integer.parseInt(m.group(3));
      int max = Integer.parseInt(m.group(4));
      if (c.phaseDone && cur == max) {
         this.show(this.terms, "§a§lPhase Done!", "§f" + name + " finished the section", false);
         return true;
      }
      String clazz = "";
      for (Dungeon.Teammate tm : Dungeon.teammates()) {
         if (tm.name().equals(name)) {
            clazz = tm.clazz();
         }
      }
      String col = classColor(clazz);
      String typeName = switch (type) {
         case "terminal" -> "§5Terminal";
         case "device" -> "§bDevice";
         default -> "§cLever";
      };
      String prog = (cur * 3 >= max * 2 ? "§a" : cur * 3 >= max ? "§e" : "§c") + cur + "§8/§a" + max;
      this.show(this.terms, col + name + " " + typeName, prog + (clazz.isEmpty() ? "" : " §7" + clazz), false);
      return true;
   }

   private static String classColor(String clazz) {
      return switch (clazz.toLowerCase(Locale.ROOT)) {
         case "archer" -> "§6";
         case "berserk" -> "§4";
         case "healer" -> "§d";
         case "mage" -> "§b";
         case "tank" -> "§2";
         default -> "§f";
      };
   }

   private void boss(String top, String sub) {
      this.show(this.bubble, top, sub, true);
   }

   private void show(Bubble b, String top, String sub, boolean ding) {
      Minecraft.getInstance().execute(() -> {
         b.show(top, sub);
         if (ding && c().sound) {
            F7Util.sound(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 0.5F);
         }
      });
   }

   public static final class Config {
      private static Config instance;
      public boolean crystals = true;
      public boolean wither = true;
      public boolean sound = true;
      public boolean lightning = true;
      public boolean lightningBox = true;
      public int opacity = 60;
      public HudPos lightningPos = new HudPos(0.48F, 0.42F);
      public boolean terminals = true;
      public boolean phaseDone = true;
      public boolean gates = true;
      public Bubble.Style bubble = new Bubble.Style();
      public HudPos bubblePos = new HudPos(0.40F, 0.22F);
      public Bubble.Style termBubble = termStyle();
      public HudPos termPos = new HudPos(0.40F, 0.33F);

      private static Bubble.Style termStyle() {
         Bubble.Style s = new Bubble.Style();
         s.seconds = 2.5F;
         return s;
      }

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("f7titles", Config.class, Config::new);
            Config d = new Config();
            if (instance.bubble == null) instance.bubble = d.bubble;
            if (instance.bubblePos == null) instance.bubblePos = d.bubblePos;
            if (instance.termBubble == null) instance.termBubble = d.termBubble;
            if (instance.termPos == null) instance.termPos = d.termPos;
            if (instance.lightningPos == null) instance.lightningPos = d.lightningPos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("f7titles", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("F7 Titles", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Boss"));
         this.rows.add(new Toggle("Crystal titles", () -> c.crystals, v -> c.crystals = v));
         this.rows.add(new Toggle("Wither stun / death titles", () -> c.wither, v -> c.wither = v));
         this.rows.add(new Toggle("Sound", () -> c.sound, v -> c.sound = v));
         this.rows.add(new Toggle("Lightning timer", () -> c.lightning, v -> c.lightning = v));
         this.rows.add(new Toggle("Timer background", () -> c.lightningBox, v -> c.lightningBox = v));
         this.rows.add(new Slider("Timer box opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         Bubble.rows(this, this.rows, c.bubble);
         this.rows.add(new Header("Terminals"));
         this.rows.add(new Toggle("Terminal / device / lever titles", () -> c.terminals, v -> c.terminals = v));
         this.rows.add(new Toggle("\"Phase Done\" on the last one", () -> c.phaseDone, v -> c.phaseDone = v));
         this.rows.add(new Toggle("Gate titles", () -> c.gates, v -> c.gates = v));
         Bubble.rows(this, this.rows, c.termBubble);
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
