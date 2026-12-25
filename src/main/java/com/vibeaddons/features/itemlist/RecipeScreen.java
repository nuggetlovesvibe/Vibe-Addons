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

/** Recipes or usages of one item, drawn like a crafting menu over the screen it was opened from. */
public final class RecipeScreen extends Screen {
   private record View(String id, boolean usage, int page) {
   }

   private static final int W = 196;
   private static final int H = 150;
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

   private int px() {
      return (this.width - W) / 2;
   }

   private int py() {
      return (this.height - H) / 2;
   }

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float pt) {
      if (this.parent != null) this.parent.extractBackground(g, -1, -1, pt);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
      if (this.parent != null) this.parent.extractRenderState(g, -1, -1, pt);
      Theme.dim(g, this.width, this.height);
      int x = this.px(), y = this.py();
      Theme.panel(g, x, y, W, H);
      this.hits.clear();
      ItemRepo.Entry e = ItemRepo.get(this.view.id());
      String title = (this.view.usage() ? "Uses of " : "") + (e == null ? this.view.id() : e.name);
      g.text(this.font, this.font.plainSubstrByWidth(title, W - 50, true), x + 8, y + 7, 0xFFFFFFFF, true);
      int pages = Math.max(1, this.recipes.size());
      int p = Math.min(this.view.page(), pages - 1);
      String pl = (p + 1) + "/" + pages;
      g.text(this.font, "§7◀ " + pl + " ▶", x + W - 14 - this.font.width("◀ " + pl + " ▶"), y + 7, 0xFFFFFFFF, false);
      ItemStack hover = ItemStack.EMPTY;
      if (!this.recipes.isEmpty()) {
         ItemRepo.Recipe r = this.recipes.get(p);
         String kind = switch (r.type) {
            case CRAFTING -> "Crafting";
            case FORGE -> "Forge";
            case NPC_SHOP -> "NPC Shop";
            case TRADE -> "Trade";
            case KAT -> "Kat";
            case DROPS -> "Mob Drops";
         };
         g.text(this.font, "§8" + kind, x + 8, y + 19, 0xFFFFFFFF, false);
         int gx = x + 20, gy = y + 34;
         if (r.type == ItemRepo.RecipeType.CRAFTING) {
            for (int i = 0; i < 9; i++) {
               this.slot(g, gx + (i % 3) * 20, gy + (i / 3) * 20, i < r.inputs.size() ? r.inputs.get(i) : null);
            }
            g.text(this.font, "§7➜", gx + 70, gy + 26, 0xFFFFFFFF, false);
            this.slot(g, gx + 92, gy + 20, r.output);
            ItemRepo.Entry oe = r.output == null ? null : ItemRepo.get(r.output.id());
            if (oe != null && !oe.requires.isEmpty()) {
               g.text(this.font, "§c" + oe.requires, x + 8, y + H - 32, 0xFFFFFFFF, false);
            }
         } else if (r.type == ItemRepo.RecipeType.DROPS) {
            String mob = r.note.substring(0, Math.max(0, r.note.indexOf('|')));
            g.text(this.font, mob, x + 8, y + 30, 0xFFFFFFFF, false);
            Map<String, String> ch = ItemRepo.dropChances(r);
            int i = 0;
            for (ItemRepo.Stack s : r.inputs) {
               int sx = x + 10 + (i % 4) * 46, sy = y + 44 + (i / 4) * 22;
               if (sy > y + H - 26) break;
               this.slot(g, sx, sy, s);
               g.text(this.font, "§e" + ch.getOrDefault(s.id(), ""), sx + 20, sy + 5, 0xFFFFFFFF, false);
               i++;
            }
         } else {
            int i = 0;
            for (ItemRepo.Stack s : r.inputs) {
               this.slot(g, gx + (i % 4) * 20, gy + (i / 4) * 20, s);
               i++;
            }
            g.text(this.font, "§7➜", gx + 90, gy + 6, 0xFFFFFFFF, false);
            this.slot(g, gx + 110, gy, r.output);
            if (r.type == ItemRepo.RecipeType.FORGE) {
               g.text(this.font, "§e⌚ Forge time: §f" + r.note, x + 8, y + H - 32, 0xFFFFFFFF, false);
               ItemRepo.Entry oe = r.output == null ? null : ItemRepo.get(r.output.id());
               if (oe != null && !oe.requires.isEmpty()) {
                  g.text(this.font, "§c" + oe.requires, x + 8, y + H - 44, 0xFFFFFFFF, false);
               }
            } else if (!r.note.isEmpty()) {
               g.text(this.font, "§7" + r.note, x + 8, y + H - 32, 0xFFFFFFFF, false);
            }
         }
         if (r.type == ItemRepo.RecipeType.CRAFTING || r.type == ItemRepo.RecipeType.FORGE) {
            this.craftHelper(g, r, x + W + 4, y);
         }
         for (Hit h : this.hits) {
            if (mx >= h.x() && mx < h.x() + 18 && my >= h.y() && my < h.y() + 18) {
               hover = ItemRepo.stack(h.stack());
            }
         }
      }
      String hint = "§8Click: recipe  Right: uses  " + (this.history.isEmpty() ? "" : "Backspace: back");
      g.text(this.font, hint, x + 8, y + H - 14, 0xFFFFFFFF, false);
      boolean fav = ItemListConfig.get().favorites.contains(this.view.id());
      g.text(this.font, fav ? "§d★" : "§8☆", x + W - 14, y + 19, 0xFFFFFFFF, false);
      if (!hover.isEmpty()) {
         g.setTooltipForNextFrame(this.font, hover, mx, my);
      }
   }

   /** Craft helper: how many of each ingredient the player has vs needs. */
   private void craftHelper(GuiGraphicsExtractor g, ItemRepo.Recipe r, int x, int y) {
      java.util.LinkedHashMap<String, Double> need = new java.util.LinkedHashMap<>();
      for (ItemRepo.Stack s : r.inputs) {
         if (s != null && !s.id().equals("SKYBLOCK_COIN")) need.merge(s.id(), s.amount(), Double::sum);
      }
      if (need.isEmpty() || this.minecraft == null || this.minecraft.player == null) return;
      java.util.HashMap<String, Integer> have = new java.util.HashMap<>();
      var inv = this.minecraft.player.getInventory();
      for (int i = 0; i < inv.getContainerSize(); i++) {
         ItemStack st = inv.getItem(i);
         if (st.isEmpty()) continue;
         String id = ItemRepo.idOf(st);
         if (id != null && need.containsKey(id)) have.merge(id, st.getCount(), Integer::sum);
      }
      int h = 16 + need.size() * 12;
      Theme.panel(g, x, y, 120, h);
      g.text(this.font, "Craft helper", x + 6, y + 5, 0xFFFFFFFF, true);
      int ly = y + 17;
      for (Map.Entry<String, Double> en : need.entrySet()) {
         int got = have.getOrDefault(en.getKey(), 0);
         long n = (long) Math.ceil(en.getValue());
         ItemRepo.Entry e = ItemRepo.get(en.getKey());
         String name = e == null ? en.getKey() : e.name;
         String cnt = (got >= n ? "§a" : "§c") + got + "/" + n;
         g.text(this.font, this.font.plainSubstrByWidth("§7" + name, 112 - this.font.width(cnt) - 4, true), x + 6, ly, 0xFFFFFFFF, false);
         g.text(this.font, cnt, x + 114 - this.font.width(cnt), ly, 0xFFFFFFFF, false);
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
         g.pose().pushMatrix();
         g.pose().translate(0, 0);
         g.text(this.font, n, x + 18 - this.font.width(n), y + 10, 0xFFFFFFFF, true);
         g.pose().popMatrix();
      }
      this.hits.add(new Hit(x, y, st));
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
      double mx = e.x(), my = e.y();
      int x = this.px(), y = this.py();
      if (mx < x || mx >= x + W || my < y || my >= y + H) {
         this.onClose();
         return true;
      }
      if (my < y + 17 && mx > x + W - 70) {
         this.turn(mx < x + W - 40 ? -1 : 1);
         return true;
      }
      if (my >= y + 17 && my < y + 29 && mx >= x + W - 16) {
         ItemListOverlay.toggleFavorite(this.view.id());
         return true;
      }
      for (Hit h : this.hits) {
         if (mx >= h.x() && mx < h.x() + 18 && my >= h.y() && my < h.y() + 18 && h.stack() != null && !h.stack().id().equals("SKYBLOCK_COIN")) {
            boolean usage = e.button() == 1;
            if (!list(h.stack().id(), usage).isEmpty() && !(h.stack().id().equals(this.view.id()) && usage == this.view.usage())) {
               open(this, h.stack().id(), usage);
            }
            return true;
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
