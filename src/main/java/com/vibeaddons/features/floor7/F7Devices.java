package com.vibeaddons.features.floor7;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.features.quoi.LightsDevice;
import net.minecraft.client.gui.screens.Screen;

/** One module for the Floor 7 devices: Simon Says, Arrow Align, Lights Device and I4, each with its own toggle and page. */
public final class F7Devices extends Feature {
   public static final F7Devices INSTANCE = new F7Devices();

   private F7Devices() {
      super("f7devices", "F7 Devices", "F7 device solvers: Simon Says, Arrow Align, Lights Device and I4", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "◉";
   }

   @Override
   public int iconColor() {
      return 0xFF51CF66;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   public static Config c() {
      return Config.get();
   }

   /** Whether a device is on: the module and its own toggle. */
   public static boolean on(int device) {
      Config c = c();
      return INSTANCE.isEnabled() && (device == 0 ? c.simonSays : device == 1 ? c.arrowAlign : device == 2 ? c.lights : c.i4);
   }

   public static void set(int device, boolean v) {
      Config c = c();
      if (device == 0) {
         c.simonSays = v;
      } else if (device == 1) {
         c.arrowAlign = v;
      } else if (device == 2) {
         c.lights = v;
      } else {
         c.i4 = v;
      }
      if (v && !INSTANCE.isEnabled()) {
         INSTANCE.setEnabled(true);
      }
      c.save();
   }

   @Override
   public void init() {
      Config.get();
      SimonSays.INSTANCE.init();
      ArrowAlign.INSTANCE.init();
      LightsDevice.INSTANCE.init();
      I4Solver.INSTANCE.init();
   }

   public static final class Config {
      private static Config instance;
      public boolean simonSays = true;
      public boolean arrowAlign = true;
      public boolean lights = true;
      public boolean i4 = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("f7devices", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("f7devices", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("F7 Devices", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Devices"));
         this.rows.add(new Toggle("Simon Says", () -> c.simonSays, v -> c.simonSays = v));
         this.rows.add(new Link("Simon Says settings", () -> "", () -> SimonSays.INSTANCE.createSettingsScreen(this)));
         this.rows.add(new Toggle("Arrow Align", () -> c.arrowAlign, v -> c.arrowAlign = v));
         this.rows.add(new Link("Arrow Align settings", () -> "", () -> ArrowAlign.INSTANCE.createSettingsScreen(this)));
         this.rows.add(new Toggle("Lights Device", () -> c.lights, v -> c.lights = v));
         this.rows.add(new Link("Lights Device settings", () -> "", () -> LightsDevice.INSTANCE.createSettingsScreen(this)));
         this.rows.add(new Toggle("I4 Solver", () -> c.i4, v -> c.i4 = v));
         this.rows.add(new Link("I4 Solver settings", () -> "", () -> I4Solver.INSTANCE.createSettingsScreen(this)));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
