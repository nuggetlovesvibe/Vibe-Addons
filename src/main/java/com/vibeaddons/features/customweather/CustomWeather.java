package com.vibeaddons.features.customweather;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;

/**
 * Custom Weather: clear skies, rain, storms, snow and falling petals, embers, ash or fireflies, whatever the server
 * says. Only the drawing asks this class; the level's own rain state stays real for everything that reads it.
 */
public final class CustomWeather extends Feature {
   public static final CustomWeather INSTANCE = new CustomWeather();
   static final String[] MODES = {"Clear", "Rain", "Storm", "Snow", "Blizzard", "Cherry petals", "Embers", "Ash", "Fireflies"};
   private static final int CLEAR = 0;
   private static final int RAIN = 1;
   private static final int STORM = 2;
   private static final int SNOW = 3;
   private static final int BLIZZARD = 4;
   private static final int PETALS = 5;
   private static final int EMBERS = 6;
   private static final int ASH = 7;

   private int nextFlash = 200;

   private CustomWeather() {
      super("customweather", "Custom Weather", "Choose the weather you see: clear, rain, storm, snow, blizzard, petals, embers, ash or fireflies", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "☂";
   }

   @Override
   public int iconColor() {
      return 0xFF74C0FC;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   private static int mode() {
      return c().mode;
   }

   /** Rain strength to draw (0-1) in place of the level's. */
   public static float rain(float real) {
      if (!INSTANCE.isEnabled()) {
         return real;
      }
      int m = mode();
      return m >= RAIN && m <= BLIZZARD ? c().strength / 100.0F : 0.0F;
   }

   public static float thunder(float real) {
      if (!INSTANCE.isEnabled()) {
         return real;
      }
      return mode() == STORM ? c().strength / 100.0F : 0.0F;
   }

   /** What falls at a spot; forced even in dry biomes, like most of SkyBlock's islands. */
   public static Biome.Precipitation precipitation(Biome.Precipitation real) {
      if (!INSTANCE.isEnabled()) {
         return real;
      }
      return switch (mode()) {
         case RAIN, STORM -> Biome.Precipitation.RAIN;
         case SNOW, BLIZZARD -> Biome.Precipitation.SNOW;
         default -> Biome.Precipitation.NONE;
      };
   }

   /** Distance in blocks where the weather's fog closes in, or 0 for none. */
   public static float hazeDistance() {
      if (!INSTANCE.isEnabled() || c().fog <= 0) {
         return 0.0F;
      }
      return 260.0F - 2.3F * c().fog;
   }

   @Override
   public void init() {
      Config.get();
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.level == null || mc.player == null || mc.isPaused()) {
            return;
         }
         try {
            if (mode() == STORM) {
               this.lightning(mc);
            } else if (mode() >= PETALS) {
               particles(mc, mc.level);
            }
         } catch (Throwable ignored) {
         }
      });
   }

   /** A distant flash and thunder now and then. */
   private void lightning(Minecraft mc) {
      if (!c().lightning || --this.nextFlash > 0) {
         return;
      }
      RandomSource r = mc.level.getRandom();
      this.nextFlash = 160 + r.nextInt(400);
      mc.level.setSkyFlashTime(2);
      if (c().sound) {
         mc.getSoundManager().playDelayed(SimpleSoundInstance.forUI(SoundEvents.LIGHTNING_BOLT_THUNDER, 0.6F + r.nextFloat() * 0.3F, 0.12F), 10 + r.nextInt(30));
      }
   }

   private static void particles(Minecraft mc, ClientLevel level) {
      RandomSource r = level.getRandom();
      int m = mode();
      ParticleOptions type = m == PETALS ? ParticleTypes.CHERRY_LEAVES : m == EMBERS ? ParticleTypes.FLAME : m == ASH ? r.nextBoolean() ? ParticleTypes.WHITE_ASH : ParticleTypes.ASH : ParticleTypes.FIREFLY;
      int count = Math.max(1, Math.round((m == ASH ? 60 : m == PETALS ? 14 : 8) * c().strength / 100.0F));
      for (int i = 0; i < count; i++) {
         double x = mc.player.getX() + (r.nextDouble() - 0.5) * 32.0;
         double z = mc.player.getZ() + (r.nextDouble() - 0.5) * 32.0;
         double y = mc.player.getY() + (m == PETALS ? 4.0 + r.nextDouble() * 10.0 : r.nextDouble() * 12.0 - 2.0);
         level.addParticle(type, x, y, z, m == EMBERS ? (r.nextDouble() - 0.5) * 0.03 : 0.0, m == EMBERS ? 0.02 + r.nextDouble() * 0.03 : 0.0,
            m == EMBERS ? (r.nextDouble() - 0.5) * 0.03 : 0.0);
      }
   }

   /** Rain on the roof can be turned off without turning off the rain. */
   public static boolean silent() {
      return INSTANCE.isEnabled() && !c().sound;
   }

   public static final class Config {
      private static Config instance;
      public int mode = SNOW;
      public int strength = 80;
      /** 0 = none, 100 = thick. */
      public int fog = 0;
      public boolean lightning = true;
      public boolean sound = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("customweather", Config.class, Config::new);
            instance.mode = Math.max(0, Math.min(MODES.length - 1, instance.mode));
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("customweather", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Custom Weather", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Dropdown("Weather", MODES, () -> c.mode, v -> {
            c.mode = v;
            // A blizzard is snow you can't see through.
            c.fog = v == BLIZZARD ? 85 : v == CLEAR ? 0 : Math.min(c.fog, 60);
         }));
         this.rows.add(new Slider("Strength", 10.0, 100.0, 5.0, () -> c.strength, v -> c.strength = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Slider("Fog", 0.0, 100.0, 5.0, () -> c.fog, v -> c.fog = (int)Math.round(v), v -> v < 1.0 ? "None" : Math.round(v) + "%"));
         this.rows.add(new Toggle("Storm lightning flashes", () -> c.lightning, v -> c.lightning = v));
         this.rows.add(new Toggle("Weather sounds", () -> c.sound, v -> c.sound = v));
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
