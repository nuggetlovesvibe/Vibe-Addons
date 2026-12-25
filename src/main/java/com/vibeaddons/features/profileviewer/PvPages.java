package com.vibeaddons.features.profileviewer;

import static com.vibeaddons.features.profileviewer.PvUi.AQUA;
import static com.vibeaddons.features.profileviewer.PvUi.DIM;
import static com.vibeaddons.features.profileviewer.PvUi.FAINT;
import static com.vibeaddons.features.profileviewer.PvUi.GAP;
import static com.vibeaddons.features.profileviewer.PvUi.GOLD;
import static com.vibeaddons.features.profileviewer.PvUi.GREEN;
import static com.vibeaddons.features.profileviewer.PvUi.PINK;
import static com.vibeaddons.features.profileviewer.PvUi.RED;
import static com.vibeaddons.features.profileviewer.PvUi.TILE;
import static com.vibeaddons.features.profileviewer.PvUi.WHITE;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.features.itemlist.ItemRepo;
import com.vibeaddons.features.profileviewer.PvUi.Row;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The Profile Viewer's pages. Each draws into x, y, w (h is the visible height) and returns its full height. */
final class PvPages {
   enum Page {
      OVERVIEW("Overview", Items.NETHER_STAR), ITEMS("Items", Items.CHEST), DUNGEONS("Dungeons", Items.TOTEM_OF_UNDYING),
      SLAYER("Slayer", Items.ROTTEN_FLESH), SKILLS("Skills", Items.DIAMOND_SWORD), PETS("Pets", Items.BONE), NETWORTH("Networth", Items.GOLD_INGOT),
      MINING("Mining", Items.DIAMOND_PICKAXE), FARMING("Farming", Items.GOLDEN_HOE), FISHING("Fishing", Items.FISHING_ROD),
      COLLECTIONS("Collections", Items.PAINTING), CRIMSON("Crimson Isle", Items.BLAZE_POWDER), BESTIARY("Bestiary", Items.ZOMBIE_HEAD),
      MUSEUM("Museum", Items.GOLDEN_HELMET), CHOCOLATE("Chocolate", Items.COOKIE), RIFT("Rift", Items.ENDER_EYE);

      final String title;
      final Item icon;

      Page(String title, Item icon) {
         this.title = title;
         this.icon = icon;
      }

      /** What the search box on the page looks for, or null if it has none. */
      String search() {
         return this == ITEMS ? "Find an item..." : this == BESTIARY ? "Find a mob..." : null;
      }
   }

   private record Skill(String id, String name, Item icon) {
      boolean counts() {
         return !this.id.equals("runecrafting") && !this.id.equals("social");
      }
   }

   private static final List<Skill> SKILLS = List.of(new Skill("farming", "Farming", Items.GOLDEN_HOE), new Skill("mining", "Mining", Items.STONE_PICKAXE),
      new Skill("combat", "Combat", Items.STONE_SWORD), new Skill("foraging", "Foraging", Items.JUNGLE_SAPLING), new Skill("fishing", "Fishing", Items.FISHING_ROD),
      new Skill("enchanting", "Enchanting", Items.ENCHANTING_TABLE), new Skill("alchemy", "Alchemy", Items.BREWING_STAND), new Skill("taming", "Taming", Items.BONE),
      new Skill("carpentry", "Carpentry", Items.CRAFTING_TABLE), new Skill("hunting", "Hunting", Items.LEAD), new Skill("runecrafting", "Runecrafting", Items.MAGMA_CREAM),
      new Skill("social", "Social", Items.EMERALD));

   private record Slayer(String id, String name, String boss, Item icon, int color) {
   }

   private static final List<Slayer> SLAYERS = List.of(new Slayer("zombie", "Zombie", "Revenant Horror", Items.ROTTEN_FLESH, 0xFF6BE38A),
      new Slayer("spider", "Spider", "Tarantula Broodfather", Items.SPIDER_EYE, 0xFFFF7272), new Slayer("wolf", "Wolf", "Sven Packmaster", Items.MUTTON, 0xFFE8E8F0),
      new Slayer("enderman", "Enderman", "Voidgloom Seraph", Items.ENDER_PEARL, 0xFFC58BFF), new Slayer("blaze", "Blaze", "Inferno Demonlord", Items.BLAZE_POWDER, 0xFFFFC94D),
      new Slayer("vampire", "Vampire", "Riftstalker Bloodfiend", Items.REDSTONE, 0xFFFF5C7A));

   private static final String[] CLASSES = {"healer", "mage", "berserk", "archer", "tank"};
   private static final Item[] CLASS_ICONS = {Items.POTION, Items.BLAZE_ROD, Items.IRON_SWORD, Items.BOW, Items.LEATHER_CHESTPLATE};
   private static final int[] SPLIT = {0xFF9D7BFF, 0xFF6FE3FF, 0xFFFFC94D, 0xFF6BE38A, 0xFFFF8DF0, 0xFFFF9A5C, 0xFF7C93FF, 0xFFFF7272, 0xFF5CE0C2, 0xFFD9D26A, 0xFFB0A8C0, 0xFF8A7A66};

   private final PvUi ui;
   /** Goes back to the top of the page. */
   private final Runnable toTop;
   private final PvModel model = new PvModel();
   /** Set by the screen before drawing. */
   String query = "";
   private PvData data;
   private PvProfile p;
   private int storage;
   private int storagePage;
   private String island;

   PvPages(PvUi ui, Runnable toTop) {
      this.ui = ui;
      this.toTop = toTop;
   }

   /** Forgets the open island and storage page (another player, profile or page). */
   void reset() {
      this.storagePage = 0;
      this.island = null;
   }

   /** Left and right arrow keys: the next storage tab. */
   void side(Page page, int by) {
      if (page == Page.ITEMS) {
         this.storage = Math.floorMod(this.storage + by, STORAGE.length);
         this.storagePage = 0;
         this.toTop.run();
      }
   }

   int draw(Page page, PvData data, PvProfile p, int x, int y, int w, int h) {
      this.data = data;
      this.p = p;
      return switch (page) {
         case OVERVIEW -> this.overview(x, y, w, h);
         case ITEMS -> this.items(x, y, w, h);
         case DUNGEONS -> this.dungeons(x, y, w, h);
         case SLAYER -> this.slayer(x, y, w, h);
         case SKILLS -> this.skills(x, y, w, h);
         case PETS -> this.pets(x, y, w);
         case NETWORTH -> this.networth(x, y, w, h);
         case MINING -> this.mining(x, y, w);
         case FARMING -> this.farming(x, y, w);
         case FISHING -> this.fishing(x, y, w);
         case COLLECTIONS -> this.collections(x, y, w);
         case CRIMSON -> this.crimson(x, y, w);
         case BESTIARY -> this.bestiary(x, y, w);
         case MUSEUM -> this.museum(x, y, w);
         case CHOCOLATE -> this.chocolate(x, y, w);
         case RIFT -> this.rift(x, y, w);
      };
   }

   // ----- numbers -----
   static String nice(String id) {
      StringBuilder b = new StringBuilder();
      for (String w : id.toLowerCase(Locale.ROOT).split("[_ ]")) {
         if (!w.isEmpty()) {
            b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
         }
      }
      return b.toString();
   }

   private static String full(double v) {
      return String.format(Locale.ROOT, "%,.0f", v);
   }

   private static String dec(double v) {
      return String.format(Locale.ROOT, "%.2f", v);
   }

   private static String fmt(double v) {
      return PvLevels.fmt(v);
   }

   private double xp(Skill s) {
      return this.p.num("player_data.experience.SKILL_" + s.id.toUpperCase(Locale.ROOT));
   }

   private double level(Skill s) {
      return PvLevels.level(this.xp(s), PvLevels.skillTable(s.id), PvLevels.skillCap(s.id), 0);
   }

   private double skillAverage() {
      return SKILLS.stream().filter(Skill::counts).mapToDouble(s -> Math.floor(this.level(s))).average().orElse(0);
   }

   private double cata() {
      return PvLevels.dungeonLevel(this.p.num("dungeons.dungeon_types.catacombs.experience"));
   }

   private double classLevel(String c) {
      return PvLevels.level(this.p.num("dungeons.player_classes." + c + ".experience"), PvLevels.DUNGEON, 50, 0);
   }

   private int runs(int floor, boolean master) {
      return (int) this.p.num("dungeons.dungeon_types." + (master ? "master_catacombs" : "catacombs") + ".tier_completions." + floor);
   }

   private int allRuns() {
      int n = 0;
      for (int f = 0; f <= 7; f++) {
         n += this.runs(f, false) + this.runs(f, true);
      }
      return n;
   }

   private String selectedClass() {
      String c = this.p.str("dungeons.selected_dungeon_class", null);
      return c == null ? null : nice(c);
   }

   private String power() {
      String s = this.p.str("accessory_bag_storage.selected_power", null);
      return s == null ? "No power stone" : nice(s);
   }

   private static int levelColor(int lvl) {
      int[] c = {0xFFAAAAAA, 0xFFFFFFFF, 0xFFFFFF55, 0xFF55FF55, 0xFF00AA00, 0xFF55FFFF, 0xFF00AAAA, 0xFF5555FF, 0xFFFF55FF, 0xFFAA00AA, 0xFFFFAA00, 0xFFFF5555, 0xFFAA0000};
      return c[Math.max(0, Math.min(c.length - 1, lvl / 40))];
   }

