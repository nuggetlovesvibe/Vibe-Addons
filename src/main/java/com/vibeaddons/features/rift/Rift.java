package com.vibeaddons.features.rift;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.ui.HudMessage;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.PacketHooks;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.tunnelmaps.Area;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;

/** Rift modules: time left, motes tracker, effigy status, vampire slayer alerts and Rift mob highlight. */
public final class Rift {
   private static final Pattern TIME = Pattern.compile("(?:(\\d+)m\\s*)?(\\d+)s\\s*ф?\\s*Left");
   private static final Pattern MOTES = Pattern.compile("Motes:\\s*([0-9,]+)");
   static int secondsLeft = -1;
   static long timeSeenAt;
   static long motes = -1, motesStart = -1, motesStartAt, motesLastChange;
   static String effigies = "";

   private Rift() {
   }

   static boolean inRift() {
      for (String l : Area.sidebarLines()) if (l.contains("ф")) return true;
      return Skyblock.area().contains("Rift");
   }

   static String fmt(long n) {
      return String.format(Locale.ROOT, "%,d", n);
   }

   static void ping() {
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.0F)));
   }

   /** Saved HUD positions and options. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos time = new HudPos(0.45F, 0.08F);
      public HudPos motes = new HudPos(0.01F, 0.40F);
      public HudPos effigies = new HudPos(0.01F, 0.50F);
      public int warnSeconds = 60;

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("rift", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("rift", this);
      }
   }

   private static boolean ticking;

   static void startReader() {
      if (ticking) return;
      ticking = true;
      ChatBus.listen((msg, overlay) -> {
         if (!overlay) return;
         Matcher m = TIME.matcher(Skyblock.strip(msg.getString()));
         if (m.find()) {
            secondsLeft = (m.group(1) == null ? 0 : Integer.parseInt(m.group(1))) * 60 + Integer.parseInt(m.group(2));
            timeSeenAt = System.currentTimeMillis();
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.player == null || mc.player.tickCount % 20 != 0) return;
         String eff = "";
         for (String raw : Area.sidebarLines()) {
            String l = Skyblock.strip(raw);
            Matcher m = MOTES.matcher(l);
            if (m.find()) {
               long v = Long.parseLong(m.group(1).replace(",", ""));
               if (motesStart < 0) {
                  motesStart = v;
                  motesStartAt = System.currentTimeMillis();
               }
               if (v != motes) motesLastChange = System.currentTimeMillis();
               motes = v;
            }
            if (l.startsWith("Effigies:")) eff = raw.substring(raw.indexOf(':') + 1).trim();
         }
         effigies = eff;
      });
   }

   /** Rift Time: shows the Rift time you have left and warns when it gets low. */
   public static final class Time extends Feature {
      public static final Time INSTANCE = new Time();
      private boolean warned;

      private Time() {
         super("rifttime", "Rift Time", "Shows your Rift time left on screen and warns you when it's running out", Category.RIFT, false);
      }

      @Override
      public String icon() {
         return "⌛";
      }

      @Override
      public void init() {
         startReader();
         ChatBus.listen((msg, overlay) -> {
            if (!overlay || !this.isEnabled() || secondsLeft < 0) return;
            int warn = Cfg.get().warnSeconds;
            if (secondsLeft <= warn && !this.warned) {
               this.warned = true;
               HudMessage.show("§c§lRift time low! §f" + secondsLeft + "s left", 3000L);
               ping();
            } else if (secondsLeft > warn + 5) this.warned = false;
         });
         TextHud.register("Rift Time", "rifttime", () -> Cfg.get().time, new HudPos(0.45F, 0.08F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
            int s = preview ? 754 : secondsLeft;
            if (s < 0 || (!preview && System.currentTimeMillis() - timeSeenAt > 5000L)) return List.of();
            String c = s <= Cfg.get().warnSeconds ? "§c" : s <= 180 ? "§e" : "§a";
            return List.of("§5ф Rift Time: " + c + (s / 60) + "m " + (s % 60) + "s");
         });
      }
   }

   /** Motes Tracker: motes gained this session and per hour. */
   public static final class Motes extends Feature {
      public static final Motes INSTANCE = new Motes();

      private Motes() {
         super("motestracker", "Motes Tracker", "Tracks motes gained this session and per hour in the Rift", Category.RIFT, false);
      }

      @Override
      public String icon() {
         return "✧";
      }

      @Override
      protected void onToggle(boolean enabled) {
         motesStart = -1;
      }

      @Override
      public void init() {
         startReader();
         TextHud.register("Motes Tracker", "motestracker", () -> Cfg.get().motes, new HudPos(0.01F, 0.40F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
            if (!preview && (motes < 0 || !inRift())) return List.of();
            long now = preview ? 12345 : motes, gained = preview ? 2400 : motes - motesStart;
            double hours = Math.max(1.0 / 60, (System.currentTimeMillis() - motesStartAt) / 3_600_000.0);
            List<String> l = new ArrayList<>();
            l.add("§dMotes: §f" + fmt(now));
            l.add("§7Gained: §a+" + fmt(gained) + " §7(" + fmt(Math.round(preview ? 9600 : gained / hours)) + "/h)");
            return l;
         });
      }
   }

   /** Effigy Status: the Stillgore Château effigies from the sidebar, big and on screen. */
   public static final class Effigies extends Feature {
      public static final Effigies INSTANCE = new Effigies();

      private Effigies() {
         super("effigystatus", "Effigy Status", "Shows which Blood Effigies are up (red) or down (grey) on screen", Category.RIFT, false);
      }

      @Override
      public String icon() {
         return "⧯";
      }

      @Override
      public void init() {
         startReader();
         TextHud.register("Effigy Status", "effigystatus", () -> Cfg.get().effigies, new HudPos(0.01F, 0.50F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
            String e = preview ? "§c⧯§c⧯§7⧯§c⧯§7⧯§c⧯" : effigies;
            if (e.isEmpty()) return List.of();
            int up = 0;
            for (int i = 0; i + 2 < e.length(); i++) if (e.startsWith("§c⧯", i)) up++;
            return List.of("§cEffigies: " + e + " §7(" + up + " up)");
         });
      }
   }

   /** Vampire Slayer: alerts for Twinclaws, Mania and when the boss can be staked. */
   public static final class Vampire extends Feature {
      public static final Vampire INSTANCE = new Vampire();
      private long lastStake, lastAlert;

      private Vampire() {
         super("vampirehelper", "Vampire Slayer Helper", "Alerts for Twinclaws and Mania, and when your Bloodfiend can be staked", Category.RIFT, false);
      }

      @Override
      public String icon() {
         return "☠";
      }

      private void title(String raw) {
         String t = Skyblock.strip(raw).toUpperCase(Locale.ROOT);
         long now = System.currentTimeMillis();
         if (now - this.lastAlert < 1500L) return;
         if (t.contains("TWINCLAWS")) {
            this.lastAlert = now;
            HudMessage.show("§c§lTWINCLAWS §f- get away!", 1500L);
            ping();
         } else if (t.contains("MANIA")) {
            this.lastAlert = now;
            HudMessage.show("§d§lMANIA §f- look at the blocks!", 1500L);
            ping();
         }
      }

      @Override
      public void init() {
         PacketHooks.register(packet -> {
            if (!this.isEnabled()) return false;
            if (packet instanceof ClientboundSetTitleTextPacket p) this.title(p.text().getString());
            else if (packet instanceof ClientboundSetSubtitleTextPacket p) this.title(p.text().getString());
            return false;
         });
         ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!this.isEnabled() || mc.player == null || mc.level == null || mc.player.tickCount % 5 != 0) return;
            for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(20), x -> x.hasCustomName())) {
               String n = e.getCustomName().getString();
               if (n.contains("Bloodfiend") && n.contains("҉") && System.currentTimeMillis() - this.lastStake > 3000L) {
                  this.lastStake = System.currentTimeMillis();
                  HudMessage.show("§c§lSTAKE IT! §fUse your Steak Stake", 2000L);
                  ping();
               }
            }
         });
      }
   }

   /** Rift Mob Highlight: boxes the Rift's hard-to-see targets (Larva, Living Metal, Ichor, Shy crux, Horsezooka...). */
   public static final class Highlight extends Feature {
      public static final Highlight INSTANCE = new Highlight();
      private static final String[] NAMES = {"Larva", "Living Metal", "Ichor", "Bloodfiend", "Shy", "Crux", "Barry", "Timite", "Wilted", "Agaricus", "Berberis", "Odonata", "Leech"};

      private Highlight() {
         super("riftmobhighlight", "Rift Highlight", "Boxes Rift targets through walls: Larva, Living Metal, Ichor, Shy/Crux, Agaricus and more", Category.RIFT, false);
      }

      @Override
      public String icon() {
         return "◎";
      }

      @Override
      public void init() {
         LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
            Minecraft mc = Minecraft.getInstance();
            if (!this.isEnabled() || mc.player == null || mc.level == null || !inRift()) return;
            try {
               for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(48), x -> x.hasCustomName())) {
                  String n = Skyblock.strip(e.getCustomName().getString());
                  for (String k : NAMES) {
                     if (n.contains(k)) {
                        WorldBoxes.outline(ctx, e.getBoundingBox().inflate(0.3, 0, 0.3).expandTowards(0, -2, 0), 0xFFFF55FF, 2.0F, true);
                        break;
                     }
                  }
               }
            } catch (Throwable ignored) {
            }
         });
      }
   }
}
