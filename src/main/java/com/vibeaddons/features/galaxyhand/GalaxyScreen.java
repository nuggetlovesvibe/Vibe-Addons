package com.vibeaddons.features.galaxyhand;

import com.mojang.blaze3d.platform.NativeImage;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;

/** Galaxy Hand settings: shared Vibe Addons layout plus a live preview card and animated galaxy background. */
public class GalaxyScreen extends VibeScreen {
   private static final Identifier BG_ID = VibeAddons.id("galaxyhand/dynamic/background");
   private static final Identifier HAND_ID = VibeAddons.id("galaxyhand/dynamic/hand");
   private static final int CARD_W = 150;
   private static DynamicTexture bgTex;
   private static DynamicTexture handTex;
   private final GalaxySettings s = GalaxySettings.get();
   private PreviewWorker worker;
   private boolean haveFrame;
   private Dropdown colourDropdown;
   private Dropdown lookDropdown;

   public GalaxyScreen(Screen parent) {
      super("Galaxy", parent);
   }

   @Override
   protected void init() {
      if (bgTex == null) {
         TextureManager tm = Minecraft.getInstance().getTextureManager();
         bgTex = new DynamicTexture(() -> "galaxyhand background", PreviewWorker.BG_W, PreviewWorker.BG_H, false);
         handTex = new DynamicTexture(() -> "galaxyhand hand", 140, 180, false);
         tm.register(BG_ID, bgTex);
         tm.register(HAND_ID, handTex);
      }
      if (this.worker == null) {
         this.worker = new PreviewWorker(this.s);
         this.worker.start();
      }
      super.init();
   }

   @Override
   protected void buildRows() {
      GalaxySettings s = this.s;
      this.rows.add(new Toggle("Enabled", GalaxyHandFeature.INSTANCE::isEnabled, GalaxyHandFeature.INSTANCE::setEnabled));
      this.colourDropdown = new Dropdown("Colour", GalaxySettings.STYLE_NAMES, () -> s.style, v -> s.style = v);
      this.rows.add(new Toggle("Whole body (F5)", () -> s.wholeBody, v -> s.wholeBody = v));
      this.rows.add(new Toggle("Body outline", () -> s.bodyOutline, v -> s.bodyOutline = v));
      this.rows.add(new Toggle("Galaxy on cape", () -> s.galaxyCape, v -> s.galaxyCape = v));
      this.lookDropdown = new Dropdown("Look", GalaxySettings.LOOKS, () -> s.look, v -> s.look = v);
      this.rows.add(this.lookDropdown);
      this.rows.add(this.colourDropdown);
      this.rows.add(new Dropdown("Background Direction", GalaxySettings.BACKGROUND_MODES, () -> s.backgroundMode, v -> s.backgroundMode = v));
      this.rows.add(new Dropdown("Vapour direction", GalaxySettings.VAPOR_DIRECTIONS, () -> s.vaporDirection, v -> s.vaporDirection = v));
      this.rows.add(new Dropdown("Star drift", GalaxySettings.STAR_DRIFT, () -> s.starDrift, v -> s.starDrift = v));
      this.rows.add(new Toggle("Hand outline", () -> s.outline, v -> s.outline = v));
      this.rows.add(new Toggle("Star twinkle", () -> s.twinkle, v -> s.twinkle = v));
      this.rows.add(new Slider("Brightness", 0.2, 3.0, () -> s.brightness, v -> s.brightness = (float)v, v -> Math.round(v * 100.0) + "%"));
      this.rows.add(new Slider("Outline brightness", 0.0, 2.0, () -> s.outlineBrightness, v -> s.outlineBrightness = (float)v, v -> Math.round(v * 100.0) + "%"));
      this.rows.add(new Slider("Twinkle brightness", 0.0, 1.0, () -> s.twinkleBrightness, v -> s.twinkleBrightness = (float)v, v -> Math.round(v * 100.0) + "%"));
      this.rows.add(new Slider("Star density", 0.0, 0.5, () -> s.starDensity, v -> s.starDensity = (float)v, v -> Math.round(v * 200.0) + "%"));
      this.rows.add(new Slider("Vapour speed", 0.0, 3.0, () -> s.vaporSpeed, v -> s.vaporSpeed = (float)v, v -> String.format("%.2fx", v)));
      this.rows.add(new Slider("Vapour opacity", 0.0, 1.0, () -> s.vaporOpacity, v -> s.vaporOpacity = (float)v, v -> Math.round(v * 100.0) + "%"));
      this.rows.add(new Slider("Galaxy opacity", 0.0, 1.0, () -> s.galaxyOpacity, v -> s.galaxyOpacity = (float)v, v -> Math.round(v * 100.0) + "%"));
      this.rows.add(new Slider("See-through (new looks)", 0.0, 0.6, () -> s.seeThrough, v -> s.seeThrough = (float)v, v -> Math.round(v * 100.0) + "%"));
      this.rows.add(new Toggle("Show other players' galaxy", () -> s.showOthers, v -> s.showOthers = v));
      this.rows.add(new WhitelistRow());
   }

