package com.vibeaddons.features.breakticks;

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
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ServerStats;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Break Ticks: how many ticks the block you're looking at takes to break with your SkyBlock mining speed
 * (ticks = 30 × strength ÷ speed, at least 4, or 1 when speed ≥ 60 × strength), plus a swipe countdown for ping gliding:
 * it starts the moment you start breaking (when the server starts counting) and hits 0 when the block is broken server-side,
 * so you can move on without waiting the extra round trip (your ping) for the break to show up.
 */
public final class BreakTicks extends Feature {
   public static final BreakTicks INSTANCE = new BreakTicks();
   private static final Pattern TAB_SPEED = Pattern.compile("Mining Speed:\\s*\\S?\\s*([\\d,]+)");

   private record Hard(String name, int strength) {
   }

   private static final Map<String, Hard> BLOCKS = new HashMap<>();
   private static final String[] GEM_COLORS = {"red", "orange", "purple", "lime", "light_blue", "yellow", "magenta", "white", "black", "blue", "brown", "green"};
   private static final String[] GEM_NAMES = {"Ruby", "Amber", "Amethyst", "Jade", "Sapphire", "Topaz", "Jasper", "Opal", "Onyx", "Aquamarine", "Citrine", "Peridot"};
   private static final int[] GEM_STRENGTH = {2300, 3000, 3000, 3000, 3000, 3800, 4800, 3000, 5200, 5200, 5200, 5200};

   static {
      put("Gray Mithril", 500, "gray_wool", "cyan_terracotta");
      put("Green Mithril", 800, "prismarine", "prismarine_bricks", "dark_prismarine");
      put("Blue Mithril", 1500, "light_blue_wool");
      put("Titanium", 2000, "polished_diorite");
      put("Glacite", 6000, "packed_ice");
      put("Umber", 5600, "terracotta", "brown_terracotta", "smooth_red_sandstone");
      put("Tungsten", 5600, "clay");
      put("Obsidian", 500, "obsidian");
      put("End Stone", 30, "end_stone");
      put("Netherrack", 4, "netherrack");
      put("Diamond Block", 50, "diamond_block");
      for (int i = 0; i < GEM_COLORS.length; i++) {
         put(GEM_NAMES[i] + " Gemstone", GEM_STRENGTH[i], GEM_COLORS[i] + "_stained_glass", GEM_COLORS[i] + "_stained_glass_pane");
      }
   }

   private static void put(String name, int strength, String... ids) {
      for (String id : ids) {
         BLOCKS.put(id, new Hard(name, strength));
      }
   }

   // Swipe countdown: started when you start breaking a block (the moment the server starts counting).
   private static BlockPos countPos;
   private static BlockState countState;
   private static long countStart;
   private static int countTicks;
   private static boolean swipeSounded;
   private static long swipeShownAt;

   private int tabSpeed = -1;
   private String blockName;
   private int strength;

   private BreakTicks() {
      super("breakticks", "Break Ticks", "How many ticks the block you look at takes to break, for ping gliding", Category.MINING, false);
   }

