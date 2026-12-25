package com.vibeaddons.features.partyfinder;

import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.PartyTracker;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.partyfinder.FinderParty.Member;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Party Finder Overlay: draws Hypixel's dungeon Party Finder as cards (floor, classes, requirement, note) with a side
 * panel for the party under the mouse: its full note, members and their stats. Every click here is one click on the
 * matching item of the real menu, which stays open underneath.
 */
public final class PartyFinderOverlay extends Feature {
   public static final PartyFinderOverlay INSTANCE = new PartyFinderOverlay();
   private static final int CARD_H = 42;
   private static final int GAP = 4;
   private static final int BAR_H = 24;
   private static final int HEAD_H = 20;
   private static final int MIN_W = 300;
   private static final int GOOD = 0xFF51CF66;

   private record Entry(int slot, ItemStack head, FinderParty party) {
   }

   private record Hit(int x, int y, int w, int h, Runnable run) {
      boolean at(double mx, double my) {
         return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
      }
   }

   private final List<Entry> entries = new ArrayList<>();
   private final List<Slot> buttons = new ArrayList<>();
   private final List<Hit> hits = new ArrayList<>();
   /** Leader of the party in the side panel, so it stays put when the mouse leaves its card. */
   private String focus = "";
   private long focusSince;
   private int scroll;
   private int maxScroll;
   private boolean vanilla;
   private boolean kuudra;
   private long readAt;
   private Object readFrom;