   private double slayerXp() {
      return SLAYERS.stream().mapToDouble(s -> this.p.num("slayer.slayer_bosses." + s.id + ".xp")).sum();
   }

   /** Progress into the next slayer level, 1 when maxed. */
   private static double slayerPart(String id, double xp) {
      long[] t = PvLevels.slayerTable(id);
      int l = PvLevels.slayerLevel(id, xp);
      if (l >= t.length) {
         return 1;
      }
      long from = l == 0 ? 0 : t[l - 1];
      return (xp - from) / (t[l] - from);
   }

   private static double part(double level, double cap) {
      return level >= cap ? 1 : level - Math.floor(level);
   }

   private int message(String s, int x, int y, int w) {
      this.ui.panel(x, y, w, 40);
      this.ui.text(s, x + 10, y + 16, DIM, w - 20);
      return 40;
   }

   // ----- overview -----
   private int overview(int x, int y, int w, int h) {
      int hero = Math.max(96, Math.min(150, w / 4));
      int rx = x + hero + GAP, rw = w - hero - GAP;
      boolean split = h >= 250;
      int total = Math.max(h, 230);
      int body = total - TILE - GAP - (split ? 40 + GAP : 0);

      // Number tiles
      double lvl = this.p.num("leveling.experience") / 100, cata = this.cata();
      PvNetworth nw = this.p.networth();
      int tw = (rw - 4 * GAP) / 5;
      long maxed = SKILLS.stream().filter(s -> s.counts() && this.level(s) >= PvLevels.skillCap(s.id)).count();
      this.ui.tile("SkyBlock level", String.valueOf((int) lvl), levelColor((int) lvl), lvl - Math.floor(lvl), null, rx, y, tw);
      this.ui.tile("Networth", nw == null ? "..." : fmt(nw.total), GOLD, -1, "Coins " + fmt(this.p.coins()), rx + tw + GAP, y, tw);
      this.ui.tile("Skill average", String.format(Locale.ROOT, "%.1f", this.skillAverage()), GREEN, -1, maxed + " maxed", rx + 2 * (tw + GAP), y, tw);
      this.ui.tile("Catacombs", String.format(Locale.ROOT, "%.1f", cata), RED, cata - Math.floor(cata), null, rx + 3 * (tw + GAP), y, tw);
      this.ui.tile("Magical power", full(this.p.num("accessory_bag_storage.highest_magical_power")), AQUA, -1, this.power(), rx + 4 * (tw + GAP), y, tw);

      this.hero(x, y, hero, total);

      // Skills and slayer
      int by = y + TILE + GAP, lw = (rw - GAP) * 57 / 100, dw = rw - GAP - lw;
      int pitch = Math.min(32, (body - 48) / 9);
      this.ui.panel(rx, by, lw, body);
      this.ui.text("Skills", rx + 8, by + 6, DIM);
      int col = (lw - 24) / 2, ry = by + 20;
      for (int i = 0; i < SKILLS.size(); i++) {
         Skill s = SKILLS.get(i);
         double l = this.level(s);
         int cap = PvLevels.skillCap(s.id), sx = rx + 8 + i % 2 * (col + 8), sy = ry + i / 2 * pitch;
         this.level(s.icon, s.name, (int) l, part(l, cap), sx, sy, col);
         this.ui.tip(sx, sy, col, pitch, "§f" + s.name + " " + (int) l + "§8/" + cap, "§7Total XP: §f" + full(this.xp(s)));
      }
      ry += 6 * pitch + 6;
      this.ui.text("Slayer", rx + 8, ry, DIM);
      ry += 14;
      for (int i = 0; i < SLAYERS.size(); i++) {
         Slayer s = SLAYERS.get(i);
         double xp = this.p.num("slayer.slayer_bosses." + s.id + ".xp");
         int sx = rx + 8 + i % 2 * (col + 8), sy = ry + i / 2 * pitch;
         this.level(s.icon, s.name, PvLevels.slayerLevel(s.id, xp), slayerPart(s.id, xp), sx, sy, col);
         this.ui.tip(sx, sy, col, pitch, "§f" + s.boss, "§7XP: §f" + full(xp));
      }

      // Dungeons, gear and pet
      int dx = rx + lw + GAP, iw = dw - 16;
      this.ui.panel(dx, by, dw, body);
      this.ui.text("Dungeons", dx + 8, by + 6, DIM);
      String cls = this.selectedClass();
      double secrets = this.p.num("dungeons.secrets");
      long pbM7 = (long) this.p.num("dungeons.dungeon_types.master_catacombs.fastest_time_s_plus.7");
      long pbF7 = (long) this.p.num("dungeons.dungeon_types.catacombs.fastest_time_s_plus.7");
      String[] names = {cls == null ? "Class" : cls, "Secrets", pbM7 > 0 || pbF7 <= 0 ? "M7 PB" : "F7 PB"};
      String[] vals = {cls == null ? "-" : String.valueOf((int) this.classLevel(cls.toLowerCase(Locale.ROOT))), fmt(secrets), PvLevels.time(pbM7 > 0 ? pbM7 : pbF7)};
      int[] cols = {WHITE, WHITE, AQUA};
      for (int i = 0; i < 3; i++) {
         int cx = dx + 8 + i * iw / 3;
         this.ui.text(names[i], cx, by + 20, FAINT, iw / 3 - 4);
         this.ui.big(vals[i], cx, by + 31, 1.2F, cols[i], iw / 3 - 4);
      }
      int gy = by + 48;
      int slot = Math.max(16, Math.min(26, Math.min((iw + 2) / 5 - 2, (body - 48 - 60) / 2)));
      this.ui.text("Best gear", dx + 8, gy, DIM);
      List<ItemStack> best = this.bestGear();
      if (best.isEmpty() && this.p.items("inventory.inv_contents.data").isEmpty()) {
         this.ui.text("Inventory API is off", dx + 8, gy + 14, FAINT, iw);
      }
      this.ui.grid(this.p, best, 5, dx + 8, gy + 12, slot);
      this.ui.grid(this.p, this.p.items("inventory.equipment_contents.data"), 5, dx + 8, gy + 14 + slot, slot);
      int py = gy + 12 + 2 * (slot + 2) + 4;
      if (!this.p.pets().isEmpty() && py + 30 <= by + body) {
         JsonObject pet = this.p.pets().get(0);
         if (PvProfile.active(pet)) {
            this.pet(pet, dx + 6, py + 4, dw - 12, true);
            py += 42;
         }
      }
      // More numbers when the window is tall enough
      int runs = this.allRuns();
      Row[] more = {new Row("Class average", dec(this.classAverage()), GOLD), new Row("Dungeon runs", full(runs)), new Row("Secrets per run", dec(runs == 0 ? 0 : secrets / runs), GREEN),
         new Row("Slayer XP", fmt(this.slayerXp()), PINK), new Row("Purse", fmt(this.p.num("currencies.coin_purse")), GOLD), new Row("Pets", String.valueOf(this.p.pets().size()))};
      int free = by + body - 8 - py - 8, gap = Math.min(20, Math.max(14, free / more.length));
      for (int i = 0; i < more.length && (i + 1) * gap <= free; i++) {
         this.ui.row(more[i].label(), more[i].value(), more[i].color(), dx + 8, py + 8 + i * gap, iw);
      }
      if (split) {
         this.split(nw, rx, by + body + GAP, rw);
      }
      return total;
   }

   /** "icon Name ====== 60" */
   private void level(Item icon, String name, int lvl, double part, int x, int y, int w) {
      this.ui.icon(icon, x, y - 2, 12);
      int nameW = Math.min(62, w * 45 / 100);
      this.ui.text(name, x + 16, y, DIM, nameW - 2);
      this.ui.bar(x + 16 + nameW, y + 3, w - nameW - 34, part);
      this.ui.right(String.valueOf(lvl), x + w, y, part >= 1 ? GOLD : WHITE);
   }

   private void hero(int x, int y, int w, int h) {
      this.ui.g.pose().pushMatrix();
      this.ui.g.pose().translate(x, y);
      com.vibeaddons.core.ui.Draw.roundGradient(this.ui.g, 0, 0, w, h, Math.min(8, Theme.radius()), Theme.accent(0.26F), Theme.accent(0.04F));
      this.ui.g.pose().popMatrix();
      String name = this.data.name();
      float k = Math.min(1.5F, (w - 12) / (float) Math.max(1, this.ui.width(name)));
      this.ui.scaled(name, x + (w - this.ui.width(name) * k) / 2, y + 9, k, WHITE);
      String cls = this.selectedClass();
      String sub = (cls == null ? "" : cls + ", ") + (this.p.members <= 1 ? "solo" : this.p.members + " in co-op");
      this.ui.center(sub, x + w / 2, y + 24, DIM);
      int slot = Math.min(24, (w - 16) / 4 - 2);
      List<ItemStack> armor = this.p.armor("inventory.inv_armor.data");
      this.model.draw(this.ui, this.data, armor, x + 6, y + 36, w - 12, h - 36 - slot - 14);
      int sx = x + (w - 4 * (slot + 2) + 2) / 2;
      for (int i = 0; i < 4; i++) {
         this.ui.slot(this.p, i < armor.size() ? armor.get(i) : ItemStack.EMPTY, sx + i * (slot + 2), y + h - slot - 7, slot);
      }
   }

