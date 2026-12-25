// Port of Skyblocker's Custom Items (https://github.com/SkyblockerMod/Skyblocker), LGPL-3.0: see LICENSE-LGPL-3.0.txt.
package com.vibeaddons.features.customitems;

import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.VibeBaseScreen;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.features.packdisabler.PackDisabler;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Grid of every Minecraft item and every SkyBlock item with a search box. Click one to pick it. */
public class ItemPickerScreen extends VibeBaseScreen {
   /** A pickable item: the model it renders with and, for heads, its skin texture. */
   public record Entry(String label, String search, Identifier model, String texture, ItemStack icon) {}

   private static final int CELL = 18;
   private static final int COLS = 14;
   private static List<Entry> vanillaCache;

   private final Screen parent;
   private final Consumer<Entry> onPick;
   private final boolean headsOnly;
   private boolean skyblockTab;
   private String search = "";
   private List<Entry> skyblock = new ArrayList<>();
   private int skyblockSize = -1;
   private List<Entry> shown = new ArrayList<>();
   private int scrollRow;
   private int px;
   private int py;
   private int pw;
   private int ph;
   private int gridY;
   private int visibleRows;

   public ItemPickerScreen(Screen parent, String title, boolean headsOnly, Consumer<Entry> onPick) {
      super(Component.literal(title), parent);
      this.parent = parent;
      this.onPick = onPick;
      this.headsOnly = headsOnly;
      this.skyblockTab = headsOnly;
   }

   private static List<Entry> vanilla() {
      if (vanillaCache == null) {
         List<Entry> out = new ArrayList<>();
         BuiltInRegistries.ITEM.stream().forEach(item -> {
            if (item == Items.AIR) {
               return;
            }
            ItemStack stack = new ItemStack(item);
            Identifier model = stack.get(DataComponents.ITEM_MODEL);
            if (model == null) {
               model = BuiltInRegistries.ITEM.getKey(item);
            }
            String label = stack.getHoverName().getString();
            out.add(new Entry(label, (label + " " + model).toLowerCase(Locale.ROOT), model, null, stack));
         });
         vanillaCache = out;
      }
      return vanillaCache;
   }

   private void loadSkyblock() {
      com.vibeaddons.features.itemlist.ItemRepo.load(false);
      Map<String, Identifier> models = PackDisabler.skyblockModels();
      if (models.size() == this.skyblockSize) {
         return;
      }
      this.skyblockSize = models.size();
      List<Entry> out = new ArrayList<>();
      List<String> ids = new ArrayList<>(models.keySet());
      ids.sort(null);
      for (String id : ids) {
         Identifier model = models.get(id);
         String tex = PackDisabler.headTexture(id);
         if (this.headsOnly && tex == null) {
            continue;
         }
         ItemStack icon;
         if (tex != null) {
            icon = new ItemStack(Items.PLAYER_HEAD);
            icon.set(DataComponents.PROFILE, CustomItems.profile(tex));
         } else {
            Item item = BuiltInRegistries.ITEM.getValue(model);
            icon = new ItemStack(item == null || item == Items.AIR ? Items.BARRIER : item);
         }
         String label = pretty(id);
         out.add(new Entry(label, (label + " " + id).toLowerCase(Locale.ROOT), model, tex, icon));
      }
      this.skyblock = out;
      this.filter();
   }

   private static String pretty(String id) {
      StringBuilder sb = new StringBuilder();
      for (String w : id.toLowerCase(Locale.ROOT).split("_")) {
         if (w.isEmpty()) continue;
         if (!sb.isEmpty()) sb.append(' ');
         sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
      }
      return sb.toString();
   }

   private void filter() {
      String q = this.search.trim().toLowerCase(Locale.ROOT);
      List<Entry> src = this.skyblockTab ? this.skyblock : vanilla();
      List<Entry> out = new ArrayList<>();
      for (Entry e : src) {
         if (q.isEmpty() || e.search().contains(q)) {
            out.add(e);
         }
      }
      this.shown = out;
      this.scrollRow = 0;
   }

   @Override
   protected void init() {
      this.pw = COLS * CELL + 20;
      this.ph = Math.min(this.height - 30, 300);
      this.px = (this.width - this.pw) / 2;
      this.py = (this.height - this.ph) / 2;
      this.gridY = this.py + 58;
      this.visibleRows = Math.max(1, (this.ph - 58 - 22) / CELL);
      this.loadSkyblock();
      this.filter();
   }

   private int maxScroll() {
      int rows = (this.shown.size() + COLS - 1) / COLS;
      return Math.max(0, rows - this.visibleRows);
   }

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      Theme.refresh();
      Theme.dim(g, this.width, this.height);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      this.loadSkyblock();
      int r = Theme.radius();
      Draw.roundFill(g, this.px, this.py, this.pw, this.ph, r + 2, VibeScreen.PANEL);
      Draw.roundOutline(g, this.px, this.py, this.pw, this.ph, r + 2, VibeScreen.BORDER);
      Fonts.text(g, this.font, this.title.getString(), this.px + 10, this.py + 8, VibeScreen.TEXT, false);

