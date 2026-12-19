package com.vibeaddons.features.powder;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

/** Reads the three powders from the tab list. Shared by Powder Display and Powder Tracker. */
public final class Powder {
   static final String[] KINDS = {"Mithril", "Gemstone", "Glacite"};
   static final String[] COLORS = {"§2", "§d", "§b"};
   private static final Pattern LINE = Pattern.compile("^(Mithril|Gemstone|Glacite):\\s*([0-9,]+)");
   static final Map<String, Long> now = new LinkedHashMap<>();
   static final Map<String, Long> start = new LinkedHashMap<>();
   static long startAt;
   static long lastChange;
   /** Time spent actually gaining powder (AFK stretches are left out), for the per-hour rate. */
   static long activeMs;
   private static long lastRead;

   private Powder() {
   }

   /** Saved HUD positions. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos display = new HudPos(0.01F, 0.40F);
      public HudPos tracker = new HudPos(0.01F, 0.50F);

      static Cfg get() {
         if (instance == null) instance = com.vibeaddons.core.JsonConfig.load("powder", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         com.vibeaddons.core.JsonConfig.save("powder", this);
      }
   }

   static String time(long ms) {
      long s = ms / 1000;
      return s >= 3600 ? s / 3600 + "h " + s % 3600 / 60 + "m" : s / 60 + "m " + s % 60 + "s";
   }

   static String fmt(long n) {
      return String.format(java.util.Locale.ROOT, "%,d", n);
   }

   static void read(Minecraft mc) {
      if (mc.getConnection() == null) return;
      for (PlayerInfo info : new ArrayList<>(mc.getConnection().getListedOnlinePlayers())) {
         var c = mc.gui.hud.getTabList().getNameForDisplay(info);
         if (c == null) continue;
         Matcher m = LINE.matcher(Skyblock.strip(c.getString()).trim());
         if (!m.find()) continue;
         long v = Long.parseLong(m.group(2).replace(",", ""));
         Long old = now.put(m.group(1), v);
         if (!start.containsKey(m.group(1))) {
            start.put(m.group(1), v);
            if (startAt == 0) startAt = System.currentTimeMillis();
         }
         if (old != null && v > old) lastChange = System.currentTimeMillis();
      }
      long t = System.currentTimeMillis();
      if (lastRead > 0 && lastChange > 0 && t - lastChange < Tracker.afkMs()) activeMs += t - lastRead;
      lastRead = t;
   }

   /** Powder Display: your current Mithril, Gemstone and Glacite powder. */
   public static final class Display extends Feature {
      public static final Display INSTANCE = new Display();

      private Display() {
         super("powderdisplay", "Powder Display", "Shows your Mithril, Gemstone and Glacite powder on screen", Category.MINING, false);
      }

      @Override
      public String icon() {
         return "⛏";
      }

      @Override
      public void init() {
         ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if ((this.isEnabled() || Tracker.INSTANCE.isEnabled()) && mc.player != null && mc.player.tickCount % 20 == 0) read(mc);
         });
         TextHud.register("Powder Display", "powderdisplay", () -> Cfg.get().display, new HudPos(0.01F, 0.40F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
            List<String> l = new ArrayList<>();
            for (int i = 0; i < KINDS.length; i++) {
               Long v = preview ? Long.valueOf(123456L * (i + 1)) : now.get(KINDS[i]);
               if (v != null) l.add(COLORS[i] + KINDS[i] + ": §f" + fmt(v));
            }
            return l;
         });
      }
   }

   /** Powder Tracker: powder gained and per hour of active mining; hidden when not gaining, timer pauses when AFK. */
   public static final class Tracker extends Feature {
      public static final Tracker INSTANCE = new Tracker();

      private Tracker() {
         super("powdertracker", "Powder Tracker", "Tracks powder gained and per hour while mining. Only shows while you are gaining powder and pauses when you go AFK", Category.MINING, false);
      }

      @Override
      public String icon() {
         return "⌚";
      }

      @Override
      protected void onToggle(boolean enabled) {
         start.clear();
         startAt = 0;
         activeMs = 0;
         lastChange = 0;
      }

      /** Seconds without powder gain before the timer pauses (AFK). */
      static long afkMs() {
         return (long) (com.vibeaddons.core.opts.Opts.n("powdertracker", "afk", 30) * 1000);
      }

      @Override
      public net.minecraft.client.gui.screens.Screen createSettingsScreen(net.minecraft.client.gui.screens.Screen parent) {
         return new com.vibeaddons.core.opts.OptsScreen(parent, this, s -> s
            .toggle("onlyGaining", "Only show while gaining powder", true)
            .slider("hide", "Hide after no gain for", 10, 600, 10, 60, v -> (int) v + "s")
            .slider("afk", "Pause timer (AFK) after", 10, 300, 5, 30, v -> (int) v + "s"));
      }

      @Override
      public void init() {
         TextHud.register("Powder Tracker", "powdertracker", () -> Cfg.get().tracker, new HudPos(0.01F, 0.50F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
            List<String> l = new ArrayList<>();
            long t = System.currentTimeMillis();
            boolean gaining = lastChange > 0 && t - lastChange < com.vibeaddons.core.opts.Opts.n("powdertracker", "hide", 60) * 1000;
            if (!preview && com.vibeaddons.core.opts.Opts.b("powdertracker", "onlyGaining", true) && !gaining) return l;
            boolean afk = !preview && t - lastChange >= afkMs();
            l.add("§6Powder gained" + (afk ? " §7(paused)" : ""));
            l.add("§7Time: §f" + time(preview ? 1_800_000L : activeMs));
            double hours = Math.max(1.0 / 60, activeMs / 3_600_000.0);
            for (int i = 0; i < KINDS.length; i++) {
               long gained;
               if (preview) gained = 5000L * (i + 1);
               else {
                  Long a = start.get(KINDS[i]), b = now.get(KINDS[i]);
                  if (a == null || b == null) continue;
                  gained = b - a;
               }
               l.add(COLORS[i] + KINDS[i] + ": §f+" + fmt(gained) + " §7(" + fmt(Math.round(preview ? gained * 3 : gained / hours)) + "/h)");
            }
            return l;
         });
      }
   }
}