   private List<ItemStack> bestGear() {
      List<ItemStack> out = new ArrayList<>(this.p.items("inventory.inv_contents.data"));
      out.removeIf(s -> s.isEmpty() || this.p.value(s) <= 0);
      out.sort((a, b) -> Double.compare(this.p.value(b), this.p.value(a)));
      return out.size() > 5 ? out.subList(0, 5) : out;
   }

   private static List<Map.Entry<String, Double>> sorted(PvNetworth n) {
      List<Map.Entry<String, Double>> l = new ArrayList<>(n.categories.entrySet());
      l.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
      return l;
   }

   /** One bar split by where the networth is, with as many labels as fit. */
   private void split(PvNetworth nw, int x, int y, int w) {
      this.ui.card("Networth split", nw == null ? "Working it out..." : full(nw.total), GOLD, x, y, w, 40);
      if (nw == null || nw.total <= 0) {
         return;
      }
      List<Map.Entry<String, Double>> cats = sorted(nw);
      int bx = x + 8, lx = x + 8;
      for (int i = 0; i < cats.size(); i++) {
         int color = SPLIT[i % SPLIT.length];
         double v = cats.get(i).getValue();
         int bw = (int) Math.round((w - 16) * v / nw.total * this.ui.grow);
         if (bw > 1) {
            this.ui.fill(bx, y + 18, bw - 1, 6, 2, color);
            this.ui.tip(bx, y + 16, bw, 10, "§f" + cats.get(i).getKey() + ": §6" + full(v));
            bx += bw;
         }
         String amount = fmt(v);
         int need = 7 + this.ui.width(cats.get(i).getKey()) + 4 + this.ui.width(amount);
         if (lx + need <= x + w - 8) {
            this.ui.fill(lx, y + 30, 4, 4, 2, color);
            this.ui.text(cats.get(i).getKey(), lx + 7, y + 28, DIM);
            this.ui.right(amount, lx + need, y + 28, WHITE);
            lx += need + 10;
         }
      }
   }

   // ----- networth -----
   private int networth(int x, int y, int w, int h) {
      PvNetworth nw = this.p.networth();
      this.split(nw, x, y, w);
      if (nw == null) {
         return 40;
      }
      int cy = y + 40 + GAP, lw = Math.max(130, w * 32 / 100), rx = x + lw + GAP, rw = w - lw - GAP;
      List<Map.Entry<String, Double>> cats = sorted(nw);
      int lh = 22 + cats.size() * 18;
      this.ui.card("Where it is", x, cy, lw, lh);
      for (int i = 0; i < cats.size(); i++) {
         int ry = cy + 20 + i * 18;
         double v = cats.get(i).getValue();
         this.ui.row(cats.get(i).getKey(), fmt(v), WHITE, x + 8, ry, lw - 16);
         this.ui.bar(x + 8, ry + 10, lw - 16, v / cats.get(0).getValue(), SPLIT[i % SPLIT.length]);
      }
      return Math.max(lh, this.valued("Most valuable items", nw.top, rx, cy, rw, nw.top.size())) + 40 + GAP;
   }

   /** List of items with where they are and what they're worth. */
   private int valued(String title, List<PvNetworth.Valued> top, int x, int y, int w, int max) {
      int n = Math.min(max, top.size()), h = 24 + Math.max(1, n) * 24;
      this.ui.card(title, x, y, w, h);
      if (n == 0) {
         this.ui.text("Nothing with a known price", x + 8, y + 22, FAINT, w - 16);
      }
      for (int i = 0; i < n; i++) {
         PvNetworth.Valued v = top.get(i);
         this.itemRow(v.stack(), v.where(), v.value(), x + 8, y + 20 + i * 24, w - 16);
      }
      return h;
   }

   private void itemRow(ItemStack s, String where, double value, int x, int y, int w) {
      this.ui.slot(this.p, s, x, y, 20);
      this.ui.hover(this.p, s, x, y, w, 22);
      String v = value > 0 ? fmt(value) : "";
      int vw = this.ui.width(v), rgb = this.p.rarity(s);
      String name = com.vibeaddons.core.util.Skyblock.strip(s.getHoverName().getString()) + (s.getCount() > 1 ? " x" + s.getCount() : "");
      this.ui.text(name, x + 26, y + 2, rgb < 0 ? WHITE : 0xFF000000 | rgb, w - 32 - vw);
      this.ui.text(where, x + 26, y + 12, FAINT, w - 32 - vw);
      this.ui.right(v, x + w, y + 7, GOLD);
   }

   // ----- items -----
   private static final String[] STORAGE = {"Inventory", "Ender Chest", "Backpacks", "Wardrobe", "Accessories", "Vault", "Bags", "Sacks"};

   private int items(int x, int y, int w, int h) {
      int px = x, py = y;
      for (int i = 0; i < STORAGE.length; i++) {
         int idx = i, pw = this.ui.width(STORAGE[i]) + 14;
         if (px + pw > x + w) {
            px = x;
            py += 20;
         }
         px += this.ui.pill(STORAGE[i], i == this.storage && this.query.isEmpty(), px, py, 16, () -> {
            this.storage = idx;
            this.storagePage = 0;
            this.toTop.run();
         }) + 4;
      }
      int top = py + 16 + GAP, room = h - (top - y);
      if (!this.query.isEmpty()) {
         List<PvProfile.Found> found = this.p.find(this.query);
         List<PvNetworth.Valued> l = found.stream().map(f -> new PvNetworth.Valued(f.stack(), this.p.value(f.stack()), f.where())).toList();
         return top - y + this.valued("Found " + found.size() + (found.size() == 1 ? " item" : " items"), l, x, top, w, 200);
      }
      if (this.storage == 7) {
         return top - y + this.sacks(x, top, w);
      }
      // The grid, with the worth of what's shown beside it when there is room.
      boolean side = w >= 420;
      int gw = side ? w * 62 / 100 : w;
      int gh = switch (this.storage) {
         case 0 -> this.inventory(x, top, gw, room, "inventory.", "Inventory");
         case 4 -> this.accessories(x, top, gw);
         default -> this.storage(x, top, gw, room);
      };
      if (side) {
         PvNetworth nw = this.p.networth();
         List<PvNetworth.Valued> l = this.p.valued(this.storage == 0 ? java.util.Set.of("Inventory", "Armor", "Equipment") : java.util.Set.of(STORAGE[this.storage]),
            this.storage == 6 ? this.boxName() : null);
         if (nw == null) {
            this.ui.card("Working out values...", x + gw + GAP, top, w - gw - GAP, 40);
         } else {
            gh = Math.max(gh, this.valued("Most valuable", l, x + gw + GAP, top, w - gw - GAP, Math.max(4, (Math.max(gh, room) - 24) / 24)));
         }
      }
      return top - y + gh;
   }

   private String boxName() {
      List<PvProfile.Box> bags = this.p.boxes("Bags");
      return bags.get(Math.min(this.storagePage, bags.size() - 1)).where();
   }

   private int cell(int w, int cols, int room, int rows) {
      return Math.max(15, Math.min(34, Math.min((w - 16) / cols - 2, room / Math.max(1, rows) - 2)));
   }

   private String worth(List<ItemStack> l) {
      double v = l.stream().mapToDouble(this.p::value).sum();
      return v > 0 ? fmt(v) : null;
   }

   /** Worn armor and equipment beside the 36 inventory slots. */
   private int inventory(int x, int y, int w, int room, String root, String title) {
      List<ItemStack> inv = this.p.inventory(root + "inv_contents.data");
      List<ItemStack> armor = this.p.armor(root + "inv_armor.data"), equip = this.p.items(root + "equipment_contents.data");
      if (inv.isEmpty() && armor.isEmpty()) {
         return this.message("Empty, or this player's inventory API is off", x, y, w);
      }
      int s = this.cell(w - 8, 11, room - 30, 4), h = 24 + 4 * (s + 2) + 6;
      this.ui.card(title, this.worth(inv), GOLD, x, y, w, h);
      int cx = x + Math.max(8, (w - 11 * (s + 2) - 8) / 2), cy = y + 20;
      for (int i = 0; i < 4; i++) {
         this.ui.slot(this.p, i < armor.size() ? armor.get(i) : ItemStack.EMPTY, cx, cy + i * (s + 2), s);
         this.ui.slot(this.p, i < equip.size() ? equip.get(i) : ItemStack.EMPTY, cx + s + 2, cy + i * (s + 2), s);
      }
      int gx = cx + 2 * (s + 2) + 8;
      for (int i = 0; i < inv.size(); i++) {
         this.ui.slot(this.p, inv.get(i), gx + i % 9 * (s + 2), cy + i / 9 * (s + 2) + (i >= 27 ? 4 : 0), s);
      }
      return h;
   }

