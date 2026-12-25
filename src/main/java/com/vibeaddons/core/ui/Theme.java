package com.vibeaddons.core.ui;

import com.vibeaddons.core.JsonConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Menu look, set in the menu's Settings tab. Saved as config/vibeaddons/menu.json. */
public final class Theme {
   public static final String[] BACKGROUNDS = {"Glass", "Gradient", "Galaxy", "Transparent"};
   public static final int GLASS = 0;
   public static final int GRADIENT = 1;
   public static final int GALAXY = 2;
   public static final int TRANSPARENT = 3;
   public static final int MODERN = 0;
   public static final int BUBBLE = 1;
   public static final int PIXEL = 2;
   public static final String[] LAYOUTS = {"Grid", "List", "Tabs"};
   public static final int GRID = 0;
   public static final int LIST = 1;
   public static final int TABS = 2;

   /**
    * How a style draws module cards. Colours are ARGB; "on" mixes the body toward the accent (at onAlpha) by onMix.
    * radius = the style's starting corner roundness (-1 = keep the current one); the Corner roundness slider always wins.
    * outline 0 = none.
    */
   public record StyleDef(String name, int font, int radius, boolean smooth, int body, int bodyHover, float onAlpha, float onMix,
                          int outline, int outlineHover, float outlineOn, boolean glow, boolean bar) {
   }

   public static final StyleDef[] STYLE_DEFS = {
      new StyleDef("Modern", Fonts.SLEEK, -1, true, 0x12FFFFFF, 0x22FFFFFF, 0.20F, 1.0F, 0x1AFFFFFF, 0x40FFFFFF, 0.70F, false, false),
      new StyleDef("Bubble", Fonts.SLEEK, -1, true, 0xA0101014, 0xB01A1A22, 0.35F, 0.25F, 0x30FFFFFF, 0x60FFFFFF, 0.85F, true, true),
      new StyleDef("Pixel", Fonts.MINECRAFT, 2, false, 0xD10C0C10, 0xD1201828, 0.55F, 0.70F, 0x40FFFFFF, 0x60FFFFFF, 1.0F, false, false),
      new StyleDef("Neon", Fonts.SLEEK, 3, true, 0xE0050508, 0xE00B0B14, 0.25F, 0.50F, 0x50FFFFFF, 0x80FFFFFF, 1.0F, true, false),
      new StyleDef("Terminal", Fonts.MINECRAFT, 0, false, 0xF0000000, 0xF00A0F0A, 0.20F, 0.50F, 0x30FFFFFF, 0x50FFFFFF, 0.9F, false, true),
      new StyleDef("Soft", Fonts.SLEEK, 10, true, 0x26FFFFFF, 0x36FFFFFF, 0.35F, 0.80F, 0, 0x30FFFFFF, 0.5F, false, false),
      new StyleDef("Minimal", Fonts.SLEEK, 4, true, 0x06FFFFFF, 0x14FFFFFF, 0.14F, 1.0F, 0, 0, 0.0F, false, true),
      new StyleDef("Midnight", Fonts.SLEEK, -1, true, 0xC0080B1A, 0xC0111733, 0.30F, 0.45F, 0x283C5AFF, 0x50607AFF, 0.85F, true, false)
   };
   public static final String[] STYLES = java.util.Arrays.stream(STYLE_DEFS).map(StyleDef::name).toArray(String[]::new);

