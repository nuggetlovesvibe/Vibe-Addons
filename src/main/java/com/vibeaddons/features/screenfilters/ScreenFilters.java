package com.vibeaddons.features.screenfilters;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.render.PostFx;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.PostChain;

/** Screen Filters: colour grading, glow, sharpening and lens effects on the world, under the HUD. */
public final class ScreenFilters extends Feature {
   public static final ScreenFilters INSTANCE = new ScreenFilters();
   private static final String PLAIN = "filters";
   private static final String GLOW = "filters_glow";
   static final String[] LOOKS = {"Custom", "Vibrant", "Cinematic", "Warm", "Cold", "Dreamy", "Black & White", "Old Film", "Night Vision",
      "Noir", "Golden Hour", "Fantasy", "Retro"};
   /** Extra filters that can be stacked on top of the base look, in the order the shader runs them. */
   static final String[] EXTRAS = {"Blur", "Pixelate", "Focus", "Gamma", "Hue Shift", "Posterize", "Black and White", "Colour Blind Help", "Cinema Bars"};
   static final String[] BLIND = {"Deuteranopia (red-green)", "Protanopia (red-green)", "Tritanopia (blue-yellow)"};
   private static final Gson GSON = new Gson();
   /** Set while the FPS is too low, so the filters stay off until it recovers a little. */
   private boolean tooSlow;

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
      if (c.minFps > 0) {
         int fps = Minecraft.getInstance().getFps();
         // A small gap between off and on, so it doesn't flicker right at the limit.
         this.tooSlow = this.tooSlow ? fps < c.minFps + 5 : fps < c.minFps;
         if (this.tooSlow) {
            return;
         }
      }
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
      PostFx.set(effect, chain, "FxConfig",
         c.on("Blur") ? c.blur / 100.0F : 0.0F, c.on("Pixelate") ? c.pixel : 0.0F, c.on("Posterize") ? c.posterize : 0.0F, c.on("Hue Shift") ? c.hue / 360.0F : 0.0F,
         c.on("Gamma") ? c.gamma / 100.0F : 1.0F, c.on("Cinema Bars") ? c.bars / 100.0F : 0.0F, c.focusAt / 100.0F, c.focusSize / 100.0F,
         c.on("Focus") ? c.focusBlur / 100.0F : 0.0F, c.on("Black and White") ? c.bw / 100.0F : 0.0F, c.blindMode + 1.0F, c.on("Colour Blind Help") ? c.blindHelp / 100.0F : 0.0F);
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
      /** Extra filters turned on, by name from EXTRAS. */
      public List<String> extras = new ArrayList<>();
      public int blur = 40;
      /** Size of one big pixel, in screen pixels. */
      public int pixel = 4;
      public int focusAt = 50;
      public int focusSize = 30;
      public int focusBlur = 60;
      public int gamma = 100;
      /** Degrees. */
      public int hue = 0;
      /** Colour steps per channel. */
      public int posterize = 8;
      public int bw = 100;
      public int blindMode = 0;
      public int blindHelp = 100;
      /** Height of each bar, percent of the screen. */
      public int bars = 12;
      /** Filters switch off below this FPS; 0 = never. */
      public int minFps = 0;
      /** Three saved looks, as json, or null when empty. */
      public String[] slots = new String[3];

      boolean on(String extra) {
         return this.extras.contains(extra);
      }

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

      /** Everything but the saved slots and the FPS limit, as json. */
      String snapshot() {
         Config copy = GSON.fromJson(GSON.toJson(this), Config.class);
         copy.slots = null;
         copy.look = 0;
         return GSON.toJson(copy);
      }

      void restore(String json) {
         Config from = GSON.fromJson(json, Config.class);
         String[] keep = this.slots;
         int fps = this.minFps;
         JsonConfig.assign(this, from);
         this.slots = keep;
         this.minFps = fps;
         this.look = 0;
         if (this.extras == null) {
            this.extras = new ArrayList<>();
         }
      }

