package com.vibeaddons.features.itemlist;

import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Theme;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

/** Recipes or usages of one item, in its own window. Closing it returns to the screen it was opened from. */
public final class RecipeScreen extends Screen {
   private record View(String id, boolean usage, int page) {
   }

   private static final int MIN_W = 196;
   private static final int GRID_Y = 34;
   private static final int BUTTON_H = 16;
   private static final int DROP_COLS = 3;
   private final Screen parent;
   private final Deque<View> history = new ArrayDeque<>();
   private View view;
   private List<ItemRepo.Recipe> recipes = List.of();
   private final List<Hit> hits = new ArrayList<>();

   private record Hit(int x, int y, ItemRepo.Stack stack) {
   }

   private RecipeScreen(Screen parent, String id, boolean usage) {
      super(Component.literal("Recipes"));
      this.parent = parent;
      this.show(new View(id, usage, 0));
   }

   public static void open(Screen from, String id, boolean usage) {
      Screen base = from instanceof RecipeScreen r ? r.parent : from;
      List<ItemRepo.Recipe> list = list(id, usage);
      if (list.isEmpty()) {
         // Nothing to craft or buy it with: say how it is obtained instead.
         if (list(id, false).isEmpty() && ItemRepo.get(id) != null) {
            Minecraft.getInstance().gui.setScreen(new ObtainScreen(from, ItemRepo.get(id)));
            return;
         }
         com.vibeaddons.core.ui.HudMessage.show("§7No " + (usage ? "usages" : "recipes") + " for that item");
         return;
      }
      if (from instanceof RecipeScreen r) {
         r.history.push(r.view);
         r.show(new View(id, usage, 0));
         return;
      }
      Minecraft.getInstance().gui.setScreen(new RecipeScreen(base, id, usage));
   }

   private static List<ItemRepo.Recipe> list(String id, boolean usage) {
      if (usage) return ItemRepo.usages(id);
      ItemRepo.Entry e = ItemRepo.get(id);
      return e == null ? List.of() : e.recipes;
   }

   private void show(View v) {
      this.view = v;
      this.recipes = list(v.id(), v.usage());
   }

   /** Where everything goes this frame. The window grows with its text, and sits centred together with the craft helper. */
   private record Layout(int x, int y, int w, int h, int helperW) {
      boolean in(double mx, double my) {
         return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
      }
   }

   private record Need(String name, String count) {
   }

   private int mouseX = -1;
   private int mouseY = -1;
   private Layout layout = new Layout(0, 0, 0, 0, 0);

   private ItemRepo.Recipe recipe() {
      return this.recipes.isEmpty() ? null : this.recipes.get(Math.min(this.view.page(), this.recipes.size() - 1));
   }

   private String title() {
      ItemRepo.Entry e = ItemRepo.get(this.view.id());
      return (this.view.usage() ? "Uses of " : "") + (e == null ? this.view.id() : e.name);
   }

   private String pageLabel() {
      return (Math.min(this.view.page(), Math.max(0, this.recipes.size() - 1)) + 1) + "/" + Math.max(1, this.recipes.size());
   }

   /** Width of "◀ 1/3 ▶" at the top right, 0 when there is only one page. */
   private int pagerW() {
      return this.recipes.size() < 2 ? 0 : this.font.width("◀ " + this.pageLabel() + " ▶");
   }

   private String hint() {
      return "§7Click: recipe  Right: uses" + (this.history.isEmpty() ? "" : "  " + keyName(ItemListConfig.get().keyBack) + ": back");
   }

   private String marketLabel(ItemRepo.Entry e) {
      int key = ItemListConfig.get().keyMarket;
      return Market.label(e) + (key < 0 ? "" : " §7[" + keyName(key) + "]");
   }

   private static String keyName(int key) {
      return key < 0 ? "None" : InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString();
   }

   /** Lines under the ingredients: what it requires, forge time, price note. */
   private static List<String> notes(ItemRepo.Recipe r) {
      List<String> out = new ArrayList<>();
      if (r == null || r.type == ItemRepo.RecipeType.DROPS) return out;
      if (r.type == ItemRepo.RecipeType.CRAFTING || r.type == ItemRepo.RecipeType.FORGE) {
         ItemRepo.Entry oe = r.output == null ? null : ItemRepo.get(r.output.id());
         if (oe != null && !oe.requires.isEmpty()) out.add("§c" + oe.requires);
      }
      if (r.type == ItemRepo.RecipeType.FORGE) out.add("§e⌚ Forge time: §f" + r.note);
      else if (r.type != ItemRepo.RecipeType.CRAFTING && !r.note.isEmpty()) {
         for (String line : r.note.split("\\|")) out.add("§7" + line);
      }
      return out;
   }

