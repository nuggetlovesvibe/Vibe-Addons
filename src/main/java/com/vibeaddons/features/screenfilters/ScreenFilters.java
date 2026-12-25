package com.vibeaddons.features.screenfilters;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.render.PostFx;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.PostChain;

/** Screen Filters: colour grading, glow, sharpening and lens effects on the world, under the HUD. */
public final class ScreenFilters extends Feature {
   public static final ScreenFilters INSTANCE = new ScreenFilters();
   private static final String PLAIN = "filters";
   private static final String GLOW = "filters_glow";
   static final String[] LOOKS = {"Custom", "Vibrant", "Cinematic", "Warm", "Cold", "Dreamy", "Black & White", "Old Film", "Night Vision"};

   private ScreenFilters() {
      super("screenfilters", "Screen Filters", "Colour looks for the world: glow, sharpen, saturation, warmth, vignette, film grain and more", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "◐";
   }

   @Override
   public int iconColor() {
      return 0xFFFF922B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
   }

   @Override
   protected void onToggle(boolean enabled) {
      PostFx.retry(PLAIN);
      PostFx.retry(GLOW);
   }

   /** Called once per frame when the world has been drawn. */
   public void render() {
      if (!this.isEnabled()) {
         return;
      }
      Config c = Config.get();
      boolean glow = c.glow > 0;
      String effect = glow ? GLOW : PLAIN;
      PostChain chain = PostFx.chain(effect);
      if (chain == null) {
         return;
      }
      int tint = Palette.rgb(c.tint);
      PostFx.set(effect, chain, "GradeConfig",
         c.brightness / 100.0F, c.contrast / 100.0F, c.saturation / 100.0F, c.warmth / 100.0F,
         c.vignette / 100.0F, c.grain / 400.0F, c.split / 100.0F, c.sharpen / 50.0F,
         (tint >> 16 & 0xFF) / 255.0F, (tint >> 8 & 0xFF) / 255.0F, (tint & 0xFF) / 255.0F, c.tintAmount / 100.0F,
         c.glow / 100.0F, 0.0F, 0.0F, 0.0F);
      if (glow) {
         PostFx.set(effect, chain, "BrightConfig", c.glowFrom / 100.0F);
      }
      PostFx.run(effect, chain);
   }

   public static final class Config {
      private static Config instance;
      public int look = 1;
      public int brightness = 100;
      public int contrast = 108;
      public int saturation = 135;
      /** -100 cold to 100 warm. */
      public int warmth = 0;
      public int glow = 20;
      /** How bright something has to be before it glows. */
      public int glowFrom = 65;
      public int sharpen = 15;
      public int vignette = 0;
      public int grain = 0;
      public int split = 0;
      public int tint = Palette.custom(0xFFFFFF);
      public int tintAmount = 0;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("screenfilters", Config.class, Config::new);
         }
         return instance;
      }

      private void set(int brightness, int contrast, int saturation, int warmth, int glow, int sharpen, int vignette, int grain, int split, int tint, int tintAmount) {
         this.brightness = brightness;
         this.contrast = contrast;
         this.saturation = saturation;
         this.warmth = warmth;
         this.glow = glow;
         this.glowFrom = 65;
         this.sharpen = sharpen;
         this.vignette = vignette;
         this.grain = grain;
         this.split = split;
         this.tint = Palette.custom(tint);
         this.tintAmount = tintAmount;
      }

      void use(int look) {
         this.look = look;
         switch (look) {
            case 1 -> this.set(100, 108, 135, 0, 20, 15, 0, 0, 0, 0xFFFFFF, 0);
            case 2 -> this.set(97, 118, 88, 22, 25, 10, 45, 8, 10, 0xFFFFFF, 0);
            case 3 -> this.set(103, 104, 110, 55, 20, 0, 15, 0, 0, 0xFFFFFF, 0);
            case 4 -> this.set(100, 106, 95, -55, 15, 5, 15, 0, 0, 0xFFFFFF, 0);
            case 5 -> this.set(106, 92, 112, 15, 75, 0, 20, 0, 0, 0xFFFFFF, 0);
            case 6 -> this.set(102, 118, 0, 0, 15, 10, 25, 0, 0, 0xFFFFFF, 0);
            case 7 -> this.set(98, 105, 60, 30, 10, 0, 60, 45, 15, 0xE8C48A, 65);
            case 8 -> this.set(180, 110, 20, 0, 40, 0, 55, 30, 0, 0x55FF77, 80);
            default -> {
            }
         }
      }

      public void save() {
         JsonConfig.save("screenfilters", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Screen Filters", parent);
      }

      private void percent(String label, int min, int max, int step, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
         this.rows.add(new Slider(label, min, max, step, get::getAsInt, v -> {
            set.accept((int)Math.round(v));
            Config.get().look = 0;
         }, v -> Math.round(v) + "%"));
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Dropdown("Look", LOOKS, () -> c.look, c::use));
         this.rows.add(new Header("Colour"));
         this.percent("Brightness", 40, 180, 1, () -> c.brightness, v -> c.brightness = v);
         this.percent("Contrast", 50, 170, 1, () -> c.contrast, v -> c.contrast = v);
         this.percent("Saturation", 0, 250, 5, () -> c.saturation, v -> c.saturation = v);
         this.percent("Warmth", -100, 100, 5, () -> c.warmth, v -> c.warmth = v);
         this.rows.add(new ColorPicker("Tint colour", () -> c.tint, v -> c.tint = v));
         this.percent("Tint amount", 0, 100, 5, () -> c.tintAmount, v -> c.tintAmount = v);
         this.rows.add(new Header("Glow"));
         this.percent("Glow", 0, 150, 5, () -> c.glow, v -> c.glow = v);
         this.percent("Glow starts at", 30, 95, 5, () -> c.glowFrom, v -> c.glowFrom = v);
         this.rows.add(new Header("Lens"));
         this.percent("Sharpen", 0, 100, 5, () -> c.sharpen, v -> c.sharpen = v);
         this.percent("Dark corners", 0, 100, 5, () -> c.vignette, v -> c.vignette = v);
         this.percent("Film grain", 0, 100, 5, () -> c.grain, v -> c.grain = v);
         this.percent("Colour split", 0, 100, 5, () -> c.split, v -> c.split = v);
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