   @Override
   protected int cardWidth() {
      return CARD_W;
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      this.s.copyFrom(new GalaxySettings());
      return true;
   }

   @Override
   protected void save() {
      this.s.save();
      GalaxySync.share();
   }

   @Override
   public void removed() {
      if (this.worker != null) {
         this.worker.stop();
         this.worker = null;
      }
      super.removed();
   }

   private static void upload(DynamicTexture tex, int[] px, int w, int h) {
      NativeImage img = tex.getPixels();
      if (img != null) {
         for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
               img.setPixelABGR(x, y, px[y * w + x]);
            }
         }
         tex.upload();
      }
   }

   @Override
   protected void drawScreenBackground(GuiGraphicsExtractor g) {
      if (this.worker != null && this.worker.takeFrame((bg, hand) -> {
         upload(bgTex, bg, PreviewWorker.BG_W, PreviewWorker.BG_H);
         upload(handTex, hand, 140, 180);
      })) {
         this.haveFrame = true;
      }
      super.drawScreenBackground(g);
   }

   /** Panels show the galaxy in the style being edited (live), instead of the random menu backdrop. */
   @Override
   protected void panelBackdrop(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      if (this.haveFrame) {
         g.blit(RenderPipelines.GUI_TEXTURED, BG_ID, x, y, 0.0F, 0.0F, w, h,
            PreviewWorker.BG_W, PreviewWorker.BG_H, PreviewWorker.BG_W, PreviewWorker.BG_H);
         g.fill(x, y, x + w, y + h, 0xB0000000);
      } else {
         super.panelBackdrop(g, x, y, w, h);
      }
   }

   @Override
   protected void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      if (this.worker != null) {
         this.worker.styleOverride = this.openDropdown == this.colourDropdown && this.colourDropdown != null ? this.colourDropdown.hoveredItem(mx, my) : -1;
         this.worker.lookOverride = this.openDropdown == this.lookDropdown && this.lookDropdown != null ? this.lookDropdown.hoveredItem(mx, my) : -1;
      }
      g.text(this.font, "Preview", x + PAD + 1, y + PAD, -1, false);
      if (this.haveFrame) {
         int hw = 140;
         int hh = hw * 180 / 140;
         g.enableScissor(x + 2, y + HEADER, x + w - 2, y + h - 6);
         g.blit(RenderPipelines.GUI_TEXTURED, HAND_ID, x + 5, y + h - hh - 2, 0.0F, 0.0F, hw, hh, 140, 180, 140, 180);
         g.disableScissor();
      }
   }

   private class WhitelistRow extends Dropdown {
      WhitelistRow() {
         super("Whitelist", () -> GalaxyScreen.this.s.whitelistNames.stream().map(n -> "✕  " + n).toArray(String[]::new), () -> -1, GalaxyWhitelist::remove);
      }

      @Override
      protected String current() {
         return "";
      }

      @Override
      protected String value() {
         this.options = this.optionsSupplier.get();
         int n = this.options.length;
         return n == 0 ? "empty (set key in Controls)" : n + (n == 1 ? " item" : " items") + (GalaxyScreen.this.openDropdown == this ? "  ▴" : "  ▾");
      }
   }
}