   private int accessories(int x, int y, int w) {
      List<ItemStack> all = this.p.items("inventory.bag_contents.talisman_bag.data");
      List<ItemStack> acc = all.stream().filter(s -> !s.isEmpty()).toList();
      StringBuilder tuning = new StringBuilder();
      for (Map.Entry<String, JsonElement> t : this.p.obj("accessory_bag_storage.tuning.slot_0").entrySet()) {
         if (t.getValue() instanceof JsonPrimitive v && v.isNumber() && v.getAsInt() > 0) {
            tuning.append(tuning.isEmpty() ? "" : ", ").append(v.getAsInt()).append(' ').append(nice(t.getKey()));
         }
      }
      int h1 = this.ui.rows("Magical power", x, y, w, 0, List.of(
         new Row("Highest magical power", full(this.p.num("accessory_bag_storage.highest_magical_power")), AQUA),
         new Row("Power stone", this.power()), new Row("Tuning", tuning.isEmpty() ? "None" : tuning.toString())));
      if (acc.isEmpty()) {
         return h1 + GAP + this.message("No accessories, or this player's inventory API is off", x, y + h1 + GAP, w);
      }
      int s = this.cell(w, 9, 999, 1), cols = 9, h = 26 + (acc.size() + cols - 1) / cols * (s + 2);
      this.ui.card(acc.size() + " accessories", this.worth(acc), GOLD, x, y + h1 + GAP, w, h);
      this.ui.grid(this.p, acc, cols, x + (w - cols * (s + 2) + 2) / 2, y + h1 + GAP + 20, s);
      return h1 + GAP + h;
   }

   /** Ender chest, backpacks, wardrobe, vault or bags: page buttons, then the open page. */
   private int storage(int x, int y, int w, int room) {
      List<String> names = new ArrayList<>();
      List<List<ItemStack>> pages = new ArrayList<>();
      for (PvProfile.Box b : this.p.boxes(STORAGE[this.storage])) {
         List<ItemStack> l = this.p.items(b.path());
         int size = b.pageSize() <= 0 ? Math.max(1, l.size()) : b.pageSize();
         for (int i = 0; i == 0 && this.storage == 6 || i < l.size(); i += size) {
            names.add(b.pageSize() <= 0 ? b.where() : b.where() + " " + (i / size + 1));
            pages.add(l.subList(Math.min(i, l.size()), Math.min(l.size(), i + size)));
         }
      }
      if (pages.isEmpty()) {
         return this.message("Empty, or this player's inventory API is off", x, y, w);
      }
      this.storagePage = Math.min(this.storagePage, pages.size() - 1);
      int px = x, py = y;
      if (pages.size() > 1) {
         for (int i = 0; i < pages.size(); i++) {
            int idx = i;
            String label = this.storage == 6 ? names.get(i) : names.get(i).substring(names.get(i).lastIndexOf(' ') + 1);
            int pw = Math.max(20, this.ui.width(label) + 12);
            if (px + pw > x + w) {
               px = x;
               py += 18;
            }
            this.ui.pill(label, i == this.storagePage, px, py, pw, 15, () -> this.storagePage = idx);
            px += pw + 3;
         }
         py += 15 + GAP;
      }
      List<ItemStack> l = pages.get(this.storagePage);
      int rows = Math.max(1, (l.size() + 8) / 9), s = this.cell(w, 9, room - (py - y) - 28, Math.min(rows, 6));
      int h = 26 + rows * (s + 2);
      this.ui.card(names.get(this.storagePage), this.worth(l), GOLD, x, py, w, h);
      this.ui.grid(this.p, l, 9, x + (w - 9 * (s + 2) + 2) / 2, py + 20, s);
      return py - y + h;
   }

   private record Sack(ItemStack stack, String name, double count, double value) {
   }

   private List<Sack> sacks;
   private PvProfile sacksOf;
   private PvNetworth sacksAt;

   private int sacks(int x, int y, int w) {
      if (this.sacksOf != this.p || this.sacksAt != this.p.networth()) {
         this.sacksOf = this.p;
         this.sacksAt = this.p.networth();
         this.sacks = new ArrayList<>();
         for (Map.Entry<String, JsonElement> e : this.p.obj("inventory.sacks_counts").entrySet()) {
            if (e.getValue() instanceof JsonPrimitive v && v.isNumber() && v.getAsDouble() > 0) {
               ItemStack icon = itemIcon(e.getKey());
               ItemRepo.Entry r = ItemRepo.get(e.getKey().replace(':', '-'));
               String name = r != null ? com.vibeaddons.core.util.Skyblock.strip(icon.getHoverName().getString()) : nice(e.getKey());
               this.sacks.add(new Sack(icon, name, v.getAsDouble(), v.getAsDouble() * PvNetworth.price(e.getKey())));
            }
         }
         this.sacks.sort((a, b) -> Double.compare(b.value, a.value));
      }
      if (this.sacks.isEmpty()) {
         return this.message("No sacks, or this player's inventory API is off", x, y, w);
      }
      double all = this.sacks.stream().mapToDouble(Sack::value).sum();
      int cols = Math.max(1, (w - 8) / 150), cw = (w - 16 - (cols - 1) * 8) / cols, h = 24 + (this.sacks.size() + cols - 1) / cols * 18;
      this.ui.card("Sacks", all > 0 ? fmt(all) : null, GOLD, x, y, w, h);
      for (int i = 0; i < this.sacks.size(); i++) {
         Sack s = this.sacks.get(i);
         int sx = x + 8 + i % cols * (cw + 8), sy = y + 20 + i / cols * 18;
         this.ui.icon(s.stack, sx, sy, 14);
         this.ui.row(s.name, fmt(s.count), WHITE, sx + 18, sy + 3, cw - 18);
         this.ui.tip(sx, sy, cw, 16, "§f" + s.name, "§7Amount: §f" + full(s.count), "§7Value: §6" + fmt(s.value));
      }
      return h;
   }

   // ----- dungeons -----
   private static final String[] FLOORS = {"Entrance", "Bonzo", "Scarf", "Professor", "Thorn", "Livid", "Sadan", "Necron"};

   private double classAverage() {
      double avg = 0;
      for (String c : CLASSES) {
         avg += this.classLevel(c) / CLASSES.length;
      }
      return avg;
   }

   private int dungeons(int x, int y, int w, int h) {
      double cata = this.cata(), secrets = this.p.num("dungeons.secrets");
      double avg = this.classAverage();
      int runs = this.allRuns(), tw = (w - 3 * GAP) / 4;
      double xp = this.p.num("dungeons.dungeon_types.catacombs.experience");
      this.ui.tile("Catacombs", dec(cata), RED, cata - Math.floor(cata), null, x, y, tw);
      this.ui.tip(x, y, tw, TILE, "§7Catacombs XP: §f" + full(xp));
      this.ui.tile("Class average", dec(avg), GOLD, -1, this.selectedClass() == null ? null : "Playing " + this.selectedClass(), x + tw + GAP, y, tw);
      this.ui.tile("Secrets", fmt(secrets), GREEN, -1, dec(runs == 0 ? 0 : secrets / runs) + " per run", x + 2 * (tw + GAP), y, tw);
      this.ui.tile("Total runs", full(runs), AQUA, -1, full(this.runs(7, true)) + " on M7", x + 3 * (tw + GAP), y, tw);
      int cy = y + TILE + GAP, lw = Math.max(110, w * 26 / 100), body = Math.max(134, h - TILE - GAP);
      this.ui.card("Classes", x, cy, lw, body);
      int pitch = Math.min(64, (body - 24) / 5);
      for (int i = 0; i < CLASSES.length; i++) {
         double l = this.classLevel(CLASSES[i]);
         int ry = cy + 21 + i * pitch;
         boolean sel = nice(CLASSES[i]).equals(this.selectedClass());
         this.ui.icon(CLASS_ICONS[i], x + 8, ry, 14);
         this.ui.text(nice(CLASSES[i]), x + 27, ry, sel ? WHITE : DIM);
         this.ui.right(String.valueOf((int) l), x + lw - 8, ry, l >= 50 ? GOLD : WHITE);
         this.ui.bar(x + 27, ry + 11, lw - 35, part(l, 50));
         this.ui.tip(x + 4, ry - 2, lw - 8, pitch, "§f" + nice(CLASSES[i]) + " " + dec(l), "§7XP: §f" + full(this.p.num("dungeons.player_classes." + CLASSES[i] + ".experience")));
      }
      int fw = (w - lw - 2 * GAP) / 2;
      this.floors(false, x + lw + GAP, cy, fw, body);
      this.floors(true, x + lw + 2 * GAP + fw, cy, fw, body);
      return TILE + GAP + body;
   }

   private void floors(boolean master, int x, int y, int w, int h) {
      String root = "dungeons.dungeon_types." + (master ? "master_catacombs." : "catacombs.");
      this.ui.card(master ? "Master mode" : "Catacombs", x, y, w, h);
      int[] c = {x + w * 50 / 100, x + w * 74 / 100, x + w - 8};
      String[] head = {"Runs", "Score", w >= 160 ? "Best S+" : "S+"};
      for (int i = 0; i < 3; i++) {
         this.ui.right(head[i], c[i], y + 20, FAINT);
      }
      int pitch = Math.min(40, (h - 38) / 8);
      for (int f = master ? 1 : 0; f <= 7; f++) {
         int ry = y + 33 + (master ? f - 1 : f) * pitch;
         int runs = this.runs(f, master);
         int color = runs == 0 ? FAINT : WHITE;
         String name = f == 0 ? "E" : (master ? "M" : "F") + f;
         this.ui.text(name, x + 8, ry, runs == 0 ? FAINT : master ? RED : GREEN);
         if (w >= 190) {
            this.ui.text(FLOORS[f], x + 24, ry, DIM, w / 2 - 56);
         }
         this.ui.right(runs == 0 ? "-" : full(runs), c[0], ry, color);
         int score = (int) this.p.num(root + "best_score." + f);
         this.ui.right(score <= 0 ? "-" : String.valueOf(score), c[1], ry, score >= 300 ? GOLD : color);
         long sp = (long) this.p.num(root + "fastest_time_s_plus." + f);
         this.ui.right(PvLevels.time(sp), c[2], ry, sp > 0 ? AQUA : FAINT);
         this.ui.tip(x + 4, ry - 2, w - 8, pitch, "§f" + name + " " + FLOORS[f],
            "§7Fastest: §f" + PvLevels.time((long) this.p.num(root + "fastest_time." + f)),
            "§7Fastest S: §f" + PvLevels.time((long) this.p.num(root + "fastest_time_s." + f)),
            "§7Fastest S+: §f" + PvLevels.time(sp),
            "§7Most mobs killed: §f" + full(this.p.num(root + "most_mobs_killed." + f)));
      }
   }

