package com.vibeaddons.features.screenstretch;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Screen Stretch: "stretched resolution" without touching the monitor. The 3D world is drawn as if the screen
 * were 4:3, 5:4, 5:3, 16:10 or a custom ratio and stretched to fill the window. Separately, mod HUDs can be kept
 * in place: their positions are measured in a fixed 16:9 frame around the screen centre instead of as a share of
 * the whole width, so switching resolution or aspect ratio no longer moves them.
 */
public final class ScreenStretch extends Feature {
   public static final ScreenStretch INSTANCE = new ScreenStretch();
   static final String[] PRESETS = {"Native", "4:3", "5:4", "5:3", "16:10", "Custom"};
   static final float[][] RATIOS = {{0, 0}, {4, 3}, {5, 4}, {5, 3}, {16, 10}};
   private static final float HUD_FRAME = 16.0F / 9.0F;

   private ScreenStretch() {
      super("screenstretch", "Screen Stretch", "Stretched resolution (4:3, 5:3, 16:10, custom) and HUDs that stay put when the resolution changes", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "⇔";
   }

   @Override
   public int iconColor() {
      return 0xFF7FD4FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
   }

   public static Config c() {
      return Config.get();
   }

   /** The width:height the world should be drawn at, or 0 to leave it alone. */
   public static float aspect() {
      if (!INSTANCE.isEnabled()) {
         return 0.0F;
      }
      Config c = c();
      if (c.preset <= 0) {
         return 0.0F;
      }
      if (c.preset >= RATIOS.length) {
         return c.customH <= 0 ? 0.0F : c.customW / c.customH;
      }
      return RATIOS[c.preset][0] / RATIOS[c.preset][1];
   }

   /** See {@link com.vibeaddons.core.hud.HudPos#frame(int)}. */
   public static float hudFrame(int w) {
      if (!INSTANCE.isEnabled() || c().hudFollowsScreen) {
         return w;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.getWindow() == null) {
         return w;
      }
      return mc.getWindow().getGuiScaledHeight() * HUD_FRAME;
   }

   public static final class Config {
      private static Config instance;
      public int preset = 1;
      public float customW = 4.0F;
      public float customH = 3.0F;
      /** true: mod HUDs scale with the screen (a share of its width); false: they keep their place. */
      public boolean hudFollowsScreen = false;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("screenstretch", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("screenstretch", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Screen Stretch", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Stretch"));
         this.rows.add(new Dropdown("Aspect ratio", PRESETS, () -> c.preset, v -> c.preset = v));
         this.rows.add(new Slider("Custom width", 1, 32, 0.5, () -> c.customW, v -> c.customW = (float)v, v -> String.format(Locale.ROOT, "%.1f", v)));
         this.rows.add(new Slider("Custom height", 1, 32, 0.5, () -> c.customH, v -> c.customH = (float)v, v -> String.format(Locale.ROOT, "%.1f", v)));
         this.rows.add(new Header("Mod HUDs"));
         this.rows.add(new Toggle("Scale mod HUDs with the screen", () -> c.hudFollowsScreen, v -> c.hudFollowsScreen = v));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
