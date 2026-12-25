package com.vibeaddons.features.profileviewer;

import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.VibeBaseScreen;
import com.vibeaddons.core.ui.Theme;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The profile viewer window. Icon tabs along the top pick a category, icon tabs down the left pick a page
 * inside it, and the bottom bar holds the profile picker, the page name and a player search box.
 */
final class PvScreen extends VibeBaseScreen {
   private record Tab(String name, Item icon, String[] subs, Item[] subIcons) {
   }

   private static final Tab[] TABS = {
      new Tab("General", Items.PLAYER_HEAD, new String[]{"General", "Networth"}, new Item[]{Items.PLAYER_HEAD, Items.GOLD_INGOT}),
      new Tab("Skills", Items.DIAMOND_PICKAXE, new String[]{"Skills"}, new Item[]{Items.DIAMOND_PICKAXE}),
      new Tab("Dungeons", Items.WITHER_SKELETON_SKULL, new String[]{"Dungeons"}, new Item[]{Items.WITHER_SKELETON_SKULL}),
      new Tab("Slayer", Items.ROTTEN_FLESH, new String[]{"Slayer"}, new Item[]{Items.ROTTEN_FLESH}),
      new Tab("Inventories", Items.CHEST,
         new String[]{"Inventory", "Ender Chest", "Backpacks", "Wardrobe", "Accessories", "Potion Bag", "Fishing Bag", "Quiver"},
         new Item[]{Items.CHEST, Items.ENDER_CHEST, Items.BUNDLE, Items.LEATHER_CHESTPLATE, Items.GOLD_NUGGET, Items.POTION, Items.FISHING_ROD, Items.ARROW}),
      new Tab("Loadouts", Items.ARMOR_STAND, new String[]{"Loadout"}, new Item[]{Items.ARMOR_STAND}),
      new Tab("Pets", Items.BONE, new String[]{"Pets"}, new Item[]{Items.BONE}),
      new Tab("Collections", Items.WHEAT, new String[]{"Collections"}, new Item[]{Items.WHEAT}),
      new Tab("Bestiary", Items.ZOMBIE_HEAD, new String[]{"Bestiary", "Kills", "Deaths"}, new Item[]{Items.ZOMBIE_HEAD, Items.IRON_SWORD, Items.SKELETON_SKULL}),
      new Tab("Crimson Isle", Items.BLAZE_ROD, new String[]{"Crimson Isle"}, new Item[]{Items.BLAZE_ROD}),
      new Tab("Rift", Items.ENDER_EYE, new String[]{"Rift", "Rift Inventory"}, new Item[]{Items.ENDER_EYE, Items.CHEST}),
   };
   private static final String[][] SKILLS = {
      {"farming", "Farming"}, {"mining", "Mining"}, {"combat", "Combat"}, {"foraging", "Foraging"}, {"fishing", "Fishing"},
      {"enchanting", "Enchanting"}, {"alchemy", "Alchemy"}, {"taming", "Taming"}, {"carpentry", "Carpentry"},
      {"runecrafting", "Runecrafting"}, {"social", "Social"}, {"hunting", "Hunting"}};
   private static final Item[] SKILL_ICONS = {Items.GOLDEN_HOE, Items.STONE_PICKAXE, Items.STONE_SWORD, Items.JUNGLE_SAPLING, Items.FISHING_ROD,
      Items.ENCHANTING_TABLE, Items.BREWING_STAND, Items.BONE, Items.CRAFTING_TABLE, Items.MAGMA_CREAM, Items.EMERALD, Items.LEAD};
   private static final String[][] SLAYERS = {{"zombie", "Revenant Horror", "§2"}, {"spider", "Tarantula Broodfather", "§4"}, {"wolf", "Sven Packmaster", "§f"},
      {"enderman", "Voidgloom Seraph", "§5"}, {"blaze", "Inferno Demonlord", "§6"}, {"vampire", "Riftstalker Bloodfiend", "§c"}};
   private static final Item[] SLAYER_ICONS = {Items.ROTTEN_FLESH, Items.SPIDER_EYE, Items.MUTTON, Items.ENDER_PEARL, Items.BLAZE_POWDER, Items.REDSTONE};
   private static final String[] ESSENCE = {"WITHER", "SPIDER", "UNDEAD", "DRAGON", "GOLD", "DIAMOND", "ICE", "CRIMSON"};
   private static final Item[] ESSENCE_ICONS = {Items.WITHER_ROSE, Items.COBWEB, Items.BONE_MEAL, Items.DRAGON_BREATH, Items.GOLD_INGOT, Items.DIAMOND, Items.PACKED_ICE, Items.NETHER_WART};
   private static final String[] RARITY_COLOR = {"COMMON", "§f", "UNCOMMON", "§a", "RARE", "§9", "EPIC", "§5", "LEGENDARY", "§6", "MYTHIC", "§d"};

   private final JsonObject data;
   private final JsonArray profiles;
   private int profile;
   private int tab;
   private int sub;
   private int pageIdx;
   private boolean textOn;
   private String island;
   private int contentH = 200;
   private EditBox mobSearch;
   private record Zone(int x, int y, int w, int h, Runnable run) {
   }
   private final List<Zone> zones = new ArrayList<>();
   private int scroll;
   private boolean pickerOpen;
   private EditBox nameBox;
   private final Map<String, List<ItemStack>> items = new java.util.HashMap<>();
   private List<String> lines = List.of();
   private int linesKey = -1;

   PvScreen(JsonObject data) {
      super(Component.literal("Profile Viewer"), null);
      this.data = data;
      this.profiles = data.getAsJsonArray("profiles");
      com.vibeaddons.features.itemlist.ItemRepo.load(false);
      for (int i = 0; i < this.profiles.size(); i++) {
         if (this.profiles.get(i).getAsJsonObject().get("selected").getAsBoolean()) {
            this.profile = i;
         }
      }
   }

   @Override
   protected void init() {
      super.init();
      int bw = 130;
      this.nameBox = new EditBox(this.font, this.px() + this.pw() - bw - 4, this.barY() + 2, bw, 14, Component.literal("Player"));
      this.nameBox.setMaxLength(16);
      this.nameBox.setHint(Component.literal("§8Search player..."));
      this.nameBox.setValue(this.data.get("name").getAsString());
      this.addRenderableWidget(this.nameBox);
      this.mobSearch = new EditBox(this.font, this.px() + this.pw() - 150, this.py() + 8, 140, 14, Component.literal("Mob"));
      this.mobSearch.setMaxLength(32);
      this.mobSearch.setHint(Component.literal("§8Search mob..."));
      this.mobSearch.setResponder(v -> this.scroll = 0);
      this.addRenderableWidget(this.mobSearch);
   }

   // ----- json helpers -----
   private JsonObject prof() {
      return this.profiles.get(this.profile).getAsJsonObject();
   }

   private JsonObject member() {
      return this.prof().getAsJsonObject("member");
   }

   private static JsonElement at(JsonObject o, String path) {
      JsonElement e = o;
      for (String k : path.split("\\.")) {
         if (e == null || !e.isJsonObject()) {
            return null;
         }
         e = e.getAsJsonObject().get(k);
      }
      return e;
   }

   private double num(String path) {
      JsonElement e = at(this.member(), path);
      try {
         return e != null && e.isJsonPrimitive() ? e.getAsDouble() : 0;
      } catch (Exception ex) {
         return 0;
      }
   }

   private JsonObject obj(String path) {
      JsonElement e = at(this.member(), path);
      return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
   }

   private List<ItemStack> items(String path) {
      String key = this.profile + ":" + path;
      return this.items.computeIfAbsent(key, k -> {
         JsonElement e = at(this.member(), path);
         return PvItems.decode(e != null && e.isJsonPrimitive() ? e.getAsString() : null);
      });
   }

   private double skillXp(String id) {
      return this.num("player_data.experience.SKILL_" + id.toUpperCase(Locale.ROOT));
   }

   private double skillLevel(String id) {
      double xp = this.skillXp(id);
      return switch (id) {
         case "runecrafting" -> PvLevels.level(xp, PvLevels.RUNECRAFTING, 25, 0);
         case "social" -> PvLevels.level(xp, PvLevels.SOCIAL, 25, 0);
         case "fishing", "alchemy", "carpentry", "taming", "hunting" -> PvLevels.level(xp, PvLevels.SKILL, 50, 0);
         case "foraging" -> PvLevels.level(xp, PvLevels.SKILL, 54, 0);
         default -> PvLevels.level(xp, PvLevels.SKILL, 60, 0);
      };
   }

   private static String rarity(String r) {
      for (int i = 0; i < RARITY_COLOR.length; i += 2) {
         if (RARITY_COLOR[i].equals(r)) {
            return RARITY_COLOR[i + 1];
         }
      }
      return "§7";
   }

   private static String nice(String id) {
      StringBuilder b = new StringBuilder();
      for (String w : id.toLowerCase(Locale.ROOT).split("_")) {
         if (!w.isEmpty()) {
            b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
         }
      }
      return b.toString();
   }

   // ----- layout -----
   private int pw() {
      return Math.min(640, this.width - 60);
   }

   private int ph() {
      return Math.min(360, this.height - 56);
   }

   private int px() {
      return (this.width - this.pw()) / 2 + 10;
   }

   private int py() {
      return (this.height - this.ph()) / 2 + 4;
   }

   private int barY() {
      return this.py() + this.ph() + 3;
   }

   private static final int TAB = 20;

   private boolean in(double mx, double my, int x, int y, int w, int h) {
      return mx >= x && mx < x + w && my >= y && my < y + h;
   }

   private void icon(GuiGraphicsExtractor g, Item it, int x, int y) {
      g.item(new ItemStack(it), x, y);
   }

   /** A titled box like the reference's panels: an accent header strip over a dark body. */
   private void box(GuiGraphicsExtractor g, String title, int x, int y, int w, int h) {
      Draw.roundFill(g, x, y, w, h, 4, 0x50000000);
      Draw.roundFill(g, x, y, w, 14, 4, Theme.accent(0.45F));
      int tw = Math.min(w - 8, this.font.width(title));
      this.fit(g, title, x + (w - tw) / 2, y + 3, w - 8, true);
   }

