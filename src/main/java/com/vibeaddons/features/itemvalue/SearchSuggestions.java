package com.vibeaddons.features.itemvalue;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemlist.ItemRepo;
import com.vibeaddons.features.signcalc.SignCalculator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.network.chat.Component;

/**
 * Search Suggestions: while you type on the Bazaar or Auction House search sign, lists matching items with their price.
 * Clicking one searches for it.
 */
public final class SearchSuggestions extends Feature {
   public static final SearchSuggestions INSTANCE = new SearchSuggestions();
   static final String ID = "searchsuggestions";
   private static final int MAX = 10;
   private static final Pattern LEVEL = Pattern.compile("^.+ (?:[IVXL]+|\\d+)$");
   private static final Pattern PET_LEVEL = Pattern.compile("^\\[Lvl [^]]*] ");

   /** @param name plain name to search for; @param shown the same with its colour; @param key price-list key */
   record Item(String name, String lower, String shown, String key) {
   }

   record Hit(Item item, double price) {
   }

   /** Can be auctioned but nobody has sold one yet. */
   static final double NO_PRICE = -1;

   private static List<Item> index = List.of();
   private static int indexedFrom;
   /** Title of the last menu, to tell a Bazaar search from an Auction House one. */
   private String lastMenu = "";

   private SearchSuggestions() {
      super(ID, "Search Suggestions", "Shows matching items and prices while you type a Bazaar or Auction House search. Click one to search it", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⌕";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD43B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.slider("rows", "Suggestions shown", 3, MAX, 1, 8, v -> String.valueOf(Math.round(v))));
   }

   private static boolean searchSign(String[] lines) {
      if (lines != null) {
         for (int i = 1; i < lines.length; i++) {
            if (Skyblock.strip(lines[i]).toLowerCase(Locale.ROOT).contains("enter query")) {
               return true;
            }
         }
      }
      return false;
   }

   @Override
   public void init() {
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (screen instanceof AbstractContainerScreen<?>) {
            this.lastMenu = Skyblock.strip(screen.getTitle().getString());
            return;
         }
         if (!(screen instanceof AbstractSignEditScreen sign) || !this.isEnabled() || !Skyblock.inSkyblock() || !searchSign(SignCalculator.lines(sign))) {
            return;
         }
         ItemRepo.load(false);
         ItemValue.refresh(false);
         int rows = Math.max(1, Math.min(MAX, Opts.i(ID, "rows", 8)));
         int px = w / 2 + 64;
         int bw = Math.max(80, Math.min(220, w - px - 10));
         int py = Math.max(6, h / 2 - rows * 9);
         List<Button> buttons = new ArrayList<>();
         List<Hit> hits = new ArrayList<>();
         for (int i = 0; i < rows; i++) {
            int n = i;
            Button b = Button.builder(Component.empty(), x -> {
               if (n < hits.size()) {
                  this.pick(sign, hits.get(n).item.name);
               }
            }).bounds(px + 4, py + 4 + i * 18, bw, 16).build();
            b.visible = false;
            buttons.add(b);
            Screens.getWidgets(screen).add(b);
         }
         String[] last = {null};
         boolean[] ready = {false};
         int[] priced = {0};
         // Before the widgets are drawn, so the buttons already show this frame's matches.
         ScreenEvents.beforeExtract(screen).register((s, g, mx, my, d) -> {
            try {
               String[] l = SignCalculator.lines(sign);
               String q = l == null || l.length == 0 || !this.isEnabled() ? "" : l[0].trim();
               if (!q.equals(last[0]) || ready[0] != ItemRepo.ready() || priced[0] != ItemValue.newPrices()) {
                  last[0] = q;
                  ready[0] = ItemRepo.ready();
                  priced[0] = ItemValue.newPrices();
                  hits.clear();
                  hits.addAll(q.length() < 2 ? List.of() : find(index(), q, rows, this::price));
                  for (int i = 0; i < buttons.size(); i++) {
                     Button b = buttons.get(i);
                     b.visible = i < hits.size();
                     if (b.visible) {
                        b.setMessage(Component.literal(hits.get(i).item.shown + (hits.get(i).price == NO_PRICE ? " §8no price yet" : " §6" + ItemValue.shortNum(hits.get(i).price))));
                     }
                  }
               }
            } catch (Throwable ignored) {
            }
         });
         ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
            if (!hits.isEmpty()) {
               com.vibeaddons.core.ui.Draw.roundOutline(g, px, py, bw + 8, hits.size() * 18 + 6, Theme.radius(), Theme.accent(0.6F));
            }
         });
      });
   }

   /** Price in the shop being searched, 0 when it isn't sold there. */
   private double price(String key) {
      boolean bz = ItemValue.onBazaar(key);
      if (this.lastMenu.contains("Bazaar") && !bz || this.lastMenu.contains("Auction") && bz) {
         return 0;
      }
      double p = ItemValue.unitPrice(key, true);
      // New skins are worth finding before anyone has sold one.
      if (p <= 0 && !this.lastMenu.contains("Bazaar") && ItemValue.binsLoaded()) {
         ItemRepo.Entry e = ItemRepo.get(key);
         return e != null && e.kind == ItemRepo.Kind.ITEM && e.plainName.endsWith(" skin") ? NO_PRICE : 0;
      }
      return p;
   }

   private void pick(AbstractSignEditScreen sign, String name) {
      String[] l = SignCalculator.lines(sign);
      if (l != null && l.length > 0) {
         l[0] = name;
         sign.onClose();
      }
   }

   private static List<Item> index() {
      List<ItemRepo.Entry> all = ItemRepo.all();
      if (all.size() != indexedFrom) {
         List<Item> out = new ArrayList<>();
         for (ItemRepo.Entry e : all) {
            String shown = e.kind == ItemRepo.Kind.ENCHANT ? bookName(e.lore) : e.kind == ItemRepo.Kind.ITEM || e.kind == ItemRepo.Kind.PET ? e.name : null;
            if (shown == null) {
               continue;
            }
            String plain = PET_LEVEL.matcher(Skyblock.strip(shown).trim()).replaceAll("");
            if (e.kind == ItemRepo.Kind.PET) {
               shown = "§f" + plain + " Pet";
            }
            if (!plain.isEmpty()) {
               out.add(new Item(plain, plain.toLowerCase(Locale.ROOT), shown, e.id));
            }
         }
         index = out;
         indexedFrom = all.size();
      }
      return index;
   }

   /** An enchanted book is called "Enchanted Book"; what it holds is the first lore line ending in a level. */
   private static String bookName(List<String> lore) {
      for (String l : lore) {
         if (LEVEL.matcher(Skyblock.strip(l).trim()).matches()) {
            return l;
         }
      }
      return null;
   }

   /** Items matching every typed word and sold somewhere, names starting with the text first, then the shortest. */
   static List<Hit> find(List<Item> items, String query, int max, java.util.function.ToDoubleFunction<String> price) {
      String q = query.toLowerCase(Locale.ROOT).trim();
      String[] words = q.split("\\s+");
      List<Item> found = new ArrayList<>();
      next:
      for (Item i : items) {
         for (String w : words) {
            if (!i.lower.contains(w)) {
               continue next;
            }
         }
         found.add(i);
      }
      found.sort(Comparator.comparingInt((Item i) -> i.lower.startsWith(q) ? 0 : 1).thenComparingInt(i -> i.lower.length()).thenComparing(Item::lower));
      // Pets of every rarity share a name: one row, at the cheapest price.
      Map<String, Hit> out = new LinkedHashMap<>();
      for (Item i : found) {
         if (out.size() >= max && !out.containsKey(i.name)) {
            break;
         }
         double p = price.applyAsDouble(i.key);
         if (p > 0 || p == NO_PRICE) {
            out.merge(i.name, new Hit(i, p), (a, b) -> a.price == NO_PRICE || b.price != NO_PRICE && b.price < a.price ? b : a);
         }
      }
      return new ArrayList<>(out.values());
   }
}