   private PartyFinderOverlay() {
      super("partyfinderoverlay", "Party Finder Overlay", "Shows Hypixel's dungeon Party Finder as clean cards with floor, classes, requirements and notes. Hover a party for its full note and each member's stats", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "▦";
   }

   @Override
   public int iconColor() {
      return GOOD;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      PartyQueue.register();
      ContainerHooks.REPLACE.add((s, g, mx, my) -> {
         if (!this.takesOver(s)) {
            return false;
         }
         this.draw(s, g, mx, my);
         return true;
      });
      ContainerHooks.CLICKS.add(this::click);
      ContainerHooks.SCROLLS.add((s, mx, my, amount) -> {
         if (!this.takesOver(s)) {
            return false;
         }
         this.scroll = clamp(this.scroll - (int)Math.signum(amount) * (CARD_H + GAP), this.maxScroll);
         return true;
      });
      // "Vanilla menu" lasts until you close the finder; turning a page swaps screens without closing it.
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         if (!(mc.gui.screen() instanceof AbstractContainerScreen<?>)) {
            this.vanilla = false;
            this.scroll = 0;
            this.readFrom = null;
         }
      });
   }

   private boolean takesOver(AbstractContainerScreen<?> s) {
      if (!this.isEnabled() || this.vanilla || s.width < MIN_W || !s.getTitle().getString().equals("Party Finder")) {
         return false;
      }
      this.read(s);
      return !this.kuudra;
   }

   private static int clamp(int v, int max) {
      return Math.max(0, Math.min(max, v));
   }

   // ---------------------------------------------------------------- reading the menu

   private void read(AbstractContainerScreen<?> s) {
      long now = System.currentTimeMillis();
      if (this.readFrom == s && now - this.readAt < 100L) {
         return;
      }
      if (this.readFrom != s) {
         this.scroll = 0;
      }
      this.readFrom = s;
      this.readAt = now;
      this.entries.clear();
      this.buttons.clear();
      this.kuudra = false;
      List<Slot> slots = s.getMenu().slots;
      for (Slot slot : slots.subList(0, Math.max(0, slots.size() - 36))) {
         ItemStack st = slot.getItem();
         if (st.isEmpty()) {
            continue;
         }
         String name = Skyblock.strip(st.getHoverName().getString()).trim();
         List<String> lore = ItemData.lore(st).stream().map(Skyblock::strip).toList();
         if (lore.stream().anyMatch(l -> l.trim().startsWith("Combat Level"))) {
            this.kuudra = true; // the Kuudra finder has the same title
            return;
         }
         FinderParty p = st.is(Items.PLAYER_HEAD) ? FinderParty.parse(name, lore) : null;
         if (p != null) {
            SelfLevels.fromParty(p);
            this.entries.add(new Entry(slot.index, st, p));
         } else if (!name.isEmpty()) {
            this.buttons.add(slot); // everything but filler glass: pages, refresh, search settings, close
         }
      }
      this.dropLeavers();
      Config c = Config.get();
      if (c.onlyJoinable) {
         this.entries.removeIf(e -> !e.party().joinable(cata()));
      }
      if (c.onlyMine) {
         this.entries.removeIf(e -> !e.party().needs(mine()));
      }
      if (c.bestFirst) {
         this.entries.sort(Comparator.comparingInt(e -> !e.party().joinable(cata()) ? 2 : e.party().needs(mine()) ? 0 : 1));
      }
   }

   private void dropLeavers() {
      List<FinderParty> now = FinderParty.withoutLeavers(this.entries.stream().map(Entry::party).toList(), PartyQueue.self(), PartyTracker.leader, PartyTracker.GONE);
      for (int i = 0; i < now.size(); i++) {
         Entry e = this.entries.get(i);
         this.entries.set(i, now.get(i) == null ? null : new Entry(e.slot(), e.head(), now.get(i)));
      }
      this.entries.removeIf(Objects::isNull);
   }

   private static String mine() {
      return PartyFinderHelper.CLASSES[Math.max(0, Math.min(4, PartyFinderHelper.c().myClass))];
   }

   private static int cata() {
      return PartyFinderHelper.c().catacombsLevel;
   }

   private Entry focused() {
      for (Entry e : this.entries) {
         if (e.party().leader().equals(this.focus)) {
            return e;
         }
      }
      return null;
   }

   // ---------------------------------------------------------------- drawing

   private void draw(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      Font f = Minecraft.getInstance().font;
      this.hits.clear();
      Theme.dim(g, s.width, s.height);
      int w = Math.min(s.width - 16, 560);
      int h = Math.min(s.height - 16, 330);
      int x = (s.width - w) / 2;
      int y = (s.height - h) / 2;
      Theme.panel(g, x, y, w, h);
      int side = Math.min(200, w * 2 / 5);
      int listX = x + 8;
      int listW = w - side - 22;
      this.header(s, g, f, x + 8, y + 6, w - 16, mx, my);
      int top = y + HEAD_H + 6;
      int listH = h - HEAD_H - BAR_H - 14;
      this.list(s, g, f, listX, top, listW, listH, mx, my);
      Draw.roundFill(g, x + w - side - 8, top, side, listH, Theme.radius(), 0x18FFFFFF);
      this.details(g, f, x + w - side - 2, top + 6, side - 12, listH - 10);
      this.toolbar(s, g, f, x + 8, y + h - BAR_H, mx, my);
   }

   private void header(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Font f, int x, int y, int w, int mx, int my) {
      Config c = Config.get();
      Fonts.text(g, f, "Party Finder", x, y + 3, Theme.accentLight(), true);
      Fonts.text(g, f, this.entries.size() + (this.entries.size() == 1 ? " party" : " parties"), x + Fonts.width(f, "Party Finder") + 8, y + 3, 0xFF9A9AA6, false);
      int right = x + w;
      right = this.chip(g, f, "Vanilla menu", false, right, y, mx, my, () -> this.vanilla = true);
      right = this.chip(g, f, "Joinable", c.onlyJoinable, right, y, mx, my, () -> c.onlyJoinable = !c.onlyJoinable);
      this.chip(g, f, "Needs " + mine(), c.onlyMine, right, y, mx, my, () -> c.onlyMine = !c.onlyMine);
   }

   /** A small toggle, laid out right to left. Returns where the next one ends. */
   private int chip(GuiGraphicsExtractor g, Font f, String text, boolean on, int right, int y, int mx, int my, Runnable run) {
      int w = Fonts.width(f, text) + 12;
      int x = right - w;
      Hit hit = new Hit(x, y, w, 14, () -> {
         run.run();
         Config.get().save();
         this.readFrom = null;
         this.scroll = 0;
      });
      this.hits.add(hit);
      Draw.roundFill(g, x, y, w, 14, Math.min(6, Theme.radius()), on ? Theme.accent(0.5F) : hit.at(mx, my) ? 0x40FFFFFF : 0x20FFFFFF);
      Fonts.text(g, f, text, x + 6, y + 3, on ? 0xFFFFFFFF : 0xFFC8C8D2, false);
      return x - 4;
   }

   private void list(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, int mx, int my) {
      if (this.entries.isEmpty()) {
         String none = Config.get().onlyMine || Config.get().onlyJoinable ? "No parties match your filters" : "No parties found";
         Fonts.text(g, f, none, x + (w - Fonts.width(f, none)) / 2, y + h / 2 - 4, 0xFF9A9AA6, false);
         return;
      }
      int cols = w >= 300 ? 2 : 1;
      int cw = (w - (cols - 1) * GAP) / cols;
      int rows = (this.entries.size() + cols - 1) / cols;
      this.maxScroll = Math.max(0, rows * (CARD_H + GAP) - GAP - h);
      this.scroll = clamp(this.scroll, this.maxScroll);
      boolean inside = mx >= x && mx < x + w && my >= y && my < y + h;
      g.enableScissor(x, y, x + w, y + h);
      for (int i = 0; i < this.entries.size(); i++) {
         int cx = x + i % cols * (cw + GAP);
         int cy = y + i / cols * (CARD_H + GAP) - this.scroll;
         if (cy + CARD_H <= y || cy >= y + h) {
            continue;
         }
         Entry e = this.entries.get(i);
         boolean hover = inside && mx >= cx && mx < cx + cw && my >= cy && my < cy + CARD_H;
         if (hover && !e.party().leader().equals(this.focus)) {
            this.focus = e.party().leader();
            this.focusSince = System.currentTimeMillis();
         }
         // Only the visible part of a half-scrolled card is clickable.
         int t = Math.max(cy, y);
         this.hits.add(new Hit(cx, t, cw, Math.min(cy + CARD_H, y + h) - t, () -> {
            PartyQueue.clicked(e.party());
            press(s, e.slot());
         }));
         this.card(g, f, e, cx, cy, cw, hover);
      }
      g.disableScissor();
      if (this.maxScroll > 0) {
         int bar = Math.max(12, h * h / (h + this.maxScroll));
         g.fill(x + w + 2, y + (h - bar) * this.scroll / this.maxScroll, x + w + 4, y + (h - bar) * this.scroll / this.maxScroll + bar, 0x60FFFFFF);
      }
   }

   private void card(GuiGraphicsExtractor g, Font f, Entry e, int x, int y, int w, boolean hover) {
      FinderParty p = e.party();
      boolean open = p.joinable(cata());
      boolean good = open && p.needs(mine());
      boolean bad = PartyBlacklist.INSTANCE.isEnabled() && p.members().stream().anyMatch(m -> PartyBlacklist.listed(m.name()));
      int r = Theme.radius();
      Draw.roundFill(g, x, y, w, CARD_H, r, hover ? Theme.accent(0.3F) : bad ? 0x40FF4040 : 0x20FFFFFF);
      Draw.roundOutline(g, x, y, w, CARD_H, r, bad ? 0xFFFF5555 : good ? GOOD : hover ? Theme.accent() : 0x24FFFFFF);
      g.item(e.head(), x + 5, y + 5);
      int tx = x + 26;
      String floor = FinderParty.floorName(p.floor(), p.master());
      String req = p.cataReq() > 0 ? "Cata " + p.cataReq() : "";
      int rightW = Fonts.width(f, req);
      Fonts.text(g, f, floor, tx, y + 5, p.master() ? 0xFFFF6B6B : 0xFF74C0FC, true);
      int nx = tx + Fonts.width(f, floor) + 5;
      Fonts.text(g, f, cut(f, p.leader(), x + w - 8 - rightW - nx), nx, y + 5, open ? 0xFFFFFFFF : 0xFF9A9AA6, true);
      Fonts.text(g, f, req, x + w - 5 - rightW, y + 5, open ? 0xFF9A9AA6 : 0xFFFF6B6B, false);
      // Classes: level in the class colour when taken, a dim letter when free.
      int px = tx;
      for (String clazz : PartyFinderHelper.CLASSES) {
         String t = "§8" + clazz.charAt(0);
         for (Member m : p.members()) {
            if (m.clazz().equals(clazz)) {
               t = PartyQueueDisplay.code(clazz) + clazz.charAt(0) + m.level();
               break;
            }
         }
         Fonts.text(g, f, t, px, y + 16, 0xFFFFFFFF, true);
         px += Fonts.width(f, t) + 5;
      }
      String note = p.note().isEmpty() ? "§8No note" : "§7" + p.note();
      Fonts.text(g, f, cut(f, note, w - 12), x + 6, y + 29, 0xFFFFFFFF, false);
      if (!open) {
         Draw.roundFill(g, x, y, w, CARD_H, r, 0x60000000);
      }
   }

   private void details(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h) {
      Entry e = this.focused();
      if (e == null) {
         Fonts.text(g, f, "Hover a party", x, y, 0xFF9A9AA6, false);
         return;
      }
      FinderParty p = e.party();
      int end = y + h;
      g.enableScissor(x - 2, y - 2, x + w + 4, end);
      Fonts.text(g, f, cut(f, p.leader(), w), x, y, 0xFFFFFFFF, true);
      y += 11;
      String req = "§7Class §f" + (p.classReq() > 0 ? p.classReq() : "any") + " §8| §7Cata §f" + (p.cataReq() > 0 ? p.cataReq() : "any");
      Fonts.text(g, f, "§c" + FinderParty.floorName(p.floor(), p.master()) + " §7" + p.members().size() + "/5 §8| " + req, x, y, 0xFFFFFFFF, false);
      y += 13;
      for (String line : wrap(f, p.note(), w)) {
         Fonts.text(g, f, "§e" + line, x, y, 0xFFFFFFFF, false);
         y += 10;
      }
      y += 4;
      // A lookup per member costs API requests, so only start once the mouse has settled on a party.
      boolean stats = Config.get().stats && HypixelStats.hasKey() && System.currentTimeMillis() - this.focusSince > 350L;
      for (Member m : p.members()) {
         boolean listed = PartyBlacklist.INSTANCE.isEnabled() && PartyBlacklist.listed(m.name());
         Fonts.text(g, f, m.name(), x, y, listed ? 0xFFFF5555 : 0xFFFFFFFF, true);
         String c = m.clazz() + " " + m.level();
         Fonts.text(g, f, c, x + w - Fonts.width(f, c), y, Dungeon.classColor(m.clazz()), false);
         y += 10;
         if (stats) {
            for (String line : memberStats(HypixelStats.peek(m.name()), p)) {
               Fonts.text(g, f, line, x + 4, y, 0xFFFFFFFF, false);
               y += 10;
            }
         }
         y += 2;
      }
      g.disableScissor();
   }

   private static List<String> memberStats(HypixelStats.Result r, FinderParty p) {
      if (r == null) {
         return List.of();
      }
      if (r.stats() == null) {
         return List.of(r.loading() ? "§8Loading..." : "§8" + r.error());
      }
      PlayerStats s = r.stats();
      return List.of("§7Cata §e" + (int)s.cata() + " §7MP §d" + (s.magicalPower() < 0 ? "?" : s.magicalPower()) + " §7S+ §a" + PlayerStats.time(s.sPlusOn(p.floor(), p.master())),
         String.format(java.util.Locale.ROOT, "§7Secrets §b%,d §8(%.1f/run)", s.secrets(), s.secretsPerRun()));
   }

   /** The menu's own buttons (pages, refresh, search settings...), as icons. */
   private void toolbar(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Font f, int x, int y, int mx, int my) {
      Slot over = null;
      for (Slot slot : this.buttons) {
         Hit hit = new Hit(x, y, 20, 20, () -> press(s, slot.index));
         this.hits.add(hit);
         boolean hover = hit.at(mx, my);
         Draw.roundFill(g, x, y, 20, 20, Math.min(6, Theme.radius()), hover ? Theme.accent(0.4F) : 0x20FFFFFF);
         g.item(slot.getItem(), x + 2, y + 2);
         if (hover) {
            over = slot;
         }
         x += 24;
      }
      if (over != null) {
         this.tooltip(s, g, f, over.getItem(), mx, my);
      }
   }

   private void tooltip(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Font f, ItemStack st, int mx, int my) {
      List<String> lines = new ArrayList<>();
      lines.add(ItemData.formatted(st.getHoverName()));
      lines.addAll(ItemData.lore(st));
      int w = 0;
      for (String l : lines) {
         w = Math.max(w, Fonts.width(f, l));
      }
      int h = lines.size() * 10 + 8;
      int x = clamp(mx + 8, s.width - w - 14);
      int y = clamp(my - h - 4, s.height - h);
      g.nextStratum();
      Draw.roundFill(g, x, y, w + 12, h, Math.min(6, Theme.radius()), 0xF0101014);
      Draw.roundOutline(g, x, y, w + 12, h, Math.min(6, Theme.radius()), 0x40FFFFFF);
      for (int i = 0; i < lines.size(); i++) {
         Fonts.text(g, f, lines.get(i), x + 6, y + 5 + i * 10, 0xFFFFFFFF, true);
      }
   }

   private static String cut(Font f, String text, int max) {
      if (Fonts.width(f, text) <= max) {
         return text;
      }
      String t = text;
      while (t.length() > 1 && Fonts.width(f, t + "…") > max) {
         t = t.substring(0, t.length() - 1);
      }
      return t + "…";
   }

   private static List<String> wrap(Font f, String text, int max) {
      List<String> out = new ArrayList<>();
      String line = "";
      for (String word : text.split(" ")) {
         String next = line.isEmpty() ? word : line + " " + word;
         if (!line.isEmpty() && Fonts.width(f, next) > max) {
            out.add(line);
            next = word;
         }
         line = next;
      }
      if (!line.isEmpty()) {
         out.add(line);
      }
      return out;
   }

   // ---------------------------------------------------------------- input

   private boolean click(AbstractContainerScreen<?> s, MouseButtonEvent e) {
      if (!this.takesOver(s)) {
         return false;
      }
      if (com.vibeaddons.core.util.Keys.button(e) == 0) {
         for (Hit h : List.copyOf(this.hits)) {
            if (h.at(e.x(), e.y())) {
               Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
               h.run().run();
               break;
            }
         }
      }
      return true; // never let a click fall through to the hidden menu
   }

   private static void press(AbstractContainerScreen<?> s, int slot) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.gameMode != null && mc.player != null) {
         mc.gameMode.handleContainerInput(s.getMenu().containerId, slot, 0, ContainerInput.PICKUP, mc.player);
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean onlyMine;
      public boolean onlyJoinable;
      public boolean bestFirst = true;
      public boolean stats = true;

      static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("partyfinderoverlay", Config.class, Config::new);
         }
         return instance;
      }

      void save() {
         JsonConfig.save("partyfinderoverlay", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Party Finder Overlay", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         PartyFinderHelper.Config you = PartyFinderHelper.c();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("You (shared with Party Finder Helper)"));
         this.rows.add(new Toggle(SelfLevels.label(), () -> you.autoClass, v -> {
            SelfLevels.setAuto(v);
            this.rebuild();
         }));
         if (!you.autoClass) {
            this.rows.add(new Dropdown("Your class", PartyFinderHelper.CLASSES, () -> you.myClass, v -> you.myClass = v));
            this.rows.add(new Slider("Your Catacombs level (0 = ignore)", 0, 60, 1, () -> you.catacombsLevel, v -> you.catacombsLevel = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         }
         this.rows.add(new Header("Parties"));
         this.rows.add(new Toggle("Parties that need you first", () -> c.bestFirst, v -> c.bestFirst = v));
         this.rows.add(new Toggle("Only parties that need your class", () -> c.onlyMine, v -> c.onlyMine = v));
         this.rows.add(new Toggle("Only parties you can join", () -> c.onlyJoinable, v -> c.onlyJoinable = v));
         this.rows.add(new Toggle("Member stats (needs a Hypixel API key)", () -> c.stats, v -> c.stats = v));
         this.rows.add(new Action("Hypixel API key: " + HypixelStats.keyState() + " (click to paste)", PartyJoinProfile::pasteKey));
      }

      @Override
      protected void save() {
         Config.get().save();
         PartyFinderHelper.c().save();
      }
   }
}