   // ----- slayer -----
   private int slayer(int x, int y, int w, int h) {
      this.ui.card("Total slayer XP", full(this.slayerXp()), PINK, x, y, w, 20);
      int cols = w >= 380 ? 3 : 2, rows = 6 / cols, cw = (w - (cols - 1) * GAP) / cols;
      int ch = Math.max(104, Math.min(230, (h - 20 - rows * GAP) / rows));
      for (int i = 0; i < SLAYERS.size(); i++) {
         Slayer s = SLAYERS.get(i);
         int cx = x + i % cols * (cw + GAP), cy = y + 20 + GAP + i / cols * (ch + GAP);
         double xp = this.p.num("slayer.slayer_bosses." + s.id + ".xp");
         long[] t = PvLevels.slayerTable(s.id);
         int lvl = PvLevels.slayerLevel(s.id, xp);
         this.ui.panel(cx, cy, cw, ch);
         this.ui.icon(s.icon, cx + 7, cy + 7, 20);
         this.ui.text(s.boss, cx + 32, cy + 8, s.color, cw - 58);
         this.ui.text(lvl >= t.length ? fmt(xp) + " XP" : fmt(xp) + " / " + fmt(t[lvl]) + " XP", cx + 32, cy + 19, DIM, cw - 58);
         this.ui.big(String.valueOf(lvl), cx + cw - 8 - Math.round(this.ui.width(String.valueOf(lvl)) * 1.7F), cy + 9, 1.7F, lvl >= t.length ? GOLD : WHITE, 24);
         this.ui.bar(cx + 8, cy + 34, cw - 16, slayerPart(s.id, xp));
         // Kills per tier as small columns
         int tiers = 5, most = 1, all = 0, colW = (cw - 16) / tiers, base = cy + ch - 14, room = ch - 68;
         int[] kills = new int[tiers];
         for (int k = 0; k < tiers; k++) {
            kills[k] = (int) this.p.num("slayer.slayer_bosses." + s.id + ".boss_kills_tier_" + k);
            most = Math.max(most, kills[k]);
            all += kills[k];
         }
         for (int k = 0; k < tiers; k++) {
            int bx = cx + 8 + k * colW, bh = kills[k] == 0 ? 0 : Math.max(2, Math.round(room * kills[k] / (float) most * this.ui.grow));
            this.ui.fill(bx + 2, base - bh, colW - 4, Math.max(1, bh), 1, kills[k] == 0 ? 0x18FFFFFF : 0xB0000000 | s.color & 0xFFFFFF);
            this.ui.center("T" + (k + 1), bx + colW / 2, base + 3, FAINT);
            if (kills[k] > 0) {
               this.ui.center(fmt(kills[k]), bx + colW / 2, base - bh - 10, DIM);
            }
         }
         this.ui.tip(cx, cy, cw, ch, "§f" + s.boss, "§7Bosses killed: §f" + full(all), "§7XP: §f" + full(xp));
      }
      return 20 + rows * (ch + GAP);
   }

   // ----- skills -----
   private int skills(int x, int y, int w, int h) {
      this.ui.card("Skill average", dec(this.skillAverage()), GREEN, x, y, w, 20);
      int cols = 2, cw = (w - GAP) / cols, ch = Math.max(38, Math.min(64, (h - 20) / 6 - GAP));
      for (int i = 0; i < SKILLS.size(); i++) {
         Skill s = SKILLS.get(i);
         int cx = x + i % cols * (cw + GAP), cy = y + 20 + GAP + i / cols * (ch + GAP);
         double xp = this.xp(s);
         long[] t = PvLevels.skillTable(s.id);
         int cap = PvLevels.skillCap(s.id);
         double lvl = this.level(s);
         boolean maxed = lvl >= cap;
         this.ui.panel(cx, cy, cw, ch);
         int o = (ch - 34) / 2;
         this.ui.icon(s.icon, cx + 8, cy + o + 8, 18);
         this.ui.text(s.name, cx + 34, cy + o + 7, WHITE);
         this.ui.right(maxed ? cap + " max" : (int) lvl + " / " + cap, cx + cw - 8, cy + o + 7, maxed ? GOLD : WHITE);
         this.ui.bar(cx + 34, cy + o + 19, cw - 42, part(lvl, cap));
         double over = PvLevels.overflowXp(xp, t, cap);
         String note = maxed ? "+" + fmt(over) + " overflow XP" : fmt((lvl - Math.floor(lvl)) * t[(int) lvl]) + " / " + fmt(t[(int) lvl]) + " XP to " + ((int) lvl + 1);
         this.ui.text(note, cx + 34, cy + o + 24, FAINT, cw - 42);
         this.ui.tip(cx, cy, cw, ch, "§f" + s.name, "§7Total XP: §f" + full(xp),
            "§7Level with overflow: §f" + dec(PvLevels.overflowLevel(xp, t, cap)));
      }
      return 20 + 6 * (ch + GAP);
   }

   // ----- pets -----
   private final Map<String, ItemStack> petIcons = new HashMap<>();
   private int petIconsFor = -1;

   private int pets(int x, int y, int w) {
      List<JsonObject> pets = this.p.pets();
      if (pets.isEmpty()) {
         return this.message("No pets", x, y, w);
      }
      Map<String, Integer> best = new HashMap<>();
      java.util.Set<String> maxed = new java.util.HashSet<>();
      for (JsonObject pet : pets) {
         String type = PvProfile.text(pet, "type");
         best.merge(type, PvProfile.TIERS.indexOf(PvProfile.text(pet, "tier")) + 1, Math::max);
         if (PvProfile.petLevel(pet) >= PvProfile.petMax(pet)) {
            maxed.add(type);
         }
      }
      int score = best.values().stream().mapToInt(Integer::intValue).sum() + maxed.size();
      PvNetworth nw = this.p.networth();
      int tw = (w - 3 * GAP) / 4;
      this.ui.tile("Pets", String.valueOf(pets.size()), WHITE, -1, best.size() + " different", x, y, tw);
      this.ui.tile("Pet score", String.valueOf(score), AQUA, -1, "From rarity and max levels", x + tw + GAP, y, tw);
      this.ui.tile("Max level", String.valueOf(maxed.size()), GOLD, -1, "Different pets", x + 2 * (tw + GAP), y, tw);
      this.ui.tile("Pet value", nw == null ? "..." : fmt(nw.categories.getOrDefault("Pets", 0.0)), GREEN, -1, "Part of networth", x + 3 * (tw + GAP), y, tw);
      int cols = Math.max(2, w / 160), cw = (w - (cols - 1) * GAP) / cols;
      for (int i = 0; i < pets.size(); i++) {
         this.pet(pets.get(i), x + i % cols * (cw + GAP), y + TILE + GAP + i / cols * (32 + GAP), cw, false);
      }
      return TILE + GAP + (pets.size() + cols - 1) / cols * (32 + GAP);
   }

   /** Pet card, 32 high. */
   private void pet(JsonObject pet, int x, int y, int w, boolean plain) {
      String type = PvProfile.text(pet, "type"), tier = PvProfile.text(pet, "tier"), skin = PvProfile.text(pet, "skin"), held = PvProfile.text(pet, "heldItem");
      int lvl = PvProfile.petLevel(pet), max = PvProfile.petMax(pet), rgb = PvProfile.rarityColor(tier);
      boolean active = PvProfile.active(pet);
      if (!plain) {
         this.ui.panel(x, y, w, 32);
         if (active) {
            this.ui.outline(x, y, w, 32, Math.min(8, Theme.radius()), Theme.accent(0.9F));
         }
      }
      this.ui.slot(rgb, x + 5, y + 5, 22);
      this.ui.icon(this.petIcon(type, tier, skin), x + 7, y + 7, 18);
      String right = "Lvl " + lvl;
      this.ui.text(nice(type) + (skin == null ? "" : " ✦"), x + 32, y + 7, 0xFF000000 | rgb, w - 44 - this.ui.width(right));
      this.ui.right(right, x + w - 7, y + 7, lvl >= max ? GOLD : WHITE);
      this.ui.bar(x + 32, y + 20, w - 39, lvl / (double) max);
      int candy = pet.get("candyUsed") instanceof JsonPrimitive c ? c.getAsInt() : 0;
      this.ui.tip(x, y, w, 32, "§f" + nice(type) + (active ? " §a(active)" : ""), "§7Level: §f" + lvl + "§8/" + max, "§7XP: §f" + full(pet.get("exp").getAsDouble()),
         "§7Held item: §f" + (held == null ? "None" : nice(held.replace("PET_ITEM_", ""))), "§7Candy used: §f" + candy + "§8/10",
         "§7Skin: §f" + (skin == null ? "None" : nice(skin)), "§7Value: §6" + fmt(PvProfile.petValue(pet)));
   }

