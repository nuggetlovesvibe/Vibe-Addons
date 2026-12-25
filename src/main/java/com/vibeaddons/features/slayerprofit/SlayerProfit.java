package com.vibeaddons.features.slayerprofit;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.HudStyle;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemvalue.ItemValue;
import com.vibeaddons.features.profittracker.ProfitTracker;
import com.vibeaddons.features.tunnelmaps.Area;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;

/**
 * Slayer Profit Tracker: drops counted separately per boss type (Revenant drops only go to Revenant, and so on),
 * bosses done, spawn costs paid, priced with Item Value's cheapest price (instant sell / lowest BIN).
 * A "Reset" button above the player inventory resets the shown boss's session.
 */
public final class SlayerProfit extends Feature {
   private static final String[] BOSSES = {
      "Revenant Horror", "Tarantula Broodfather", "Sven Packmaster", "Voidgloom Seraph", "Inferno Demonlord", "Riftstalker Bloodfiend"
   };
   private static final String[] SHORT = {"Revenant", "Tarantula", "Sven", "Voidgloom", "Blaze", "Vampire"};
   /** Spawn cost in coins per tier (I..V). Vampire is paid in motes, so it costs no coins. */
   private static final long[][] COST = {
      {2_000, 7_500, 20_000, 50_000, 100_000},
      {2_000, 7_500, 20_000, 50_000, 100_000},
      {2_000, 7_500, 20_000, 50_000, 0},
      {2_000, 7_500, 20_000, 50_000, 0},
      {10_000, 25_000, 60_000, 150_000, 0},
      {0, 0, 0, 0, 0}
   };
   private static final Pattern SACK_LINE = Pattern.compile("^\\s*([+-])([\\d,]+) (.+?) \\(.+\\)\\s*$");
   /** Drops can land a few seconds after the quest completes. */
   private static final long GRACE_MS = 15_000L;
   /** Each boss's own drops (SkyHanni-REPO SlayerProfitTrackerItems.json, refreshed from the web at start). */
   private static volatile String[][] DROPS = {
      {"ATTRIBUTE_SHARD_EXPERIENCE;1", "ATTRIBUTE_SHARD_LIFE_RECOVERY;1", "ATTRIBUTE_SHARD_MIDAS_TOUCH;1", "ATTRIBUTE_SHARD_ROTTEN_PICKAXE;1", "ATTRIBUTE_SHARD_SLAYER_DISCOUNT;1", "ATTRIBUTE_SHARD_UNDEAD_ESSENCE;1", "BEHEADED_HORROR", "DYE_MATCHA", "FESTERING_MAGGOT", "FOUL_FLESH", "GHOUL;3", "GHOUL;4", "GOLD_INGOT", "GOLDEN_POWDER", "REVENANT_CATALYST", "REVENANT_FLESH", "REVENANT_FRAGMENT", "REVENANT_VISCERA", "ROTTEN_FLESH", "SCYTHE_BLADE", "SEVERED_HAND", "SHARD_OF_THE_SHREDDED", "SMITE;6", "SMITE;7", "SNAKE_RUNE;1", "UNDEAD_CATALYST", "WARDEN_HEART", "ZOMBIE_SLAYER_RUNE;1"},
      {"ARACHNE_KEEPER_FRAGMENT", "ATTRIBUTE_SHARD_ARACHNO;1", "ATTRIBUTE_SHARD_ARACHNO_RESISTANCE;1", "ATTRIBUTE_SHARD_COCOON_CHANCE;1", "ATTRIBUTE_SHARD_SLAYER_DISCOUNT;1", "ATTRIBUTE_SHARD_SPIDER_ESSENCE;1", "BANE_OF_ARTHROPODS;6", "BITE_RUNE;1", "BONE", "BURNING_EYE", "DARKNESS_WITHIN_RUNE;1", "DIGESTED_MOSQUITO", "DYE_BRICK_RED", "ENSNARED_SNAIL", "FLY_SWATTER", "PRIMORDIAL_EYE", "SHRIVELED_WASP", "SPIDER_CATALYST", "SPIDER_EYE", "SPIDERS_DEN_TOP_TRAVEL_SCROLL", "STRING", "TARANTULA;3", "TARANTULA;4", "TARANTULA_CATALYST", "TARANTULA_FRAGMENT", "TARANTULA_SILK", "TARANTULA_TALISMAN", "TARANTULA_WEB", "TOXIC_ARROW_POISON", "VIAL_OF_VENOM"},
      {"ATTRIBUTE_SHARD_ANIMAL_RESISTANCE;1", "ATTRIBUTE_SHARD_COMBO;1", "ATTRIBUTE_SHARD_FRAGMENT_EXTRACT;1", "ATTRIBUTE_SHARD_SLAYER_DISCOUNT;1", "BONE", "BOWL_OF_FRESH_AIR", "BUTCHER;6", "COUTURE_RUNE;1", "CRITICAL;6", "DYE_CELESTE", "EVER_REGENERATING_HEART", "FURBALL", "GOLDEN_TOOTH", "GRIZZLY_BAIT", "HAMSTER_WHEEL", "HOUND;3", "HOUND;4", "NATURE_SPIRIT", "OVERFLUX_CAPACITOR", "PARK_CAVE_TRAVEL_SCROLL", "PET_ITEM_FORAGING_SKILL_BOOST_EPIC", "PLASMA_NUCLEUS", "POINTY_EYE", "RED_CLAW_EGG", "SLAYENT_RING", "SOUL_OF_THE_OMEGA", "SPIRIT_RUNE;1", "SVEN_FRAGMENT", "WEAK_WOLF_CATALYST", "WOLF_TALISMAN", "WOLF_TOOTH"},
      {"ATTRIBUTE_SHARD_ENDER;1", "ATTRIBUTE_SHARD_ENDER_RESISTANCE;1", "ATTRIBUTE_SHARD_SLAYER_DISCOUNT;1", "BIG_BRAIN;3", "DRAGON_RUNE;1", "DYE_BYZANTIUM", "ENCHANT_RUNE;1", "ENCHANTED_ENDER_PEARL", "ENDER_PEARL", "ENDER_SLAYER;7", "ENDERMAN;0", "ENDERMAN;1", "ENDERMAN;2", "ENDERMAN;3", "ENDERMAN;4", "ENDERMAN_CORTEX_REWRITER", "ENDERSNAKE_RUNE;1", "ENDSTONE_IDOL", "ETHERWARP_MERGER", "EXCEEDINGLY_RARE_ENDER_ARTIFACT_UPGRADER", "HANDY_BLOOD_CHALICE", "HAZMAT_ENDERMAN", "JUDGEMENT_CORE", "MANA_STEAL;1", "NULL_ATOM", "NULL_SPHERE", "PET_SKIN_ENDERMAN_SLAYER", "POCKET_ESPRESSO_MACHINE", "SINFUL_DICE", "SMARTY_PANTS;1", "SUMMONING_EYE", "TRANSMISSION_TUNER", "TWILIGHT_ARROW_POISON", "VOIDGLOOM_FRAGMENT"},
      {"ARCHFIEND_DICE", "ARROW_BUNDLE_MAGMA", "ATTRIBUTE_SHARD_ATTACK_SPEED;1", "ATTRIBUTE_SHARD_SLAYER_DISCOUNT;1", "BLAZE_ASHES", "BLAZE_ROD", "BLAZE_ROD_DISTILLATE", "CORRUPTED_NETHER_STAR", "CRUDE_GABAGOOL_DISTILLATE", "DERELICT_ASHE", "DYE_CYCLAMEN", "DYE_FLAME", "ENCHANTED_BLAZE_POWDER", "FIERY_BURST_RUNE;1", "FINE_OPAL_GEM", "FIRE_ASPECT;3", "FLAWED_OPAL_GEM", "ULTIMATE_REITERATE;1", "HIGH_CLASS_ARCHFIEND_DICE", "INFERNO_FRAGMENT", "KELVIN_INVERTER", "LAVATEARS_RUNE;1", "MAGMA_CREAM_DISTILLATE", "MANA_DISINTEGRATOR", "MILLENIA_OLD_BLAZE_ASHES", "NETHER_STALK_DISTILLATE", "NETHERRACK_LOOKING_SUNSHADE", "SCORCHED_BOOKS", "SCORCHED_POWER_CRYSTAL", "SHARPNESS;7", "SMOLDERING;1", "SMOLDERING;6", "SWORD_OF_BAD_HEALTH", "ULTIMATE_REITERATE;1", "WILSON_ENGINEERING_PLANS", "WISP_POTION"},
      {"BUBBA_BLISTER", "CHOCOLATE_CHIP", "COVEN_SEAL", "DYE_SANGRIA", "ENCHANTED_BOOK_BUNDLE_QUANTUM", "ENCHANTED_BOOK_BUNDLE_THE_ONE", "GUARDIAN_LUCKY_BLOCK", "HEMOVIBE", "MCGRUBBER_BURGER", "SOULTWIST_RUNE;1", "UNFANGED_VAMPIRE_PART", "VAMPIRIC_MELON"}
   };
   public static final SlayerProfit INSTANCE = new SlayerProfit();

