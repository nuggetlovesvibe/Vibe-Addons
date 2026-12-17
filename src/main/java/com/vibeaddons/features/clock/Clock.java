package com.vibeaddons.features.clock;

import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import net.minecraft.client.gui.screens.Screen;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Clock: a movable HUD showing your computer's local time and date. */
public final class Clock extends Feature {
   public static final Clock INSTANCE = new Clock();
   private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);
   private static final DateTimeFormatter H24 = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
   private static final DateTimeFormatter H12S = DateTimeFormatter.ofPattern("h:mm:ss a", Locale.ENGLISH);
   private static final DateTimeFormatter H12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
   private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);

   private Clock() {
      super("clock", "Clock", "Shows your computer's time and date on screen", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⌚";
   }

   /** Saved HUD position. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos pos = new HudPos(0.90F, 0.01F);

      static Cfg get() {
         if (instance == null) instance = com.vibeaddons.core.JsonConfig.load("clock", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         com.vibeaddons.core.JsonConfig.save("clock", this);
      }
   }

   @Override
   public void init() {
      TextHud.register("Clock", "clock", () -> Cfg.get().pos, new HudPos(0.90F, 0.01F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
         LocalDateTime now = LocalDateTime.now();
         String t = (Opts.b("clock", "h24", true) ? (Opts.b("clock", "seconds", true) ? TIME : H24) : (Opts.b("clock", "seconds", true) ? H12S : H12)).format(now);
         return Opts.b("clock", "date", true) ? List.of("§b" + t, "§7" + DATE.format(now)) : List.of("§b" + t);
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("h24", "24-hour time", true).toggle("seconds", "Show seconds", true).toggle("date", "Show date", true));
   }
}
