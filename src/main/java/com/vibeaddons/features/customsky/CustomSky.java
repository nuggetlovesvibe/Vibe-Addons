package com.vibeaddons.features.customsky;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;

/**
 * Custom Sky: replaces the sky with one of eight animated styles drawn by our own shader (shaders/include/sky.glsl),
 * with your own colours. Only the picture changes; the world's real time and weather are untouched.
 */
public final class CustomSky extends Feature {
   public static final CustomSky INSTANCE = new CustomSky();
   static final String[] STYLES = {"Gradient", "Starfield", "Aurora", "Nebula", "Milky Way", "Black Hole", "Sunset", "Retro Grid"};
   static final String[] QUALITY = {"Low", "Medium", "High"};
   private static final int[] OCTAVES = {2, 4, 5};
   /** Top, accent and horizon colour each style starts with. */
   private static final int[][] STYLE_COLORS = {
      {0x1B2A6B, 0x8E5BD0, 0xFF9E7A},
      {0x02030A, 0x3A4C8C, 0x0A1024},
      {0x040A1E, 0x35F2A0, 0x0B2036},
      {0x05030F, 0xE0479E, 0x2A3FA8},
      {0x02040C, 0xB08CFF, 0x101B3A},
      {0x010106, 0xFFC27A, 0xC2410C},
      {0x1E2A5E, 0xC2557F, 0xFF9A4D},
      {0x0B0424, 0xFF2E93, 0xFFC93C}
   };

   private static final long START = System.nanoTime();
   private static long irisCheckedAt;
   private static boolean irisShaders;

   private CustomSky() {
      super("customsky", "Custom Sky", "Animated skies in your own colours: aurora, nebula, Milky Way, black hole, sunset and more", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "☁";
   }

   @Override
   public int iconColor() {
      return 0xFFB197FC;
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

   /** Whether our sky is drawn instead of vanilla's. Shader packs draw their own sky, so it steps aside for them. */
   public static boolean active() {
      return INSTANCE.isEnabled() && !SkyPainter.failed() && !shaderPack();
   }

   /** Vanilla's sun, moon and stars stay on top of our sky when this is on. */
   public static boolean keepSun() {
      return c().keepSun;
   }

   /** Vanilla's clouds cover the drawn skies, so they're hidden unless asked for. */
   public static boolean hideClouds() {
      return active() && !c().clouds;
   }

   /** Fog colour that matches the horizon as {r, g, b}, or null to leave the fog alone. */
   public static float[] fogColor() {
      if (!active() || !c().matchFog) {
         return null;
      }
      Config c = c();
      // Styles whose horizon isn't simply the horizon colour.
      int rgb = c.style == 7 ? mix(Palette.rgb(c.top), Palette.rgb(c.mid), 0.7F) : c.style == 5 ? mix(Palette.rgb(c.top), Palette.rgb(c.horizon), 0.12F) : Palette.rgb(c.horizon);
      float b = c.brightness;
      return new float[]{Math.min(1.0F, (rgb >> 16 & 0xFF) / 255.0F * b), Math.min(1.0F, (rgb >> 8 & 0xFF) / 255.0F * b), Math.min(1.0F, (rgb & 0xFF) / 255.0F * b)};
   }

   private static int mix(int a, int b, float t) {
      int r = Math.round((a >> 16 & 0xFF) * (1.0F - t) + (b >> 16 & 0xFF) * t);
      int g = Math.round((a >> 8 & 0xFF) * (1.0F - t) + (b >> 8 & 0xFF) * t);
      int bl = Math.round((a & 0xFF) * (1.0F - t) + (b & 0xFF) * t);
      return r << 16 | g << 8 | bl;
   }

   /** Animation clock in seconds. Wraps every two hours so the shader keeps its float precision. */
   static float seconds() {
      return (float)((System.nanoTime() - START) / 1.0E9 * c().speed % 7200.0);
   }

   private static final int COVERED_TICKS = 20;
   private static long coveredTick = -1L;
   private static int coveredFor;

   /**
    * True after a second somewhere dark with blocks overhead, like the Glacite Tunnels: the sky is still drawn on every
    * pixel behind the walls there, so only its plain colours are.
    */
   static boolean covered() {
      long now = com.vibeaddons.core.util.Ticks.now();
      if (coveredTick != now) {
         coveredTick = now;
         net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
         net.minecraft.core.BlockPos eye = net.minecraft.core.BlockPos.containing(mc.gameRenderer.mainCamera().position());
         boolean under = mc.level != null && mc.level.dimensionType().hasSkyLight()
            && mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, eye) == 0
            && mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, eye.getX(), eye.getZ()) > eye.getY() + 1;
         coveredFor = under ? coveredFor + 1 : 0;
      }
      return coveredFor >= COVERED_TICKS;
   }