   private static int gridRows(ItemRepo.Recipe r) {
      return r == null ? 1 : r.type == ItemRepo.RecipeType.CRAFTING ? 3 : Math.max(1, Math.ceilDiv(r.inputs.size(), r.type == ItemRepo.RecipeType.DROPS ? DROP_COLS : 4));
   }

   private static int rowH(ItemRepo.Recipe r) {
      return r != null && r.type == ItemRepo.RecipeType.DROPS ? 22 : 20;
   }

   private Layout place(ItemRepo.Recipe r, List<String> notes, List<Need> needs) {
      int pager = this.pagerW();
      int w = Math.max(MIN_W, this.font.width(this.title()) + 16 + (pager == 0 ? 0 : pager + 10));
      w = Math.max(w, this.font.width(this.hint()) + 16);
      for (String n : notes) w = Math.max(w, this.font.width(n) + 16);
      w = Math.min(w, this.width - 8);
      int h = GRID_Y + gridRows(r) * rowH(r) + 4 + notes.size() * 12 + (Market.sold(ItemRepo.get(this.view.id())) ? BUTTON_H + 6 : 0) + 16;
      if (r != null && r.type == ItemRepo.RecipeType.DROPS) h += 12;
      h = Math.min(h, this.height - 8);
      int helper = 0;
      if (!needs.isEmpty()) {
         helper = this.font.width("Craft helper") + 16;
         for (Need n : needs) helper = Math.max(helper, this.font.width(n.name()) + this.font.width(n.count()) + 24);
         helper = Math.min(helper, this.width - w - 12);
         if (helper < 80) helper = 0; // no room beside the recipe
      }
      int total = w + (helper == 0 ? 0 : helper + 4);
      return new Layout((this.width - total) / 2, (this.height - h) / 2, w, h, helper);
   }

   /** Shortens text (colour codes included) from its end so it fits. */
   private String fit(String s, int max) {
      if (this.font.width(s) <= max) return s;
      int end = s.length();
      while (end > 0 && this.font.width(s.substring(0, end) + "...") > max) end--;
      if (end > 0 && s.charAt(end - 1) == '§') end--;
      return s.substring(0, end) + "...";
   }

