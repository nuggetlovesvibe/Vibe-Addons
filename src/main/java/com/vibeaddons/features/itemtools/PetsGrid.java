package com.vibeaddons.features.itemtools;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Keys;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/**
 * Pets Grid: every pet from every page of the Pets menu in one panel beside it, with search and favourites. Each click
 * of yours is one click in the menu: it summons a pet on the open page, or turns one page towards a pet on another.
 */
public final class PetsGrid extends Feature {
   public static final PetsGrid INSTANCE = new PetsGrid();
   static final String ID = "petsgrid";
   private static final Pattern LEVEL = Pattern.compile("\\[Lvl (\\d+)]");
   private static final int[] TIERS = {0xFFFFFF, 0x55FF55, 0x5555FF, 0xAA00AA, 0xFFAA00, 0xFF55FF};
   private static final int CELL = 20;

   record Pet(String id, String name, int page, int slot, ItemStack stack, int tier, int level, boolean favourite) {
   }

   /** Real items of the pages opened since the game started, for icons and tooltips. */
   private final Map<Integer, List<ItemStack>> live = new HashMap<>();
   private ItemStore.Profile liveOf;
   private AbstractContainerScreen<?> screen;
   private EditBox search;
   private String query = "";
   private List<Pet> pets = List.of();
   private int total;
   private long builtAt;
   private double scroll;
   /** Plain name of a pet you clicked that is on another page: marked until you get there. */
   private String wanted;
   private int px;
   private int py;
   private int cols;
   private int rows;

   private PetsGrid() {
      super(ID, "Pets Grid", "Every pet from every page beside the Pets menu, with search and favourites. Click to summon, right-click to favourite. Open each page once to fill it", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "❤";
   }

   @Override
   public int iconColor() {
      return 0xFFFF9EC4;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .slider("cols", "Pets per row at most", 4, 12, 1, 7, v -> String.valueOf(Math.round(v)))
         .toggle("level", "Sort by level before rarity", false));
   }

