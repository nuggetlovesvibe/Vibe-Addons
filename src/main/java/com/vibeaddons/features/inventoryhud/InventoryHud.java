package com.vibeaddons.features.inventoryhud;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.SafeEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * Inventory HUD: your inventory on screen while playing, in the dark rounded style. Each part toggles on its own:
 * your character, equipment (armor + off-hand), the main inventory and the hotbar.
 */
public final class InventoryHud extends Feature {
   public static final InventoryHud INSTANCE = new InventoryHud();
   private static final int SLOT = 18;
   private static final int PAD = 6;
   private static final int CHAR_W = 50;
   private static final int GAP = 5;
   private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

   private InventoryHud() {
      super("inventoryhud", "Inventory HUD", "Shows your inventory, hotbar, equipment and character on screen", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "▤";
   }

   @Override
   public int iconColor() {
      return 0xFFC8A0FF;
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
      HudPos def = new HudPos();
      def.copy(new Config().pos);
      HudLayout.register(new PosElement("Inventory", () -> c().pos, def, () -> size()[0], () -> size()[1],
         g -> draw(g), () -> c().save(), this::isEnabled));
      SafeEvents.attachElementAfter(VanillaHudElements.HOTBAR, VibeAddons.id("inventory_hud"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         Config c = c();
         if (c.hideInScreens && mc.gui.screen() != null) {
            return;
         }
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c.pos.x(w), c.pos.y(h));
         g.pose().scale(c.pos.scale, c.pos.scale);
         draw(g);
         g.pose().popMatrix();
      });
   }

   private static boolean anyGrid() {
      return c().showInventory || c().showHotbar;
   }

   private static int[] size() {
      Config c = c();
      int w = PAD;
      int h = 0;
      if (c.showCharacter) {
         w += CHAR_W + GAP;
         h = Math.max(h, 4 * SLOT + 2);
      }
      if (c.showEquipment) {
         w += SLOT + GAP;
         h = Math.max(h, 5 * SLOT + 2);
      }
      if (anyGrid()) {
         w += 9 * SLOT;
         int rows = (c.showInventory ? 3 : 0) + (c.showHotbar ? 1 : 0);
         h = Math.max(h, rows * SLOT + (c.showInventory && c.showHotbar ? 4 : 0));
      } else {
         w -= GAP;
      }
      if (w <= PAD) {
         w = 60;
         h = Math.max(h, SLOT);
      }
      return new int[]{w + PAD, h + PAD * 2};
   }

   /** Draws at local (0,0) under the pose transform. */
   private static void draw(GuiGraphicsExtractor g) {
      Config c = c();
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer p = mc.player;
      int[] sz = size();
      int a = Math.round(Math.max(0, Math.min(100, c.opacity)) * 2.55F);
      boolean clear = com.vibeaddons.core.hud.HudStyle.clear(c.transparent);
      if (clear || com.vibeaddons.core.hud.HudStyle.themed() || com.vibeaddons.core.hud.HudStyle.menuLook()) {
         com.vibeaddons.core.hud.HudStyle.box(g, sz[0], sz[1], c.background ? c.opacity : 0, c.outline, c.transparent);
      } else {
      if (c.background) {
         Draw.roundFill(g, 0, 0, sz[0], sz[1], 6, a << 24 | 0x0E0E12);
      }
      if (c.outline) {
         Draw.roundOutline(g, 0, 0, sz[0], sz[1], 6, 0x30FFFFFF);
      }
      }
      int x = PAD;
      int top = PAD;
      if (c.showCharacter) {
         int ch = sz[1] - PAD * 2;
         Draw.roundFill(g, x, top, CHAR_W, ch, 4, clear ? 0x4008080B : 0xFF08080B);
         Draw.roundOutline(g, x, top, CHAR_W, ch, 4, 0x28FFFFFF);
         if (p != null) {
            drawCharacter(g, p, x, top, CHAR_W, ch);
         }
         x += CHAR_W + GAP;
      }
      if (c.showEquipment) {
         for (int i = 0; i < 5; i++) {
            ItemStack st = p == null ? ItemStack.EMPTY : i < 4 ? p.getItemBySlot(ARMOR[i]) : p.getOffhandItem();
            slot(g, x, top + i * SLOT + (i == 4 ? 2 : 0), st);
         }
         x += SLOT + GAP;
      }
      if (anyGrid()) {
         int y = top;
         if (c.showInventory) {
            for (int r = 0; r < 3; r++) {
               for (int col = 0; col < 9; col++) {
                  slot(g, x + col * SLOT, y + r * SLOT, p == null ? ItemStack.EMPTY : p.getInventory().getItem(9 + r * 9 + col));
               }
            }
            y += 3 * SLOT + 4;
         }
         if (c.showHotbar) {
            int sel = p == null ? -1 : p.getInventory().getSelectedSlot();
            for (int col = 0; col < 9; col++) {
               slot(g, x + col * SLOT, y, p == null ? ItemStack.EMPTY : p.getInventory().getItem(col));
               if (col == sel && c.highlightSelected) {
                  Draw.roundOutline(g, x + col * SLOT, y, SLOT, SLOT, 3, 0xCCFFFFFF);
               }
            }
         }
      }
   }