   /** Only the game stays visible behind the window: drawing the menu it was opened from made both unreadable. */
   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float pt) {
      Theme.dim(g, this.width, this.height);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
      this.mouseX = mx;
      this.mouseY = my;
      ItemRepo.Recipe r = this.recipe();
      List<String> notes = notes(r);
      List<Need> needs = this.needs(r);
      Layout l = this.layout = this.place(r, notes, needs);
      int x = l.x(), y = l.y(), w = l.w(), h = l.h();
      Theme.window(g, x, y, w, h);
      this.hits.clear();
      int pager = this.pagerW();
      g.text(this.font, this.fit(this.title(), w - 16 - (pager == 0 ? 0 : pager + 10)), x + 8, y + 8, 0xFFFFFFFF, true);
      if (pager > 0) {
         int side = this.pagerSide(mx, my);
         g.text(this.font, (side < 0 ? "§f" : "§7") + "◀ §7" + this.pageLabel() + (side > 0 ? " §f▶" : " ▶"), x + w - 8 - pager, y + 8, 0xFFFFFFFF, false);
      }
      boolean fav = ItemListConfig.get().favorites.contains(this.view.id());
      g.text(this.font, fav ? "§d★" : "§8☆", x + w - 16, y + 20, 0xFFFFFFFF, false);
      if (r != null) {
         String kind = switch (r.type) {
            case CRAFTING -> "Crafting";
            case FORGE -> "Forge";
            case NPC_SHOP -> "NPC Shop";
            case TRADE -> "Trade";
            case KAT -> "Kat";
            case DROPS -> "Mob Drops";
            case BREWING -> "Brewing";
            case ANVIL -> "Anvil";
         };
         g.text(this.font, "§7" + kind, x + 8, y + 20, 0xFFFFFFFF, false);
         this.drawRecipe(g, r, x, y + GRID_Y, w);
      }
      int button = this.buttonY();
      ItemRepo.Entry viewed = ItemRepo.get(this.view.id());
      boolean sold = Market.sold(viewed);
      int ny = (sold ? button : y + h - 14) - 4 - notes.size() * 12;
      for (String n : notes) {
         g.text(this.font, this.fit(n, w - 16), x + 8, ny, 0xFFFFFFFF, false);
         ny += 12;
      }
      if (sold) {
         boolean over = this.overButton(mx, my);
         Draw.roundFill(g, x + 8, button, w - 16, BUTTON_H, 4, over ? Theme.accent(0.45F) : 0x30FFFFFF);
         Draw.roundOutline(g, x + 8, button, w - 16, BUTTON_H, 4, over ? Theme.accent(0.8F) : 0x30FFFFFF);
         String t = this.fit(this.marketLabel(viewed), w - 24);
         g.text(this.font, t, x + (w - this.font.width(t)) / 2, button + 4, 0xFFFFFFFF, false);
      }
      g.text(this.font, this.fit(this.hint(), w - 16), x + 8, y + h - 13, 0xFFFFFFFF, false);
      if (l.helperW() > 0) {
         this.craftHelper(g, needs, x + w + 4, y, l.helperW());
      }
      Hit hit = this.hitAt(mx, my);
      if (hit != null) {
         g.setTooltipForNextFrame(this.font, ItemRepo.stack(hit.stack()), mx, my);
      }
   }

   private void drawRecipe(GuiGraphicsExtractor g, ItemRepo.Recipe r, int x, int top, int w) {
      if (r.type == ItemRepo.RecipeType.DROPS) {
         g.text(this.font, this.fit(r.note.substring(0, Math.max(0, r.note.indexOf('|'))), w - 16), x + 8, top, 0xFFFFFFFF, false);
         Map<String, String> chances = ItemRepo.dropChances(r);
         int cell = (w - 16) / DROP_COLS;
         for (int i = 0; i < r.inputs.size(); i++) {
            int sx = x + 8 + (i % DROP_COLS) * cell, sy = top + 12 + (i / DROP_COLS) * 22;
            if (sy + 18 > this.buttonY() - 2) break;
            ItemRepo.Stack s = r.inputs.get(i);
            this.slot(g, sx, sy, s);
            g.text(this.font, this.fit("§e" + chances.getOrDefault(s.id(), ""), cell - 20), sx + 20, sy + 5, 0xFFFFFFFF, false);
         }
         return;
      }
      boolean craft = r.type == ItemRepo.RecipeType.CRAFTING;
      int cols = craft ? 3 : Math.max(1, Math.min(4, r.inputs.size()));
      int rows = gridRows(r);
      int gx = x + (w - (cols * 20 + 50)) / 2;
      for (int i = 0; i < (craft ? 9 : r.inputs.size()); i++) {
         this.slot(g, gx + (i % cols) * 20, top + (i / cols) * 20, i < r.inputs.size() ? r.inputs.get(i) : null);
      }
      int mid = top + (rows - 1) * 10;
      g.text(this.font, "§7➜", gx + cols * 20 + 10, mid + 5, 0xFFFFFFFF, false);
      this.slot(g, gx + cols * 20 + 32, mid, r.output);
   }

   private int buttonY() {
      Layout l = this.layout;
      return l.y() + l.h() - 18 - BUTTON_H;
   }

   private boolean overButton(double mx, double my) {
      Layout l = this.layout;
      return mx >= l.x() + 8 && mx < l.x() + l.w() - 8 && my >= this.buttonY() && my < this.buttonY() + BUTTON_H;
   }

   /** -1 over the left half of the page switcher, 1 over the right half, 0 elsewhere. */
   private int pagerSide(double mx, double my) {
      Layout l = this.layout;
      int pager = this.pagerW(), right = l.x() + l.w() - 4;
      if (pager == 0 || my < l.y() + 3 || my >= l.y() + 18 || mx < right - pager - 8 || mx >= right) return 0;
      return mx < right - (pager + 8) / 2.0 ? -1 : 1;
   }

   private Hit hitAt(double mx, double my) {
      for (Hit h : this.hits) {
         if (mx >= h.x() && mx < h.x() + 18 && my >= h.y() && my < h.y() + 18) return h;
      }
      return null;
   }

   /** Craft helper: how many of each ingredient the player has vs needs. */
   private List<Need> needs(ItemRepo.Recipe r) {
      if (r == null || r.type != ItemRepo.RecipeType.CRAFTING && r.type != ItemRepo.RecipeType.FORGE) return List.of();
      java.util.LinkedHashMap<String, Double> need = new java.util.LinkedHashMap<>();
      for (ItemRepo.Stack s : r.inputs) {
         if (s != null && !s.id().equals("SKYBLOCK_COIN")) need.merge(s.id(), s.amount(), Double::sum);
      }
      if (need.isEmpty() || this.minecraft == null || this.minecraft.player == null) return List.of();
      java.util.HashMap<String, Integer> have = new java.util.HashMap<>();
      var inv = this.minecraft.player.getInventory();
      for (int i = 0; i < inv.getContainerSize(); i++) {
         ItemStack st = inv.getItem(i);
         if (st.isEmpty()) continue;
         String id = ItemRepo.idOf(st);
         if (id != null && need.containsKey(id)) have.merge(id, st.getCount(), Integer::sum);
      }
      List<Need> out = new ArrayList<>();
      need.forEach((id, amount) -> {
         int got = have.getOrDefault(id, 0);
         long n = (long) Math.ceil(amount);
         ItemRepo.Entry e = ItemRepo.get(id);
         out.add(new Need(e == null ? "§7" + id : e.name, (got >= n ? "§a" : "§c") + got + "/" + n));
      });
      return out;
   }

   private void craftHelper(GuiGraphicsExtractor g, List<Need> needs, int x, int y, int w) {
      Theme.window(g, x, y, w, 24 + needs.size() * 12);
      g.text(this.font, "Craft helper", x + 8, y + 8, 0xFFFFFFFF, true);
      int ly = y + 21;
      for (Need n : needs) {
         int cw = this.font.width(n.count());
         g.text(this.font, this.fit(n.name(), w - 24 - cw), x + 8, ly, 0xFFFFFFFF, false);
         g.text(this.font, n.count(), x + w - 8 - cw, ly, 0xFFFFFFFF, false);
         ly += 12;
      }
   }

   private void slot(GuiGraphicsExtractor g, int x, int y, ItemRepo.Stack st) {
      Draw.roundFill(g, x, y, 18, 18, 3, 0x50000000);
      Draw.roundOutline(g, x, y, 18, 18, 3, 0x30FFFFFF);
      if (st == null) return;
      ItemStack s = ItemRepo.stack(st);
      g.item(s, x + 1, y + 1);
      if (st.amount() > 1) {
         String n = st.amount() >= 1000 ? ItemListCalc.format(st.amount()).replace(",000", "k") : String.valueOf((long) st.amount());
         g.text(this.font, n, x + 18 - this.font.width(n), y + 10, 0xFFFFFFFF, true);
      }
      this.hits.add(new Hit(x, y, st));
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
      double mx = e.x(), my = e.y();
      Layout l = this.layout;
      if (!l.in(mx, my)) {
         boolean helper = l.helperW() > 0 && mx >= l.x() + l.w() && mx < l.x() + l.w() + 4 + l.helperW() && my >= l.y() && my < l.y() + l.h();
         if (!helper) this.onClose();
         return true;
      }
      int side = this.pagerSide(mx, my);
      if (side != 0) {
         this.turn(side);
         return true;
      }
      if (my >= l.y() + 18 && my < l.y() + 31 && mx >= l.x() + l.w() - 20) {
         ItemListOverlay.toggleFavorite(this.view.id());
         return true;
      }
      ItemRepo.Entry viewed = ItemRepo.get(this.view.id());
      if (Market.sold(viewed) && this.overButton(mx, my)) {
         Market.open(viewed);
         return true;
      }
      Hit h = this.hitAt(mx, my);
      if (h != null && !h.stack().id().equals("SKYBLOCK_COIN")) {
         boolean usage = com.vibeaddons.core.util.Keys.button(e) == 1;
         if (!(h.stack().id().equals(this.view.id()) && usage == this.view.usage())) {
            open(this, h.stack().id(), usage);
         }
      }
      return true;
   }

   private void turn(int d) {
      int n = Math.max(1, this.recipes.size());
      this.view = new View(this.view.id(), this.view.usage(), Math.floorMod(this.view.page() + d, n));
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      this.turn(sy > 0 ? -1 : 1);
      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      ItemListConfig c = ItemListConfig.get();
      if (e.key() == c.keyBack && !this.history.isEmpty()) {
         this.show(this.history.pop());
         return true;
      }
      if (e.key() == GLFW.GLFW_KEY_ESCAPE || Minecraft.getInstance().options.keyInventory.matches(e)) {
         this.onClose();
         return true;
      }
      if (e.key() == GLFW.GLFW_KEY_LEFT) { this.turn(-1); return true; }
      if (e.key() == GLFW.GLFW_KEY_RIGHT) { this.turn(1); return true; }
      if (e.key() == c.keyMarket) {
         // The ingredient under the mouse, or the item being viewed.
         Hit h = this.hitAt(this.mouseX, this.mouseY);
         Market.open(ItemRepo.get(h == null ? this.view.id() : h.stack().id()));
         return true;
      }
      if (e.key() == c.keyFavorite) { ItemListOverlay.toggleFavorite(this.view.id()); return true; }
      return super.keyPressed(e);
   }

   @Override
   public void onClose() {
      Minecraft.getInstance().gui.setScreen(this.parent);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