   /** Saved fields. */
   public static final class Config {
      public int accent = 17;
      public int style = MODERN;
      public int layout = GRID;
      /** Main menu size, set by dragging its edges (0 = default). */
      public int menuW = 0;
      public int menuH = 0;
      /** Settings panel size, set by dragging its edges (0 = default). */
      public int settingsW = 0;
      public int settingsH = 0;
      /** Settings version for the corner roundness fix: 0 = saved while styles ignored the slider. */
      public int radiusVersion = 0;
      /** Menu font (Fonts index; 0 = match the style). */
      public int font = Fonts.MATCH;
      /** HUD font (Fonts index; 0 = same as the menu font). */
      public int hudFont = 0;
      /** Use the menu font for all game text (chat, HUD, everything). */
      public boolean fontEverywhere = false;
      /** HudStyle index for overlay HUD boxes. */
      public int hudStyle = 0;
      /** When on, every HUD box and bubble uses hudOpacity instead of its own opacity setting. */
      public boolean globalHudOpacity = false;
      public int hudOpacity = 60;
      /** No box or outline on any HUD or bubble, whatever their own settings. */
      public boolean transparentHuds = false;
      /** Overlays below are drawn with the menu's own background instead of their own (see {@link #syncs}). */
      public boolean syncLook = false;
      public boolean syncScoreboard = true;
      public boolean syncStorage = true;
      public boolean syncInventory = true;
      public boolean syncHuds = true;
      public int background = GLASS;
      /** Gradient background colours (Palette values). */
      public int gradientTop = 17;
      public int gradientBottom = 0;
      public int opacity = 92;
      public int radius = 6;
      public int dim = 35;
      public boolean animations = true;
      public boolean smooth = true;
      public boolean descriptions = true;
      public boolean categoryCounts = true;
      /** The little symbols next to each category / tab name. */
      public boolean categoryIcons = true;
      /** Category the menu was last on, so it opens there again. */
      public String lastCategory = "";
      /** How far that category was scrolled down when the menu closed. */
      public double lastScroll = 0.0;
   }

   private static Config config;

   private Theme() {
   }

   public static Config get() {
      if (config == null) {
         config = JsonConfig.load("menu", Config.class, Config::new);
         if (config.radiusVersion < 1) {
            // Styles used to override the slider; start from what the style looked like so nothing jumps.
            int r = STYLE_DEFS[style()].radius();
            if (r >= 0) {
               config.radius = r;
            }
            config.radiusVersion = 1;
            save();
         }
      }
      return config;
   }

   public static void save() {
      JsonConfig.save("menu", get());
   }

   /** The category the menu was on when it was last used, or null. */
   static com.vibeaddons.core.Category lastCategory() {
      try {
         return get().lastCategory == null || get().lastCategory.isEmpty() ? null : com.vibeaddons.core.Category.valueOf(get().lastCategory);
      } catch (IllegalArgumentException e) {
         return null;
      }
   }

   /** Where the menu was left, so it opens there again. */
   static void rememberPlace(com.vibeaddons.core.Category c, double scroll) {
      if (c != null && (!c.name().equals(get().lastCategory) || scroll != get().lastScroll)) {
         get().lastCategory = c.name();
         get().lastScroll = scroll;
         save();
      }
   }

   static double lastScroll() {
      return get().lastScroll;
   }

   public static void reset() {
      String category = get().lastCategory;
      double scroll = get().lastScroll;
      JsonConfig.assign(get(), new Config());
      get().lastCategory = category;
      get().lastScroll = scroll;
   }

   /** Things that can take over the menu's look. */
   public enum Sync {
      SCOREBOARD, STORAGE, INVENTORY, HUDS
   }

   /** True when this overlay uses the menu's background, colours, opacity and corners instead of its own. */
   public static boolean syncs(Sync what) {
      Config c = get();
      return c.syncLook && switch (what) {
         case SCOREBOARD -> c.syncScoreboard;
         case STORAGE -> c.syncStorage;
         case INVENTORY -> c.syncInventory;
         case HUDS -> c.syncHuds;
      };
   }

   public static int accent() {
      return Palette.argb(get().accent);
   }

   public static int accent(float alpha) {
      return Palette.argb(get().accent, 0.0F, alpha);
   }

   /** Accent mixed toward white, for highlighted text. */
   public static int accentLight() {
      return mix(accent(), 0xFFFFFFFF, 0.55F);
   }

   public static int style() {
      return Math.max(0, Math.min(STYLE_DEFS.length - 1, get().style));
   }