   @Override
   public String icon() {
      return "⏱";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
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
      HudPos def = new HudPos();
      def.copy(new Config().pos);
      HudLayout.register(new PosElement("Break Ticks", () -> c().pos, def, () -> this.size(true)[0], () -> this.size(true)[1],
         g -> this.draw(g, true), () -> c().save(), this::isEnabled));
      HudPos cdef = new HudPos();
      cdef.copy(new Config().countPos);
      HudLayout.register(new PosElement("Break Countdown", () -> c().countPos, cdef, () -> this.countSize(7)[0], () -> this.countSize(7)[1],
         g -> this.drawCount(g, 7), () -> c().save(), () -> this.isEnabled() && c().countdown && c().countBig));
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("swipe_countdown"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         int left = countdownLeft();
         if (!this.isEnabled() || !c().countdown || !c().countBig || mc.player == null || mc.gui.screen() instanceof HudEditorScreen || left == Integer.MIN_VALUE) {
            return;
         }
         Config c = c();
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c.countPos.x(w), c.countPos.y(h));
         g.pose().scale(c.countPos.scale, c.countPos.scale);
         this.drawCount(g, left);
         g.pose().popMatrix();
      });
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("break_ticks"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen || this.blockName == null) {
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
         if (!this.isEnabled() || mc.player == null || mc.level == null) {
            this.blockName = null;
            return;
         }
         if (mc.player.tickCount % 20 == 0) {
            this.readTab(mc);
         }
         HitResult hit = mc.hitResult;
         // Backup for the start-breaking hook: holding attack on a block starts (or switches) the countdown too.
         if (c().countdown && mc.gui.screen() == null) {
            boolean attacking = mc.options.keyAttack.isDown();
            if (attacking && hit instanceof BlockHitResult target && hit.getType() == HitResult.Type.BLOCK
               && (countPos == null || !countPos.equals(target.getBlockPos()))) {
               onStartBreaking(target.getBlockPos());
            } else if (!attacking && countPos != null && !c().keepOnRelease) {
               countPos = null;
            }
         }
         tickCountdown(mc);
         this.blockName = null;
         if (!holdingMiningTool(mc.player.getMainHandItem())) {
            countPos = null;
            return;
         }
         if (hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK) {
            BlockState st = mc.level.getBlockState(bh.getBlockPos());
            Hard hd = hardness(st);
            if (hd != null) {
               this.blockName = hd.name;
               this.strength = hd.strength;
            } else if (c().showUnknown) {
               this.blockName = st.getBlock().getName().getString();
               this.strength = 0;
            }
         }
      });
   }

   /**
    * A real mining tool: pickaxe, drill, gauntlet or shovel. On SkyBlock the item's own type decides, not the vanilla item
    * it is drawn as, so swords, staffs, wands and bows that happen to be shovels or pickaxes never count.
    */
   static boolean holdingMiningTool(net.minecraft.world.item.ItemStack st) {
      if (st == null || st.isEmpty()) {
         return false;
      }
      String id = com.vibeaddons.core.util.ItemData.id(st);
      List<String> lore = com.vibeaddons.core.util.ItemData.lore(st);
      if (id.isEmpty() && lore.isEmpty()) {
         // Plain vanilla item (not a SkyBlock item): trust the item tags.
         return st.is(net.minecraft.tags.ItemTags.PICKAXES) || st.is(net.minecraft.tags.ItemTags.SHOVELS);
      }
      // Rarity line at the bottom, e.g. "LEGENDARY DRILL" or "EPIC DUNGEON SWORD".
      String type = lore.isEmpty() ? "" : Skyblock.strip(lore.get(lore.size() - 1)).toUpperCase(Locale.ROOT);
      if (isWeaponWord(type)) {
         return false;
      }
      for (String line : lore) {
         if (Skyblock.strip(line).contains("Breaking Power")) {
            return true;
         }
      }
      return isToolWord(type) || isToolWord(id) && !isWeaponWord(id);
   }

   private static boolean isToolWord(String s) {
      String u = s.toUpperCase(Locale.ROOT);
      return u.contains("DRILL") || u.contains("PICKAXE") || u.contains("GAUNTLET") || u.contains("SHOVEL") || u.contains("SPADE");
   }

   private static boolean isWeaponWord(String s) {
      String u = s.toUpperCase(Locale.ROOT);
      return u.contains("SWORD") || u.contains("STAFF") || u.contains("WAND") || u.contains("SCEPTRE") || u.contains("BOW")
         || u.contains("DAGGER") || u.contains("ROD") || u.contains("HOE") || u.contains("AXE") && !u.contains("PICKAXE");
   }

   /** From the start-breaking hook: begins (or restarts) the countdown for this block. */
   public static void onStartBreaking(BlockPos pos) {
      Minecraft mc = Minecraft.getInstance();
      if (!INSTANCE.isEnabled() || !c().countdown || mc.level == null || mc.player == null || pos == null) {
         return;
      }
      if (!holdingMiningTool(mc.player.getMainHandItem())) {
         return;
      }
      BlockState st = mc.level.getBlockState(pos);
      if (pos.equals(countPos) && st == countState) {
         return; // same block, already counting
      }
      Hard hd = hardness(st);
      int t = hd == null ? -1 : ticks(hd.strength, INSTANCE.speed());
      if (t < 0) {
         countPos = null;
         return;
      }
      countPos = pos.immutable();
      countState = st;
      countTicks = t;
      countStart = System.nanoTime();
      swipeSounded = false;
      swipeShownAt = 0L;
   }

   public static void onStopBreaking() {
      if (!c().keepOnRelease) {
         countPos = null;
      }
   }

   /** One tick in milliseconds, slowed down when the server is lagging (TPS under 20). */
   private static double tickMs() {
      if (!c().tpsAdjust) {
         return 50.0;
      }
      float tps = ServerStats.tps();
      if (tps <= 0.0F) {
         return 50.0;
      }
      return 50.0 * 20.0 / Math.max(5.0F, Math.min(20.0F, tps));
   }

   /** Ticks left until you can swipe off, or Integer.MIN_VALUE when not counting. */
   private static int countdownLeft() {
      if (countPos == null) {
         return Integer.MIN_VALUE;
      }
      double tickMs = tickMs();
      double elapsed = (System.nanoTime() - countStart) / 1.0E6;
      double leftMs = (countTicks + c().offset) * tickMs - elapsed;
      return (int)Math.ceil(leftMs / tickMs);
   }

   private static void tickCountdown(Minecraft mc) {
      if (countPos == null) {
         return;
      }
      BlockState now = mc.level.getBlockState(countPos);
      int left = countdownLeft();
      if (left <= 0) {
         if (swipeShownAt == 0L) {
            swipeShownAt = System.currentTimeMillis();
         }
         if (!swipeSounded && c().swipeSound) {
            swipeSounded = true;
            mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
               net.minecraft.sounds.SoundEvents.NOTE_BLOCK_HAT.value(), 1.6F, 0.6F));
         }
      }
      // Stop once the block is gone, or a while after SWIPE was shown.
      if (now != countState && left <= 0 || swipeShownAt > 0L && System.currentTimeMillis() - swipeShownAt > 600L) {
         countPos = null;
      }
   }

   private static boolean miningIsland() {
      if (Skyblock.inIsland("Dwarven Mines", "Crystal Hollows", "Mineshaft", "Gold Mine", "Deep Caverns")) {
         return true;
      }
      String a = Skyblock.area().toLowerCase(Locale.ROOT);
      return a.contains("mines") || a.contains("crystal") || a.contains("glacite") || a.contains("mineshaft") || a.contains("dwarven")
         || a.contains("jungle") || a.contains("goblin") || a.contains("precursor") || a.contains("magma") || a.contains("nucleus")
         || a.contains("fairy grotto") || a.contains("divan") || a.contains("lava springs") || a.contains("royal") || a.contains("cliffside")
         || a.contains("rampart") || a.contains("upper") || a.contains("forge") || a.contains("far reserve") || a.contains("great ice wall")
         || a.contains("tunnels") || a.contains("basecamp");
   }

   /** Skyblock name of a mineable block ("Mithril", "Hard Stone", ...), or null if it isn't one. */
   public static String minedName(BlockState st) {
      Hard h = hardness(st);
      return h == null ? null : h.name();
   }

   private static Hard hardness(BlockState st) {
      String id = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
      Hard h = BLOCKS.get(id);
      if (h != null) {
         return h;
      }
      boolean mines = miningIsland();
      String area = Skyblock.area().toLowerCase(Locale.ROOT);
      boolean glacite = Skyblock.inIsland("Mineshaft") || area.contains("glacite") || area.contains("mineshaft") || area.contains("tunnels") || area.contains("basecamp");
      switch (id) {
         case "stone", "stone_bricks", "infested_stone" -> {
            return mines ? new Hard("Hard Stone", 50) : new Hard("Stone", 15);
         }
         case "cobblestone" -> {
            return glacite ? new Hard("Tungsten", 5600) : new Hard("Cobblestone", 20);
         }
         case "coal_ore", "iron_ore", "gold_ore", "lapis_ore", "redstone_ore", "emerald_ore", "diamond_ore", "nether_quartz_ore",
            "coal_block", "iron_block", "gold_block", "lapis_block", "redstone_block", "emerald_block", "quartz_block" -> {
            String name = st.getBlock().getName().getString();
            return mines ? new Hard(name, 600) : id.endsWith("_block") ? null : new Hard(name, 30);
         }
         default -> {
            return null;
         }
      }
   }

   private void readTab(Minecraft mc) {
      if (mc.getConnection() == null) {
         return;
      }
      int found = -1;
      for (PlayerInfo info : new ArrayList<>(mc.getConnection().getListedOnlinePlayers())) {
         Component name = info.getTabListDisplayName();
         if (name == null) {
            continue;
         }
         Matcher m = TAB_SPEED.matcher(Skyblock.strip(name.getString()));
         if (m.find()) {
            try {
               found = Integer.parseInt(m.group(1).replace(",", ""));
            } catch (NumberFormatException ignored) {
            }
            break;
         }
      }
      this.tabSpeed = found;
   }

   private int speed() {
      Config c = c();
      if (c.manualSpeed > 0 && (c.alwaysManual || this.tabSpeed <= 0)) {
         return c.manualSpeed;
      }
      return this.tabSpeed;
   }

   /** Ticks to break, or -1 if unknown. */
   static int ticks(int strength, int speed) {
      if (strength <= 0 || speed <= 0) {
         return -1;
      }
      if (speed >= strength * 60) {
         return 1;
      }
      return Math.max(4, Math.round(30.0F * strength / speed));
   }

   private List<String[]> lines(boolean preview) {
      Config c = c();
      String name = this.blockName;
      int str = this.strength;
      int speed = this.speed();
      if (preview && name == null) {
         name = "Ruby Gemstone";
         str = 2300;
         if (speed <= 0) {
            speed = 3450;
         }
      }
      List<String[]> out = new ArrayList<>();
      int t = ticks(str, speed);
      String top = c.showBlock ? name + ": " : "";
      if (t < 0) {
         out.add(new String[]{top, speed <= 0 ? "no mining speed" : "unknown"});
         if (speed <= 0) {
            out.add(new String[]{"", "§7add Stats to your tab list, or set it in settings"});
         }
         return out;
      }
      int left = preview ? Integer.MIN_VALUE : countdownLeft();
      if (c.countdown && left != Integer.MIN_VALUE) {
         int total = Math.max(1, countTicks + c.offset);
         out.add(new String[]{top, left <= 0 ? "§a0/" + total + " BREAK" : left + "/" + total + " ticks"});
      } else if (c.countdown && preview) {
         out.add(new String[]{top, "37/" + t + " ticks"});
      } else {
         out.add(new String[]{top, t + " ticks" + (c.showMs ? " §7(" + t * 50 + "ms)" : "")});
      }
      if (c.showPing) {
         int ping = Math.max(0, ServerStats.ping());
         out.add(new String[]{"Ping: ", ping + "ms §7(breaks on screen ~" + Math.round(ping / 50.0F) + " ticks after you can swipe)"});
      }
      if (c.showDetails) {
         out.add(new String[]{"", "§7" + String.format(Locale.ROOT, "%,d", str) + " strength · " + String.format(Locale.ROOT, "%,d", speed) + " speed"});
      }
      return out;
   }

   private static String countText(int left) {
      int total = Math.max(1, countTicks + c().offset);
      return left <= 0 ? "BREAK" : left + "/" + total;
   }

   private int[] countSize(int left) {
      Font f = Minecraft.getInstance().font;
      int w = Math.max(Fonts.width(f, countText(left)), Fonts.width(f, "000/000"));
      return new int[]{w + HudStyle.padX() * 2, HudStyle.lineBoxH() + (c().countBar ? 4 : 0)};
   }

   private void drawCount(GuiGraphicsExtractor g, int left) {
      Config c = c();
      Font f = Minecraft.getInstance().font;
      int[] sz = this.countSize(left);
      if (c.background || HudStyle.themed()) {
         HudStyle.box(g, sz[0], sz[1], c.background ? c.opacity : 0, c.outline, c.transparent);
      }
      String t = countText(left);
      int color = Colors.argb(left <= 0 ? c.swipeColor : c.countColor);
      text(g, f, t, (sz[0] - Fonts.width(f, t)) / 2, HudStyle.textY(HudStyle.lineBoxH()), color, c.textShadow);
      if (c.countBar && countTicks > 0) {
         float done = left <= 0 ? 1.0F : 1.0F - Math.max(0, left) / (float)Math.max(1, countTicks + c.offset);
         int bw = sz[0] - 4;
         g.fill(2, sz[1] - 3, 2 + bw, sz[1] - 1, 0x60000000);
         g.fill(2, sz[1] - 3, 2 + Math.round(bw * Math.max(0.0F, Math.min(1.0F, done))), sz[1] - 1, color);
      }
   }

   private int[] size(boolean preview) {
      return size(this.lines(preview));
   }

   private static int[] size(List<String[]> ls) {
      Font f = Minecraft.getInstance().font;
      int w = 0;
      for (String[] l : ls) {
         w = Math.max(w, Fonts.width(f, l[0] + l[1]));
      }
      return new int[]{w + HudStyle.padX() * 2, HudStyle.lineBoxH() + (ls.size() - 1) * 10};
   }

   private void draw(GuiGraphicsExtractor g, boolean preview) {
      Config c = c();
      Font f = Minecraft.getInstance().font;
      // Lines are built once per draw, not once for the size and again to draw.
      List<String[]> ls = this.lines(preview);
      int[] sz = size(ls);
      if (c.background || HudStyle.themed()) {
         HudStyle.box(g, sz[0], sz[1], c.background ? c.opacity : 0, c.outline, c.transparent);
      }
      int y = HudStyle.textY(HudStyle.lineBoxH());
      for (String[] l : ls) {
         int x = HudStyle.padX();
         if (!l[0].isEmpty()) {
            text(g, f, l[0], x, y, Colors.argb(c.nameColor), c.textShadow);
            x += Fonts.width(f, l[0]);
         }
         text(g, f, l[1], x, y, Colors.argb(c.valueColor), c.textShadow);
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
      public int manualSpeed = 0;
      public boolean alwaysManual = false;
      public boolean showBlock = true;
      public boolean showMs = true;
      public boolean showPing = false;
      public boolean countdown = true;
      public int offset = 0;
      public boolean tpsAdjust = true;
      public boolean keepOnRelease = false;
      public boolean swipeSound = false;
      public boolean countBar = true;
      /** Extra countdown box near the crosshair (the main display counts down too). */
      public boolean countBig = true;
      public int countColor = 14;
      public int swipeColor = 10;
      public HudPos countPos = new HudPos(0.505F, 0.52F);
      public boolean showDetails = false;
      public boolean showUnknown = false;
      public int nameColor = 11;
      public int valueColor = 15;
      public boolean background = true;
      public int opacity = 60;
      public boolean outline = true;
      /** No box or outline, just the content. */
      public boolean transparent = false;
      public boolean textShadow = true;
      public HudPos pos = new HudPos(0.52F, 0.55F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("breakticks", Config.class, Config::new);
            if (instance.pos == null) instance.pos = new Config().pos;
            if (instance.countPos == null) instance.countPos = new Config().countPos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("breakticks", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Break Ticks", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Header("Break countdown (ping glide)"));
         this.rows.add(new Toggle("Count down while breaking", () -> c.countdown, v -> c.countdown = v));
         this.rows.add(new Toggle("Extra countdown by crosshair", () -> c.countBig, v -> c.countBig = v));
         this.rows.add(new Slider("Countdown offset", -5.0, 5.0, 1.0, () -> c.offset, v -> c.offset = (int)Math.round(v), v -> (v > 0 ? "+" : "") + Math.round(v) + " ticks"));
         this.rows.add(new Toggle("Adjust for server lag (TPS)", () -> c.tpsAdjust, v -> c.tpsAdjust = v));
         this.rows.add(new Toggle("Keep counting after letting go", () -> c.keepOnRelease, v -> c.keepOnRelease = v));
         this.rows.add(new Toggle("Click sound at 0 (break)", () -> c.swipeSound, v -> c.swipeSound = v));
         this.rows.add(new Toggle("Progress bar", () -> c.countBar, v -> c.countBar = v));
         this.rows.add(new ColorPicker("Countdown colour", () -> c.countColor, v -> c.countColor = v));
         this.rows.add(new ColorPicker("BREAK colour", () -> c.swipeColor, v -> c.swipeColor = v));
         this.rows.add(new Header("Mining speed"));
         this.rows.add(new Link("From tab list", () -> INSTANCE.tabSpeed > 0 ? String.format(Locale.ROOT, "%,d", INSTANCE.tabSpeed) : "not found", () -> null));
         this.rows.add(new Slider("Manual speed (0 = off)", 0.0, 15000.0, 50.0, () -> c.manualSpeed, v -> c.manualSpeed = (int)Math.round(v), v -> v <= 0 ? "Off" : String.format(Locale.ROOT, "%,d", Math.round(v))));
         this.rows.add(new Toggle("Always use manual speed", () -> c.alwaysManual, v -> c.alwaysManual = v));
         this.rows.add(new Header("Show"));
         this.rows.add(new Toggle("Block name", () -> c.showBlock, v -> c.showBlock = v));
         this.rows.add(new Toggle("Milliseconds", () -> c.showMs, v -> c.showMs = v));
         this.rows.add(new Toggle("Ping line", () -> c.showPing, v -> c.showPing = v));
         this.rows.add(new Toggle("Strength and speed", () -> c.showDetails, v -> c.showDetails = v));
         this.rows.add(new Toggle("Unknown blocks too", () -> c.showUnknown, v -> c.showUnknown = v));
         this.rows.add(new Header("Look"));
         this.rows.add(new ColorPicker("Label colour", () -> c.nameColor, v -> c.nameColor = v));
         this.rows.add(new ColorPicker("Value colour", () -> c.valueColor, v -> c.valueColor = v));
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