      // Tabs
      if (!this.headsOnly) {
         this.tab(g, "Minecraft", this.px + 10, !this.skyblockTab, mx, my);
         this.tab(g, "SkyBlock", this.px + 10 + 70, this.skyblockTab, mx, my);
      }

      // Search box
      int sy = this.py + 38;
      Draw.roundFill(g, this.px + 10, sy - 4, this.pw - 20, 15, r, VibeScreen.ROW);
      boolean blink = System.currentTimeMillis() / 500L % 2L == 0L;
      String s = this.search.isEmpty() ? "Search..." : this.search + (blink ? "_" : "");
      Fonts.text(g, this.font, s, this.px + 15, sy, this.search.isEmpty() ? VibeScreen.TEXT_DIM : VibeScreen.TEXT, false);

      // Grid
      Entry hovered = null;
      int start = this.scrollRow * COLS;
      int end = Math.min(this.shown.size(), start + this.visibleRows * COLS);
      for (int i = start; i < end; i++) {
         int idx = i - start;
         int cx = this.px + 10 + idx % COLS * CELL;
         int cy = this.gridY + idx / COLS * CELL;
         boolean hover = mx >= cx && mx < cx + CELL && my >= cy && my < cy + CELL;
         if (hover) {
            g.fill(cx, cy, cx + CELL, cy + CELL, Theme.accent(0.35F));
            hovered = this.shown.get(i);
         }
         g.item(this.shown.get(i).icon(), cx + 1, cy + 1);
      }
      if (this.shown.isEmpty()) {
         String msg = this.skyblockTab && this.skyblock.isEmpty() ? "Loading SkyBlock items..." : "No items found";
         Fonts.text(g, this.font, msg, this.px + 12, this.gridY + 4, VibeScreen.TEXT_DIM, false);
      }

      // Scrollbar
      int max = this.maxScroll();
      if (max > 0) {
         int trackH = this.visibleRows * CELL;
         int barH = Math.max(12, trackH * this.visibleRows / (this.visibleRows + max));
         int barY = this.gridY + (trackH - barH) * this.scrollRow / max;
         g.fill(this.px + this.pw - 7, barY, this.px + this.pw - 5, barY + barH, VibeScreen.BORDER);
      }

      // Hovered label
      String foot = hovered != null ? hovered.label() : this.shown.size() + " items  ·  click one to pick it";
      Fonts.text(g, this.font, foot, this.px + 10, this.py + this.ph - 14, hovered != null ? VibeScreen.TEXT : VibeScreen.TEXT_DIM, false);
   }

   private void tab(GuiGraphicsExtractor g, String label, int x, boolean on, int mx, int my) {
      int y = this.py + 20;
      int w = 64;
      boolean hover = mx >= x && mx < x + w && my >= y - 2 && my < y + 11;
      Draw.roundFill(g, x, y - 2, w, 13, Theme.radius(), on ? Theme.accent(0.35F) : hover ? VibeScreen.ROW : 0);
      Fonts.text(g, this.font, label, x + (w - Fonts.width(this.font, label)) / 2, y, on ? VibeScreen.TEXT : VibeScreen.TEXT_DIM, false);
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      double mx = e.x();
      double my = e.y();
      if (!this.headsOnly && my >= this.py + 18 && my < this.py + 31) {
         if (mx >= this.px + 10 && mx < this.px + 74) {
            this.skyblockTab = false;
            this.filter();
            return true;
         }
         if (mx >= this.px + 80 && mx < this.px + 144) {
            this.skyblockTab = true;
            this.filter();
            return true;
         }
      }
      if (mx >= this.px + 10 && mx < this.px + 10 + COLS * CELL && my >= this.gridY && my < this.gridY + this.visibleRows * CELL) {
         int idx = this.scrollRow * COLS + (int)((my - this.gridY) / CELL) * COLS + (int)((mx - this.px - 10) / CELL);
         if (idx >= 0 && idx < this.shown.size()) {
            this.onPick.accept(this.shown.get(idx));
            this.minecraft.gui.setScreen(this.parent);
            return true;
         }
      }
      return super.mouseClicked(e, doubleClick);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      this.scrollRow = Math.max(0, Math.min(this.maxScroll(), this.scrollRow - (int)Math.signum(sy) * 2));
      return true;
   }

   @Override
   public boolean charTyped(CharacterEvent e) {
      int cp = e.codepoint();
      if (cp >= 32 && cp != 127 && this.search.length() < 40) {
         this.search += new String(Character.toChars(cp));
         this.filter();
      }
      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      int k = e.key();
      if (k == InputConstants.KEY_BACKSPACE) {
         if (!this.search.isEmpty()) {
            this.search = this.search.substring(0, this.search.length() - 1);
            this.filter();
         }
         return true;
      }
      if (k == InputConstants.KEY_ESCAPE) {
         this.minecraft.gui.setScreen(this.parent);
         return true;
      }
      return super.keyPressed(e);
   }
}