   public static StyleDef styleDef() {
      return STYLE_DEFS[style()];
   }

   public static int layout() {
      return Math.max(0, Math.min(LAYOUTS.length - 1, get().layout));
   }

   /** Corner roundness from the slider in Menu Settings (0 = square corners). */
   public static int radius() {
      return Math.max(0, Math.min(MAX_RADIUS, get().radius));
   }

   public static final int MAX_RADIUS = 14;

   /** Picks a style and moves the roundness slider to that style's own corners. */
   public static void setStyle(int style) {
      Config c = get();
      c.style = style;
      int r = STYLE_DEFS[style()].radius();
      if (r >= 0) {
         c.radius = r;
      }
   }

   /** Smoothing factor for hover/fade animations this frame (instant when animations are off). */
   public static float lerp(float dt, float speed) {
      return get().animations ? Math.min(1.0F, dt * speed) : 1.0F;
   }

   public static int mix(int a, int b, float t) {
      int r = 0;
      for (int s = 0; s <= 24; s += 8) {
         int ca = a >>> s & 0xFF;
         int cb = b >>> s & 0xFF;
         r |= Math.round(ca + (cb - ca) * t) << s;
      }
      return r;
   }

   private static int withAlpha(int rgb, float a) {
      return Math.round(Math.max(0.0F, Math.min(1.0F, a)) * 255.0F) << 24 | rgb & 0xFFFFFF;
   }

   /** Fills a window/panel with the chosen background, rounded. */
   public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      panel(g, x, y, w, h, get().background, get().opacity, 1.0F);
   }

   /** The same panel for a HUD, at its own opacity (0-100); {@code fade} 0-1 fades all of it for animations. */
   public static void hudPanel(GuiGraphicsExtractor g, int x, int y, int w, int h, int opacity, float fade) {
      panel(g, x, y, w, h, get().background, opacity, fade);
   }

   /** A panel drawn over other content: never transparent, so what's underneath doesn't show through. */
   public static void popup(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      int bg = get().background;
      panel(g, x, y, w, h, bg == TRANSPARENT ? GLASS : bg, get().opacity, 1.0F);
   }

   /** A window that has to stay readable over anything: the menu's look, but close to solid whatever its opacity. */
   public static void window(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      int bg = get().background;
      panel(g, x, y, w, h, bg == TRANSPARENT ? GLASS : bg, Math.max(94, get().opacity), 1.0F);
   }

   private static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int background, int opacity, float fade) {
      Config c = get();
      int r = radius() + 2;
      float a = opacity / 100.0F;
      int base = mix(0xFF0E0E13, accent() | 0xFF000000, 0.05F);
      switch (background) {
         case TRANSPARENT -> {
         }
         case GALAXY -> AnimatedBackground.drawIn(g, x, y, w, h, r, withAlpha(0x000000, Math.min(0.92F, a * 0.85F)), fade);
         case GRADIENT -> Draw.roundGradient(g, x, y, w, h, r, withAlpha(mix(base, Palette.argb(c.gradientTop), 0.55F), a * fade), withAlpha(mix(base, Palette.argb(c.gradientBottom), 0.55F), a * fade));
         default -> Draw.roundFill(g, x, y, w, h, r, withAlpha(base, a * fade));
      }
      Draw.roundOutline(g, x, y, w, h, r, VibeScreen.alpha(0x24FFFFFF, fade));
   }

   /** Dims the game behind a menu. */
   public static void dim(GuiGraphicsExtractor g, int w, int h) {
      g.fill(0, 0, w, h, withAlpha(0, get().dim / 100.0F));
   }

   /** Pushes the theme into the shared VibeScreen colours. Call once per frame. */
   public static void refresh() {
      VibeScreen.ACCENT = accentLight();
      VibeScreen.HOVER = accent(0.30F);
      VibeScreen.ENABLED = accent(0.16F);
   }
}