   static int octaves() {
      return OCTAVES[Math.max(0, Math.min(2, c().quality))];
   }

   /** True while an Iris shader pack is on (asked through Iris' public API, checked twice a second). */
   private static boolean shaderPack() {
      if (!FabricLoader.getInstance().isModLoaded("iris")) {
         return false;
      }
      long now = System.currentTimeMillis();
      if (now - irisCheckedAt > 500L) {
         irisCheckedAt = now;
         try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            irisShaders = (Boolean)api.getMethod("isShaderPackInUse").invoke(iris);
         } catch (Throwable t) {
            irisShaders = false;
         }
      }
      return irisShaders;
   }

   public static final class Config {
      private static Config instance;
      public int style = 2;
      public int top = Palette.custom(STYLE_COLORS[2][0]);
      public int mid = Palette.custom(STYLE_COLORS[2][1]);
      public int horizon = Palette.custom(STYLE_COLORS[2][2]);
      public float brightness = 1.0F;
      public float strength = 1.0F;
      public float scale = 1.0F;
      public float stars = 1.0F;
      public float speed = 1.0F;
      /** Full turns of the sky per hour. */
      public float turn = 2.0F;
      public boolean shooting = true;
      public boolean keepSun = false;
      public boolean clouds = false;
      public boolean matchFog = true;
      public int quality = 1;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("customsky", Config.class, Config::new);
            instance.style = Math.max(0, Math.min(STYLES.length - 1, instance.style));
         }
         return instance;
      }

      void useStyleColors() {
         int[] s = STYLE_COLORS[this.style];
         this.top = Palette.custom(s[0]);
         this.mid = Palette.custom(s[1]);
         this.horizon = Palette.custom(s[2]);
      }

      public void save() {
         JsonConfig.save("customsky", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Custom Sky", parent);
      }

      private static String x(double v) {
         return Math.round(v * 100.0) + "%";
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Dropdown("Style", STYLES, () -> c.style, v -> {
            c.style = v;
            c.useStyleColors();
         }));
         this.rows.add(new Header("Colours"));
         this.rows.add(new ColorPicker("Top", () -> c.top, v -> c.top = v));
         this.rows.add(new ColorPicker("Accent", () -> c.mid, v -> c.mid = v));
         this.rows.add(new ColorPicker("Horizon", () -> c.horizon, v -> c.horizon = v));
         this.rows.add(new Action("Back to the style's colours", c::useStyleColors));
         this.rows.add(new Slider("Brightness", 0.0, 3.0, 0.05, () -> c.brightness, v -> c.brightness = (float)v, SettingsScreen::x));
         this.rows.add(new Header("Effect"));
         this.rows.add(new Slider("Strength", 0.1, 2.0, 0.05, () -> c.strength, v -> c.strength = (float)v, SettingsScreen::x));
         this.rows.add(new Slider("Pattern size", 0.4, 2.5, 0.05, () -> c.scale, v -> c.scale = (float)v, SettingsScreen::x));
         this.rows.add(new Slider("Stars", 0.0, 3.0, 0.1, () -> c.stars, v -> c.stars = (float)v, SettingsScreen::x));
         this.rows.add(new Toggle("Shooting stars", () -> c.shooting, v -> c.shooting = v));
         this.rows.add(new Slider("Animation speed", 0.0, 4.0, 0.1, () -> c.speed, v -> c.speed = (float)v, SettingsScreen::x));
         this.rows.add(new Slider("Sky turning", 0.0, 60.0, 1.0, () -> c.turn, v -> c.turn = (float)v, v -> v < 0.5 ? "Off" : String.format(Locale.ROOT, "%.0f per hour", v)));
         this.rows.add(new Header("Blending"));
         this.rows.add(new Toggle("Keep Minecraft's sun and moon", () -> c.keepSun, v -> c.keepSun = v));
         this.rows.add(new Toggle("Keep Minecraft's clouds", () -> c.clouds, v -> c.clouds = v));
         this.rows.add(new Toggle("Match the fog to the sky", () -> c.matchFog, v -> c.matchFog = v));
         this.rows.add(new Dropdown("Quality", QUALITY, () -> c.quality, v -> c.quality = v));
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