   static final class Session {
      Map<String, long[]> drops = new LinkedHashMap<>();
      Map<String, String> names = new HashMap<>();
      long bosses;
      long spent;
      long activeMs;
   }

   /** Saved to disk (slayerprofit_data.json) so both survive restarts. */
   public static final class Data {
      public Session[] session;
      public Session[] overall;
   }

   private Session[] sessions = new Session[BOSSES.length];
   private Session[] overall = new Session[BOSSES.length];
   private boolean dirty;
   private int[] toggle = new int[4];
   /** Boss type shown and credited with drops; -1 = none yet. */
   private int boss = -1;
   private int tier;
   private boolean quest;
   private long questEnd;
   /** Last quest start, kill or drop. */
   private long lastActivity;
   private boolean spawned;
   private String xpLine = "";
   private long lastXpGain;
   private boolean chargePending;
   private boolean counted;
   private Map<String, Integer> lastInv;
   private boolean screenWasOpen;
   private long lastTick;
   private int[] button = new int[4];
   /** Mouse x/y and button offset when the press started; null = not dragging. */
   private double[] drag;
   private boolean dragMoved;

   private SlayerProfit() {
      super("slayerprofit", "Slayer Profit Tracker", "Tracks drops, bosses done and spawn costs for each slayer boss on its own", Category.SLAYERS, false);
      for (int i = 0; i < this.sessions.length; i++) {
         this.sessions[i] = new Session();
         this.overall[i] = new Session();
      }
   }