      void use(int look) {
         this.look = look;
         if (look > 0) {
            this.extras = new ArrayList<>();
         }
         switch (look) {
            case 1 -> this.set(100, 108, 135, 0, 20, 15, 0, 0, 0, 0xFFFFFF, 0);
            case 2 -> this.set(97, 118, 88, 22, 25, 10, 45, 8, 10, 0xFFFFFF, 0);
            case 3 -> this.set(103, 104, 110, 55, 20, 0, 15, 0, 0, 0xFFFFFF, 0);
            case 4 -> this.set(100, 106, 95, -55, 15, 5, 15, 0, 0, 0xFFFFFF, 0);
            case 5 -> this.set(106, 92, 112, 15, 75, 0, 20, 0, 0, 0xFFFFFF, 0);
            case 6 -> this.set(102, 118, 0, 0, 15, 10, 25, 0, 0, 0xFFFFFF, 0);
            case 7 -> this.set(98, 105, 60, 30, 10, 0, 60, 45, 15, 0xE8C48A, 65);
            case 8 -> this.set(180, 110, 20, 0, 40, 0, 55, 30, 0, 0x55FF77, 80);
            case 9 -> {
               this.set(96, 135, 100, 0, 10, 15, 55, 25, 0, 0xFFFFFF, 0);
               this.extras.add("Black and White");
               this.bw = 100;
               this.extras.add("Gamma");
               this.gamma = 115;
            }
            case 10 -> this.set(104, 106, 118, 70, 35, 5, 25, 0, 0, 0xFFC86B, 25);
            case 11 -> {
               this.set(104, 102, 160, -10, 60, 0, 20, 0, 0, 0xFFFFFF, 0);
               this.extras.add("Hue Shift");
               this.hue = -12;
            }
            case 12 -> {
               this.set(100, 112, 120, 15, 0, 0, 30, 10, 0, 0xFFFFFF, 0);
               this.extras.add("Pixelate");
               this.pixel = 3;
               this.extras.add("Posterize");
               this.posterize = 6;
            }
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

      private void looks(Config c) {
         this.rows.add(new Header("My looks"));
         for (int i = 0; i < 3; i++) {
            int slot = i;
            String name = "Look " + (i + 1);
            if (c.slots[slot] == null) {
               this.rows.add(new Action("Save current as " + name, () -> {
                  c.slots[slot] = c.snapshot();
                  this.rebuild();
               }));
            } else {
               this.rows.add(new Action("Load " + name, () -> {
                  c.restore(c.slots[slot]);
                  this.rebuild();
               }));
               this.rows.add(new Action("Overwrite " + name + " with current", () -> c.slots[slot] = c.snapshot()));
               this.rows.add(new Action("Delete " + name, () -> {
                  c.slots[slot] = null;
                  this.rebuild();
               }));
            }
         }
      }

      private void extras(Config c) {
         this.rows.add(new Header("Extra filters"));
         List<String> left = new ArrayList<>();
         for (String e : EXTRAS) {
            if (!c.on(e)) {
               left.add(e);
            }
         }
         if (!left.isEmpty()) {
            String[] opts = new String[left.size() + 1];
            opts[0] = "Pick one";
            for (int i = 0; i < left.size(); i++) {
               opts[i + 1] = left.get(i);
            }
            this.rows.add(new Dropdown("Add a filter", opts, () -> 0, i -> {
               if (i > 0) {
                  c.extras.add(opts[i]);
                  c.look = 0;
                  this.rebuild();
               }
            }));
         }
         // Shown in the order the shader applies them.
         for (String e : EXTRAS) {
            if (!c.on(e)) {
               continue;
            }
            this.rows.add(new Header(e));
            switch (e) {
               case "Blur" -> this.percent("Amount", 0, 100, 5, () -> c.blur, v -> c.blur = v);
               case "Pixelate" -> this.rows.add(new Slider("Pixel size", 2, 16, 1, () -> c.pixel, v -> {
                  c.pixel = (int)Math.round(v);
                  c.look = 0;
               }, v -> Math.round(v) + "px"));
               case "Focus" -> {
                  this.percent("Focus height", 0, 100, 5, () -> c.focusAt, v -> c.focusAt = v);
                  this.percent("Focus size", 5, 90, 5, () -> c.focusSize, v -> c.focusSize = v);
                  this.percent("Blur outside", 0, 100, 5, () -> c.focusBlur, v -> c.focusBlur = v);
               }
               case "Gamma" -> this.percent("Gamma", 50, 200, 5, () -> c.gamma, v -> c.gamma = v);
               case "Hue Shift" -> this.rows.add(new Slider("Hue", -180, 180, 5, () -> c.hue, v -> {
                  c.hue = (int)Math.round(v);
                  c.look = 0;
               }, v -> Math.round(v) + "°"));
               case "Posterize" -> this.rows.add(new Slider("Colour steps", 2, 32, 1, () -> c.posterize, v -> {
                  c.posterize = (int)Math.round(v);
                  c.look = 0;
               }, v -> String.valueOf(Math.round(v))));
               case "Black and White" -> this.percent("Amount", 0, 100, 5, () -> c.bw, v -> c.bw = v);
               case "Colour Blind Help" -> {
                  this.rows.add(new Dropdown("Type", BLIND, () -> c.blindMode, v -> c.blindMode = v));
                  this.percent("Strength", 0, 100, 5, () -> c.blindHelp, v -> c.blindHelp = v);
               }
               case "Cinema Bars" -> this.percent("Bar height", 2, 25, 1, () -> c.bars, v -> c.bars = v);
               default -> {
               }
            }
            this.rows.add(new Action("Remove " + e, () -> {
               c.extras.remove(e);
               c.look = 0;
               this.rebuild();
            }));
         }
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Dropdown("Look", LOOKS, () -> c.look, v -> {
            c.use(v);
            this.rebuild();
         }));
         this.looks(c);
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
         this.extras(c);
         this.rows.add(new Header("Performance"));
         this.rows.add(new Slider("Off below this FPS", 0, 120, 5, () -> c.minFps, v -> c.minFps = (int)Math.round(v),
            v -> v < 1 ? "Never" : Math.round(v) + " FPS"));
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
