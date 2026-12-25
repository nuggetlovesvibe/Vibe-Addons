package com.vibeaddons.features.timechanger;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import java.time.LocalTime;
import net.minecraft.client.gui.screens.Screen;

/** Time Changer: the time of day you see, fixed, following your PC's clock, or running at your own speed. */
public final class TimeChanger extends Feature {
   public static final TimeChanger INSTANCE = new TimeChanger();
   private static final String ID = "timechanger";
   private static final String[] MODES = {"Fixed time", "Your PC's clock", "Running"};
   private static final long DAY = 24000L;

   private TimeChanger() {
      super(ID, "Time Changer", "Set the time of day you see: a fixed time, your PC's clock, or your own day length", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "☀";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD43B;
   }

   @Override
   public void init() {
   }

   /** The clock (in ticks) the sky and light are drawn with. */
   public static long ticks(long real) {
      return INSTANCE.isEnabled() ? day(real) * DAY + (long)timeOfDay() : real;
   }

   public static boolean active() {
      return INSTANCE.isEnabled();
   }

   /** Keeps the real day number, so the moon phase still moves on. */
   private static long day(long real) {
      return Math.floorDiv(real, DAY);
   }

   private static double timeOfDay() {
      return switch (Opts.i(ID, "mode", 0)) {
         // Tick 0 is 06:00.
         case 1 -> Math.floorMod(Math.round(LocalTime.now().toSecondOfDay() / 86400.0 * DAY) - 6000L, DAY);
         case 2 -> {
            double length = Math.max(0.5, Opts.n(ID, "length", 5.0)) * 60000.0;
            yield System.currentTimeMillis() % (long)length / length * DAY;
         }
         default -> Math.floorMod(Math.round(Opts.n(ID, "hour", 18.5) * 1000.0) - 6000L, DAY);
      };
   }

   private static String clock(double hour) {
      int minutes = (int)Math.round(hour * 60.0) % 1440;
      return String.format("%02d:%02d", minutes / 60, minutes % 60);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .dropdown("mode", "Time", MODES, 0)
         .slider("hour", "Fixed time", 0.0, 23.75, 0.25, 18.5, TimeChanger::clock)
         .slider("length", "Length of a running day", 0.5, 60.0, 0.5, 5.0, v -> String.format("%.1f min", v)));
   }
}
