package com.vibeaddons.features.itemlist;

import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

/** The item panel beside container screens, the favorites panel on the other side and the shared search bar. */
final class ItemListOverlay {
   static String search = "";
   /** Text cursor position in the search bar. */
   private static int cursor = -1;
   /** Inventory highlight, toggled by double-clicking the search bar. */
   static boolean invHighlight = false;
   private static long lastBarClick;
   static boolean focused;
   private static int page;
   private static int favPage;
   private static List<ItemRepo.Entry> filtered = List.of();
   private static String filteredFor;
   private static int filteredFilter = -1;
   private static int filteredSize = -1;
   private static ItemRepo.Entry hovered;
   private static String hoveredFavorite;
   private static long lastToggle;

   private ItemListOverlay() {
   }

   static void register() {
      search = ItemListConfig.get().lastSearch;
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!(screen instanceof AbstractContainerScreen<?> acs)) {
            return;
         }
         if (ItemList.INSTANCE.isEnabled()) {
            ItemRepo.load(false); // picks up new items during a long session
         }
         ScreenEvents.afterExtract(screen).register((s, g, mx, my, pt) -> {
            if (active()) {
               draw(acs, g, mx, my);
            }
         });
         // Storage Overlay's buttons, pages and slots win over the item list drawn on top of it.
         ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> com.vibeaddons.features.storageoverlay.StorageOverlay.INSTANCE.ownsClick(s, e.x(), e.y()) || !com.vibeaddons.features.invbuttons.InventoryButtons.click(s, e.x(), e.y(), com.vibeaddons.core.util.Keys.button(e)) && (!active() || !click(acs, e)));
         ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, sx, sy) -> !active() || !scroll(acs, mx, my, sy));
         ScreenKeyboardEvents.allowKeyPress(screen).register((s, e) -> !ItemList.INSTANCE.isEnabled() || !key(acs, e));
         ScreenKeyboardEvents.allowCharType(screen).register((s, e) -> !active() || !type(e));
         ScreenEvents.remove(screen).register(s -> {
            setFocused(false);
            MATCHES.clear();
            ItemListConfig c = ItemListConfig.get();
            if (!c.lastSearch.equals(search)) {
               c.lastSearch = search;
               c.save();
            }
         });
      });
      ContainerHooks.SLOT_POST.add(ItemListOverlay::slotHighlight);
   }

   /** Minecraft 26.3 only sends typed characters while text input is started, so start/stop it with the focus. */
   static void setFocused(boolean f) {
      if (focused == f) return;
      focused = f;
      try {
         if (f) com.vibeaddons.core.util.Compat.startTextInput(ItemListOverlay.class);
         else com.vibeaddons.core.util.Compat.stopTextInput(ItemListOverlay.class);
      } catch (Throwable ignored) {
      }
   }

   static boolean active() {
      ItemListConfig c = ItemListConfig.get();
      return ItemList.INSTANCE.isEnabled() && !c.hidden && (c.showOutsideSkyblock || Skyblock.inSkyblock());
   }

   // ----- layout -----
   private record Box(int x, int y, int w, int h) {
      boolean in(double mx, double my) {
         return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
      }
   }

   private static boolean right() {
      return ItemListConfig.get().listSide == 0;
   }

   private static Box mainBox(AbstractContainerScreen<?> s) {
      int left = ContainerHooks.left(s), imgW = s.width - 2 * left;
      int avail = right() ? s.width - (left + imgW) - 8 : left - 8;
      int w = Math.max(0, (int) (avail * Math.max(0.25F, Math.min(1F, ItemListConfig.get().maxWidth))));
      int x = right() ? s.width - 4 - w : 4;
      return new Box(x, 4, w, s.height - 30);
   }

   private static Box favBox(AbstractContainerScreen<?> s) {
      int left = ContainerHooks.left(s), imgW = s.width - 2 * left;
      int avail = right() ? left - 8 : s.width - (left + imgW) - 8;
      int x = right() ? 4 : s.width - 4 - avail;
      return new Box(x, 4, Math.max(0, avail), s.height - 30);
   }

   private static Box searchBox(AbstractContainerScreen<?> s) {
      Box m = mainBox(s);
      int w = Math.min(180, Math.max(80, m.w() - 20));
      int x = ItemListConfig.get().centeredSearchBar ? (s.width - w) / 2 : m.x() + (m.w() - w - 16) / 2;
      return new Box(x, s.height - 22, w, 16);
   }

   private static Box gearBox(AbstractContainerScreen<?> s) {
      Box sb = searchBox(s);
      return new Box(sb.x() + sb.w() + 3, sb.y(), 16, 16);
   }

   private static int cell(boolean fav) {
      ItemListConfig c = ItemListConfig.get();
      return Math.max(8, Math.min(48, fav ? c.favoritesItemSize : c.itemSize)) + 2;
   }

   // ----- data -----
   private static List<ItemRepo.Entry> filtered() {
      ItemListConfig c = ItemListConfig.get();
      List<ItemRepo.Entry> all = ItemRepo.all();
      if (search.equals(filteredFor) && c.filter == filteredFilter && all.size() == filteredSize) {
         return filtered;
      }
      filteredFor = search;
      filteredFilter = c.filter;
      filteredSize = all.size();
      String q = search.trim().toLowerCase(Locale.ROOT);
      boolean calc = calc() != null;
      List<ItemRepo.Entry> starts = new ArrayList<>();
      List<ItemRepo.Entry> rest = new ArrayList<>();
      for (ItemRepo.Entry e : all) {
         if (!kindMatches(e, c.filter)) {
            continue;
         }
         if (q.isEmpty() || calc) {
            rest.add(e);
         } else if (matches(e, q, c.fuzzySearch)) {
            (c.prioritizePrefixMatches && e.plainName.startsWith(q) ? starts : rest).add(e);
         }
      }
      starts.addAll(rest);
      filtered = starts;
      page = 0;
      return filtered;
   }

   private static boolean kindMatches(ItemRepo.Entry e, int filter) {
      return switch (filter) {
         case 1 -> e.kind == ItemRepo.Kind.ITEM || e.kind == ItemRepo.Kind.RUNE;
         case 2 -> e.kind == ItemRepo.Kind.PET;
         case 3 -> e.kind == ItemRepo.Kind.MOB;
         case 4 -> e.kind == ItemRepo.Kind.NPC;
         case 5 -> e.kind == ItemRepo.Kind.ENCHANT;
         default -> true;
      };
   }

   static boolean matches(ItemRepo.Entry e, String q, boolean fuzzy) {
      for (String word : q.split("\\s+")) {
         if (word.isEmpty()) continue;
         if (word.startsWith("#")) {
            if (!e.id.toLowerCase(Locale.ROOT).contains(word.substring(1))) return false;
            continue;
         }
         if (e.plainName.contains(word)) continue;
         if (word.startsWith("$") && loreContains(e.lore, word.substring(1))) continue;
         if (fuzzy && subsequence(e.plainName, word)) continue;
         return false;
      }
      return true;
   }

   private static boolean loreContains(List<String> lore, String w) {
      for (String l : lore) {
         if (com.vibeaddons.core.util.Skyblock.strip(l).toLowerCase(Locale.ROOT).contains(w)) return true;
      }
      return false;
   }

   private static boolean subsequence(String text, String q) {
      int i = 0;
      for (int j = 0; j < text.length() && i < q.length(); j++) {
         if (text.charAt(j) == q.charAt(i)) i++;
      }
      return i == q.length() && q.length() >= 3;
   }

   /** Does a stack in a menu match the search bar (inventory search)? */
   static boolean stackMatches(ItemStack s) {
      String q = search.trim().toLowerCase(Locale.ROOT);
      if (s.isEmpty()) return false;
      String name = s.getHoverName().getString().toLowerCase(Locale.ROOT);
      for (String word : q.split("\\s+")) {
         if (word.isEmpty()) continue;
         if (name.contains(word)) continue;
         if (word.startsWith("#") && ItemData.id(s).toLowerCase(Locale.ROOT).contains(word.substring(1))) continue;
         if (loreContains(ItemData.lore(s), word.startsWith("$") ? word.substring(1) : word)) continue;
         return false;
      }
      return true;
   }

   private static String calcFor;
   private static Double calcValue;
   private static final java.util.Map<ItemStack, Boolean> MATCHES = new java.util.IdentityHashMap<>();
   private static String matchesFor = "";

   /** Calculator result for the current search, worked out once per change of the text. */
   static Double calc() {
      if (!ItemListConfig.get().calculator) return null;
      if (!search.equals(calcFor)) {
         calcFor = search;
         calcValue = ItemListCalc.eval(search);
      }
      return calcValue;
   }

   private static boolean searchingInventory() {
      ItemListConfig c = ItemListConfig.get();
      return c.inventorySearch && invHighlight && !search.isBlank() && calc() == null;
   }

   /** Inventory search result per stack, kept until the search text changes. */
   private static boolean cachedMatch(ItemStack s) {
      if (!search.equals(matchesFor) || MATCHES.size() > 4000) {
         MATCHES.clear();
         matchesFor = search;
      }
      return MATCHES.computeIfAbsent(s, ItemListOverlay::stackMatches);
   }

   private static void slotHighlight(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Slot slot) {
      if (!active() || !searchingInventory()) return;
      if (cachedMatch(slot.getItem())) {
         Draw.roundOutline(g, slot.x - 1, slot.y - 1, 18, 18, 3, Theme.accentLight() | 0xFF000000);
      } else {
         g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0xA0101016);
      }
   }

   // ----- drawing -----
   private static void draw(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      Font font = Minecraft.getInstance().font;
      ItemListConfig c = ItemListConfig.get();
      hovered = null;
      hoveredFavorite = null;
      Box sb = searchBox(s);
      // search bar
      int border = invHighlight ? 0xFFFFD040 : focused ? Theme.accentLight() | 0xFF000000 : 0x40FFFFFF;
      Draw.roundFill(g, sb.x(), sb.y(), sb.w(), sb.h(), 5, 0xE0101016);
      Draw.roundOutline(g, sb.x(), sb.y(), sb.w(), sb.h(), 5, border);
      Double calc = calc();
      clampCursor();
      int avail = sb.w() - 10;
      String text;
      int cx;
      if (search.isEmpty()) {
         text = focused ? "" : "§8Search...";
         cx = sb.x() + 5;
      } else {
         scrollFrom = Math.min(scrollFrom, cursor);
         while (scrollFrom < cursor && font.width(search.substring(scrollFrom, cursor)) > avail) scrollFrom++;
         text = font.plainSubstrByWidth(search.substring(scrollFrom), avail);
         cx = sb.x() + 5 + font.width(search.substring(scrollFrom, cursor));
      }
      g.text(font, text, sb.x() + 5, sb.y() + 4, 0xFFFFFFFF, false);
      if (focused && (Util.getMillis() / 500) % 2 == 0) {
         g.fill(cx, sb.y() + 3, cx + 1, sb.y() + 13, 0xFFFFFFFF);
      }
      if (calc != null) {
         String r = "§a= " + ItemListCalc.format(calc);
         Draw.roundFill(g, sb.x(), sb.y() - 14, font.width(r) + 10, 12, 4, 0xE0101016);
         g.text(font, r, sb.x() + 5, sb.y() - 12, 0xFFFFFFFF, false);
      } else if (c.calculator && search.trim().matches("(?i)=?.*\\b(bz|lb|npc|bin)\\(.*")) {
         ItemListCalc.refresh();
      }
      Box gear = gearBox(s);
      Draw.roundFill(g, gear.x(), gear.y(), gear.w(), gear.h(), 5, gear.in(mx, my) ? Theme.accent(0.45F) : 0xE0101016);
      g.text(font, "⚙", gear.x() + 4, gear.y() + 4, 0xFFFFFFFF, false);

      if (!ItemRepo.ready()) {
         Box m = mainBox(s);
         g.text(font, "§7" + ItemRepo.status(), m.x() + 4, m.y() + 4, 0xFFFFFFFF, false);
         return;
      }
      boolean hideList = c.hideListWhen == 0 && search.isBlank();
      if (!hideList) {
         ItemStack h = drawPanel(s, g, font, mainBox(s), filtered(), false, mx, my);
         if (h != null) {
            itemTooltip(g, font, h, mx, my);
         }
      }
      if (c.enableFavorites && !c.favorites.isEmpty()) {
         List<ItemRepo.Entry> favs = new ArrayList<>();
         for (String id : c.favorites) {
            ItemRepo.Entry e = ItemRepo.get(id);
            if (e != null) favs.add(e);
         }
         ItemStack h = drawPanel(s, g, font, favBox(s), favs, true, mx, my);
         if (h != null) {
            itemTooltip(g, font, h, mx, my);
         }
      }
   }

   private static int scrollFrom;

   private static void clampCursor() {
      if (cursor < 0 || cursor > search.length()) cursor = search.length();
      scrollFrom = Math.max(0, Math.min(scrollFrom, search.length()));
   }

   /** Draws the item's name and lore right away (a deferred tooltip set this late in the frame never shows). */
   private static void itemTooltip(GuiGraphicsExtractor g, Font font, ItemStack h, int mx, int my) {
      List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent> lines = new ArrayList<>();
      for (net.minecraft.network.chat.Component line : net.minecraft.client.gui.screens.Screen.getTooltipFromItem(Minecraft.getInstance(), h)) {
         lines.add(net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent.create(line.getVisualOrderText()));
      }
      g.nextStratum();
      com.vibeaddons.core.util.Compat.tooltip(g, font, lines, mx, my, net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner.INSTANCE, null);
   }

   private static int wordLeft(int i) {
      while (i > 0 && search.charAt(i - 1) == ' ') i--;
      while (i > 0 && search.charAt(i - 1) != ' ') i--;
      return i;
   }

   private static int wordRight(int i) {
      int n = search.length();
      while (i < n && search.charAt(i) == ' ') i++;
      while (i < n && search.charAt(i) != ' ') i++;
      return i;
   }

   private static void insert(String t) {
      clampCursor();
      t = t.substring(0, Math.min(t.length(), Math.max(0, 256 - search.length())));
      search = search.substring(0, cursor) + t + search.substring(cursor);
      cursor += t.length();
   }

   private static int perPage(Box b, boolean fav) {
      int cell = cell(fav);
      return Math.max(1, (b.w() - 8) / cell) * Math.max(1, (b.h() - 20) / cell);
   }

   private static ItemStack drawPanel(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Font font, Box b, List<ItemRepo.Entry> list, boolean fav, int mx, int my) {
      if (b.w() < 30) return null;
      int cell = cell(fav);
      int cols = Math.max(1, (b.w() - 8) / cell);
      int rows = Math.max(1, (b.h() - 20) / cell);
      int per = cols * rows;
      int pages = Math.max(1, (list.size() + per - 1) / per);
      int p = Math.min(fav ? favPage : page, pages - 1);
      if (fav) favPage = p; else page = p;
      // header: arrows + page
      String label = (p + 1) + " / " + pages;
      int hx = b.x() + b.w() / 2;
      g.text(font, "§7" + label, hx - font.width(label) / 2, b.y() + 3, 0xFFFFFFFF, false);
      boolean lh = my >= b.y() && my < b.y() + 13 && mx >= b.x() + 2 && mx < b.x() + 16;
      boolean rh = my >= b.y() && my < b.y() + 13 && mx >= b.x() + b.w() - 16 && mx < b.x() + b.w() - 2;
      g.text(font, (lh ? "§f" : "§7") + "◀", b.x() + 4, b.y() + 3, 0xFFFFFFFF, false);
      g.text(font, (rh ? "§f" : "§7") + "▶", b.x() + b.w() - 12, b.y() + 3, 0xFFFFFFFF, false);
      if (!fav) {
         String f = ItemListConfig.FILTERS[ItemListConfig.get().filter];
         int fx = b.x() + 18;
         g.text(font, "§8" + f, fx, b.y() + 3, 0xFFFFFFFF, false);
      } else {
         g.text(font, "§d★", b.x() + 18, b.y() + 3, 0xFFFFFFFF, false);
      }
      int gx = b.x() + (b.w() - cols * cell) / 2;
      int gy = b.y() + 16;
      float scale = (cell - 2) / 16F;
      ItemStack hov = null;
      for (int i = 0; i < per && p * per + i < list.size(); i++) {
         ItemRepo.Entry e = list.get(p * per + i);
         int x = gx + (i % cols) * cell;
         int y = gy + (i / cols) * cell;
         boolean over = mx >= x && mx < x + cell && my >= y && my < y + cell;
         if (over) {
            Draw.roundFill(g, x, y, cell, cell, 3, Theme.accent(0.35F));
            hov = e.stack();
            if (fav) hoveredFavorite = e.id; else hovered = e;
            if (fav) hovered = e;
         }
         if (scale == 1F) {
            g.item(e.stack(), x + 1, y + 1);
         } else {
            g.pose().pushMatrix();
            g.pose().translate(x + 1, y + 1);
            g.pose().scale(scale, scale);
            g.item(e.stack(), 0, 0);
            g.pose().popMatrix();
         }
      }
      return hov;
   }

   // ----- input -----
   private static boolean click(AbstractContainerScreen<?> s, MouseButtonEvent e) {
      double mx = e.x(), my = e.y();
      ItemListConfig c = ItemListConfig.get();
      Box sb = searchBox(s);
      if (sb.in(mx, my)) {
         setFocused(true);
         if (com.vibeaddons.core.util.Keys.button(e) == 1) {
            search = "";
            cursor = 0;
            return true;
         }
         long now = Util.getMillis();
         if (now - lastBarClick < 300) {
            invHighlight = !invHighlight;
            lastBarClick = 0;
         } else {
            lastBarClick = now;
         }
         // place the cursor where the bar was clicked
         clampCursor();
         Font font = Minecraft.getInstance().font;
         int rel = (int) mx - (sb.x() + 5);
         int pos = scrollFrom;
         while (pos < search.length() && font.width(search.substring(scrollFrom, pos + 1)) - font.width(String.valueOf(search.charAt(pos))) / 2 <= rel) pos++;
         cursor = pos;
         return true;
      }
      setFocused(false);
      if (gearBox(s).in(mx, my)) {
         Minecraft.getInstance().gui.setScreen(new ItemListScreen(s));
         return true;
      }
      if (!ItemRepo.ready()) return false;
      for (boolean fav : new boolean[]{false, true}) {
         Box b = fav ? favBox(s) : mainBox(s);
         if (fav && (!c.enableFavorites || c.favorites.isEmpty())) continue;
         if (!fav && c.hideListWhen == 0 && search.isBlank()) continue;
         if (!b.in(mx, my) || b.w() < 30) continue;
         if (my < b.y() + 13) {
            if (mx < b.x() + 16) { turn(fav, -1); return true; }
            if (mx >= b.x() + b.w() - 16) { turn(fav, 1); return true; }
            if (!fav && mx < b.x() + 18 + Minecraft.getInstance().font.width(ItemListConfig.FILTERS[c.filter]) + 2) {
               c.filter = (c.filter + (com.vibeaddons.core.util.Keys.button(e) == 1 ? ItemListConfig.FILTERS.length - 1 : 1)) % ItemListConfig.FILTERS.length;
               c.save();
               return true;
            }
            return true;
         }
         ItemRepo.Entry hit = hovered;
         if (hit != null) {
            int action = switch (com.vibeaddons.core.util.Keys.button(e)) {
               case 0 -> c.leftClickAction;
               case 1 -> c.rightClickAction;
               case 2 -> c.middleClickAction;
               default -> 4;
            };
            act(s, hit, action);
         }
         return true;
      }
      return false;
   }

   static void act(Screen s, ItemRepo.Entry e, int action) {
      switch (action) {
         case 0 -> RecipeScreen.open(s, e.id, false);
         case 1 -> RecipeScreen.open(s, e.id, true);
         case 2 -> {
            if (e.wiki != null) net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(s, java.net.URI.create(e.wiki));
         }
         case 3 -> toggleFavorite(e.id);
         case 5 -> Market.open(e);
         default -> {
         }
      }
   }

   static void toggleFavorite(String id) {
      ItemListConfig c = ItemListConfig.get();
      if (!c.favorites.remove(id)) c.favorites.add(id);
      c.save();
   }

   private static void turn(boolean fav, int d) {
      if (fav) favPage = Math.max(0, favPage + d);
      else page = Math.max(0, page + d);
      if (!fav) {
         int max = Math.max(0, (filtered().size() - 1) / Math.max(1, lastPer));
         if (page > max) page = 0;
      }
   }

   private static int lastPer = 1;

   private static boolean scroll(AbstractContainerScreen<?> s, double mx, double my, double amount) {
      ItemListConfig c = ItemListConfig.get();
      for (boolean fav : new boolean[]{false, true}) {
         Box b = fav ? favBox(s) : mainBox(s);
         if (!b.in(mx, my)) continue;

         boolean ctrl = com.vibeaddons.core.util.Compat.keyDown(341)
            || com.vibeaddons.core.util.Compat.keyDown(345)
            || com.vibeaddons.core.util.Compat.keyDown(343);
         if (ctrl) {
            if (fav) c.favoritesItemSize = Math.max(8, Math.min(48, c.favoritesItemSize + (amount > 0 ? 2 : -2)));
            else c.itemSize = Math.max(8, Math.min(48, c.itemSize + (amount > 0 ? 2 : -2)));
            c.save();
            return true;
         }
         if (c.scrollToNavigate) {
            lastPer = perPage(b, fav);
            turn(fav, amount > 0 ? -1 : 1);
            return true;
         }
      }
      return false;
   }

   private static boolean key(AbstractContainerScreen<?> s, KeyEvent e) {
      ItemListConfig c = ItemListConfig.get();
      boolean ctrl = (e.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
      if (ctrl && e.key() == c.keyToggle) {
         if (Util.getMillis() - lastToggle > 150) {
            c.hidden = !c.hidden;
            c.save();
            lastToggle = Util.getMillis();
         }
         return true;
      }
      if (!active()) return false;
      if (focused) {
         switch (e.key()) {
            case GLFW.GLFW_KEY_ESCAPE -> {
               setFocused(false);
               return true;
            }
            case GLFW.GLFW_KEY_BACKSPACE -> {
               clampCursor();
               int from = ctrl ? wordLeft(cursor) : Math.max(0, cursor - 1);
               search = search.substring(0, from) + search.substring(cursor);
               cursor = from;
               return true;
            }
            case GLFW.GLFW_KEY_DELETE -> {
               clampCursor();
               int to = ctrl ? wordRight(cursor) : Math.min(search.length(), cursor + 1);
               search = search.substring(0, cursor) + search.substring(to);
               return true;
            }
            case GLFW.GLFW_KEY_LEFT -> {
               clampCursor();
               cursor = ctrl ? wordLeft(cursor) : Math.max(0, cursor - 1);
               return true;
            }
            case GLFW.GLFW_KEY_RIGHT -> {
               clampCursor();
               cursor = ctrl ? wordRight(cursor) : Math.min(search.length(), cursor + 1);
               return true;
            }
            case GLFW.GLFW_KEY_HOME -> {
               cursor = 0;
               return true;
            }
            case GLFW.GLFW_KEY_END -> {
               cursor = search.length();
               return true;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
               Double v = calc();
               if (v != null && c.replaceWithEnter) {
                  search = (search.trim().startsWith("=") ? "=" : "") + stripZeros(v);
                  cursor = search.length();
               }
               else setFocused(false);
               return true;
            }
            default -> {
               if (ctrl && e.key() == GLFW.GLFW_KEY_A) {
                  search = "";
                  cursor = 0;
                  return true;
               }
               if (ctrl && e.key() == GLFW.GLFW_KEY_V) {
                  insert(Minecraft.getInstance().keyboardHandler.getClipboard().replace("\n", " "));
                  return true;
               }
               return true; // swallow every other key while typing (no closing the menu with E)
            }
         }
      }
      if (ctrl && e.key() == GLFW.GLFW_KEY_F) {
         setFocused(true);
         return true;
      }
      ItemRepo.Entry target = hovered;
      if (target == null) {
         Slot slot = ContainerHooks.hovered(s);
         if (slot != null && slot.hasItem()) {
            String id = ItemRepo.idOf(slot.getItem());
            target = id == null ? null : ItemRepo.get(id);
         }
      }
      if (target != null) {
         if (e.key() == c.keyRecipe) { RecipeScreen.open(s, target.id, false); return true; }
         if (e.key() == c.keyUsage) { RecipeScreen.open(s, target.id, true); return true; }
         if (e.key() == c.keyMarket) { Market.open(target); return true; }
         if (e.key() == c.keyFavorite) { toggleFavorite(target.id); return true; }
      }
      return false;
   }

   private static String stripZeros(double v) {
      return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
   }

   private static boolean type(CharacterEvent e) {
      if (!focused) return false;
      if (e.isAllowedChatCharacter() && search.length() < 256) {
         insert(e.codepointAsString());
      }
      return true;
   }
}
