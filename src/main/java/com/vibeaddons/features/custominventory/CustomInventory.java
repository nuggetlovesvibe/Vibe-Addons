package com.vibeaddons.features.custominventory;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;

/**
 * Custom Inventory: every container screen (your inventory, chests, Pets, Storage, crafting, SkyBlock menus) drawn as a
 * dark rounded panel with rounded slot squares instead of the vanilla grey textures. Light labels, dark frame
 * behind your character. Creative mode keeps the vanilla look (its tabs need the textures).
 */
public final class CustomInventory extends Feature {
   public static final CustomInventory INSTANCE = new CustomInventory();
   static final String[] SLOT_STYLES = {"Rounded", "Square", "Outline"};

   /** True while a container's labels are drawn, so their dark grey can be swapped for a light colour. */
   private static boolean inLabels;

   private CustomInventory() {
      super("custominventory", "Custom Inventory", "Dark rounded look for your inventory and every menu: chests, Pets, Storage, crafting", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "▦";
   }

   @Override
   public int iconColor() {
      return 0xFFB0B0FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
   }

   static Config c() {
      return Config.get();
   }

   public static boolean active(Screen s) {
      return INSTANCE.isEnabled() && s instanceof AbstractContainerScreen<?> && !(s instanceof CreativeModeInventoryScreen)
         && (c().allMenus || s instanceof InventoryScreen);
   }

   /** Vanilla container background textures are skipped while the custom look is on. */
   public static boolean skipTexture(Identifier id) {
      if (id == null || !id.getPath().startsWith("textures/gui/container/")) {
         return false;
      }
      Screen s = Minecraft.getInstance().gui.screen();
      return active(s) || takenOver(s);
   }

   /** Screens a module draws completely by itself (Leap Menu, Storage Overlay): no container panel or texture behind them. */
   public static boolean takenOver(Screen s) {
      return s instanceof AbstractContainerScreen<?> cs && (com.vibeaddons.features.dungeons.LeapMenu.INSTANCE.takesOver(cs)
         || com.vibeaddons.features.storageoverlay.StorageOverlay.INSTANCE.takesOver(cs));
   }

   /** The Transparent background: no panel and no darkening, just the slots over the game. */
   public static boolean transparent(Screen s) {
      if (s instanceof AbstractContainerScreen<?> cs && com.vibeaddons.features.storageoverlay.StorageOverlay.INSTANCE.takesOver(cs)) {
         return com.vibeaddons.features.storageoverlay.StorageOverlay.transparent();
      }
      return c().background == com.vibeaddons.core.ui.PanelBackground.TRANSPARENT && active(s) && !takenOver(s);
   }

   public static void setInLabels(boolean v) {
      inLabels = v;
   }

   /** Label colour swap: vanilla draws container titles in dark grey, unreadable on the dark panel. */
   public static int labelColor(int color) {
      if (inLabels && (color & 0xFFFFFF) == 0x404040 && active(Minecraft.getInstance().gui.screen())) {
         return 0xFF000000 | Colors.argb(c().labelColor);
      }
      return color;
   }

   /** The panel, slot squares and character frame, drawn where the vanilla texture would have been. */
   public static void drawPanel(AbstractContainerScreen<?> s, GuiGraphicsExtractor g) {
      Config c = c();
      int x = s.leftPos;
      int y = s.topPos;
      int w = s.imageWidth;
      int h = s.imageHeight;
      com.vibeaddons.core.ui.PanelBackground.draw(g, x, y, w, h, c.background, c.gradientTop, c.gradientBottom, c.opacity, c.radius, c.outline, c.accentOutline);
      boolean clear = c.background == com.vibeaddons.core.ui.PanelBackground.TRANSPARENT;
      if (s instanceof InventoryScreen && c.playerFrame) {
         // Where vanilla's black character box is.
         Draw.roundFill(g, x + 26, y + 8, 49, 70, 4, clear ? 0x4008080B : 0xFF08080B);
         Draw.roundOutline(g, x + 26, y + 8, 49, 70, 4, 0x28FFFFFF);
      }
      int slotCol = slotColor();
      for (Slot slot : s.getMenu().slots) {
         if (!slot.isActive()) {
            continue;
         }
         int sx = x + slot.x - 1;
         int sy = y + slot.y - 1;
         switch (c.slotStyle) {
            case 1 -> g.fill(sx, sy, sx + 18, sy + 18, slotCol);
            case 2 -> Draw.roundOutline(g, sx, sy, 18, 18, 3, slotCol);
            default -> Draw.roundFill(g, sx, sy, 18, 18, 3, slotCol);
         }
      }
   }

   /** Slots are see-through too on the Transparent background (Slot opacity); the Outline style stays solid. */
   private static int slotAlpha() {
      Config c = c();
      if (c.background != com.vibeaddons.core.ui.PanelBackground.TRANSPARENT || c.slotStyle == 2) {
         return 0xFF;
      }
      return Math.round(Math.max(0, Math.min(100, c.slotOpacity)) * 2.55F);
   }

   private static int slotColor() {
      int v = Math.max(0, Math.min(100, c().slotBrightness));
      int shade = 0x14 + Math.round(v * 0.6F);
      return slotAlpha() << 24 | shade << 16 | shade << 8 | (shade + 6);
   }

   public static final class Config {
      private static Config instance;
      public boolean allMenus = true;
      public int opacity = 94;
      public int radius = 6;
      public boolean outline = true;
      public int slotStyle = 0;
      /** 0-100: how light the slot squares are. */
      public int slotBrightness = 35;
      /** 0-100, only used on the Transparent background. */
      public int slotOpacity = 35;
      public int labelColor = 7;
      public boolean playerFrame = true;
      /** PanelBackground type: Dark, Gradient, Galaxy, Menu theme, Transparent. */
      public int background = 0;
      /** Gradient colours (Palette values). */
      public int gradientTop = 17;
      public int gradientBottom = 0;
      public boolean accentOutline = false;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("custominventory", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("custominventory", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Custom Inventory", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Every menu (chests, Pets, Storage...)", () -> c.allMenus, v -> c.allMenus = v));
         this.rows.add(new Header("Panel"));
         this.rows.add(new Dropdown("Background", com.vibeaddons.core.ui.PanelBackground.NAMES, () -> c.background, v -> {
            c.background = v;
            this.rebuild();
         }));
         if (c.background == com.vibeaddons.core.ui.PanelBackground.GRADIENT) {
            this.rows.add(new ColorPicker("Gradient top color", () -> c.gradientTop, v -> c.gradientTop = v));
            this.rows.add(new ColorPicker("Gradient bottom color", () -> c.gradientBottom, v -> c.gradientBottom = v));
         }
         if (c.background != com.vibeaddons.core.ui.PanelBackground.TRANSPARENT) {
            this.rows.add(new Slider("Opacity", 20.0, 100.0, 2.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         }
         this.rows.add(new Slider("Corner roundness", 0.0, 10.0, 1.0, () -> c.radius, v -> c.radius = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
         this.rows.add(new Toggle("Outline in accent color", () -> c.accentOutline, v -> c.accentOutline = v));
         this.rows.add(new ColorPicker("Title colour", () -> c.labelColor, v -> c.labelColor = v));
         this.rows.add(new Toggle("Character frame", () -> c.playerFrame, v -> c.playerFrame = v));
         this.rows.add(new Header("Slots"));
         this.rows.add(new Dropdown("Slot style", SLOT_STYLES, () -> c.slotStyle, v -> c.slotStyle = v));
         this.rows.add(new Slider("Slot brightness", 0.0, 100.0, 5.0, () -> c.slotBrightness, v -> c.slotBrightness = (int)Math.round(v), v -> Math.round(v) + "%"));
         if (c.background == com.vibeaddons.core.ui.PanelBackground.TRANSPARENT) {
            this.rows.add(new Slider("Slot opacity", 0.0, 100.0, 5.0, () -> c.slotOpacity, v -> c.slotOpacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         }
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
