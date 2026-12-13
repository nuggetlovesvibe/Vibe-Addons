package com.vibeaddons.features.nametags;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;

/**
 * Nametag Tweaks: show your own nametag, change the nametag background opacity, hide "Dinnerbone" nametags.
 * Based on NoammAddons' NameTagTweaks (https://github.com/Noamm9/NoammAddons, CC0).
 */
public final class NametagTweaks extends Feature {
   public static final NametagTweaks INSTANCE = new NametagTweaks();
   /** True while the game builds a nametag, so its background opacity can be changed. */
   public static volatile boolean drawingTag;

   private NametagTweaks() {
      super("nametagtweaks", "Nametag Tweaks", "Show your own nametag, change nametag backgrounds, hide Dinnerbone tags", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "✎";
   }

   @Override
   public int iconColor() {
      return 0xFFF8F9FA;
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
   }

   public static boolean showOwn(Entity e) {
      try {
         return INSTANCE.isEnabled() && c().showOwn && e == Minecraft.getInstance().player;
      } catch (Throwable t) {
         return false;
      }
   }

   public static boolean hideDinnerbone(Entity e) {
      try {
         return INSTANCE.isEnabled() && c().hideDinnerbone && e.hasCustomName() && e.getCustomName().getString().equalsIgnoreCase("Dinnerbone");
      } catch (Throwable t) {
         return false;
      }
   }

   /** Background opacity (0-1) for the nametag being drawn, or -1 to leave it. */
   public static float backgroundOpacity() {
      try {
         if (!drawingTag || !INSTANCE.isEnabled() || !c().customBackground) {
            return -1.0F;
         }
         return c().backgroundOpacity / 100.0F;
      } catch (Throwable t) {
         return -1.0F;
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean showOwn = true;
      public boolean customBackground = true;
      public int backgroundOpacity = 0;
      public boolean hideDinnerbone = false;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("nametagtweaks", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("nametagtweaks", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Nametag Tweaks", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Show own nametag (third person)", () -> c.showOwn, v -> c.showOwn = v));
         this.rows.add(new Toggle("Custom background", () -> c.customBackground, v -> c.customBackground = v));
         this.rows.add(new Slider("Background opacity", 0.0, 100.0, 5.0, () -> c.backgroundOpacity, v -> c.backgroundOpacity = (int)Math.round(v), v -> Math.round(v) == 0 ? "Hidden" : Math.round(v) + "%"));
         this.rows.add(new Toggle("Hide Dinnerbone nametags", () -> c.hideDinnerbone, v -> c.hideDinnerbone = v));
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