   /** The pet's item from the item repo (PET_ID;rarity), wearing its pet skin's head texture if it has one. */
   private ItemStack petIcon(String type, String tier, String skin) {
      int now = PvModels.generation() * 2 + (ItemRepo.ready() ? 1 : 0);
      if (this.petIconsFor != now) {
         this.petIconsFor = now;
         this.petIcons.clear();
      }
      return this.petIcons.computeIfAbsent(type + tier + skin, k -> {
         ItemRepo.Entry e = null;
         for (int i = Math.max(0, PvProfile.TIERS.indexOf(tier)); i >= 0 && e == null; i--) {
            e = ItemRepo.get(type + ";" + i);
         }
         ItemRepo.Entry se = skin == null ? null : ItemRepo.get("PET_SKIN_" + skin);
         if (se != null && se.texture != null) {
            return head(se.texture);
         }
         return e != null ? e.stack().copy() : new ItemStack(Items.BONE);
      });
   }

   static ItemStack head(String texture) {
      ItemStack s = new ItemStack(Items.PLAYER_HEAD);
      s.set(net.minecraft.core.component.DataComponents.PROFILE, net.minecraft.world.item.component.ResolvableProfile.createResolved(new com.mojang.authlib.GameProfile(
         java.util.UUID.nameUUIDFromBytes(texture.getBytes(java.nio.charset.StandardCharsets.UTF_8)), "VibePv",
         new com.mojang.authlib.properties.PropertyMap(com.google.common.collect.ImmutableMultimap.of("textures", new com.mojang.authlib.properties.Property("textures", texture))))));
      return s;
   }

   // ----- mining -----
   private int mining(int x, int y, int w) {
      double xp = Math.max(this.p.num("skill_tree.experience.mining"), this.p.num("mining_core.experience"));
      double hotm = PvLevels.level(xp, PvLevels.HOTM, PvLevels.HOTM.length, 0);
      int tw = (w - 3 * GAP) / 4;
      this.ui.tile("Heart of the Mountain", String.valueOf((int) hotm), GREEN, part(hotm, PvLevels.HOTM.length), null, x, y, tw);
      String[][] powders = {{"mithril", "Mithril powder"}, {"gemstone", "Gemstone powder"}, {"glacite", "Glacite powder"}};
      int[] colors = {GREEN, PINK, AQUA};
      for (int i = 0; i < 3; i++) {
         double now = this.p.num("mining_core.powder_" + powders[i][0]), spent = this.p.num("mining_core.powder_spent_" + powders[i][0]);
         this.ui.tile(powders[i][1], fmt(now + spent), colors[i], -1, fmt(now) + " unspent", x + (i + 1) * (tw + GAP), y, tw);
      }
      int cy = y + TILE + GAP, cw = (w - 2 * GAP) / 3;
      List<Row> crystals = new ArrayList<>();
      int nucleus = Integer.MAX_VALUE;
      for (String c : new String[]{"jade", "amber", "topaz", "sapphire", "amethyst", "jasper", "ruby", "opal", "aquamarine", "peridot", "onyx", "citrine"}) {
         String root = "mining_core.crystals." + c + "_crystal.";
         int found = (int) this.p.num(root + "total_found");
         if (List.of("jade", "amber", "topaz", "sapphire", "amethyst").contains(c)) {
            nucleus = Math.min(nucleus, (int) this.p.num(root + "total_placed"));
         }
         String state = this.p.str(root + "state", "NOT_FOUND");
         crystals.add(new Row(nice(c), found == 0 ? "-" : full(found), state.equals("NOT_FOUND") ? FAINT : GREEN));
      }
      int h1 = this.ui.rows("Crystals found", x, cy, cw, 0, crystals);
      List<Row> glacite = new ArrayList<>(List.of(new Row("Mineshafts entered", full(this.p.num("glacite_player_data.mineshafts_entered")), AQUA),
         new Row("Fossils donated", String.valueOf(this.p.size("glacite_player_data.fossils_donated")))));
      for (Map.Entry<String, JsonElement> e : this.p.obj("glacite_player_data.corpses_looted").entrySet()) {
         if (e.getValue() instanceof JsonPrimitive v && v.isNumber()) {
            glacite.add(new Row(nice(e.getKey()) + " corpses", full(v.getAsDouble())));
         }
      }
      int h2 = this.ui.rows("Glacite", x + cw + GAP, cy, cw, 0, glacite);
      Skill mining = SKILLS.get(1);
      int h3 = this.ui.rows("Progress", x + 2 * (cw + GAP), cy, cw, 0, List.of(new Row("Mining level", String.valueOf((int) this.level(mining)), GOLD),
         new Row("Nucleus runs", full(nucleus)), new Row("HOTM XP", fmt(xp))));
      return TILE + GAP + Math.max(h1, Math.max(h2, h3));
   }

   // ----- farming -----
   private int farming(int x, int y, int w) {
      JsonObject garden = this.p.garden();
      double gxp = garden == null ? 0 : PvProfile.num(garden, "garden_experience");
      double glvl = PvLevels.level(gxp, PvLevels.GARDEN, PvLevels.GARDEN.length, 0);
      double farming = this.level(SKILLS.get(0));
      int tw = (w - 3 * GAP) / 4;
      this.ui.tile("Farming", String.valueOf((int) farming), GOLD, part(farming, PvLevels.skillCap("farming")), null, x, y, tw);
      this.ui.tile("Garden level", garden == null ? "..." : gxp <= 0 ? "-" : String.valueOf((int) glvl), GREEN, garden == null || gxp <= 0 ? -1 : part(glvl, PvLevels.GARDEN.length), null, x + tw + GAP, y, tw);
      double done = garden == null ? 0 : PvProfile.num(garden, "commission_data.total_completed");
      this.ui.tile("Visitors served", garden == null ? "..." : full(done), AQUA, -1,
         garden == null ? null : full(PvProfile.num(garden, "commission_data.unique_npcs_served")) + " different", x + 2 * (tw + GAP), y, tw);
      this.ui.tile("Contests", String.valueOf(this.p.size("jacobs_contest.contests")), WHITE, -1, "Jacob's farming contests", x + 3 * (tw + GAP), y, tw);
      int cy = y + TILE + GAP, cw = (w - 2 * GAP) / 3;
      int h1 = this.ui.rows("Contest medals", x, cy, cw, 0, List.of(new Row("Gold", full(this.p.num("jacobs_contest.medals_inv.gold")), GOLD),
         new Row("Silver", full(this.p.num("jacobs_contest.medals_inv.silver")), WHITE), new Row("Bronze", full(this.p.num("jacobs_contest.medals_inv.bronze")), 0xFFD98A4E),
         new Row("Extra farming fortune", full(this.p.num("jacobs_contest.perks.double_drops")) + " / 15"),
         new Row("Extra level cap", full(this.p.num("jacobs_contest.perks.farming_level_cap")) + " / 10")));
      int h2 = this.amounts("Best contest results", this.p.obj("jacobs_contest.personal_bests"), null, x + cw + GAP, cy, cw);
      int h3 = garden == null ? this.message("Loading garden...", x + 2 * (cw + GAP), cy, cw)
         : this.amounts("Crops grown in the garden", PvProfile.obj(garden, "resources_collected"), PvProfile.obj(garden, "crop_upgrade_levels"), x + 2 * (cw + GAP), cy, cw);
      return TILE + GAP + Math.max(h1, Math.max(h2, h3));
   }

   /** Item id to amount rows with icons, biggest first. levels adds a hover line. */
   private int amounts(String title, JsonObject o, JsonObject levels, int x, int y, int w) {
      List<Map.Entry<String, JsonElement>> l = new ArrayList<>(o.entrySet());
      l.removeIf(e -> !(e.getValue() instanceof JsonPrimitive v) || !v.isNumber());
      l.sort((a, b) -> Double.compare(b.getValue().getAsDouble(), a.getValue().getAsDouble()));
      int h = 24 + Math.max(1, l.size()) * 16;
      this.ui.card(title, x, y, w, h);
      if (l.isEmpty()) {
         this.ui.text("Nothing yet", x + 8, y + 21, FAINT);
      }
      for (int i = 0; i < l.size(); i++) {
         String key = l.get(i).getKey(), id = key.replaceFirst("^\\d+:", "");
         ItemStack icon = itemIcon(id);
         String name = com.vibeaddons.core.util.Skyblock.strip(ItemRepo.get(id.replace(':', '-')) == null ? nice(id) : icon.getHoverName().getString());
         double v = l.get(i).getValue().getAsDouble();
         int ry = y + 20 + i * 16;
         this.ui.icon(icon, x + 8, ry - 2, 12);
         this.ui.row(name, fmt(v), WHITE, x + 24, ry, w - 32);
         if (levels != null) {
            this.ui.tip(x + 4, ry - 3, w - 8, 16, "§f" + name, "§7Collected: §f" + full(v), "§7Crop upgrade: §f" + full(PvProfile.num(levels, key)));
         }
      }
      return h;
   }