   private static void slot(GuiGraphicsExtractor g, int x, int y, ItemStack st) {
      Draw.roundFill(g, x + 1, y + 1, SLOT - 2, SLOT - 2, 3, com.vibeaddons.core.hud.HudStyle.clear(c().transparent) ? 0x5923232B : 0xFF23232B);
      if (!st.isEmpty()) {
         g.item(st, x + 1, y + 1);
         g.itemDecorations(Minecraft.getInstance().font, st, x + 1, y + 1);
      }
   }

   private static final long CHARACTER_NANOS = 33_000_000L;
   /** Screen box of the character, so its picture can be told apart from the inventory screen's. */
   private static int[] box;

   /** True when a player picture at this box is ours and was drawn less than 1/30 s ago, so it can be shown again. */
   public static boolean reuse(int x0, int y0, int x1, int y1, long drawnAt) {
      int[] b = box;
      return b != null && b[0] == x0 && b[1] == y0 && b[2] == x1 && b[3] == y1 && System.nanoTime() - drawnAt < CHARACTER_NANOS;
   }

   /** The player model is drawn in screen space (picture-in-picture ignores the pose), so map the box by hand. */
   private static void drawCharacter(GuiGraphicsExtractor g, LocalPlayer p, int bx, int by, int bw, int bh) {
      var m = g.pose();
      org.joml.Vector2f a = m.transformPosition(bx, by, new org.joml.Vector2f());
      org.joml.Vector2f b = m.transformPosition(bx + bw, by + bh, new org.joml.Vector2f());
      int x0 = Math.round(a.x);
      int y0 = Math.round(a.y);
      int x1 = Math.round(b.x);
      int y1 = Math.round(b.y);
      box = new int[]{x0, y0, x1, y1};
      float s = (b.y - a.y) / bh;
      int scale = Math.max(4, Math.round(30 * s * bh / 72.0F));
      float cx = (x0 + x1) / 2.0F;
      float cy = (y0 + y1) / 2.0F;
      // Mouse at the box centre: the character looks straight ahead.
      InventoryScreen.extractEntityInInventoryFollowsMouse(g, x0, y0, x1, y1, scale, 0.0625F, cx, cy - 10, p);
   }

   public static final class Config {
      private static Config instance;
      public boolean showCharacter = true;
      public boolean showEquipment = true;
      public boolean showInventory = true;
      public boolean showHotbar = true;
      public boolean highlightSelected = true;
      public boolean hideInScreens = true;
      public boolean background = true;
      public int opacity = 70;
      public boolean outline = true;
      /** No box or outline, just the content. */
      public boolean transparent = false;
      public HudPos pos = new HudPos(0.01F, 0.55F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("inventoryhud", Config.class, Config::new);
            if (instance.pos == null) instance.pos = new Config().pos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("inventoryhud", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Inventory HUD", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Header("Show"));
         this.rows.add(new Toggle("Player character", () -> c.showCharacter, v -> c.showCharacter = v));
         this.rows.add(new Toggle("Equipment (armor + off-hand)", () -> c.showEquipment, v -> c.showEquipment = v));
         this.rows.add(new Toggle("Inventory", () -> c.showInventory, v -> c.showInventory = v));
         this.rows.add(new Toggle("Hotbar", () -> c.showHotbar, v -> c.showHotbar = v));
         this.rows.add(new Toggle("Outline selected hotbar slot", () -> c.highlightSelected, v -> c.highlightSelected = v));
         this.rows.add(new Toggle("Hide while a menu is open", () -> c.hideInScreens, v -> c.hideInScreens = v));
         this.rows.add(new Header("Look"));
         this.rows.add(new Toggle("Transparent", () -> c.transparent, v -> c.transparent = v));
         this.rows.add(new Toggle("Background", () -> c.background, v -> c.background = v));
         this.rows.add(new Slider("Background opacity", 0.0, 100.0, 5.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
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