   /** Draws text, shrinking it so it never runs past maxW. */
   private void fit(GuiGraphicsExtractor g, String s, int x, int y, int maxW, boolean shadow) {
      int tw = this.font.width(s);
      if (tw <= maxW || maxW <= 0) {
         g.text(this.font, s, x, y, 0xFFFFFFFF, shadow);
         return;
      }
      float sc = maxW / (float) tw;
      g.pose().pushMatrix();
      g.pose().translate(x, y + 4 * (1 - sc));
      g.pose().scale(sc, sc);
      g.text(this.font, s, 0, 0, 0xFFFFFFFF, shadow);
      g.pose().popMatrix();
   }

   /** Rows of small "icon value" chips centred inside a box; returns the height used. */
   private int chips(GuiGraphicsExtractor g, int x, int y, int w, Item[] icons, String[] vals, String[] tips, int mx, int my) {
      int chipW = 0;
      for (String v : vals) {
         chipW = Math.max(chipW, 20 + this.font.width(v));
      }
      int per = Math.max(1, (w - 8) / (chipW + 3));
      int rows = (vals.length + per - 1) / per;
      for (int r = 0; r < rows; r++) {
         int n = Math.min(per, vals.length - r * per);
         int sx = x + (w - n * (chipW + 3)) / 2;
         for (int i = 0; i < n; i++) {
            int k = r * per + i;
            int cx = sx + i * (chipW + 3), cy = y + r * 20;
            boolean hov = this.in(mx, my, cx, cy, chipW, 18);
            Draw.roundFill(g, cx, cy, chipW, 18, 3, hov ? 0x40FFFFFF : 0x30000000);
            this.icon(g, icons[k], cx + 1, cy + 1);
            this.fit(g, vals[k], cx + 18, cy + 5, chipW - 19, true);
            if (hov && tips != null) {
               g.setTooltipForNextFrame(this.font, Component.literal(tips[k]), mx, my);
            }
         }
      }
      return rows * 20;
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
      Theme.refresh();
      Theme.dim(g, this.width, this.height);
      // MC 26.3 only delivers typed characters while text input is started.
      boolean typing = this.nameBox != null && this.nameBox.isFocused() || this.mobSearch != null && this.mobSearch.visible && this.mobSearch.isFocused();
      if (typing != this.textOn) {
         this.textOn = typing;
         if (typing) {
            com.vibeaddons.core.util.Compat.startTextInput(this);
         } else {
            com.vibeaddons.core.util.Compat.stopTextInput(this);
         }
      }
      int x = this.px(), y = this.py(), w = this.pw(), h = this.ph();
      // top category tabs
      for (int i = 0; i < TABS.length; i++) {
         int tx = x + 4 + i * (TAB + 2);
         boolean sel = i == this.tab, hov = this.in(mx, my, tx, y - TAB, TAB, TAB);
         Draw.roundFill(g, tx, y - TAB + (sel ? 0 : 2), TAB, TAB + (sel ? 3 : 0), 3, sel ? Theme.accent(0.55F) : hov ? 0x60303040 : 0x90202028);
         this.icon(g, TABS[i].icon(), tx + 2, y - TAB + 3);
         if (hov) {
            g.setTooltipForNextFrame(this.font, Component.literal(TABS[i].name()), mx, my);
         }
      }
      Theme.panel(g, x, y, w, h);
      // left sub-tabs (only when the category has more than one page)
      Tab t = TABS[this.tab];
      if (t.subs().length > 1) {
         for (int i = 0; i < t.subs().length; i++) {
            int sy = y + 8 + i * (TAB + 2);
            boolean sel = i == this.sub, hov = this.in(mx, my, x - TAB, sy, TAB, TAB);
            Draw.roundFill(g, x - TAB + (sel ? 0 : 2), sy, TAB + (sel ? 3 : 0), TAB, 3, sel ? Theme.accent(0.55F) : hov ? 0x60303040 : 0x90202028);
            this.icon(g, t.subIcons()[i], x - TAB + 2, sy + 2);
            if (hov) {
               g.setTooltipForNextFrame(this.font, Component.literal(t.subs()[i]), mx, my);
            }
         }
      }
      // content
      int cx = x + 8, cy = y + 8, cw = w - 16, ch = h - 16;
      g.enableScissor(cx, cy, cx + cw, cy + ch);
      ItemStack hovered = ItemStack.EMPTY;
      String page = t.name() + "/" + t.subs()[this.sub];
      int key = this.profile * 1000 + this.tab * 20 + this.sub;
      boolean textPage = page.equals("Bestiary/Kills") || page.equals("Bestiary/Deaths");
      this.zones.clear();
      this.contentH = ch;
      this.mobSearch.visible = page.equals("Bestiary/Bestiary");
      boolean cached = textPage && key == this.linesKey;
      List<String> lines = cached ? this.lines : new ArrayList<>();
      int sy = cy - this.scroll;
      try {
         switch (page) {
            case "General/General" -> this.general(g, cx, sy, cw, ch, mx, my);
            case "General/Networth" -> hovered = this.networthPage(g, cx, sy, cw, mx, my);
            case "Skills/Skills" -> this.skills(g, cx, sy, cw);
            case "Inventories/Inventory" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.inventory(), 9);
            case "Inventories/Ender Chest" -> hovered = this.paged(g, cx, sy, cw, mx, my, this.chunks(this.items("inventory.ender_chest_contents.data"), 45), null, Items.ENDER_CHEST);
            case "Inventories/Backpacks" -> hovered = this.backpackPage(g, cx, sy, cw, mx, my);
            case "Inventories/Wardrobe" -> hovered = this.paged(g, cx, sy, cw, mx, my, this.chunks(this.items("inventory.wardrobe_contents.data"), 36), null, Items.LEATHER_CHESTPLATE);
            case "Inventories/Accessories" -> hovered = this.accessories(g, cx, sy, cw, mx, my);
            case "Inventories/Potion Bag" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.items("inventory.bag_contents.potion_bag.data"), 9);
            case "Inventories/Fishing Bag" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.items("inventory.bag_contents.fishing_bag.data"), 9);
            case "Inventories/Quiver" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.items("inventory.bag_contents.quiver.data"), 9);
            case "Loadouts/Loadout" -> hovered = this.gear(g, cx, sy, cw, mx, my);
            case "Bestiary/Bestiary" -> hovered = this.bestiary(g, cx, sy, cw, mx, my);
            case "Crimson Isle/Crimson Isle" -> this.crimson(g, cx, sy, cw);
            case "Dungeons/Dungeons" -> this.dungeons(g, cx, sy, cw, mx, my);
            case "Slayer/Slayer" -> this.slayers(g, cx, sy, cw, mx, my);
            case "Pets/Pets" -> this.pets(g, cx, sy, cw, mx, my);
            case "Collections/Collections" -> this.collections(g, cx, sy, cw, mx, my);
            case "Rift/Rift" -> this.rift(g, cx, sy, cw, mx, my);
            case "Rift/Rift Inventory" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.riftInv(), 9, "rift.inventory.");
            default -> {
               if (!cached) {
                  switch (page) {
                     case "Bestiary/Kills" -> this.counts(lines, "player_stats.kills", "§7Kills");
                     case "Bestiary/Deaths" -> this.counts(lines, "player_stats.deaths", "§7Deaths");
                     default -> {
                     }
                  }
               }
            }
         }
      } catch (Exception ex) {
         lines.add("§8Nothing to show here for this profile.");
      }
      if (textPage) {
         this.lines = lines;
         this.linesKey = key;
         int ly = sy + 2;
         for (String l : lines) {
            this.fit(g, l, cx + 4, ly, cw - 8, false);
            ly += 11;
         }
      }
      g.disableScissor();
      if (!hovered.isEmpty() && my >= cy && my < cy + ch) {
         g.setTooltipForNextFrame(this.font, hovered, mx, my);
      }
      // bottom bar: profile picker, socials-style info, page name, search box (drawn by the widget)
      int by = this.barY();
      JsonObject p = this.prof();
      String label = "§n" + this.profileLabel(this.profile);
      Draw.roundFill(g, x, by, 100, 18, 4, this.in(mx, my, x, by, 100, 18) ? Theme.accent(0.45F) : 0xC0202028);
      this.fit(g, label, x + 5, by + 5, 82, true);
      g.text(this.font, this.pickerOpen ? "▼" : "▲", x + 90, by + 5, 0xFFAAAAAA, false);
      String pn = t.subs()[this.sub];
      g.text(this.font, pn, x + (w - this.font.width(pn)) / 2, by + 5, 0xFFCCCCCC, true);
      String hint = "§8Enter to search";
      int hintX = this.nameBox.getX() - this.font.width(hint) - 4;
      // Small windows have no room for the hint next to the page name.
      if (hintX > x + (w + this.font.width(pn)) / 2 + 4) {
         g.text(this.font, hint, hintX, by + 5, 0xFFFFFFFF, false);
      }
      super.extractRenderState(g, mx, my, pt);
      if (this.pickerOpen) {
         int n = this.profiles.size();
         int ly = by - 2 - n * 16;
         Draw.roundFill(g, x, ly - 2, 100, n * 16 + 2, 4, 0xF0181820);
         for (int i = 0; i < n; i++) {
            boolean hov = this.in(mx, my, x, ly + i * 16, 100, 16);
            if (hov || i == this.profile) {
               Draw.roundFill(g, x + 2, ly + i * 16, 96, 15, 3, i == this.profile ? Theme.accent(0.45F) : 0x30FFFFFF);
            }
            this.fit(g, this.profileLabel(i), x + 6, ly + i * 16 + 4, 88, false);
         }
      }
   }

   private ItemStack head;

   /** The player's head with their real skin (fallback while the 3D model loads). */
   private ItemStack headItem() {
      if (this.head == null) {
         this.head = new ItemStack(Items.PLAYER_HEAD);
         java.util.UUID id = PvSkin.parse(this.data.has("uuid") ? this.data.get("uuid").getAsString() : "");
         if (id != null) {
            this.head.set(net.minecraft.core.component.DataComponents.PROFILE, net.minecraft.world.item.component.ResolvableProfile.createUnresolved(id));
         }
      }
      return this.head;
   }

   private String profileLabel(int i) {
      JsonObject pr = this.profiles.get(i).getAsJsonObject();
      String icon = switch (pr.get("mode").getAsString()) {
         case "ironman" -> " §7♲";
         case "island" -> " §b☀";
         case "bingo" -> " §eⒷ";
         default -> "";
      };
      return (pr.get("selected").getAsBoolean() ? "§a✦ §f" : "§f") + pr.get("cute").getAsString() + icon;
   }

   private boolean modelBroken;
   private PvNetworth nw;
   private int nwProfile = -1;
   private long nwAt;

   /** Networth of the selected profile, recomputed when the profile changes or prices may have loaded (every 10s). */
   private PvNetworth networth() {
      if (this.nw == null || this.nwProfile != this.profile || System.currentTimeMillis() - this.nwAt > 10_000L) {
         PvNetworth n = new PvNetworth();
         try {
            List<ItemStack> armor = this.items("inventory.inv_armor.data");
            n.items("Armor", armor);
            n.items("Equipment", this.items("inventory.equipment_contents.data"));
            n.items("Inventory", this.items("inventory.inv_contents.data"));
            n.items("Ender Chest", this.items("inventory.ender_chest_contents.data"));
            n.items("Backpacks", this.backpacks());
            for (int i = 0; i < 18; i++) {
               n.items("Backpacks", this.items("inventory.backpack_icons." + i + ".data"));
            }
            n.items("Bags", this.items("inventory.bag_contents.sacks_bag.data"));
            n.items("Wardrobe", this.items("inventory.wardrobe_contents.data"));
            n.items("Accessories", this.items("inventory.bag_contents.talisman_bag.data"));
            n.items("Personal Vault", this.items("inventory.personal_vault_contents.data"));
            n.items("Bags", this.items("inventory.bag_contents.potion_bag.data"));
            n.items("Bags", this.items("inventory.bag_contents.fishing_bag.data"));
            n.items("Bags", this.items("inventory.bag_contents.quiver.data"));
            for (Map.Entry<String, JsonElement> e : this.obj("inventory.sacks_counts").entrySet()) {
               if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) {
                  n.add("Sacks", e.getValue().getAsDouble() * PvNetworth.price(e.getKey()));
               }
            }
            for (String es : ESSENCE) {
               n.add("Essence", this.num("currencies.essence." + es + ".current") * PvNetworth.price("ESSENCE_" + es));
            }
            JsonElement arr = at(this.member(), "pets_data.pets");
            if (arr != null && arr.isJsonArray()) {
               for (JsonElement e : arr.getAsJsonArray()) {
                  JsonObject p = e.getAsJsonObject();
                  if (p.has("type") && p.has("tier")) {
                     int r = java.util.Arrays.asList(RARITIES).indexOf(p.get("tier").getAsString());
                     String ty = p.get("type").getAsString();
                     int lvl = p.has("exp") ? PvLevels.petLevel(p.get("exp").getAsDouble(), p.get("tier").getAsString(), ty.equals("GOLDEN_DRAGON") || ty.equals("JADE_DRAGON") ? 200 : 100) : 1;
                     double v = SkyNetworth.ready() ? SkyNetworth.pet(p) : PvNetworth.pet(ty, Math.max(0, r), lvl);
                     if (SkyNetworth.ready()) {
                        n.add("Pets", v);
                        continue;
                     }
                     if (p.has("heldItem") && !p.get("heldItem").isJsonNull()) {
                        v += PvNetworth.price(p.get("heldItem").getAsString());
                     }
                     if (p.has("skin") && !p.get("skin").isJsonNull()) {
                        v += PvNetworth.price("PET_SKIN_" + p.get("skin").getAsString());
                     }
                     n.add("Pets", v);
                  }
               }
            }
            n.add("Purse", this.num("currencies.coin_purse"));
            JsonElement bank = this.prof().get("bank");
            if (bank != null && !bank.isJsonNull()) {
               n.add("Bank", bank.getAsDouble());
            }
            n.add("Bank", this.num("profile.bank_account"));
         } catch (Exception ignored) {
         }
         n.done();
         this.nw = n;
         this.nwProfile = this.profile;
         this.nwAt = System.currentTimeMillis();
      }
      return this.nw;
   }

   /** SkyCrypt's networth when it loads, else our own estimate. */
   private String networthLine() {
      double t = this.networth().total;
      return "§7Networth: §6" + String.format(Locale.ROOT, "%,.0f", t) + " §8(" + PvLevels.fmt(t) + (SkyNetworth.ready() ? ")" : ", loading prices...)");
   }

   private ItemStack networthPage(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      PvNetworth n = this.networth();
      int lw = (w - 8) / 3;
      List<String> lines = new ArrayList<>();
      lines.add(this.networthLine().replace("§7Networth: ", ""));

      lines.add("");
      List<Map.Entry<String, Double>> cats = new ArrayList<>(n.categories.entrySet());
      cats.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
      for (Map.Entry<String, Double> c : cats) {
         lines.add("§7" + c.getKey() + ": §6" + PvLevels.fmt(c.getValue()));
      }
      lines.add("");
      lines.add("§8Same method as SkyHelper (skyhelper-networth).");
      this.textBox(g, "Networth", x, y, lw, lines);
      int gx = x + lw + 8, gw = w - lw - 8;
      int cols = Math.max(1, (gw - 8) / 22);
      List<ItemStack> top = new ArrayList<>();
      for (PvNetworth.Valued v : n.top) {
         top.add(v.stack());
      }
      int rows = Math.max(1, (top.size() + cols - 1) / cols);
      this.box(g, "Most valuable items", gx, y, gw, 22 + rows * 20);
      ItemStack hov = this.grid(g, gx, y + 16, mx, my, top, cols);
      if (!hov.isEmpty()) {
         for (PvNetworth.Valued v : n.top) {
            if (v.stack() == hov) {
               this.fit(g, "§7" + hov.getHoverName().getString() + " §8= §6" + String.format(Locale.ROOT, "%,.0f", v.value()) + " coins", gx + 6, y + 26 + rows * 20, gw - 12, true);
            }
         }
      }
      return hov;
   }

   private void general(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      int side = (w - 16) * 3 / 8, mid = w - 2 * side - 16;
      JsonObject p = this.prof();
      // ---- left column: Info split into sections ----
      double sbXp = this.num("leveling.experience");
      long firstJoin = (long) this.num("profile.first_join");
      boolean cookie = at(this.member(), "profile.cookie_buff_active") instanceof JsonElement ce && ce.isJsonPrimitive() && ce.getAsBoolean();
      double avg = 0;
      int n = 0;
      for (String[] s : SKILLS) {
         if (!s[0].equals("runecrafting") && !s[0].equals("social") && !s[0].equals("hunting")) {
            avg += Math.min(PvLevels.skillCap(s[0]), Math.floor(this.skillLevel(s[0])));
            n++;
         }
      }
      double cata = PvLevels.level(this.num("dungeons.dungeon_types.catacombs.experience"), PvLevels.DUNGEON, 99, 200_000_000L);
      long slayerXp = 0;
      for (String[] b : SLAYERS) {
         slayerXp += (long) this.num("slayer.slayer_bosses." + b[0] + ".xp");
      }
      double kills = 0, deaths = 0;
      for (Map.Entry<String, JsonElement> e : this.obj("player_stats.kills").entrySet()) {
         kills += e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber() ? e.getValue().getAsDouble() : 0;
      }
      for (Map.Entry<String, JsonElement> e : this.obj("player_stats.deaths").entrySet()) {
         deaths += e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber() ? e.getValue().getAsDouble() : 0;
      }
      String power = at(this.member(), "accessory_bag_storage.selected_power") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "None";
      int members = p.get("members").getAsInt();
      List<List<String>> secs = List.of(
         List.of("§7SkyBlock Level: §b" + (int) (sbXp / 100) + " §8(" + (int) (sbXp % 100) + "/100)",
            "§7Profile: §f" + p.get("cute").getAsString() + " §8(" + p.get("mode").getAsString() + ", " + members + " member" + (members == 1 ? "" : "s") + ")",
            "§7First Join: §f" + (firstJoin > 0 ? new java.text.SimpleDateFormat("yyyy.MM.dd").format(new java.util.Date(firstJoin)) : "?"),
            "§7Cookie Buff: " + (cookie ? "§aActive" : "§cInactive")),
         List.of("§7Purse: §6" + String.format(Locale.ROOT, "%,.0f", this.num("currencies.coin_purse")),
            "§7Bank: §6" + (p.get("bank").isJsonNull() ? "§8API off" : String.format(Locale.ROOT, "%,.0f", p.get("bank").getAsDouble())),
            "§7Motes: §d" + String.format(Locale.ROOT, "%,.0f", this.num("currencies.motes_purse")),
            this.networthLine()),
         List.of("§7Skill Average: §a" + String.format(Locale.ROOT, "%.2f", n == 0 ? 0 : avg / n),
            "§7Catacombs: §c" + String.format(Locale.ROOT, "%.2f", cata),
            "§7Slayer XP: §5" + String.format(Locale.ROOT, "%,d", slayerXp),
            "§7Fairy Souls: §d" + (int) this.num("fairy_soul.total_collected"),
            "§7K/D: §f" + PvLevels.fmt(kills) + "/" + PvLevels.fmt(deaths) + " §8(" + String.format(Locale.ROOT, "%.2f", deaths == 0 ? kills : kills / deaths) + ")"),
         List.of("§7Magical Power: §b" + String.format(Locale.ROOT, "%,d", (int) this.num("accessory_bag_storage.highest_magical_power")),
            "§7Power Stone: §f" + power,
            "§7HOTM: §2" + (int) PvLevels.level(this.num("skill_tree.experience.mining"), new long[]{0, 3000, 9000, 25000, 60000, 100000, 150000, 210000, 290000, 400000}, 10, 0),
            "§7Powder: §2" + PvLevels.fmt(this.num("mining_core.powder_mithril") + this.num("mining_core.powder_spent_mithril"))
               + " §d" + PvLevels.fmt(this.num("mining_core.powder_gemstone") + this.num("mining_core.powder_spent_gemstone"))
               + " §b" + PvLevels.fmt(this.num("mining_core.powder_glacite") + this.num("mining_core.powder_spent_glacite"))));
      String[] titles = {"Profile", "Wealth", "Stats", "Gear & Mining"};
      int lines = 0;
      for (List<String> l : secs) {
         lines += l.size();
      }
      // spread the boxes over the full height: extra space goes between lines
      int gaps = (secs.size() - 1) * 6, fixed = secs.size() * 20;
      int lh = Math.max(10, Math.min(16, (h - gaps - fixed) / Math.max(1, lines)));
      int ly = y;
      for (int i = 0; i < secs.size(); i++) {
         List<String> l = secs.get(i);
         int bh = 20 + l.size() * lh;
         this.box(g, titles[i], x, ly, side, bh);
         int ty = ly + 18 + (lh - 10) / 2;
         for (String s : l) {
            this.fit(g, s, x + 6, ty, side - 12, true);
            ty += lh;
         }
         ly += bh + 6;
      }
      // ---- middle: player card, full height ----
      int mxx = x + side + 8;
      Draw.roundFill(g, mxx, y, mid, h, 4, 0x50000000);
      String name = Draw.title(this.data.get("name").getAsString());
      g.pose().pushMatrix();
      float sc = Math.min(1.5F, (mid - 8) / (float) Math.max(1, this.font.width(name)));
      g.pose().translate(mxx + mid / 2F, y + 10);
      g.pose().scale(sc, sc);
      g.text(this.font, name, -this.font.width(name) / 2, 0, 0xFFFFFFFF, true);
      g.pose().popMatrix();
      int top = y + 28, bot = y + h - 22;
      this.drawPlayer(g, mxx + 4, top, mid - 8, bot - top, mx, my);
      String cls = at(this.member(), "dungeons.selected_dungeon_class") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "No class";
      g.text(this.font, "§7" + cls, mxx + (mid - this.font.width(cls)) / 2, y + h - 14, 0xFFFFFFFF, true);
      // ---- right column: Skills / Slayer / Essence, spread over the height ----
      int rx = mxx + mid + 8, ry = y;
      String[] sv = new String[SKILLS.length], st = new String[SKILLS.length];
      for (int i = 0; i < SKILLS.length; i++) {
         sv[i] = String.valueOf((int) PvLevels.overflowLevel(this.skillXp(SKILLS[i][0]), PvLevels.skillTable(SKILLS[i][0]), PvLevels.skillCap(SKILLS[i][0])));
         st[i] = SKILLS[i][1] + " " + sv[i] + " (" + PvLevels.fmt(this.skillXp(SKILLS[i][0])) + " xp)";
      }
      String[] lv = new String[SLAYERS.length], lt = new String[SLAYERS.length];
      for (int i = 0; i < SLAYERS.length; i++) {
         double xp = this.num("slayer.slayer_bosses." + SLAYERS[i][0] + ".xp");
         lv[i] = String.valueOf(PvLevels.slayerLevel(SLAYERS[i][0], xp));
         lt[i] = SLAYERS[i][1] + " " + lv[i] + " (" + PvLevels.fmt(xp) + " xp)";
      }
      String[] ev = new String[ESSENCE.length], et = new String[ESSENCE.length];
      for (int i = 0; i < ESSENCE.length; i++) {
         double v = this.num("currencies.essence." + ESSENCE[i] + ".current");
         ev[i] = PvLevels.fmt(v);
         et[i] = nice(ESSENCE[i]) + " Essence: " + String.format(Locale.ROOT, "%,.0f", v);
      }
      int h1 = this.chipsHeight(sv, side), h2 = this.chipsHeight(lv, side), h3 = this.chipsHeight(ev, side);
      int spare = Math.max(0, h - (h1 + h2 + h3 + 3 * 22 + 12)) / 3;
      this.box(g, "Skills", rx, ry, side, 22 + h1 + spare);
      this.chips(g, rx, ry + 18 + spare / 2, side, SKILL_ICONS, sv, st, mx, my);
      ry += 28 + h1 + spare;
      this.box(g, "Slayer", rx, ry, side, 22 + h2 + spare);
      this.chips(g, rx, ry + 18 + spare / 2, side, SLAYER_ICONS, lv, lt, mx, my);
      ry += 28 + h2 + spare;
      this.box(g, "Essence", rx, ry, side, 22 + h3 + spare);
      this.chips(g, rx, ry + 18 + spare / 2, side, ESSENCE_ICONS, ev, et, mx, my);
   }

   /** 3D model with the real skin; if that fails, a flat front view drawn from the skin texture; else the head. */
   private void drawPlayer(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      java.util.UUID id = PvSkin.parse(this.data.has("uuid") ? this.data.get("uuid").getAsString() : "");
      net.minecraft.client.player.RemotePlayer model = null;
      try {
         model = PvSkin.model(id, this.data.get("name").getAsString());
      } catch (Throwable t) {
         this.modelBroken = true;
         org.slf4j.LoggerFactory.getLogger("vibeaddons").warn("PV model failed", t);
      }
      if (model != null && !this.modelBroken) {
         try {
            int size = Math.max(20, Math.min(h * 30 / 72, w * 30 / 36));
            net.minecraft.client.gui.screens.inventory.InventoryScreen.extractEntityInInventoryFollowsMouse(g, x, y, x + w, y + h, size, 0.0625F, mx, my, model);
            return;
         } catch (Throwable t) {
            this.modelBroken = true;
            org.slf4j.LoggerFactory.getLogger("vibeaddons").warn("PV model render failed", t);
         }
      }
      net.minecraft.world.entity.player.PlayerSkin skin = PvSkin.skin(id);
      if (skin != null) {
         this.flatSkin(g, skin.body().texturePath(), x, y, w, h);
         return;
      }
      int s = Math.max(2, Math.min(w, h) / 24);
      g.pose().pushMatrix();
      g.pose().translate(x + w / 2F - 8 * s, y + h / 2F - 8 * s);
      g.pose().scale(s, s);
      g.item(this.headItem(), 0, 0);
      g.pose().popMatrix();
   }

   /** Front view of a 64x64 skin: head, body, arms and legs, each with its outer layer. */
   private void flatSkin(GuiGraphicsExtractor g, net.minecraft.resources.Identifier tex, int x, int y, int w, int h) {
      int s = Math.max(1, Math.min(h / 32, w / 16));
      int ox = x + (w - 16 * s) / 2, oy = y + (h - 32 * s) / 2;
      int[][] parts = {
         {8, 8, 8, 8, 4, 0}, {20, 20, 8, 12, 4, 8}, {44, 20, 4, 12, 0, 8}, {36, 52, 4, 12, 12, 8}, {4, 20, 4, 12, 4, 20}, {20, 52, 4, 12, 8, 20},
         {40, 8, 8, 8, 4, 0}, {20, 36, 8, 12, 4, 8}, {44, 36, 4, 12, 0, 8}, {52, 52, 4, 12, 12, 8}, {4, 36, 4, 12, 4, 20}, {4, 52, 4, 12, 8, 20}};
      for (int[] p : parts) {
         g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, ox + p[4] * s, oy + p[5] * s, p[0], p[1], p[2] * s, p[3] * s, p[2], p[3], 64, 64);
      }
   }

   private int chipsHeight(String[] vals, int w) {
      int chipW = 0;
      for (String v : vals) {
         chipW = Math.max(chipW, 20 + this.font.width(v));
      }
      int per = Math.max(1, (w - 8) / (chipW + 3));
      return (vals.length + per - 1) / per * 20;
   }

   /** Armor + equipment column on the left, the item grid on the right, like the reference layout. */
   private ItemStack invPage(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my, List<ItemStack> list, int cols) {
      return this.invPage(g, x, y, w, mx, my, list, cols, "inventory.");
   }

   private ItemStack invPage(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my, List<ItemStack> list, int cols, String root) {
      List<ItemStack> armor = new ArrayList<>(this.items(root + "inv_armor.data"));
      java.util.Collections.reverse(armor);
      List<ItemStack> equip = this.items(root + "equipment_contents.data");
      List<ItemStack> side = new ArrayList<>();
      for (int i = 0; i < 4; i++) {
         side.add(i < armor.size() ? armor.get(i) : ItemStack.EMPTY);
         side.add(i < equip.size() ? equip.get(i) : ItemStack.EMPTY);
      }
      int rows = Math.max(1, (list.size() + cols - 1) / cols);
      int cell = Math.max(18, Math.min(34, Math.min((w - 34) / (cols + 2) - 2, (this.contentH - 24 - (y - this.py() - 8 + this.scroll)) / Math.max(4, rows) - 2)));
      int step = cell + 2;
      int sideW = 2 * step + 8, gridW = cols * step + 8;
      int ox = x + Math.max(0, (w - sideW - 12 - gridW) / 2);
      Draw.roundFill(g, ox, y + 2, sideW, 4 * step + 8, 4, 0x50000000);
      ItemStack hov = this.grid(g, ox, y + 2, mx, my, side, 2, cell);
      int gx = ox + sideW + 12;
      Draw.roundFill(g, gx, y + 2, gridW, rows * step + 8 + (list.size() == 36 ? 5 : 0), 4, 0x50000000);
      return this.or(hov, this.grid(g, gx, y + 2, mx, my, list, cols, cell));
   }

   private List<ItemStack> riftInv() {
      List<ItemStack> inv = this.items("rift.inventory.inv_contents.data");
      if (inv.size() < 36) {
         return inv;
      }
      List<ItemStack> out = new ArrayList<>(inv.subList(9, 36));
      out.addAll(inv.subList(0, 9));
      return out;
   }

   private List<ItemStack> backpacks() {
      List<ItemStack> out = new ArrayList<>();
      for (int i = 0; i < 18; i++) {
         out.addAll(this.items("inventory.backpack_contents." + i + ".data"));
      }
      return out;
   }

   private void counts(List<String> l, String path, String title) {
      JsonObject o = this.obj(path);
      if (o.isEmpty()) {
         l.add("§8No data for this profile.");
         return;
      }
      List<Map.Entry<String, JsonElement>> list = new ArrayList<>(o.entrySet());
      list.removeIf(e -> !e.getValue().isJsonPrimitive() || !e.getValue().getAsJsonPrimitive().isNumber());
      list.sort((a, b) -> Double.compare(b.getValue().getAsDouble(), a.getValue().getAsDouble()));
      double sum = 0;
      for (Map.Entry<String, JsonElement> e : list) {
         sum += e.getValue().getAsDouble();
      }
      l.add(title + " §f" + PvLevels.fmt(sum));
      l.add("");
      for (Map.Entry<String, JsonElement> e : list) {
         l.add("§f" + nice(e.getKey()) + " §7" + PvLevels.fmt(e.getValue().getAsDouble()));
      }
   }

   private int size(String path) {
      JsonElement e = at(this.member(), path);
      return e != null && e.isJsonArray() ? e.getAsJsonArray().size() : 0;
   }

   private void overview(List<String> l) {
      JsonObject p = this.prof();
      double sbXp = this.num("leveling.experience");
      double avg = 0;
      int n = 0;
      for (String[] s : SKILLS) {
         if (!s[0].equals("runecrafting") && !s[0].equals("social") && !s[0].equals("hunting")) {
            avg += Math.floor(this.skillLevel(s[0]));
            n++;
         }
      }
      double cata = PvLevels.level(this.num("dungeons.dungeon_types.catacombs.experience"), PvLevels.DUNGEON, 99, 200_000_000L);
      l.add("§7SkyBlock Level §b" + (int) (sbXp / 100) + " §8(" + (int) (sbXp % 100) + "/100)");
      l.add("§7Profile §f" + p.get("cute").getAsString() + " §8(" + p.get("mode").getAsString() + ", " + p.get("members").getAsInt() + " member" + (p.get("members").getAsInt() == 1 ? "" : "s") + ")");
      l.add("");
      l.add("§7Purse §6" + PvLevels.fmt(this.num("currencies.coin_purse")));
      l.add("§7Bank §6" + (p.get("bank").isJsonNull() ? "§8API off" : PvLevels.fmt(p.get("bank").getAsDouble())));
      l.add("§7Motes §d" + PvLevels.fmt(this.num("currencies.motes_purse")));
      l.add("");
      l.add("§7Skill Average §a" + String.format(Locale.ROOT, "%.2f", n == 0 ? 0 : avg / n));
      l.add("§7Catacombs §c" + String.format(Locale.ROOT, "%.2f", cata));
      int slayerXp = 0;
      for (Map.Entry<String, JsonElement> e : this.obj("slayer.slayer_bosses").entrySet()) {
         JsonElement xp = e.getValue().getAsJsonObject().get("xp");
         slayerXp += xp == null ? 0 : xp.getAsInt();
      }
      l.add("§7Slayer XP §5" + PvLevels.fmt(slayerXp));
      l.add("§7Fairy Souls §d" + (int) this.num("fairy_soul.total_collected"));
      l.add("§7Magical Power §b" + (int) this.num("accessory_bag_storage.highest_magical_power"));
      String power = at(this.member(), "accessory_bag_storage.selected_power") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "None";
      l.add("§7Power Stone §f" + power);
      l.add("§7Heart of the Mountain §2" + (int) PvLevels.level(this.num("skill_tree.experience.mining"), new long[]{0, 3000, 9000, 25000, 60000, 100000, 150000, 210000, 290000, 400000}, 10, 0));
      l.add("§7Mithril Powder §2" + PvLevels.fmt(this.num("mining_core.powder_mithril") + this.num("mining_core.powder_spent_mithril"))
         + " §7Gemstone §d" + PvLevels.fmt(this.num("mining_core.powder_gemstone") + this.num("mining_core.powder_spent_gemstone"))
         + " §7Glacite §b" + PvLevels.fmt(this.num("mining_core.powder_glacite") + this.num("mining_core.powder_spent_glacite")));
   }

   private void skills(GuiGraphicsExtractor g, int x, int y, int w) {
      int colW = (w - 12) / 2;
      this.box(g, "Skills §7(with overflow XP)", x, y, w, 22 + ((SKILLS.length + 1) / 2) * 30);
      for (int i = 0; i < SKILLS.length; i++) {
         String id = SKILLS[i][0];
         int bx = x + 6 + (i % 2) * (colW + 2);
         int by = y + 18 + (i / 2) * 30;
         double xp = this.skillXp(id);
         int cap = PvLevels.skillCap(id);
         double lvl = PvLevels.overflowLevel(xp, PvLevels.skillTable(id), cap);
         int whole = (int) lvl;
         boolean maxed = whole >= cap;
         this.icon(g, SKILL_ICONS[i], bx, by + 2);
         String head = "§f" + SKILLS[i][1] + " " + (maxed ? "§6" + cap + (whole > cap ? " §d(+" + (whole - cap) + ")" : "") : "§b" + whole);
         String xpS = "§7" + PvLevels.fmt(xp) + " xp";
         int xw = this.font.width(xpS);
         this.fit(g, head, bx + 19, by, colW - 30 - xw, true);
         g.text(this.font, xpS, bx + colW - 8 - xw, by, 0xFFFFFFFF, true);
         this.bar(g, bx + 19, by + 11, colW - 28, maxed ? 1 : lvl - whole);
         if (maxed) {
            double over = PvLevels.overflowXp(xp, PvLevels.skillTable(id), cap);
            this.fit(g, "§dOverflow: §f" + PvLevels.fmt(over) + " xp §8(lvl " + String.format(Locale.ROOT, "%.2f", lvl) + ")", bx + 19, by + 17, colW - 28, false);
         }
      }
   }

   private List<ItemStack> inventory() {
      List<ItemStack> inv = this.items("inventory.inv_contents.data");
      if (inv.size() < 36) {
         return inv;
      }
      // Hypixel stores the hotbar first; show it below the main inventory like the game does.
      List<ItemStack> out = new ArrayList<>(inv.subList(9, 36));
      out.addAll(inv.subList(0, 9));
      return out;
   }

   private ItemStack gear(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      ItemStack hov = ItemStack.EMPTY;
      List<ItemStack> armor = new ArrayList<>(this.items("inventory.inv_armor.data"));
      java.util.Collections.reverse(armor);
      List<ItemStack> equip = this.items("inventory.equipment_contents.data");
      List<ItemStack> weapons = new ArrayList<>();
      for (ItemStack s : this.items("inventory.inv_contents.data")) {
         String lore = s.isEmpty() || s.get(net.minecraft.core.component.DataComponents.LORE) == null ? "" : s.get(net.minecraft.core.component.DataComponents.LORE).lines().toString();
         if (lore.contains("SWORD") || lore.contains("BOW") || lore.contains("WAND") || lore.contains("PICKAXE") || lore.contains("DRILL") || lore.contains("ROD")
            || lore.contains("AXE") || lore.contains("HOE") || lore.contains("SHOVEL") || lore.contains("DUNGEON")) {
            weapons.add(s);
         }
      }
      int cols = 6;
      int cell = Math.max(18, Math.min(36, (w - 24 - 3 * 8) / (cols + 2) - 2));
      int step = cell + 2;
      int colW = step + 8;
      int ww = w - 2 * colW - 16;
      int bh = 18 + 4 * step + 8;
      this.box(g, "Armor", x, y, colW, bh);
      hov = this.or(hov, this.grid(g, x, y + 16, mx, my, armor, 1, cell));
      this.box(g, "Equipment", x + colW + 8, y, colW, bh);
      hov = this.or(hov, this.grid(g, x + colW + 8, y + 16, mx, my, equip, 1, cell));
      int wc = Math.max(1, (ww - 8) / step);
      int wr = Math.max(1, (weapons.size() + wc - 1) / wc);
      this.box(g, "Weapons & Tools §7(" + weapons.size() + ")", x + 2 * colW + 16, y, ww, Math.max(bh, 18 + wr * step + 8));
      hov = this.or(hov, this.grid(g, x + 2 * colW + 16, y + 16, mx, my, weapons, wc, cell));
      // Active pet and wardrobe slot under the panels
      int ly = y + Math.max(bh, 18 + wr * step + 8) + 8;
      String pet = "None";
      JsonElement arr = at(this.member(), "pets_data.pets");
      if (arr != null && arr.isJsonArray()) {
         for (JsonElement e : arr.getAsJsonArray()) {
            JsonObject p = e.getAsJsonObject();
            if (p.has("active") && p.get("active").getAsBoolean() && p.has("type")) {
               pet = rarity(p.has("tier") ? p.get("tier").getAsString() : "") + nice(p.get("type").getAsString());
            }
         }
      }
      this.textBox(g, "Loadout", x, ly, w, List.of(
         "§7Active Pet: " + pet,
         "§7Wardrobe Slot: §f" + (int) this.num("inventory.wardrobe_equipped_slot"),
         "§7Power Stone: §f" + (at(this.member(), "accessory_bag_storage.selected_power") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "None")));
      return hov;
   }

   private ItemStack or(ItemStack a, ItemStack b) {
      return a.isEmpty() ? b : a;
   }

   private ItemStack grid(GuiGraphicsExtractor g, int x, int y, int mx, int my, List<ItemStack> list, int cols) {
      return this.grid(g, x, y, mx, my, list, cols, 18);
   }

   /** Item grid with square cells of size s (items scale up with the cell). */
   private ItemStack grid(GuiGraphicsExtractor g, int x, int y, int mx, int my, List<ItemStack> list, int cols, int s) {
      ItemStack hov = ItemStack.EMPTY;
      if (list.isEmpty()) {
         g.text(this.font, "§8Nothing here, or the player has this API off.", x + 4, y + 4, 0xFFFFFFFF, false);
         return hov;
      }
      int step = s + 2;
      for (int i = 0; i < list.size(); i++) {
         int sx = x + 4 + (i % cols) * step;
         int sy = y + 4 + (i / cols) * step + (cols == 9 && list.size() == 36 && i >= 27 ? 5 : 0);
         Draw.roundFill(g, sx, sy, s, s, 3, 0x40000000);
         ItemStack st = list.get(i);
         if (!st.isEmpty()) {
            float k = (s - 2) / 16F;
            g.pose().pushMatrix();
            g.pose().translate(sx + 1, sy + 1);
            g.pose().scale(k, k);
            g.item(st, 0, 0);
            g.itemDecorations(this.font, st, 0, 0);
            g.pose().popMatrix();
            if (mx >= sx && mx < sx + s && my >= sy && my < sy + s) {
               g.fill(sx + 1, sy + 1, sx + s - 1, sy + s - 1, 0x40FFFFFF);
               hov = st;
            }
         }
      }
      return hov;
   }

   // ----- paged inventories, accessories, bestiary, crimson isle -----
   private List<List<ItemStack>> chunks(List<ItemStack> all, int size) {
      List<List<ItemStack>> out = new ArrayList<>();
      for (int i = 0; i < all.size(); i += size) {
         out.add(all.subList(i, Math.min(all.size(), i + size)));
      }
      return out;
   }

   /** A row of numbered page buttons on top, then the chosen page as an inventory. */
   private ItemStack paged(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my, List<List<ItemStack>> pages, List<ItemStack> icons, Item fallback) {
      if (pages.isEmpty()) {
         return this.invPage(g, x, y, w, mx, my, List.of(), 9);
      }
      this.pageIdx = Math.min(this.pageIdx, pages.size() - 1);
      int bw = 22, per = Math.max(1, (w + 2) / (bw + 2));
      int rows = (pages.size() + per - 1) / per;
      ItemStack hov = ItemStack.EMPTY;
      for (int i = 0; i < pages.size(); i++) {
         int n = Math.min(per, pages.size() - (i / per) * per);
         int bx = x + (w - n * (bw + 2)) / 2 + (i % per) * (bw + 2), by = y + (i / per) * (bw + 2);
         boolean sel = i == this.pageIdx, h = this.in(mx, my, bx, by, bw, bw);
         Draw.roundFill(g, bx, by, bw, bw, 3, sel ? Theme.accent(0.55F) : h ? 0x50FFFFFF : 0x40000000);
         ItemStack ic = icons != null && i < icons.size() && !icons.get(i).isEmpty() ? icons.get(i) : new ItemStack(fallback);
         g.item(ic, bx + 3, by + 3);
         String num = String.valueOf(i + 1);
         g.text(this.font, num, bx + bw - 2 - this.font.width(num), by + bw - 9, 0xFFFFFFFF, true);
         if (h && icons != null && i < icons.size() && !icons.get(i).isEmpty()) {
            hov = icons.get(i);
         }
         int idx = i;
         this.zones.add(new Zone(bx, by - 0, bw, bw, () -> this.pageIdx = idx));
      }
      int top = rows * (bw + 2) + 4;
      return this.or(hov, this.invPage(g, x, y + top, w, mx, my, pages.get(this.pageIdx), 9));
   }

   private ItemStack backpackPage(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      List<List<ItemStack>> pages = new ArrayList<>();
      List<ItemStack> icons = new ArrayList<>();
      for (int i = 0; i < 18; i++) {
         if (at(this.member(), "inventory.backpack_contents." + i + ".data") == null) {
            continue;
         }
         pages.add(this.items("inventory.backpack_contents." + i + ".data"));
         List<ItemStack> ic = this.items("inventory.backpack_icons." + i + ".data");
         icons.add(ic.isEmpty() ? ItemStack.EMPTY : ic.get(0));
      }
      return this.paged(g, x, y, w, mx, my, pages, icons, Items.CHEST);
   }

   private ItemStack accessories(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      int mp = (int) this.num("accessory_bag_storage.highest_magical_power");
      String power = at(this.member(), "accessory_bag_storage.selected_power") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "None";
      StringBuilder tuning = new StringBuilder();
      for (Map.Entry<String, JsonElement> t : this.obj("accessory_bag_storage.tuning.slot_0").entrySet()) {
         if (t.getValue().isJsonPrimitive() && t.getValue().getAsJsonPrimitive().isNumber() && t.getValue().getAsInt() > 0) {
            tuning.append(nice(t.getKey())).append(" ").append(t.getValue().getAsInt()).append("  ");
         }
      }
      List<ItemStack> acc = this.items("inventory.bag_contents.talisman_bag.data");
      int count = 0;
      for (ItemStack s : acc) {
         count += s.isEmpty() ? 0 : 1;
      }
      int bw = (w - 16) / 3;
      this.box(g, "Magical Power", x, y, bw, 32);
      this.fit(g, "§b" + String.format(Locale.ROOT, "%,d", mp) + " Magical Power", x + 6, y + 18, bw - 12, true);
      this.box(g, "Power Stone", x + bw + 8, y, bw, 32);
      this.fit(g, "§f" + power + "  §7(" + count + " accessories)", x + bw + 14, y + 18, bw - 12, true);
      this.box(g, "Tuning", x + 2 * bw + 16, y, bw, 32);
      this.fit(g, tuning.isEmpty() ? "§8None" : "§a" + tuning.toString().trim(), x + 2 * bw + 22, y + 18, bw - 12, true);
      return this.invPage(g, x, y + 38, w, mx, my, acc, 9);
   }

   private void crimson(GuiGraphicsExtractor g, int x, int y, int w) {
      int bw = (w - 16) / 3;
      String[][] dojo = {{"mob_kb", "Force"}, {"wall_jump", "Stamina"}, {"archer", "Mastery"}, {"sword_swap", "Swiftness"}, {"snake", "Discipline"}, {"lock_head", "Tenacity"}, {"fireball", "Control"}};
      List<String> dl = new ArrayList<>();
      int total = 0;
      for (String[] d : dojo) {
         int pts = (int) this.num("nether_island_player_data.dojo.dojo_points_" + d[0]);
         total += pts;
         dl.add("§7" + d[1] + ": §f" + pts + " " + dojoGrade(pts));
      }
      dl.add("§7Total: §f" + total + " §6(" + belt(total) + ")");
      this.textBox(g, "Dojo Stats", x, y, bw, dl);
      String[][] tiers = {{"none", "Basic"}, {"hot", "Hot"}, {"burning", "Burning"}, {"fiery", "Fiery"}, {"infernal", "Infernal"}};
      List<String> kl = new ArrayList<>();
      int runs = 0;
      for (String[] t : tiers) {
         int c = (int) this.num("nether_island_player_data.kuudra_completed_tiers." + t[0]);
         runs += c;
         kl.add("§7" + t[1] + ": §f" + c);
      }
      kl.add("§7Total Runs: §f" + runs);
      this.textBox(g, "Kuudra Stats", x + bw + 8, y, bw, kl);
      String faction = at(this.member(), "nether_island_player_data.selected_faction") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "None";
      this.textBox(g, "Reputation", x + 2 * bw + 16, y, bw, List.of(
         "§7Faction: §f" + faction,
         "§5Mage: §f" + PvLevels.fmt(this.num("nether_island_player_data.mages_reputation")),
         "§cBarbarian: §f" + PvLevels.fmt(this.num("nether_island_player_data.barbarians_reputation"))));
   }

   private static String dojoGrade(int p) {
      return p >= 1000 ? "§6(S)" : p >= 800 ? "§a(A)" : p >= 600 ? "§9(B)" : p >= 400 ? "§e(C)" : p >= 200 ? "§c(D)" : p > 0 ? "§7(F)" : "";
   }

   private static String belt(int t) {
      return t >= 7000 ? "Black Belt" : t >= 6000 ? "Brown Belt" : t >= 4000 ? "Blue Belt" : t >= 2000 ? "Green Belt" : t >= 1000 ? "Yellow Belt" : "White Belt";
   }

   // Bestiary: islands from the NEU repo's constants/bestiary.json, kills from the profile.
   private ItemStack bestiary(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      List<PvBestiary.Island> islands = PvBestiary.islands();
      if (islands.isEmpty()) {
         this.fit(g, "§7Loading bestiary data... (needs the Item List repo)", x + 4, y + 4, w - 160, false);
         return ItemStack.EMPTY;
      }
      JsonObject kills = this.obj("bestiary.kills");
      String q = this.mobSearch.getValue().trim().toLowerCase(Locale.ROOT);
      ItemStack hov = ItemStack.EMPTY;
      if (q.isEmpty() && this.island == null) {
         int got = 0, all = 0;
         for (PvBestiary.Island is : islands) {
            for (PvBestiary.Mob m : is.mobs()) {
               all += PvBestiary.maxTier(m);
               got += PvBestiary.tier(m, PvBestiary.kills(m, kills));
            }
         }
         this.fit(g, "§7Bestiary Level §a" + String.format(Locale.ROOT, "%.1f", got / 10.0) + " §8(" + got + "/" + all + " tiers)  §7Click an island to open it.", x + 4, y + 4, w - 160, true);
         int cols = Math.max(1, (w + 6) / 130), cw = (w - (cols - 1) * 6) / cols;
         for (int i = 0; i < islands.size(); i++) {
            PvBestiary.Island is = islands.get(i);
            int bx = x + (i % cols) * (cw + 6), by = y + 22 + (i / cols) * 40;
            int done = 0, maxed = 0;
            for (PvBestiary.Mob m : is.mobs()) {
               int t = PvBestiary.tier(m, PvBestiary.kills(m, kills));
               done += t;
               maxed += t >= PvBestiary.maxTier(m) ? 1 : 0;
            }
            int tot = 0;
            for (PvBestiary.Mob m : is.mobs()) {
               tot += PvBestiary.maxTier(m);
            }
            boolean h = this.in(mx, my, bx, by, cw, 36);
            Draw.roundFill(g, bx, by, cw, 36, 4, h ? 0x50FFFFFF : 0x40000000);
            g.item(is.icon(), bx + 4, by + 4);
            this.fit(g, "§f" + is.name(), bx + 24, by + 5, cw - 28, true);
            this.fit(g, "§7" + maxed + "/" + is.mobs().size() + " maxed", bx + 24, by + 16, cw - 28, true);
            this.bar(g, bx + 4, by + 29, cw - 8, tot == 0 ? 0 : done / (double) tot);
            String key = is.key();
            this.zones.add(new Zone(bx, by, cw, 36, () -> {
               this.island = key;
               this.scroll = 0;
            }));
         }
         return hov;
      }
      List<PvBestiary.Mob> mobs = new ArrayList<>();
      String title = "Search: " + q;
      for (PvBestiary.Island is : islands) {
         if (!q.isEmpty() || is.key().equals(this.island)) {
            if (q.isEmpty()) {
               title = is.name();
            }
            for (PvBestiary.Mob m : is.mobs()) {
               if (q.isEmpty() || m.plain().toLowerCase(Locale.ROOT).contains(q)) {
                  mobs.add(m);
               }
            }
         }
      }
      // back button
      boolean bh = this.in(mx, my, x, y + 2, 50, 14);
      Draw.roundFill(g, x, y + 2, 50, 14, 3, bh ? Theme.accent(0.55F) : 0x50000000);
      g.text(this.font, "◀ Back", x + 6, y + 5, 0xFFFFFFFF, true);
      this.zones.add(new Zone(x, y + 2, 50, 14, () -> {
         this.island = null;
         this.mobSearch.setValue("");
         this.scroll = 0;
      }));
      this.fit(g, "§f" + title + " §7(" + mobs.size() + " mobs)", x + 56, y + 5, w - 220, true);
      int cols = Math.max(1, (w + 6) / 150), cw = (w - (cols - 1) * 6) / cols;
      for (int i = 0; i < mobs.size(); i++) {
         PvBestiary.Mob m = mobs.get(i);
         int bx = x + (i % cols) * (cw + 6), by = y + 22 + (i / cols) * 40;
         long k = PvBestiary.kills(m, kills);
         int t = PvBestiary.tier(m, k), max = PvBestiary.maxTier(m);
         long next = PvBestiary.next(m, t);
         Draw.roundFill(g, bx, by, cw, 36, 4, t >= max ? 0x40FFC94D : 0x40000000);
         g.item(m.icon(), bx + 4, by + 4);
         this.fit(g, m.name() + " §7" + t + "/" + max, bx + 24, by + 5, cw - 28, true);
         this.fit(g, "§7Kills: §f" + PvLevels.fmt(k) + (t >= max ? " §6Maxed" : " §8/ " + PvLevels.fmt(next)), bx + 24, by + 16, cw - 28, true);
         this.bar(g, bx + 4, by + 29, cw - 8, t >= max ? 1 : next == 0 ? 0 : k / (double) next);
         if (this.in(mx, my, bx, by, cw, 36)) {
            hov = m.icon();
         }
      }
      return hov;
   }

   // ----- panel pages -----
   private static final int GREEN = 0xFF55FF55, GOLD = 0xFFFFC94D;

   /** A thin progress bar; full bars turn gold. */
   private void bar(GuiGraphicsExtractor g, int x, int y, int w, double frac) {
      Draw.roundFill(g, x, y, w, 3, 1, 0x40FFFFFF);
      int fw = (int) (w * Math.max(0, Math.min(1, frac)));
      if (fw > 0) {
         Draw.roundFill(g, x, y, Math.max(2, fw), 3, 1, frac >= 1 ? GOLD : GREEN);
      }
   }

   /** Draws a titled box holding text lines; returns its height. */
   private int textBox(GuiGraphicsExtractor g, String title, int x, int y, int w, List<String> lines) {
      int h = 20 + lines.size() * 10;
      this.box(g, title, x, y, w, h);
      int ly = y + 18;
      for (String l : lines) {
         this.fit(g, l, x + 6, ly, w - 12, true);
         ly += 10;
      }
      return h;
   }

   private void dungeons(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      int bw = (w - 16) / 3;
      double cataXp = this.num("dungeons.dungeon_types.catacombs.experience");
      double cata = PvLevels.level(cataXp, PvLevels.DUNGEON, 99, 200_000_000L);
      String[] classes = {"healer", "mage", "berserk", "archer", "tank"};
      double clsAvg = 0;
      for (String c : classes) {
         clsAvg += PvLevels.level(this.num("dungeons.player_classes." + c + ".experience"), PvLevels.DUNGEON, 50, 0);
      }
      int runs = 0;
      for (int f = 0; f <= 7; f++) {
         runs += (int) this.num("dungeons.dungeon_types.catacombs.tier_completions." + f) + (int) this.num("dungeons.dungeon_types.master_catacombs.tier_completions." + f);
      }
      double secrets = this.num("dungeons.secrets");
      String sel = at(this.member(), "dungeons.selected_dungeon_class") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "None";
      this.textBox(g, "Dungeon Info", x, y, bw, List.of(
         "§7Class Average: §e" + String.format(Locale.ROOT, "%.2f", clsAvg / 5),
         "§7Selected Class: §f" + sel,
         "§7Secrets: §f" + PvLevels.fmt(secrets),
         "§7Secrets/Run: §f" + String.format(Locale.ROOT, "%.2f", runs == 0 ? 0 : secrets / runs),
         "§7Total Runs: §f" + PvLevels.fmt(runs)));
      // Levels with bars
      int lx = x + bw + 8;
      this.box(g, "Dungeon Levels", lx, y, bw, 20 + 6 * 16);
      int ly = y + 18;
      this.fit(g, "§cCatacombs: " + (int) cata, lx + 6, ly, bw - 12, true);
      this.bar(g, lx + 6, ly + 10, bw - 12, cata >= 50 ? 1 : cata - (int) cata);
      ly += 16;
      for (String c : classes) {
         double lv = PvLevels.level(this.num("dungeons.player_classes." + c + ".experience"), PvLevels.DUNGEON, 50, 0);
         this.fit(g, (nice(c).equals(sel) ? "§a" : "§7") + nice(c) + ": " + (int) lv, lx + 6, ly, bw - 12, true);
         this.bar(g, lx + 6, ly + 10, bw - 12, lv >= 50 ? 1 : lv - (int) lv);
         ly += 16;
      }
      // Runs table
      int rx = lx + bw + 8;
      List<String> rows = new ArrayList<>();
      String[] fl = {"Entrance", "Bonzo", "Scarf", "Professor", "Thorn", "Livid", "Sadan", "Necron"};
      int tc = 0, tm = 0;
      for (int f = 0; f <= 7; f++) {
         int comps = (int) this.num("dungeons.dungeon_types.catacombs.tier_completions." + f);
         int mc = f == 0 ? 0 : (int) this.num("dungeons.dungeon_types.master_catacombs.tier_completions." + f);
         tc += comps;
         tm += mc;
         rows.add("§7" + fl[f] + "|§a" + comps + "|§c" + (f == 0 ? "-" : String.valueOf(mc)));
      }
      rows.add("§fTotal|§a" + tc + "|§c" + tm);
      int h = 30 + rows.size() * 10;
      this.box(g, "Dungeon Runs", rx, y, bw, h);
      int c1 = rx + bw / 2, c2 = rx + bw * 3 / 4;
      g.text(this.font, "§7Cata", c1 - this.font.width("Cata") / 2, y + 18, 0xFFFFFFFF, true);
      g.text(this.font, "§7Master", c2 - this.font.width("Master") / 2, y + 18, 0xFFFFFFFF, true);
      int ry = y + 29;
      for (String r : rows) {
         String[] p = r.split("\\|");
         this.fit(g, p[0], rx + 6, ry, bw / 2 - 18, true);
         g.text(this.font, p[1], c1 - this.font.width(p[1]) / 2 + 2, ry, 0xFFFFFFFF, true);
         g.text(this.font, p[2], c2 - this.font.width(p[2]) / 2 + 2, ry, 0xFFFFFFFF, true);
         ry += 10;
      }
      // Fastest S+ times under the tables
      List<String> best = new ArrayList<>();
      for (int f = 1; f <= 7; f++) {
         best.add("§7F" + f + " §b" + PvLevels.time((long) this.num("dungeons.dungeon_types.catacombs.fastest_time_s_plus." + f))
            + "  §7M" + f + " §b" + PvLevels.time((long) this.num("dungeons.dungeon_types.master_catacombs.fastest_time_s_plus." + f)));
      }
      this.textBox(g, "Fastest S+", x, y + 80, bw, best);
   }

   private void slayers(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      int bw = (w - 16) / 3, bh = Math.max(92, (this.contentH - 8) / 2);
      for (int i = 0; i < SLAYERS.length; i++) {
         int bx = x + (i % 3) * (bw + 8), by = y + (i / 3) * (bh + 8);
         String[] b = SLAYERS[i];
         double xp = this.num("slayer.slayer_bosses." + b[0] + ".xp");
         int lvl = PvLevels.slayerLevel(b[0], xp);
         this.box(g, b[2] + b[1], bx, by, bw, bh);
         this.icon(g, SLAYER_ICONS[i], bx + 6, by + 18);
         this.fit(g, "§7Level §f" + lvl, bx + 26, by + 18, bw - 32, true);
         this.fit(g, "§7XP §d" + PvLevels.fmt(xp), bx + 26, by + 28, bw - 32, true);
         int kills = 0;
         StringBuilder t1 = new StringBuilder(), t2 = new StringBuilder();
         for (int t = 0; t < 5; t++) {
            int k = (int) this.num("slayer.slayer_bosses." + b[0] + ".boss_kills_tier_" + t);
            kills += k;
            (t < 3 ? t1 : t2).append("§7T").append(t + 1).append(" §f").append(PvLevels.fmt(k)).append("  ");
         }
         this.fit(g, t1.toString(), bx + 6, by + 44, bw - 12, true);
         this.fit(g, t2.toString(), bx + 6, by + 54, bw - 12, true);
         this.fit(g, "§7Total Kills §f" + PvLevels.fmt(kills), bx + 6, by + 66, bw - 12, true);
         this.bar(g, bx + 6, by + 80, bw - 12, lvl >= 9 ? 1 : (lvl / 9.0));
      }
   }

   private void pets(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      JsonElement arr = at(this.member(), "pets_data.pets");
      List<JsonObject> pets = new ArrayList<>();
      if (arr != null && arr.isJsonArray()) {
         arr.getAsJsonArray().forEach(e -> pets.add(e.getAsJsonObject()));
      }
      pets.removeIf(p -> !p.has("type") || !p.has("tier") || !p.has("exp"));
      pets.sort((a, b) -> Double.compare(b.get("exp").getAsDouble(), a.get("exp").getAsDouble()));
      if (pets.isEmpty()) {
         this.fit(g, "§8No pets.", x + 4, y + 4, w, false);
         return;
      }
      int cols = Math.max(2, w / 150), cw = (w - (cols - 1) * 4) / cols, chh = 36;
      this.box(g, "Pets §7(" + pets.size() + ")", x, y, w, 20 + ((pets.size() + cols - 1) / cols) * (chh + 4));
      for (int i = 0; i < pets.size(); i++) {
         JsonObject p = pets.get(i);
         int px = x + 4 + (i % cols) * (cw + 2) - 2, py = y + 18 + (i / cols) * (chh + 4);
         String type = p.get("type").getAsString(), tier = p.get("tier").getAsString();
         int max = type.equals("GOLDEN_DRAGON") || type.equals("JADE_DRAGON") ? 200 : 100;
         int lvl = PvLevels.petLevel(p.get("exp").getAsDouble(), tier, max);
         boolean active = p.has("active") && p.get("active").getAsBoolean();
         boolean hov = this.in(mx, my, px, py, cw - 4, chh);
         Draw.roundFill(g, px, py, cw - 4, chh, 3, active ? Theme.accent(0.40F) : hov ? 0x40FFFFFF : 0x30000000);
         String skin = p.has("skin") && !p.get("skin").isJsonNull() ? p.get("skin").getAsString() : null;
         int candy = p.has("candyUsed") ? p.get("candyUsed").getAsInt() : 0;
         g.item(petIcon(type, tier, skin), px + 4, py + 4);
         this.fit(g, rarity(tier) + nice(type), px + 24, py + 4, cw - 32, true);
         this.fit(g, "§7Lvl " + lvl + (active ? " §a(active)" : "") + (candy > 0 ? " §dCandy " + candy : "") + (skin != null ? " §b✦" : ""), px + 24, py + 15, cw - 32, true);
         this.bar(g, px + 4, py + 29, cw - 12, lvl >= max ? 1 : (double) lvl / max);
         if (hov) {
            String held = p.has("heldItem") && !p.get("heldItem").isJsonNull() ? nice(p.get("heldItem").getAsString().replace("PET_ITEM_", "")) : "None";
            g.setTooltipForNextFrame(this.font, List.of(Component.literal(rarity(tier) + nice(type) + " §7[Lvl " + lvl + "]").getVisualOrderText(),
               Component.literal("§7XP: §f" + PvLevels.fmt(p.get("exp").getAsDouble())).getVisualOrderText(),
               Component.literal("§7Held item: §f" + held).getVisualOrderText(),
               Component.literal("§7Pet candy used: §f" + candy + "§8/10").getVisualOrderText(),
               Component.literal("§7Skin: §f" + (skin == null ? "None" : nice(skin))).getVisualOrderText()), mx, my);
         }
      }
   }

   private static final String[] RARITIES = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};
   private final Map<String, ItemStack> petIcons = new java.util.HashMap<>();

   /** The pet's item from the item repo (PET_ID;rarity), wearing its pet skin's head texture if it has one. */
   private ItemStack petIcon(String type, String tier, String skin) {
      return this.petIcons.computeIfAbsent(type + tier + skin, k -> {
         int r = java.util.Arrays.asList(RARITIES).indexOf(tier);
         com.vibeaddons.features.itemlist.ItemRepo.Entry e = null;
         for (int i = Math.max(0, r); i >= 0 && e == null; i--) {
            e = com.vibeaddons.features.itemlist.ItemRepo.get(type + ";" + i);
         }
         ItemStack s = e != null ? e.stack().copy() : new ItemStack(Items.BONE);
         if (skin != null) {
            com.vibeaddons.features.itemlist.ItemRepo.Entry se = com.vibeaddons.features.itemlist.ItemRepo.get("PET_SKIN_" + skin);
            if (se != null && se.texture != null) {
               s = new ItemStack(Items.PLAYER_HEAD);
               s.set(net.minecraft.core.component.DataComponents.PROFILE, net.minecraft.world.item.component.ResolvableProfile.createResolved(new com.mojang.authlib.GameProfile(
                  java.util.UUID.nameUUIDFromBytes(se.texture.getBytes(java.nio.charset.StandardCharsets.UTF_8)), "VibePv",
                  new com.mojang.authlib.properties.PropertyMap(com.google.common.collect.ImmutableMultimap.of("textures", new com.mojang.authlib.properties.Property("textures", se.texture))))));
            }
         }
         return s;
      });
   }

   private static Item itemFor(String id) {
      String k = id.toLowerCase(Locale.ROOT).replace(":", "_");
      Item it = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(k));
      return it == null || it == Items.AIR ? Items.PAPER : it;
   }

   private void collections(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      PvCollections.load();
      JsonObject have = this.obj("collection");
      if (have.isEmpty()) {
         this.fit(g, "§8Collections API is off for this player.", x + 4, y + 4, w, false);
         return;
      }
      Map<String, List<PvCollections.Coll>> cats;
      synchronized (PvCollections.CATEGORIES) {
         cats = new java.util.LinkedHashMap<>(PvCollections.CATEGORIES);
      }
      if (cats.isEmpty()) {
         this.fit(g, "§7Loading collection tiers...", x + 4, y + 4, w, false);
         return;
      }
      int colW = (w - 8) / 2, cy = y;
      for (Map.Entry<String, List<PvCollections.Coll>> cat : cats.entrySet()) {
         List<PvCollections.Coll> list = cat.getValue();
         int rows = (list.size() + 1) / 2;
         this.box(g, cat.getKey(), x, cy, w, 20 + rows * 22);
         for (int i = 0; i < list.size(); i++) {
            PvCollections.Coll c = list.get(i);
            int ix = x + 6 + (i % 2) * (colW + 4), iy = cy + 18 + (i / 2) * 22;
            long amt = have.has(c.id()) ? have.get(c.id()).getAsLong() : 0;
            int tier = 0;
            while (tier < c.tiers().length && amt >= c.tiers()[tier]) {
               tier++;
            }
            boolean maxed = tier >= c.tiers().length;
            this.icon(g, itemFor(c.id()), ix, iy);
            String right = maxed ? "§6Maxed" : String.format(Locale.ROOT, "§7%.1f%% to %d", 100.0 * amt / c.tiers()[tier], tier + 1);
            int rw = this.font.width(right);
            this.fit(g, "§f" + c.name() + ": §e" + PvLevels.fmt(amt), ix + 19, iy + 1, colW - 30 - rw, true);
            g.text(this.font, right, ix + colW - 8 - rw, iy + 1, 0xFFFFFFFF, true);
            this.bar(g, ix + 19, iy + 12, colW - 28, maxed ? 1 : (double) amt / c.tiers()[tier]);
         }
         cy += 24 + rows * 22;
      }
   }

   private void rift(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      int bw = (w - 16) / 3;
      this.textBox(g, "Rift Stats", x, y, bw, List.of(
         "§7Motes: §d" + PvLevels.fmt(this.num("currencies.motes_purse")),
         "§7Lifetime Motes: §d" + PvLevels.fmt(this.num("player_stats.rift.lifetime_motes_earned")),
         "§7Burgers: §6" + (int) this.num("rift.castle.grubber_stacks") + "§8/5"));
      int souls = this.size("rift.enigma.found_souls");
      this.box(g, "Enigma Souls", x + bw + 8, y, bw, 40);
      this.fit(g, "§5" + souls + "§8/52", x + bw + 14, y + 18, bw - 12, true);
      this.bar(g, x + bw + 14, y + 30, bw - 12, souls / 52.0);
      int charms = this.size("rift.gallery.secured_trophies");
      this.box(g, "Timecharms", x + 2 * bw + 16, y, bw, 40);
      this.fit(g, "§a" + charms + "§8/8", x + 2 * bw + 22, y + 18, bw - 12, true);
      this.bar(g, x + 2 * bw + 22, y + 30, bw - 12, charms / 8.0);
   }

   // ----- input -----
   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
      double mx = e.x(), my = e.y();
      int x = this.px(), y = this.py(), by = this.barY();
      if (this.pickerOpen) {
         int n = this.profiles.size();
         int ly = by - 2 - n * 16;
         for (int i = 0; i < n; i++) {
            if (this.in(mx, my, x, ly + i * 16, 100, 16)) {
               this.profile = i;
               this.scroll = 0;
            }
         }
         this.pickerOpen = false;
         return true;
      }
      if (this.in(mx, my, x, by, 100, 18)) {
         this.pickerOpen = true;
         return true;
      }
      for (Zone z : new ArrayList<>(this.zones)) {
         if (this.in(mx, my, z.x(), z.y(), z.w(), z.h())) {
            z.run().run();
            return true;
         }
      }
      for (int i = 0; i < TABS.length; i++) {
         if (this.in(mx, my, x + 4 + i * (TAB + 2), y - TAB, TAB, TAB)) {
            this.tab = i;
            this.sub = 0;
            this.pageIdx = 0;
            this.island = null;
            this.scroll = 0;
            return true;
         }
      }
      Tab t = TABS[this.tab];
      if (t.subs().length > 1) {
         for (int i = 0; i < t.subs().length; i++) {
            if (this.in(mx, my, x - TAB, y + 8 + i * (TAB + 2), TAB, TAB)) {
               this.sub = i;
               this.pageIdx = 0;
               this.island = null;
               this.scroll = 0;
               return true;
            }
         }
      }
      return super.mouseClicked(e, dbl);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      this.scroll = Math.max(0, Math.min(3000, this.scroll - (int) (sy * 12)));
      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      if (e.isEscape()) {
         this.onClose();
         return true;
      }
      if (this.nameBox != null && this.nameBox.isFocused() && (e.key() == 257 || e.key() == 335)) {
         String n = this.nameBox.getValue().trim();
         if (n.matches("[A-Za-z0-9_]{1,16}")) {
            ProfileViewer.INSTANCE.open(n);
         }
         return true;
      }
      return super.keyPressed(e);
   }

   @Override
   public void removed() {
      if (this.textOn) {
         this.textOn = false;
         com.vibeaddons.core.util.Compat.stopTextInput(this);
      }
      super.removed();
   }

   @Override
   public void onClose() {
      Minecraft.getInstance().gui.setScreen(null);
   }
}
