package com.vibeaddons.core.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** The menu's Settings tab: accent colour, background, opacity, roundness and other menu QoL options, with a live preview. */
public class MenuSettingsScreen extends VibeScreen {
   private boolean demo = true;

   public MenuSettingsScreen(Screen parent) {
      super("Menu Settings", parent);
   }

   @Override
   protected void buildRows() {
      Theme.Config c = Theme.get();
      this.rows.add(new Header("Menu look"));
      this.rows.add(new Dropdown("Style", Theme.STYLES, () -> c.style, Theme::setStyle));
      this.rows.add(new Dropdown("Layout", Theme.LAYOUTS, () -> c.layout, v -> c.layout = v));
      this.rows.add(new ColorPicker("Accent color", () -> c.accent, v -> c.accent = v));
      this.rows.add(new Dropdown("Background", Theme.BACKGROUNDS, () -> c.background, v -> {
         c.background = v;
         this.rebuild();
      }));
      if (c.background == Theme.GRADIENT) {
         this.rows.add(new ColorPicker("Gradient top color", () -> c.gradientTop, v -> c.gradientTop = v));
         this.rows.add(new ColorPicker("Gradient bottom color", () -> c.gradientBottom, v -> c.gradientBottom = v));
      }
      this.rows.add(new Slider("Corner roundness", 0.0, Theme.MAX_RADIUS, 1.0, () -> c.radius, v -> c.radius = (int)Math.round(v), v -> Long.toString(Math.round(v))));
      if (c.background != Theme.TRANSPARENT) {
         this.rows.add(new Slider("Menu opacity", 40.0, 100.0, 1.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      }
      this.rows.add(new Slider("Dim game behind menu", 0.0, 80.0, 5.0, () -> c.dim, v -> c.dim = (int)Math.round(v), v -> Math.round(v) + "%"));
      this.rows.add(new Toggle("Smooth edges", () -> c.smooth, v -> c.smooth = v));
      this.rows.add(new Header("Use this look everywhere"));
      this.rows.add(new Toggle("Apply menu look to overlays", () -> c.syncLook, v -> {
         c.syncLook = v;
         this.rebuild();
      }));
      if (c.syncLook) {
         this.rows.add(new Toggle("Custom Scoreboard", () -> c.syncScoreboard, v -> c.syncScoreboard = v));
         this.rows.add(new Toggle("Storage Overlay", () -> c.syncStorage, v -> c.syncStorage = v));
         this.rows.add(new Toggle("Inventory, chests and Pets", () -> c.syncInventory, v -> c.syncInventory = v));
         this.rows.add(new Toggle("Other HUDs and bubbles", () -> c.syncHuds, v -> c.syncHuds = v));
      }
      this.rows.add(new Header("Fonts"));
      this.rows.add(new Dropdown("Menu font", Fonts.NAMES, () -> c.font, v -> c.font = v));
      this.rows.add(new Dropdown("HUD font", Fonts.HUD_NAMES, () -> c.hudFont, v -> c.hudFont = v));
      this.rows.add(new Toggle("Use font everywhere (chat, HUD)", () -> c.fontEverywhere, v -> c.fontEverywhere = v));
      this.rows.add(new Header("HUD"));
      this.rows.add(new Dropdown("HUD style", com.vibeaddons.core.hud.HudStyle.NAMES, () -> c.hudStyle, v -> c.hudStyle = v));
      this.rows.add(new Toggle("Transparent HUDs and bubbles (all)", () -> c.transparentHuds, v -> c.transparentHuds = v));
      this.rows.add(new Toggle("One opacity for every HUD and bubble", () -> c.globalHudOpacity, v -> {
         c.globalHudOpacity = v;
         this.rebuild();
      }));
      if (c.globalHudOpacity) {
         this.rows.add(new Slider("HUD / bubble opacity", 0.0, 100.0, 1.0, () -> c.hudOpacity, v -> c.hudOpacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      }
      this.rows.add(new Header("Behaviour"));
      this.rows.add(new Toggle("Animations", () -> c.animations, v -> c.animations = v));
      this.rows.add(new Toggle("Show module descriptions", () -> c.descriptions, v -> c.descriptions = v));
      this.rows.add(new Toggle("Show on/total counts", () -> c.categoryCounts, v -> c.categoryCounts = v));
      this.rows.add(new Toggle("Category icons", () -> c.categoryIcons, v -> c.categoryIcons = v));
      this.rows.add(new Action("Reset menu size", () -> {
         c.menuW = 0;
         c.menuH = 0;
         c.settingsW = 0;
         c.settingsH = 0;
         this.rebuild();
      }));
      var cc = com.vibeaddons.features.chatcopier.ChatCopier.get();
      this.rows.add(new Header("Chat Copier"));
      this.rows.add(new Dropdown("Copy with", com.vibeaddons.features.chatcopier.ChatCopier.BUTTONS, () -> cc.button, v -> cc.button = v));
      this.rows.add(new Dropdown("Hold key", com.vibeaddons.features.chatcopier.ChatCopier.MODIFIERS, () -> cc.modifier, v -> cc.modifier = v));
   }

   @Override
   protected int cardWidth() {
      return 150;
   }

   @Override
   protected void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      Fonts.text(g, this.font, "Preview", x + PAD + 1, y + PAD, -1, false);
      int cx = x + PAD;
      int cw = w - 2 * PAD;
      int cy = y + HEADER + 2;
      int r = Theme.radius() + 2;
      for (int i = 0; i < 2; i++) {
         boolean on = i == 0 ? this.demo : !this.demo;
         int ch = 40;
         Draw.roundFill(g, cx, cy, cw, ch, r, on ? Theme.accent(0.22F) : 0x14FFFFFF);
         Draw.roundOutline(g, cx, cy, cw, ch, r, on ? Theme.accent(0.75F) : 0x1FFFFFFF);
         Draw.roundFill(g, cx + 8, cy + 9, 5, 5, 2, Theme.accent());
         Fonts.text(g, this.font, i == 0 ? "Example Module" : "Another Module", cx + 18, cy + 8, on ? 0xFFFFFFFF : TEXT_DIM, false);
         int sw = 16;
         int sx = cx + cw - 8 - sw;
         Draw.roundFill(g, sx, cy + 7, sw, 9, 4, on ? Theme.accent() : 0x33FFFFFF);
         Draw.roundFill(g, on ? sx + sw - 8 : sx + 1, cy + 8, 7, 7, 3, 0xFFFFFFFF);
         if (Theme.get().descriptions) {
            Fonts.text(g, this.font, on ? "Turned on" : "Turned off", cx + 8, cy + 23, TEXT_DIM, false);
         }
         cy += ch + 6;
      }
      Fonts.text(g, this.font, "Click a card to try it", cx, cy + 2, TEXT_DIM, false);
   }

   @Override
   public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) {
      if (this.openDropdown == null && e.x() >= this.cardX && e.x() < this.cardX + this.cardWidth() && e.y() >= this.py + HEADER && e.y() < this.py + HEADER + 92) {
         this.demo = !this.demo;
         return true;
      }
      return super.mouseClicked(e, doubleClick);
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      Theme.reset();
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      Theme.save();
      com.vibeaddons.features.chatcopier.ChatCopier.save();
   }

   /** Back to the menu, rebuilt in case the layout changed. */
   @Override
   public void onClose() {
      if (this.parent instanceof VibeMenuScreen || this.parent instanceof VibeTabsScreen) {
         this.save();
         this.minecraft.gui.setScreen(VibeMenuScreen.open(null));
      } else {
         super.onClose();
      }
   }
}