   @Override
   public void init() {
      ItemStore.use(this::isEnabled);
      ScreenEvents.AFTER_INIT.register((mc, s, w, h) -> {
         if (!(s instanceof AbstractContainerScreen<?> cs) || !this.isEnabled() || !Skyblock.inSkyblock() || !petsMenu(ItemStore.title(s))) {
            return;
         }
         int left = ContainerHooks.left(cs) + cs.imageWidth + 6;
         this.cols = Math.min(Opts.i(ID, "cols", 7), (w - left - 14) / CELL);
         if (this.cols < 3) {
            return; // no room beside the menu
         }
         this.screen = cs;
         this.px = left;
         this.py = Math.max(4, ContainerHooks.top(cs));
         this.rows = Math.max(2, Math.min(cs.imageHeight - 40, h - this.py - 44) / CELL);
         this.builtAt = 0;
         EditBox box = new EditBox(mc.font, left + 5, this.py + 16, this.cols * CELL, 14, Component.literal("Search pets"));
         box.setHint(Component.literal("§8Search..."));
         box.setMaxLength(50);
         box.setValue(this.query);
         box.setResponder(t -> {
            this.query = t;
            this.scroll = 0;
            this.builtAt = 0;
         });
         this.search = box;
         Screens.getWidgets(s).add(box);
         ScreenEvents.beforeExtract(s).register((x, g, mx, my, d) -> {
            if (this.shows(cs)) {
               Theme.panel(g, this.px, this.py, this.cols * CELL + 10, this.rows * CELL + 40);
            }
         });
         ScreenEvents.afterExtract(s).register((x, g, mx, my, d) -> {
            try {
               if (this.shows(cs)) {
                  this.draw(cs, g, mx, my);
               }
            } catch (Throwable ignored) {
            }
         });
      });
      ContainerHooks.KEYS.add((s, e) -> {
         // While you type, letters go to the search box and not to the menu (E would close it).
         if (!this.shows(s) || !this.search.isFocused() || e.key() == GLFW.GLFW_KEY_ESCAPE) {
            return false;
         }
         this.search.keyPressed(e);
         return true;
      });
      ContainerHooks.CLICKS.add(this::click);
      ContainerHooks.SCROLLS.add((s, mx, my, amount) -> {
         if (!this.shows(s) || !this.inPanel(mx, my)) {
            return false;
         }
         this.scroll = Math.max(0, Math.min(this.maxScroll(), this.scroll - Math.signum(amount)));
         return true;
      });
      ContainerHooks.SLOT_PRE.add((s, g, slot) -> {
         if (this.wanted != null && this.shows(s) && this.wanted.equals(plain(slot.getItem()))) {
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, Theme.accent(0.75F));
         }
      });
   }

   private boolean shows(AbstractContainerScreen<?> s) {
      return s == this.screen && this.isEnabled();
   }

   /** "Pets", "Pets (1/3)" or "(1/3) Pets". */
   static boolean petsMenu(String title) {
      return title.replaceAll("\\(\\d+/\\d+\\)", "").trim().equals("Pets");
   }

   private static String plain(ItemStack st) {
      return Skyblock.strip(st.getHoverName().getString()).trim();
   }

   // ---- contents ----

   private void refresh(AbstractContainerScreen<?> s) {
      long now = System.currentTimeMillis();
      if (now - this.builtAt < 500L) {
         return;
      }
      this.builtAt = now;
      ItemStore.Profile profile = ItemStore.profile();
      if (profile != this.liveOf) {
         this.liveOf = profile;
         this.live.clear();
      }
      int open = ItemStore.page(ItemStore.title(s));
      List<ItemStack> stacks = new ArrayList<>();
      boolean any = false;
      for (ItemStack st : ItemStore.menuItems(s)) {
         stacks.add(st.copy());
         any |= ItemStore.read(st) != null;
      }
      if (any) {
         this.live.put(open, stacks);
      }
      String prefix = ItemStore.prefix("Pets");
      this.live.keySet().removeIf(p -> p != open && !profile.places.containsKey(prefix + p));
      List<Pet> all = new ArrayList<>();
      this.live.forEach((page, items) -> {
         for (int i = 0; i < items.size(); i++) {
            ItemStore.Item it = items.get(i).isEmpty() ? null : ItemStore.read(items.get(i));
            if (it != null) {
               all.add(pet(it, page, i, items.get(i)));
            }
         }
      });
      profile.places.forEach((key, place) -> {
         if (key.startsWith(prefix)) {
            int page = Integer.parseInt(key.substring(prefix.length()));
            if (!this.live.containsKey(page)) {
               for (ItemStore.Item it : place.items) {
                  all.add(pet(it, page, -1, RowScreen.icon(it.id)));
               }
            }
         }
      });
      this.total = all.size();
      this.pets = arrange(all, this.query, Opts.b(ID, "level", false));
      this.scroll = Math.max(0, Math.min(this.maxScroll(), this.scroll));
   }

   private static Pet pet(ItemStore.Item it, int page, int slot, ItemStack stack) {
      return new Pet(it.id, it.name, page, slot, stack, tier(it.id), level(it.name), Opts.b(ID, "fav." + it.id, false));
   }

   static int tier(String id) {
      int i = id.lastIndexOf(';');
      try {
         return i < 0 ? 0 : Math.max(0, Math.min(TIERS.length - 1, Integer.parseInt(id.substring(i + 1))));
      } catch (NumberFormatException e) {
         return 0;
      }
   }

   static int level(String name) {
      Matcher m = LEVEL.matcher(Skyblock.strip(name));
      return m.find() ? Integer.parseInt(m.group(1)) : 0;
   }

   /** Pets matching every search word, favourites first, then best first. */
   static List<Pet> arrange(List<Pet> all, String query, boolean byLevel) {
      String[] words = query.trim().toLowerCase(Locale.ROOT).split("\\s+");
      List<Pet> out = new ArrayList<>();
      pets:
      for (Pet p : all) {
         String text = Skyblock.strip(p.name).toLowerCase(Locale.ROOT);
         for (String w : words) {
            if (!text.contains(w)) {
               continue pets;
            }
         }
         out.add(p);
      }
      Comparator<Pet> tier = Comparator.comparingInt(p -> -p.tier);
      Comparator<Pet> level = Comparator.comparingInt(p -> -p.level);
      out.sort(Comparator.comparing((Pet p) -> !p.favourite).thenComparing(byLevel ? level : tier).thenComparing(byLevel ? tier : level).thenComparing(Pet::id));
      return out;
   }

   // ---- input ----

   private int maxScroll() {
      return Math.max(0, (this.pets.size() + this.cols - 1) / this.cols - this.rows);
   }

   private boolean inPanel(double mx, double my) {
      return mx >= this.px && mx < this.px + this.cols * CELL + 10 && my >= this.py && my < this.py + this.rows * CELL + 40;
   }

   private Pet at(double mx, double my) {
      int gx = this.px + 5;
      int gy = this.py + 34;
      if (mx < gx || my < gy || mx >= gx + this.cols * CELL || my >= gy + this.rows * CELL) {
         return null;
      }
      int i = ((int) (my - gy) / CELL + (int) this.scroll) * this.cols + (int) (mx - gx) / CELL;
      return i < this.pets.size() ? this.pets.get(i) : null;
   }

   private boolean click(AbstractContainerScreen<?> s, MouseButtonEvent e) {
      if (!this.shows(s)) {
         return false;
      }
      if (!this.inPanel(e.x(), e.y())) {
         // Clear it on the screen too, or the screen thinks the box still has focus and ignores the next click on it.
         if (s.getFocused() == this.search) {
            s.setFocused(null);
         }
         this.search.setFocused(false);
         return false;
      }
      if (this.search.isMouseOver(e.x(), e.y())) {
         return false; // the box handles it
      }
      Pet p = this.at(e.x(), e.y());
      if (p != null && Keys.button(e) == 1) {
         Opts.set(ID, "fav." + p.id, !p.favourite);
         this.builtAt = 0;
      } else if (p != null && Keys.button(e) == 0) {
         this.go(s, p);
      }
      return true;
   }

   private void go(AbstractContainerScreen<?> s, Pet p) {
      String name = Skyblock.strip(p.name).trim();
      int open = ItemStore.page(ItemStore.title(s));
      List<ItemStack> now = ItemStore.menuItems(s);
      if (p.page == open) {
         this.wanted = null;
         // The menu may have changed since the grid was built: only click the slot if that pet is still in it.
         int slot = p.slot >= 0 && p.slot < now.size() && name.equals(plain(now.get(p.slot))) ? p.slot : find(now, name);
         press(s, slot);
      } else {
         this.wanted = name;
         press(s, find(now, p.page > open ? "Next Page" : "Previous Page"));
      }
   }

   private static int find(List<ItemStack> items, String name) {
      for (int i = 0; i < items.size(); i++) {
         if (!items.get(i).isEmpty() && name.equals(plain(items.get(i)))) {
            return i;
         }
      }
      return -1;
   }

   private static void press(AbstractContainerScreen<?> s, int slot) {
      Minecraft mc = Minecraft.getInstance();
      if (slot >= 0 && mc.gameMode != null && mc.player != null) {
         mc.gameMode.handleContainerInput(s.getMenu().containerId, slot, 0, ContainerInput.PICKUP, mc.player);
      }
   }

   // ---- drawing ----

   private void draw(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      this.refresh(s);
      Minecraft mc = Minecraft.getInstance();
      Fonts.text(g, mc.font, "Pets §8(" + this.total + ")", this.px + 6, this.py + 5, Theme.accentLight(), true);
      int gx = this.px + 5;
      int gy = this.py + 34;
      Pet hover = this.at(mx, my);
      int first = (int) this.scroll * this.cols;
      for (int i = first; i < Math.min(this.pets.size(), first + this.rows * this.cols); i++) {
         Pet p = this.pets.get(i);
         int x = gx + (i - first) % this.cols * CELL;
         int y = gy + (i - first) / this.cols * CELL;
         g.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, (p == hover ? 0x90000000 : 0x40000000) | TIERS[p.tier]);
         if (!p.stack.isEmpty()) {
            g.item(p.stack, x + 2, y + 2);
         }
         if (p.favourite) {
            g.fill(x + 1, y + 1, x + 5, y + 5, 0xFFFFD700);
         }
      }
      if (this.pets.isEmpty()) {
         Fonts.text(g, mc.font, this.total == 0 ? "§7No pets here" : "§7No match", gx + 2, gy + 6, 0xFFFFFFFF, false);
      }
      int max = this.maxScroll();
      if (max > 0) {
         int view = this.rows * CELL;
         int bar = Math.max(10, view * this.rows / (this.rows + max));
         int by = gy + (int) ((view - bar) * this.scroll / max);
         g.fill(this.px + this.cols * CELL + 7, by, this.px + this.cols * CELL + 9, by + bar, Theme.accent(0.7F));
      }
      if (hover != null) {
         List<Component> tip = new ArrayList<>();
         if (hover.slot >= 0) {
            tip.add(hover.stack.getHoverName());
            for (String l : ItemData.lore(hover.stack)) {
               tip.add(Component.literal(l));
            }
         } else {
            tip.add(Component.literal(hover.name));
         }
         boolean here = hover.page == ItemStore.page(ItemStore.title(s));
         tip.add(Component.empty());
         tip.add(Component.literal(here ? "§eClick to use it" : "§eOn page " + hover.page + ", click to turn the page"));
         tip.add(Component.literal(hover.favourite ? "§eRight-click to unfavourite" : "§eRight-click to favourite"));
         g.setComponentTooltipForNextFrame(mc.font, tip, mx, my);
      }
   }
}