   private static int iconsFor = -1;
   private static final Map<String, ItemStack> ICONS = new HashMap<>();

   /** Icon for a SkyBlock item or collection id. */
   private static ItemStack itemIcon(String id) {
      int now = PvModels.generation() * 2 + (ItemRepo.ready() ? 1 : 0);
      if (iconsFor != now) {
         iconsFor = now;
         ICONS.clear();
      }
      return ICONS.computeIfAbsent(id, k -> {
         ItemRepo.Entry e = ItemRepo.get(k.replace(':', '-'));
         if (e != null) {
            return e.stack();
         }
         Item it = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(
            k.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_")));
         return new ItemStack(it == null || it == Items.AIR ? Items.PAPER : it);
      });
   }

   // ----- fishing -----
   private static final String[] TROPHY = {"sulphur_skitter", "obfuscated_fish_1", "steaming_hot_flounder", "gusher", "blobfish", "obfuscated_fish_2", "slugfish", "flyfish",
      "obfuscated_fish_3", "lava_horse", "mana_ray", "volcanic_stonefish", "vanille", "skeleton_fish", "moldfin", "soul_fish", "karate_fish", "golden_fish"};
   private static final String[] TROPHY_TIERS = {"bronze", "silver", "gold", "diamond"};
   private static final int[] TROPHY_COLORS = {0xFFD98A4E, 0xFFD8D8E0, GOLD, AQUA};

   private int fishing(int x, int y, int w) {
      double lvl = this.level(SKILLS.get(4));
      int[] got = new int[4];
      for (String f : TROPHY) {
         for (int t = 0; t < 4; t++) {
            got[t] += this.p.num("trophy_fish." + f + "_" + TROPHY_TIERS[t]) > 0 ? 1 : 0;
         }
      }
      int tw = (w - 3 * GAP) / 4;
      this.ui.tile("Fishing", String.valueOf((int) lvl), AQUA, part(lvl, PvLevels.skillCap("fishing")), null, x, y, tw);
      this.ui.tile("Items fished", fmt(this.p.num("player_stats.items_fished.total")), WHITE, -1, null, x + tw + GAP, y, tw);
      this.ui.tile("Sea creatures", fmt(this.p.num("player_stats.sea_creature_kills")), GREEN, -1, "Killed", x + 2 * (tw + GAP), y, tw);
      this.ui.tile("Trophy fish", full(this.p.num("trophy_fish.total_caught")), GOLD, -1, got[3] + " / 18 diamond", x + 3 * (tw + GAP), y, tw);
      int cy = y + TILE + GAP, cols = w >= 420 ? 3 : 2, cw = (w - 16 - (cols - 1) * 10) / cols, rows = (TROPHY.length + cols - 1) / cols;
      this.ui.card("Trophy fish", x, cy, w, 24 + rows * 20);
      for (int i = 0; i < TROPHY.length; i++) {
         String f = TROPHY[i];
         int fx = x + 8 + i % cols * (cw + 10), fy = cy + 21 + i / cols * 20;
         double all = this.p.num("trophy_fish." + f);
         String name = nice(f.replace("fish_1", "1").replace("fish_2", "2").replace("fish_3", "3"));
         this.ui.text(name, fx, fy, all > 0 ? WHITE : FAINT, cw - 74);
         this.ui.right(all > 0 ? fmt(all) : "-", fx + cw - 40, fy, DIM);
         String[] tip = new String[5];
         tip[0] = "§f" + name;
         for (int t = 0; t < 4; t++) {
            double n = this.p.num("trophy_fish." + f + "_" + TROPHY_TIERS[t]);
            this.ui.fill(fx + cw - 34 + t * 9, fy + 1, 6, 6, 3, n > 0 ? TROPHY_COLORS[t] : 0x20FFFFFF);
            tip[t + 1] = "§7" + nice(TROPHY_TIERS[t]) + ": §f" + full(n);
         }
         this.ui.tip(fx, fy - 4, cw, 18, tip);
      }
      return TILE + GAP + 24 + rows * 20;
   }

   // ----- collections -----
   private int collections(int x, int y, int w) {
      PvCollections.load();
      JsonObject have = this.p.obj("collection");
      if (have.isEmpty()) {
         return this.message("No collections, or this player's collection API is off", x, y, w);
      }
      Map<String, List<PvCollections.Coll>> cats;
      synchronized (PvCollections.CATEGORIES) {
         cats = new LinkedHashMap<>(PvCollections.CATEGORIES);
      }
      if (cats.isEmpty()) {
         return this.message("Loading collections...", x, y, w);
      }
      int cy = y, cols = w >= 460 ? 3 : 2, cw = (w - 16 - (cols - 1) * 10) / cols;
      for (Map.Entry<String, List<PvCollections.Coll>> cat : cats.entrySet()) {
         List<PvCollections.Coll> list = cat.getValue();
         int maxed = 0, h = 24 + (list.size() + cols - 1) / cols * 22;
         for (PvCollections.Coll c : list) {
            maxed += c.tiers().length > 0 && PvProfile.num(have, c.id()) >= c.tiers()[c.tiers().length - 1] ? 1 : 0;
         }
         this.ui.card(cat.getKey(), maxed + " / " + list.size() + " maxed", maxed == list.size() ? GOLD : DIM, x, cy, w, h);
         for (int i = 0; i < list.size(); i++) {
            PvCollections.Coll c = list.get(i);
            int ix = x + 8 + i % cols * (cw + 10), iy = cy + 20 + i / cols * 22;
            double amt = PvProfile.num(have, c.id());
            int tier = 0;
            while (tier < c.tiers().length && amt >= c.tiers()[tier]) {
               tier++;
            }
            boolean full = tier >= c.tiers().length;
            this.ui.icon(itemIcon(c.id()), ix, iy, 16);
            this.ui.row(c.name(), fmt(amt), amt <= 0 ? FAINT : full ? GOLD : WHITE, ix + 20, iy + 1, cw - 20);
            this.ui.bar(ix + 20, iy + 12, cw - 20, full ? 1 : amt / c.tiers()[tier]);
            this.ui.tip(ix, iy, cw, 20, "§f" + c.name(), "§7Collected: §f" + full(amt), full ? "§6Maxed" : "§7Tier " + (tier + 1) + " at §f" + full(c.tiers()[tier]));
         }
         cy += h + GAP;
      }
      return cy - y;
   }

   // ----- crimson isle -----
   private int crimson(int x, int y, int w) {
      String[][] dojo = {{"mob_kb", "Force"}, {"wall_jump", "Stamina"}, {"archer", "Mastery"}, {"sword_swap", "Swiftness"}, {"snake", "Discipline"}, {"lock_head", "Tenacity"}, {"fireball", "Control"}};
      List<Row> dl = new ArrayList<>();
      int total = 0;
      for (String[] d : dojo) {
         int pts = (int) this.p.num("nether_island_player_data.dojo.dojo_points_" + d[0]);
         total += pts;
         dl.add(new Row(d[1], pts <= 0 ? "-" : pts + " " + grade(pts), pts >= 1000 ? GOLD : pts <= 0 ? FAINT : WHITE));
      }
      String[][] tiers = {{"none", "Basic"}, {"hot", "Hot"}, {"burning", "Burning"}, {"fiery", "Fiery"}, {"infernal", "Infernal"}};
      List<Row> kl = new ArrayList<>();
      int runs = 0;
      for (String[] t : tiers) {
         int c = (int) this.p.num("nether_island_player_data.kuudra_completed_tiers." + t[0]);
         runs += c;
         kl.add(new Row(t[1], c == 0 ? "-" : full(c), c == 0 ? FAINT : WHITE));
      }
      String faction = this.p.str("nether_island_player_data.selected_faction", null);
      double mage = this.p.num("nether_island_player_data.mages_reputation"), barb = this.p.num("nether_island_player_data.barbarians_reputation");
      int tw = (w - 2 * GAP) / 3;
      this.ui.tile("Kuudra runs", full(runs), RED, -1, full(this.p.num("nether_island_player_data.kuudra_completed_tiers.infernal")) + " infernal", x, y, tw);
      this.ui.tile("Dojo points", full(total), GOLD, -1, belt(total), x + tw + GAP, y, tw);
      this.ui.tile("Reputation", full("barbarians".equals(faction) ? barb : mage), PINK, -1, faction == null ? "No faction" : nice(faction), x + 2 * (tw + GAP), y, tw);
      int cy = y + TILE + GAP;
      int h = this.ui.rows("Kuudra", x, cy, tw, 0, kl);
      h = Math.max(h, this.ui.rows("Dojo", x + tw + GAP, cy, tw, 0, dl));
      this.ui.rows("Factions", x + 2 * (tw + GAP), cy, tw, 0, List.of(new Row("Mages", full(mage), PINK), new Row("Barbarians", full(barb), RED)));
      return TILE + GAP + h;
   }

   private static String grade(int p) {
      return p >= 1000 ? "S" : p >= 800 ? "A" : p >= 600 ? "B" : p >= 400 ? "C" : p >= 200 ? "D" : "F";
   }

   private static String belt(int t) {
      return t >= 7000 ? "Black belt" : t >= 6000 ? "Brown belt" : t >= 4000 ? "Blue belt" : t >= 2000 ? "Green belt" : t >= 1000 ? "Yellow belt" : "White belt";
   }

   // ----- bestiary -----
   private int bestiary(int x, int y, int w) {
      List<PvBestiary.Island> islands = PvBestiary.islands();
      if (islands.isEmpty()) {
         return this.message("Loading bestiary...", x, y, w);
      }
      JsonObject kills = this.p.obj("bestiary.kills");
      int cols = Math.max(2, w / 160), cw = (w - (cols - 1) * GAP) / cols;
      if (this.query.isEmpty() && this.island == null) {
         int got = 0, all = 0, i = 0;
         for (PvBestiary.Island is : islands) {
            int maxed = 0, done = 0, tiers = 0;
            for (PvBestiary.Mob m : is.mobs()) {
               int t = PvBestiary.tier(m, PvBestiary.kills(m, kills)), max = PvBestiary.maxTier(m);
               done += t;
               tiers += max;
               maxed += t >= max ? 1 : 0;
            }
            got += done;
            all += tiers;
            int bx = x + i % cols * (cw + GAP), by = y + 20 + GAP + i / cols * (32 + GAP);
            i++;
            this.mob(is.icon(), is.name(), maxed + "/" + is.mobs().size(), tiers == 0 ? 0 : done / (double) tiers, bx, by, cw);
            if (this.ui.over(bx, by, cw, 32)) {
               this.ui.fill(bx, by, cw, 32, Math.min(8, Theme.radius()), 0x12FFFFFF);
            }
            String key = is.key();
            this.ui.zone(bx, by, cw, 32, () -> {
               this.island = key;
               this.toTop.run();
            });
         }
         this.ui.card("Bestiary level", String.format(Locale.ROOT, "%.1f", got / 10.0) + "  (" + got + " / " + all + " tiers)", GREEN, x, y, w, 20);
         return 20 + GAP + (islands.size() + cols - 1) / cols * (32 + GAP);
      }
      List<PvBestiary.Mob> mobs = new ArrayList<>();
      String title = "";
      for (PvBestiary.Island is : islands) {
         if (this.query.isEmpty() ? is.key().equals(this.island) : true) {
            title = is.name();
            for (PvBestiary.Mob m : is.mobs()) {
               if (this.query.isEmpty() || m.plain().toLowerCase(Locale.ROOT).contains(this.query)) {
                  mobs.add(m);
               }
            }
         }
      }
      int tx = x;
      if (this.query.isEmpty()) {
         tx += this.ui.pill("◀ Back", false, x, y, 16, () -> {
            this.island = null;
            this.toTop.run();
         }) + 8;
      }
      this.ui.text(this.query.isEmpty() ? title : "Found " + mobs.size() + " mobs", tx, y + 4, WHITE);
      for (int i = 0; i < mobs.size(); i++) {
         PvBestiary.Mob m = mobs.get(i);
         long k = PvBestiary.kills(m, kills);
         int t = PvBestiary.tier(m, k), max = PvBestiary.maxTier(m);
         long next = PvBestiary.next(m, t);
         int bx = x + i % cols * (cw + GAP), by = y + 16 + GAP + i / cols * (32 + GAP);
         this.mob(m.icon(), m.plain(), t + "/" + max, t >= max ? 1 : next == 0 ? 0 : k / (double) next, bx, by, cw);
         this.ui.tip(bx, by, cw, 32, "§f" + m.plain(), "§7Kills: §f" + full(k), t >= max ? "§6Maxed" : "§7Next tier at §f" + full(next));
      }
      return 16 + GAP + (mobs.size() + cols - 1) / cols * (32 + GAP);
   }

   private void mob(ItemStack icon, String name, String right, double part, int x, int y, int w) {
      this.ui.panel(x, y, w, 32);
      this.ui.icon(icon, x + 7, y + 7, 18);
      this.ui.text(name, x + 31, y + 7, WHITE, w - 44 - this.ui.width(right));
      this.ui.right(right, x + w - 7, y + 7, part >= 1 ? GOLD : DIM);
      this.ui.bar(x + 31, y + 20, w - 38, part);
   }

   // ----- museum -----
   private int museum(int x, int y, int w) {
      JsonObject m = this.p.museum(this.data.uuid());
      if (m == null) {
         return this.message("Loading museum...", x, y, w);
      }
      if (m.isEmpty()) {
         return this.message("No museum, or this player's museum API is off", x, y, w);
      }
      int tw = (w - 2 * GAP) / 3;
      int special = m.get("special") instanceof com.google.gson.JsonArray a ? a.size() : 0;
      this.ui.tile("Museum value", fmt(PvProfile.num(m, "value")), GOLD, -1, m.get("appraisal") instanceof JsonPrimitive b && b.getAsBoolean() ? "Appraised" : null, x, y, tw);
      this.ui.tile("Donated", String.valueOf(PvProfile.obj(m, "items").size()), GREEN, -1, "Items and armor sets", x + tw + GAP, y, tw);
      this.ui.tile("Special items", String.valueOf(special), PINK, -1, null, x + 2 * (tw + GAP), y, tw);
      List<ItemStack> l = this.p.museumItems(m);
      int s = 20, cols = Math.max(1, (w - 14) / (s + 2)), h = 26 + (l.size() + cols - 1) / cols * (s + 2);
      this.ui.card("Donated items, most valuable first", x, y + TILE + GAP, w, h);
      this.ui.grid(this.p, l, cols, x + (w - cols * (s + 2) + 2) / 2, y + TILE + GAP + 20, s);
      return TILE + GAP + h;
   }

   // ----- chocolate factory -----
   private int chocolate(int x, int y, int w) {
      String root = "events.easter.";
      if (this.p.obj("events.easter").isEmpty()) {
         return this.message("This player hasn't started the chocolate factory", x, y, w);
      }
      JsonObject rabbits = this.p.obj(root + "rabbits");
      int unique = 0, dupes = 0;
      for (Map.Entry<String, JsonElement> e : rabbits.entrySet()) {
         if (e.getValue() instanceof JsonPrimitive v && v.isNumber()) {
            unique++;
            dupes += Math.max(0, v.getAsInt() - 1);
         }
      }
      int tw = (w - 3 * GAP) / 4;
      this.ui.tile("Chocolate", fmt(this.p.num(root + "chocolate")), GOLD, -1, "Right now", x, y, tw);
      this.ui.tile("All time", fmt(this.p.num(root + "total_chocolate")), 0xFFD98A4E, -1, fmt(this.p.num(root + "chocolate_since_prestige")) + " this prestige", x + tw + GAP, y, tw);
      this.ui.tile("Prestige", full(Math.max(1, this.p.num(root + "chocolate_level"))), PINK, -1, null, x + 2 * (tw + GAP), y, tw);
      this.ui.tile("Rabbits", String.valueOf(unique), GREEN, -1, full(dupes) + " duplicates", x + 3 * (tw + GAP), y, tw);
      int cy = y + TILE + GAP, cw = (w - GAP) / 2;
      String[][] staff = {{"rabbit_bro", "Rabbit Bro"}, {"rabbit_cousin", "Rabbit Cousin"}, {"rabbit_sis", "Rabbit Sis"}, {"rabbit_father", "Rabbit Daddy"}, {"rabbit_grandma", "Rabbit Granny"},
         {"rabbit_uncle", "Rabbit Uncle"}, {"rabbit_dog", "Rabbit Dog"}};
      List<Row> sl = new ArrayList<>();
      for (String[] s : staff) {
         int l = (int) this.p.num(root + "employees." + s[0]);
         sl.add(new Row(s[1], l == 0 ? "-" : "Lvl " + l, l == 0 ? FAINT : WHITE));
      }
      int h1 = this.ui.rows("Employees", x, cy, cw, 0, sl);
      int h2 = this.ui.rows("Upgrades", x + cw + GAP, cy, cw, 0, List.of(new Row("Hand-baked chocolate", full(1 + this.p.num(root + "click_upgrades"))),
         new Row("Time tower", full(this.p.num(root + "time_tower.level"))), new Row("Rabbit shrine", full(this.p.num(root + "rabbit_rarity_upgrades"))),
         new Row("Coach jackrabbit", full(this.p.num(root + "chocolate_multiplier_upgrades"))), new Row("Rabbit barn", full(this.p.num(root + "rabbit_barn_capacity_level")))));
      return TILE + GAP + Math.max(h1, h2);
   }

   // ----- rift -----
   private int rift(int x, int y, int w) {
      int tw = (w - 3 * GAP) / 4, souls = this.p.size("rift.enigma.found_souls"), charms = this.p.size("rift.gallery.secured_trophies");
      this.ui.tile("Motes", fmt(this.p.num("currencies.motes_purse")), PINK, -1, fmt(this.p.num("player_stats.rift.lifetime_motes_earned")) + " all time", x, y, tw);
      this.ui.tile("Enigma souls", souls + " / 52", 0xFFC58BFF, souls / 52.0, null, x + tw + GAP, y, tw);
      this.ui.tile("Timecharms", charms + " / 8", GREEN, charms / 8.0, null, x + 2 * (tw + GAP), y, tw);
      int burgers = (int) this.p.num("rift.castle.grubber_stacks");
      this.ui.tile("Burgers", burgers + " / 5", GOLD, burgers / 5.0, null, x + 3 * (tw + GAP), y, tw);
      return TILE + GAP + this.inventory(x, y + TILE + GAP, w, 160, "rift.inventory.", "Rift inventory");
   }
}