   private void loadData() {
      Data d = JsonConfig.load("slayerprofit_data", Data.class, Data::new);
      for (int i = 0; i < BOSSES.length; i++) {
         if (d.session != null && i < d.session.length && d.session[i] != null) this.sessions[i] = fix(d.session[i]);
         if (d.overall != null && i < d.overall.length && d.overall[i] != null) this.overall[i] = fix(d.overall[i]);
      }
   }

   private static Session fix(Session s) {
      if (s.drops == null) s.drops = new LinkedHashMap<>();
      if (s.names == null) s.names = new HashMap<>();
      return s;
   }

   private void saveData() {
      Data d = new Data();
      d.session = this.sessions;
      d.overall = this.overall;
      JsonConfig.save("slayerprofit_data", d);
      this.dirty = false;
   }

   /** Both the session and the overall totals of a boss. */
   private Session[] both(int b) {
      this.dirty = true;
      return new Session[]{this.sessions[b], this.overall[b]};
   }

   private Session view(int b) {
      return c().overallView ? this.overall[b] : this.sessions[b];
   }

   @Override
   public String icon() {
      return "$";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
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
      loadDrops();
      this.loadData();
      HudPos def = new HudPos();
      def.copy(new Config().pos);
      HudLayout.register(new PosElement("Slayer Profit", () -> c().pos, def, () -> this.size(this.lines(true))[0], () -> this.size(this.lines(true))[1],
         g -> this.draw(g, true), () -> c().save(), this::isEnabled));
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("slayer_profit"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || this.boss < 0 || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         // Only while the boss is up or slayer XP is going up on the sidebar (1 minute window); the timer pauses with it.
         if (!this.slaying()) {
            return;
         }
         Config c = c();
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c.pos.x(w), c.pos.y(h));
         g.pose().scale(c.pos.scale, c.pos.scale);
         this.draw(g, false);
         g.pose().popMatrix();
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         long nowMs = System.currentTimeMillis();
         long dt = this.lastTick == 0L ? 0L : Math.min(1000L, nowMs - this.lastTick);
         this.lastTick = nowMs;
         if (!this.isEnabled() || mc.player == null || mc.level == null) {
            this.lastInv = null;
            return;
         }
         if (mc.player.tickCount % 10 == 0) {
            this.readSidebar();
         }
         if (this.boss >= 0 && this.quest && this.slaying()) {
            for (Session x : this.both(this.boss)) x.activeMs += dt;
         }
         if (this.dirty && mc.player.tickCount % 400 == 0) {
            this.saveData();
         }
         this.diffInventory(mc);
      });
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) {
            try {
               this.onChat(message);
            } catch (Exception ignored) {
            }
         }
      });
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!(screen instanceof InventoryScreen inv)) {
            return;
         }
         ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> {
            if (!this.showButton()) {
               return true;
            }
            int[] t = this.toggle;
            if (e.x() >= t[0] && e.x() < t[0] + t[2] && e.y() >= t[1] && e.y() < t[1] + t[3]) {
               c().overallView = !c().overallView;
               c().save();
               return false;
            }
            int[] b = this.button;
            if (e.x() >= b[0] && e.x() < b[0] + b[2] && e.y() >= b[1] && e.y() < b[1] + b[3]) {
               this.drag = new double[]{e.x(), e.y(), c().buttonX, c().buttonY};
               this.dragMoved = false;
               return false;
            }
            return true;
         });
         ScreenMouseEvents.allowMouseRelease(screen).register((s, e) -> {
            if (this.drag == null) {
               return true;
            }
            if (this.dragMoved) {
               c().save();
            } else {
               this.reset(this.boss);
            }
            this.drag = null;
            return false;
         });
         ScreenEvents.remove(screen).register(s -> this.drag = null);
      });
      com.vibeaddons.core.util.ContainerHooks.OVERLAYS.add((s, g, mx, my) -> {
         if (s instanceof InventoryScreen && this.showButton()) {
            this.drawButton(s, g, mx, my);
         }
      });
   }

   private boolean showButton() {
      return this.isEnabled() && c().resetButton && this.boss >= 0 && Skyblock.inSkyblock();
   }

   private void drawButton(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      Font f = Minecraft.getInstance().font;
      String label = "Reset " + SHORT[this.boss] + (c().overallView ? " overall" : " session");
      int w = f.width(label) + 8;
      int h = 12;
      if (this.drag != null) {
         double dx = mx - this.drag[0];
         double dy = my - this.drag[1];
         if (Math.abs(dx) + Math.abs(dy) > 2) {
            this.dragMoved = true;
         }
         if (this.dragMoved) {
            c().buttonX = (int)Math.round(this.drag[2] + dx);
            c().buttonY = (int)Math.round(this.drag[3] + dy);
         }
      }
      // Position is kept relative to the inventory's centre-top, so it stays put at any GUI scale / window size.
      int x = Math.max(0, Math.min(s.width - w, s.width / 2 - w / 2 + c().buttonX));
      int y = Math.max(0, Math.min(s.height - h, s.topPos - h - 2 + c().buttonY));
      this.button = new int[]{x, y, w, h};
      boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
      g.fill(x, y, x + w, y + h, hover ? 0xE0553311 : 0xC0101016);
      g.fill(x, y, x + w, y + 1, 0xFFFFAA00);
      g.text(f, label, x + 4, y + 2, hover ? 0xFFFFFF55 : 0xFFFFAA00, false);
      // Session / Overall switch right of the reset button.
      String tl = c().overallView ? "Overall" : "Session";
      int tw = f.width(tl) + 8;
      int tx = x + w + 2 + tw > s.width ? x - tw - 2 : x + w + 2;
      this.toggle = new int[]{tx, y, tw, h};
      boolean th = mx >= tx && mx < tx + tw && my >= y && my < y + h;
      g.fill(tx, y, tx + tw, y + h, th ? 0xE0553311 : 0xC0101016);
      g.fill(tx, y, tx + tw, y + 1, 0xFF55FFFF);
      g.text(f, tl, tx + 4, y + 2, th ? 0xFFFFFF55 : 0xFF55FFFF, false);
   }

   private boolean slaying() {
      return this.quest && (this.spawned || System.currentTimeMillis() - this.lastXpGain <= 60_000L);
   }

   private boolean idle() {
      return System.currentTimeMillis() - this.lastActivity > 300_000L;
   }

   void reset(int b) {
      if (b >= 0) {
         if (c().overallView) this.overall[b] = new Session();
         else this.sessions[b] = new Session();
         this.saveData();
      }
   }

   void resetAll() {
      for (int i = 0; i < this.sessions.length; i++) {
         this.sessions[i] = new Session();
         this.overall[i] = new Session();
      }
      this.saveData();
   }

   /** Drops count toward the current boss during its quest and a few seconds after it ends. */
   private boolean tracking() {
      return this.boss >= 0 && (this.quest || System.currentTimeMillis() - this.questEnd < GRACE_MS);
   }

   private void onChat(Component message) {
      String plain = Skyblock.strip(message.getString()).trim();
      if (plain.equals("SLAYER QUEST STARTED!")) {
         this.lastActivity = System.currentTimeMillis();
         this.chargePending = true;
         this.counted = false;
      } else if (plain.equals("SLAYER QUEST COMPLETE!") || plain.equals("NICE! SLAYER BOSS SLAIN!")) {
         if (!this.counted && this.boss >= 0) {
            for (Session x : this.both(this.boss)) x.bosses++;
            this.lastActivity = System.currentTimeMillis();
            this.counted = true;
         }
         this.questEnd = System.currentTimeMillis();
      } else if (plain.startsWith("[Sacks]") && this.tracking() && c().sacks) {
         this.onSacks(message);
      }
   }

   private void readSidebar() {
      boolean q = false;
      boolean sp = false;
      int b = -1;
      int t = 0;
      for (String raw : Area.sidebarLines()) {
         String l = Skyblock.strip(raw).trim();
         if (l.contains("Slay the boss")) {
            sp = true;
         }
         if ((l.endsWith("Combat XP") || l.endsWith("Kills")) && !l.equals(this.xpLine)) {
            if (!this.xpLine.isEmpty()) this.lastXpGain = System.currentTimeMillis();
            this.xpLine = l;
         }
         if (l.equalsIgnoreCase("Slayer Quest")) {
            q = true;
         }
         for (int i = 0; i < BOSSES.length; i++) {
            if (l.startsWith(BOSSES[i])) {
               b = i;
               t = roman(l.substring(BOSSES[i].length()).trim());
            }
         }
      }
      if (q && b >= 0) {
         this.boss = b;
         this.tier = t;
         if (this.chargePending) {
            this.chargePending = false;
            if (t >= 1 && t <= 5) {
               for (Session x : this.both(b)) x.spent += COST[b][t - 1];
            }
         }
      }
      if (this.quest && !q) {
         this.questEnd = System.currentTimeMillis();
      }
      this.quest = q && b >= 0;
      this.spawned = sp;
   }

   private static int roman(String s) {
      return switch (s) {
         case "I" -> 1;
         case "II" -> 2;
         case "III" -> 3;
         case "IV" -> 4;
         case "V" -> 5;
         default -> 0;
      };
   }

   private void add(String key, String name, long count) {
      if (count <= 0 || key == null || !this.tracking() || !isDrop(this.boss, key)) {
         return;
      }
      this.lastActivity = System.currentTimeMillis();
      for (Session s : this.both(this.boss)) {
         s.drops.computeIfAbsent(key, k -> new long[1])[0] += count;
         s.names.putIfAbsent(key, name);
      }
   }

   private static boolean isDrop(int boss, String key) {
      int semi = key.indexOf(';');
      String base = semi < 0 ? key : key.substring(0, semi);
      for (String d : DROPS[boss]) {
         if (d.equals(key) || d.equals(base) || d.startsWith(base + ";")
            || (key.equals("RUNE") || key.equals("UNIQUE_RUNE")) && d.endsWith("_RUNE;1")
            || key.equals("ATTRIBUTE_SHARD") && d.startsWith("ATTRIBUTE_SHARD")) {
            return true;
         }
      }
      return false;
   }

   private static void loadDrops() {
      java.util.concurrent.CompletableFuture.runAsync(() -> {
         try {
            java.net.http.HttpResponse<String> r = com.vibeaddons.core.util.Http.CLIENT.send(java.net.http.HttpRequest.newBuilder(
               java.net.URI.create("https://raw.githubusercontent.com/hannibal002/SkyHanni-REPO/main/constants/SlayerProfitTrackerItems.json"))
               .timeout(java.time.Duration.ofSeconds(20)).header("User-Agent", "VibeAddons").GET().build(),
               java.net.http.HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() != 200) return;
            com.google.gson.JsonObject o = new com.google.gson.Gson().fromJson(r.body(), com.google.gson.JsonObject.class).getAsJsonObject("slayers");
            String[][] out = DROPS.clone();
            for (int i = 0; i < BOSSES.length; i++) {
               if (o.has(BOSSES[i])) {
                  List<String> l = new ArrayList<>();
                  o.getAsJsonArray(BOSSES[i]).forEach(e -> l.add(e.getAsString()));
                  out[i] = l.toArray(new String[0]);
               }
            }
            DROPS = out;
         } catch (Exception ignored) {
         }
      });
   }

   private void diffInventory(Minecraft mc) {
      if (mc.gui.screen() != null) {
         this.screenWasOpen = true;
         return;
      }
      Map<String, Integer> now = new HashMap<>();
      Map<String, String> names = new HashMap<>();
      for (int i = 0; i < 36; i++) {
         ItemStack st = mc.player.getInventory().getItem(i);
         if (st.isEmpty()) {
            continue;
         }
         String key = ItemValue.priceKey(st);
         if (key == null) {
            continue;
         }
         now.merge(key, st.getCount(), Integer::sum);
         names.putIfAbsent(key, Skyblock.strip(st.getHoverName().getString()));
      }
      if (this.lastInv != null && !this.screenWasOpen && c().inventory) {
         for (Map.Entry<String, Integer> e : now.entrySet()) {
            int before = this.lastInv.getOrDefault(e.getKey(), 0);
            if (e.getValue() > before) {
               this.add(e.getKey(), names.get(e.getKey()), e.getValue() - before);
            }
         }
      }
      this.screenWasOpen = false;
      this.lastInv = now;
   }

   private void onSacks(Component message) {
      List<Component> hovers = new ArrayList<>();
      collectHovers(message, hovers);
      Map<String, String> ids = ProfitTracker.names();
      for (Component hover : hovers) {
         for (String line : Skyblock.strip(hover.getString()).split("\n")) {
            Matcher m = SACK_LINE.matcher(line);
            if (!m.find() || !m.group(1).equals("+")) {
               continue;
            }
            String name = m.group(3).trim();
            String id = ids == null ? null : ids.get(name.toLowerCase(Locale.ROOT));
            if (id == null) {
               id = name.toUpperCase(Locale.ROOT).replace(' ', '_');
            }
            this.add(id, name, Long.parseLong(m.group(2).replace(",", "")));
         }
      }
   }

   private static void collectHovers(Component c, List<Component> out) {
      HoverEvent ev = c.getStyle().getHoverEvent();
      if (ev instanceof HoverEvent.ShowText st && !out.contains(st.value())) {
         out.add(st.value());
      }
      for (Component s : c.getSiblings()) {
         collectHovers(s, out);
      }
   }

   // ---------------------------------------------------------------- drawing

   /** 5780 -> 5.8k, 950 -> 950. */
   static String amount(long n) {
      if (n < 1000) return Long.toString(n);
      double v = n;
      String s = v >= 1e6 ? String.format(Locale.ROOT, "%.1fM", v / 1e6) : String.format(Locale.ROOT, "%.1fk", v / 1e3);
      return s.replace(".0", "");
   }

   static String coins(double v) {
      String sign = v < 0 ? "-" : "";
      v = Math.abs(v);
      if (v >= 1e9) return sign + String.format(Locale.ROOT, "%.2fB", v / 1e9);
      if (v >= 1e6) return sign + String.format(Locale.ROOT, "%.2fM", v / 1e6);
      if (v >= 1e3) return sign + String.format(Locale.ROOT, "%.1fk", v / 1e3);
      return sign + String.format(Locale.ROOT, "%.0f", v);
   }

   private List<Object[]> lines(boolean preview) {
      Config c = c();
      int b = this.boss;
      Session s = b >= 0 ? this.view(b) : null;
      if (preview && (s == null || s.drops.isEmpty())) {
         b = 3;
         s = new Session();
         s.drops.put("NULL_SPHERE", new long[]{212});
         s.names.put("NULL_SPHERE", "Null Sphere");
         s.drops.put("SUMMONING_EYE", new long[]{1});
         s.names.put("SUMMONING_EYE", "Summoning Eye");
         s.bosses = 14;
         s.spent = 700_000;
         s.activeMs = 1_520_000L;
      }
      List<Object[]> items = new ArrayList<>();
      double total = 0.0;
      for (Map.Entry<String, long[]> e : s.drops.entrySet()) {
         double v = ItemValue.unitPrice(e.getKey(), false) * e.getValue()[0];
         total += v;
         items.add(new Object[]{e.getKey(), e.getValue()[0], v});
      }
      items.sort((x, y) -> Double.compare((double)y[2], (double)x[2]));
      List<Object[]> out = new ArrayList<>();
      out.add(new Object[]{SHORT[b] + " Profit" + (c.overallView ? " §b(Overall)" : "") + (this.tier > 0 && b == this.boss ? " §7(T" + this.tier + ")" : ""), "", c.titleColor});
      int n = 0;
      for (Object[] it : items) {
         if (n++ >= c.maxItems) {
            break;
         }
         double v = (double)it[2];
         out.add(new Object[]{amount((long)it[1]) + "x " + s.names.getOrDefault((String)it[0], (String)it[0]),
            v > 0 ? " " + coins(v) : " ?", c.itemColor});
      }
      double profit = total - s.spent;
      out.add(new Object[]{"Bosses: ", String.format(Locale.ROOT, "%,d", s.bosses), c.itemColor});
      out.add(new Object[]{"Drops: ", coins(total), c.itemColor});
      out.add(new Object[]{"Spawn cost: ", "-" + coins(s.spent), c.itemColor});
      out.add(new Object[]{"Profit: ", coins(profit), c.totalColor});
      out.add(new Object[]{"Profit/hr: ", s.activeMs >= 60_000L ? coins(profit / (s.activeMs / 3_600_000.0)) + "/h" : "§7after 1m", c.totalColor});
      long sec = s.activeMs / 1000L;
      out.add(new Object[]{"Time: ", sec >= 3600 ? sec / 3600 + "h " + sec / 60 % 60 + "m" : sec / 60 + "m " + sec % 60 + "s", c.itemColor});
      if (s.bosses > 0) {
         out.add(new Object[]{"Per boss: ", coins(profit / s.bosses), c.totalColor});
      }
      return out;
   }

   private int[] size(List<Object[]> ls) {
      Font f = Minecraft.getInstance().font;
      int w = 0;
      for (Object[] l : ls) {
         w = Math.max(w, Fonts.width(f, (String)l[0]) + Fonts.width(f, (String)l[1]) + 6);
      }
      return new int[]{w + HudStyle.padX() * 2, HudStyle.lineBoxH() + (ls.size() - 1) * 10};
   }

   private void draw(GuiGraphicsExtractor g, boolean preview) {
      Config c = c();
      Font f = Minecraft.getInstance().font;
      List<Object[]> ls = this.lines(preview);
      int[] sz = this.size(ls);
      if (c.background || HudStyle.themed()) {
         HudStyle.box(g, sz[0], sz[1], c.background ? c.opacity : 0, c.outline, c.transparent);
      }
      int y = HudStyle.textY(HudStyle.lineBoxH());
      for (Object[] l : ls) {
         String label = (String)l[0];
         String value = (String)l[1];
         text(g, f, label, HudStyle.padX(), y, Colors.argb((int)l[2]), c.textShadow);
         if (!value.isEmpty()) {
            text(g, f, value, sz[0] - HudStyle.padX() - Fonts.width(f, value), y, Colors.argb(c.valueColor), c.textShadow);
         }
         y += 10;
      }
   }

   private static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color, boolean shadow) {
      if (HudStyle.themed()) {
         HudStyle.text(g, f, s, x, y, color);
      } else {
         Fonts.text(g, f, s, x, y, color, shadow);
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean inventory = true;
      public boolean sacks = true;
      public boolean resetButton = true;
      /** HUD shows all-time totals instead of the session. */
      public boolean overallView = false;
      public int buttonX = 0;
      public int buttonY = 0;
      public boolean onlyDuringQuest = false;
      public int maxItems = 8;
      public int titleColor = 6;
      public int itemColor = 7;
      public int valueColor = 14;
      public int totalColor = 10;
      public boolean background = true;
      public int opacity = 60;
      public boolean outline = true;
      /** No box or outline, just the content. */
      public boolean transparent = false;
      public boolean textShadow = true;
      public HudPos pos = new HudPos(0.78F, 0.45F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("slayerprofit", Config.class, Config::new);
            if (instance.pos == null) instance.pos = new Config().pos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("slayerprofit", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Slayer Profit Tracker", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Toggle("Show overall (all-time) totals", () -> c.overallView, v -> c.overallView = v));
         this.rows.add(new Link("Reset all bosses (session + overall)", () -> "Reset", () -> {
            INSTANCE.resetAll();
            return null;
         }));
         this.rows.add(new Header("Tracking"));
         this.rows.add(new Toggle("Items in your inventory", () -> c.inventory, v -> c.inventory = v));
         this.rows.add(new Toggle("Items sent to sacks", () -> c.sacks, v -> c.sacks = v));
         this.rows.add(new Toggle("Reset button in inventory", () -> c.resetButton, v -> c.resetButton = v));
         this.rows.add(new Link("Reset button position", () -> "Reset", () -> {
            c.buttonX = 0;
            c.buttonY = 0;
            return null;
         }));
         this.rows.add(new Header("HUD"));
         this.rows.add(new Toggle("Only during a slayer quest", () -> c.onlyDuringQuest, v -> c.onlyDuringQuest = v));
         this.rows.add(new Slider("Items shown", 0.0, 20.0, 1.0, () -> c.maxItems, v -> c.maxItems = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new ColorPicker("Title colour", () -> c.titleColor, v -> c.titleColor = v));
         this.rows.add(new ColorPicker("Item colour", () -> c.itemColor, v -> c.itemColor = v));
         this.rows.add(new ColorPicker("Value colour", () -> c.valueColor, v -> c.valueColor = v));
         this.rows.add(new ColorPicker("Total colour", () -> c.totalColor, v -> c.totalColor = v));
         this.rows.add(new Toggle("Transparent", () -> c.transparent, v -> c.transparent = v));
         this.rows.add(new Toggle("Background", () -> c.background, v -> c.background = v));
         this.rows.add(new Slider("Background opacity", 0.0, 100.0, 5.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
         this.rows.add(new Toggle("Text shadow", () -> c.textShadow, v -> c.textShadow = v));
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
