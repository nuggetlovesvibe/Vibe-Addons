package com.vibeaddons.features.commissionhud;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.HudStyle;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * Commissions HUD: your commissions and their progress as a movable HUD.
 *
 * <p>Port of MiningQOL's Commission HUD (CC0-1.0), whose data model is in turn ported from
 * SkyblockCollectionTracker. The tab list's "Commissions:" widget fills one index-aligned list;
 * while the Royal Pigeon Commissions menu is open its items replace entries in place, so a claim
 * shows the new commission straight away. A snapshot of the pre-claim list stops the tab list's
 * stale re-broadcast a few seconds later from bringing the claimed commission back. Chat
 * "Commission Complete" lines mark an entry done instantly.
 *
 * <p>MiningQOL draws its Panel style with NanoVG (Vexel); here the same card (icons, glow text,
 * animated rounded bars, dark backdrop, grid or column) is drawn with Vibe's own GUI helpers.
 */
public final class CommissionHud extends Feature {
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_EDGE_UNDERSCORES = java.util.regex.Pattern.compile("^_+|_+$");
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_UNDERSCORES = java.util.regex.Pattern.compile("_+");
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_LEADING_SYMBOLS = java.util.regex.Pattern.compile("^[^A-Za-z0-9]+");
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_TRAILING_SYMBOLS = java.util.regex.Pattern.compile("[^A-Za-z0-9)\\s]+$");
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_SPACES = java.util.regex.Pattern.compile("\\s+");
   public static final CommissionHud INSTANCE = new CommissionHud();

   public static final String[] STYLES = {"Panel", "Text", "Text + Bars", "Compact"};
   public static final String[] LAYOUTS = {"Grid", "Column"};
   public static final int STYLE_PANEL = 0;
   public static final int STYLE_TEXT = 1;
   public static final int STYLE_BARS = 2;
   public static final int STYLE_COMPACT = 3;

   private static final Pattern PROGRESS_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?)%");
   private static final Pattern FRACTION_PROGRESS_PATTERN = Pattern.compile("(\\d[\\d,]*)\\s*/\\s*(\\d[\\d,]*)");
   private static final Pattern STRIP_PROGRESS_SUFFIX = Pattern.compile(
      "[:\\-\\s]*((\\d+(?:\\.\\d+)?)%|(\\d[\\d,]*)\\s*/\\s*(\\d[\\d,]*)|DONE|COMPLETED|CLAIMABLE|CLICK TO CLAIM)$",
      Pattern.CASE_INSENSITIVE
   );
   private static final Pattern NON_TEXTURE_KEY_CHARS = Pattern.compile("[^a-z0-9]+");
   private static final Pattern COMMISSIONS_HEADER = Pattern.compile("^\\s*(?:§.)*Commissions:\\s*$");
   private static final Pattern FORMATTING = Pattern.compile("§.");
   private static final Map<String, String> TEXTURE_KEY_OVERRIDES = Map.of(
      "corpse_looter", "corpse_looter_v2",
      "umber_collector", "umber_collector_v2"
   );
   /** Commissions that have an icon in assets/vibeaddons/textures/gui/commissions. */
   private static final Set<String> ICONS = Set.of(
      "aquamarine_gemstone_collector", "citrine_gemstone_collector", "corpse_looter_v2", "glacite_collector",
      "maniac_slayer", "mineshaft_explorer", "onyx_gemstone_collector", "peridot_gemstone_collector",
      "scrap_collector", "tungsten_collector", "umber_collector_v2"
   );
   private static final String[] COMMISSION_NAME_HINTS = {"collector", "slayer", "explorer", "looter", "puncher", "everywhere"};
   /** Every commission Hypixel hands out. */
   private static final List<String> KNOWN_COMMISSIONS = List.of(
      // Dwarven Mines
      "Mithril Miner", "Titanium Miner",
      "Lava Springs Mithril", "Royal Mines Mithril", "Cliffside Veins Mithril", "Rampart's Quarry Mithril", "Upper Mines Mithril",
      "Lava Springs Titanium", "Royal Mines Titanium", "Cliffside Veins Titanium", "Rampart's Quarry Titanium", "Upper Mines Titanium",
      "Goblin Raid Slayer", "Goblin Raid", "Raffle", "Lucky Raffle", "Glacite Walker Slayer", "Goblin Slayer",
      "Elusive Goblin Slayer", "Treasure Hoarder Puncher", "Star Sentry Puncher", "2x Mithril Powder Collector",
      // Crystal Hollows
      "Hard Stone Miner", "Jade Gemstone Collector", "Amber Gemstone Collector", "Topaz Gemstone Collector",
      "Sapphire Gemstone Collector", "Amethyst Gemstone Collector", "Ruby Gemstone Collector", "Chest Looter",
      "Team Treasurite Member Slayer", "Sludge Slayer", "Yog Slayer", "Automaton Slayer", "Thyst Slayer",
      "Boss Corleone Slayer", "Jade Crystal Hunter", "Amber Crystal Hunter", "Topaz Crystal Hunter",
      "Sapphire Crystal Hunter", "Amethyst Crystal Hunter",
      // Glacite Tunnels
      "Mineshaft Explorer", "Corpse Looter", "Maniac Slayer", "Scrap Collector", "Onyx Gemstone Collector",
      "Aquamarine Gemstone Collector", "Peridot Gemstone Collector", "Citrine Gemstone Collector",
      "Glacite Collector", "Umber Collector", "Tungsten Collector"
   );
   private static final List<CommissionEntry> SAMPLE = List.of(
      new CommissionEntry("Mithril Miner", 62.0), new CommissionEntry("Goblin Slayer", 31.0),
      new CommissionEntry("Titanium Miner", 100.0), new CommissionEntry("Glacite Walker Slayer", 8.5)
   );

   /** Vanilla tab-list ordering, so the widget's lines come out in the order the tab shows them. */
   private static final Comparator<PlayerInfo> TAB_ORDER = Comparator
      .comparingInt((PlayerInfo info) -> info.getGameMode() == GameType.SPECTATOR ? 1 : 0)
      .thenComparing(info -> info.getTeam() == null ? "" : info.getTeam().getName())
      .thenComparing(info -> info.getProfile().name(), String.CASE_INSENSITIVE_ORDER);

   private static final long LOCATION_REFRESH_INTERVAL_MS = 200L;
   private static final long IGNORED_STATE_MS = 20_000L;

   // ----- Panel metrics, in unscaled GUI units (MiningQOL's 220-wide card) -----
   private static final int PANEL_W = 220;
   private static final int PAD = 8;
   private static final int HEADER_H = 3;
   private static final int ROW_H = 32;
   private static final int ICON = 13;
   private static final int LABEL_GAP = 4;
   private static final int BAR_H = 3;
   private static final int RADIUS = 8;
   // ----- Text styles -----
   private static final int TEXT_BAR_H = 2;
   private static final int LINE_GAP = 2;

   private static final Map<String, Float> ANIMATED_PROGRESS = new HashMap<>();
   /** iconFor() per commission name (the regex clean-up ran every frame per cell). NO_ICON marks "no icon". */
   private static final Map<String, Identifier> ICON_CACHE = new HashMap<>();
   private static final Identifier NO_ICON = VibeAddons.id("commission_no_icon");
   /** progressLabel() per value (String.format ran twice per entry per frame). */
   private static final Map<Double, String> LABEL_CACHE = new HashMap<>();
   /** isCommissionMenuOpen() for the last screen title seen (it ran a regex on the title several times per frame). */
   private static Component lastTitle;
   private static boolean lastTitleIsCommissions;

   /** The commissions, index-aligned with the tab widget's lines and the menu's commission items. */
   private static List<CommissionEntry> commissions = new ArrayList<>();
   private static final List<IgnoredState> ignoredStates = new ArrayList<>();
   private static List<String> tabCache = List.of();
   private static int tickCounter;
   private static ClientLevel lastLevel;
   /** Which area the menu's Filter shows, or null if unread. Only Glacite listings may replace entries. */
   private static String menuFilterArea;
   private static long lastLocationRefreshAt;
   private static boolean cachedAllowedLocation;

   private CommissionHud() {
      super("commissionhud", "Commissions HUD", "Shows your commissions and their progress in a HUD", Category.MINING, false);
   }

   @Override
   public String icon() {
      return "☑";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new CommissionHudScreen(parent);
   }

   static CommissionHudConfig c() {
      return CommissionHudConfig.get();
   }

   @Override
   public void init() {
      CommissionHudConfig.get();
      HudPos def = new HudPos();
      def.copy(new CommissionHudConfig().pos);
      HudLayout.register(new PosElement(
         "Commissions", () -> c().pos, def,
         () -> size(sampleEntries())[0], () -> size(sampleEntries())[1],
         g -> draw(g, sampleEntries()),
         () -> c().save(),
         this::isEnabled
      ));
      HudElementRegistry.attachElementBefore(VanillaHudElements.SLEEP, VibeAddons.id("commission_hud"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.level == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         // Drawn on top of the menu by the overlay below instead, so it isn't hidden behind it.
         if (c().showOverMenus && isCommissionMenuOpen(mc)) {
            return;
         }
         drawLive(g, mc);
      });
      ContainerHooks.OVERLAYS.add((screen, g, mx, my) -> {
         Minecraft mc = Minecraft.getInstance();
         if (this.isEnabled() && c().showOverMenus && isCommissionMenuOpen(mc)) {
            drawLive(g, mc);
         }
      });
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) {
            onCommissionComplete(message.getString());
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (this.isEnabled()) {
            tick(mc);
         }
      });
   }

   private static void drawLive(GuiGraphicsExtractor g, Minecraft mc) {
      refreshLocation(mc);
      if (!cachedAllowedLocation || commissions.isEmpty()) {
         return;
      }
      CommissionHudConfig c = c();
      int w = mc.getWindow().getGuiScaledWidth();
      int h = mc.getWindow().getGuiScaledHeight();
      g.pose().pushMatrix();
      g.pose().translate(c.pos.x(w), c.pos.y(h));
      g.pose().scale(c.pos.scale, c.pos.scale);
      draw(g, commissions);
      g.pose().popMatrix();
   }

   /** The live list, or a stand-in for the editor when nothing is tracked. */
   private static List<CommissionEntry> sampleEntries() {
      return commissions.isEmpty() ? SAMPLE : commissions;
   }

   // ===== Rendering =====

   /** Unscaled {width, height} of the HUD for these entries. */
   private static int[] size(List<CommissionEntry> entries) {
      CommissionHudConfig c = c();
      if (c.style == STYLE_PANEL) {
         int rows = c.layout == 1 ? entries.size() : (entries.size() + 1) / 2;
         return new int[]{PANEL_W, PAD + HEADER_H + rows * ROW_H + PAD / 2};
      }
      return textSize(textLines(entries));
   }

   /** Unscaled {width, height} of a text style's lines. */
   private static int[] textSize(List<List<Seg>> lines) {
      CommissionHudConfig c = c();
      Font font = Minecraft.getInstance().font;
      int lineStep = font.lineHeight + LINE_GAP + (c.style == STYLE_BARS ? TEXT_BAR_H + LINE_GAP : 0);
      int maxWidth = 0;
      for (List<Seg> line : lines) {
         maxWidth = Math.max(maxWidth, lineWidth(font, line));
      }
      int h = lines.size() * lineStep - LINE_GAP;
      return c.background ? new int[]{maxWidth + HudStyle.PAD_X * 2, h + HudStyle.PAD_Y * 2} : new int[]{maxWidth, h};
   }

   private static void draw(GuiGraphicsExtractor g, List<CommissionEntry> entries) {
      if (c().style == STYLE_PANEL) {
         drawPanel(g, entries);
      } else {
         drawText(g, entries);
      }
   }

   private static void drawPanel(GuiGraphicsExtractor g, List<CommissionEntry> entries) {
      CommissionHudConfig c = c();
      int[] sz = size(entries);
      if (HudStyle.clear(c.transparent) || HudStyle.themed()) {
         com.vibeaddons.core.hud.HudStyle.box(g, sz[0], sz[1], c.background ? c.opacity : 0, c.outline, c.transparent);
      } else {
      if (c.background) {
         int a = Math.round(Math.max(0, Math.min(100, c.opacity)) * 2.55F);
         Draw.roundFill(g, 0, 0, sz[0], sz[1], RADIUS, a << 24 | 0x14141B);
      }
      if (c.outline) {
         Draw.roundOutline(g, 0, 0, sz[0], sz[1], RADIUS, 0x552F2F45);
      }
      }
      boolean column = c.layout == 1;
      int cellW = column ? PANEL_W - PAD * 2 : (PANEL_W - PAD * 3) / 2;
      int cy = HEADER_H + PAD / 2 + 1;
      for (int i = 0; i < entries.size(); ) {
         drawCell(g, entries.get(i), PAD, cy, cellW);
         if (!column && i + 1 < entries.size()) {
            drawCell(g, entries.get(i + 1), PAD * 2 + cellW, cy, cellW);
         }
         i += column ? 1 : 2;
         cy += ROW_H;
      }
   }

   private static void drawCell(GuiGraphicsExtractor g, CommissionEntry entry, int x, int y, int cellW) {
      Font font = Minecraft.getInstance().font;
      int textX = x;
      Identifier icon = iconFor(entry.name());
      if (icon != null) {
         g.blit(RenderPipelines.GUI_TEXTURED, icon, x, y + 1, 0.0F, 0.0F, ICON, ICON, 64, 64, 64, 64);
         textX = x + ICON + LABEL_GAP;
      }
      int maxTextW = x + cellW - textX;

      String label = entry.name();
      while (label.length() > 3 && Fonts.width(font, label) > maxTextW) {
         label = label.substring(0, label.length() - 2);
      }
      int color = progressColor(entry.progress());
      glowText(g, font, label, textX, y, 1.0F, 0xFFF3F4F6, 0.16F);
      glowText(g, font, progressLabel(entry.progress()), textX, y + 11, 8.0F / 9.0F, color, 0.22F);

      int barY = y + 22;
      float animated = animatedProgress(entry);
      Draw.roundFill(g, textX, barY, maxTextW, BAR_H, 1, 0x1AFFFFFF);
      if (animated > 0.01F) {
         Draw.roundFill(g, textX, barY, Math.max(BAR_H, Math.round(maxTextW * animated)), BAR_H, 1, color);
      }
   }

   /** Text with a soft halo in its own colour: four faint offset copies under the real one. */
   private static void glowText(GuiGraphicsExtractor g, Font font, String text, int x, int y, float size, int color, float glowAlpha) {
      int glow = (int)(glowAlpha * 255.0F) << 24 | color & 0xFFFFFF;
      float o = 0.5F;
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().scale(size, size);
      float[][] offsets = {{-o, 0}, {o, 0}, {0, -o}, {0, o}};
      for (float[] d : offsets) {
         g.pose().pushMatrix();
         g.pose().translate(d[0], d[1]);
         Fonts.text(g, font, text, 0, 0, glow, false);
         g.pose().popMatrix();
      }
      Fonts.text(g, font, text, 0, 0, color, c().textShadow);
      g.pose().popMatrix();
   }

   private static void drawText(GuiGraphicsExtractor g, List<CommissionEntry> entries) {
      CommissionHudConfig c = c();
      Font font = Minecraft.getInstance().font;
      List<List<Seg>> lines = textLines(entries);
      boolean bars = c.style == STYLE_BARS;
      int lineStep = font.lineHeight + LINE_GAP + (bars ? TEXT_BAR_H + LINE_GAP : 0);
      int[] sz = textSize(lines);
      int maxWidth = sz[0];
      g.pose().pushMatrix();
      if (c.background) {
         HudStyle.box(g, sz[0], sz[1], c.opacity, c.outline, c.transparent);
         g.pose().translate(HudStyle.PAD_X, HudStyle.PAD_Y);
         maxWidth -= HudStyle.PAD_X * 2;
      }
      boolean headerLine = c.showHeader && c.style != STYLE_COMPACT;
      int y = 0;
      int entryIndex = 0;
      for (int i = 0; i < lines.size(); i++) {
         int x = 0;
         for (Seg s : lines.get(i)) {
            Fonts.text(g, font, s.text, x, y, 0xFF000000 | s.rgb, c.textShadow);
            x += Fonts.width(font, s.text);
         }
         boolean isHeader = headerLine && i == 0;
         if (bars && !isHeader && entryIndex < entries.size()) {
            CommissionEntry entry = entries.get(entryIndex++);
            int barY = y + font.lineHeight + LINE_GAP;
            g.fill(0, barY, maxWidth, barY + TEXT_BAR_H, 0x50FFFFFF);
            int filled = Math.round(maxWidth * animatedProgress(entry));
            if (filled > 0) {
               g.fill(0, barY, filled, barY + TEXT_BAR_H, 0xFF000000 | percentRgb(entry.progress()));
            }
         }
         y += lineStep;
      }
      g.pose().popMatrix();
   }

   private record Seg(String text, int rgb) {
   }

   private static int lineWidth(Font font, List<Seg> line) {
      int w = 0;
      for (Seg s : line) {
         w += Fonts.width(font, s.text);
      }
      return w;
   }

   /** The lines a text style draws: a header, then one per commission, or a single joined line. */
   private static List<List<Seg>> textLines(List<CommissionEntry> entries) {
      CommissionHudConfig c = c();
      int header = rgb(c.headerColor);
      int name = rgb(c.nameColor);
      List<List<Seg>> lines = new ArrayList<>();
      if (c.style == STYLE_COMPACT) {
         List<Seg> line = new ArrayList<>();
         if (c.showHeader) {
            line.add(new Seg("Commissions: ", header));
         }
         for (int i = 0; i < entries.size(); i++) {
            if (i > 0) {
               line.add(new Seg(" | ", header));
            }
            CommissionEntry e = entries.get(i);
            line.add(new Seg(e.name() + " ", name));
            line.add(new Seg(progressLabel(e.progress()), percentRgb(e.progress())));
         }
         lines.add(line);
         return lines;
      }
      if (c.showHeader) {
         lines.add(List.of(new Seg("Commissions:", header)));
      }
      for (CommissionEntry e : entries) {
         lines.add(List.of(new Seg(e.name() + ": ", name), new Seg(progressLabel(e.progress()), percentRgb(e.progress()))));
      }
      return lines;
   }

   private static int rgb(int paletteIndex) {
      return Colors.argb(paletteIndex) & 0xFFFFFF;
   }

   /** Colour of a percent in the text styles: done, by tier, or the flat percent colour. */
   private static int percentRgb(double progress) {
      CommissionHudConfig c = c();
      if (progress >= 100.0) {
         return rgb(c.doneColor);
      }
      if (c.progressColors) {
         return progressColor(progress) & 0xFFFFFF;
      }
      return rgb(c.percentColor);
   }

   private static Identifier iconFor(String commissionName) {
      Identifier id = ICON_CACHE.get(commissionName);
      if (id == null) {
         String key = textureKey(commissionName);
         id = key != null && ICONS.contains(key) ? VibeAddons.id("textures/gui/commissions/" + key + ".png") : NO_ICON;
         if (ICON_CACHE.size() > 256) {
            ICON_CACHE.clear();
         }
         ICON_CACHE.put(commissionName, id);
      }
      return id == NO_ICON ? null : id;
   }

   private static String textureKey(String commissionName) {
      String normalized = NON_TEXTURE_KEY_CHARS.matcher(commissionName.toLowerCase(Locale.ROOT)).replaceAll("_");
      normalized = RX_EDGE_UNDERSCORES.matcher(normalized).replaceAll("");
      normalized = RX_EDGE_UNDERSCORES.matcher(RX_UNDERSCORES.matcher(normalized.replace("commission", "")).replaceAll("_")).replaceAll("");
      normalized = TEXTURE_KEY_OVERRIDES.getOrDefault(normalized, normalized);
      return normalized.isEmpty() ? null : normalized;
   }

   private static float animatedProgress(CommissionEntry entry) {
      String key = entry.name().toLowerCase(Locale.ROOT);
      float target = (float)Math.max(0.0, Math.min(100.0, entry.progress())) / 100.0F;
      float current = ANIMATED_PROGRESS.getOrDefault(key, target);
      float next = current + (target - current) * 0.18F;
      if (Math.abs(target - next) < 0.0025F) {
         next = target;
      }
      ANIMATED_PROGRESS.put(key, next);
      return next;
   }

   private static String progressLabel(double progress) {
      if (progress >= 100.0) {
         return "DONE";
      }
      String label = LABEL_CACHE.get(progress);
      if (label == null) {
         label = String.format(Locale.US, "%.1f%%", Math.floor(progress * 10.0) / 10.0);
         if (LABEL_CACHE.size() > 512) {
            LABEL_CACHE.clear();
         }
         LABEL_CACHE.put(progress, label);
      }
      return label;
   }

   private static int progressColor(double progress) {
      if (progress >= 100.0) {
         return 0xFF4ADE80;
      }
      if (progress >= 66.0) {
         return 0xFFFFB800;
      }
      if (progress >= 33.0) {
         return 0xFFFF8C42;
      }
      return 0xFFFF5555;
   }

   // ===== Data: tick =====

   /**
    * Every 4 ticks, re-read the tab list and, only if it changed, re-parse the Commissions widget.
    * While the Commissions menu is open the menu is read instead (every tick): it is the faster
    * source, and the tab list lags behind a claim.
    */
   private static void tick(Minecraft mc) {
      if (mc.player == null || mc.level == null) {
         return;
      }
      if (mc.level != lastLevel) {
         lastLevel = mc.level;
         commissions = new ArrayList<>();
         ignoredStates.clear();
         tabCache = List.of();
         menuFilterArea = null;
      }
      if (isCommissionMenuOpen(mc)) {
         readWholeMenu(mc, mc.player.containerMenu);
         return;
      }
      if (++tickCounter % 4 != 0) {
         return;
      }
      List<String> tab = readTabRaw(mc);
      if (tab.isEmpty() || tab.equals(tabCache)) {
         return;
      }
      tabCache = tab;
      onTabUpdate(tab);
   }

   // ===== Data: tab widget =====

   private static void onTabUpdate(List<String> tab) {
      List<String> widget = commissionWidgetLines(tab);
      List<String> lines;
      if (widget != null) {
         lines = widget;
      } else {
         // No "Commissions:" header: fall back to any tab line that reads like a commission.
         lines = new ArrayList<>();
         for (String raw : tab) {
            lines.add(FORMATTING.matcher(raw).replaceAll("").trim());
         }
      }

      List<CommissionEntry> parsed = new ArrayList<>();
      Set<String> seen = new HashSet<>();
      for (String line : lines) {
         CommissionEntry entry = parseCommission(line);
         if (entry != null && seen.add(entry.name().toLowerCase(Locale.ROOT))) {
            parsed.add(entry);
         }
      }
      if (parsed.isEmpty() || parsed.equals(commissions)) {
         return;
      }

      expireIgnoredStates();
      for (IgnoredState ignored : ignoredStates) {
         if (!ignored.sameNames(parsed)) {
            continue;
         }
         // Stale: the tab still lists the commission that was just claimed. Take only higher
         // progress for entries both agree on, since progress only climbs and the tab lags.
         for (int i = 0; i < parsed.size() && i < commissions.size(); i++) {
            CommissionEntry mine = commissions.get(i);
            CommissionEntry theirs = parsed.get(i);
            if (mine.name().equalsIgnoreCase(theirs.name()) && theirs.progress() > mine.progress()) {
               commissions.set(i, new CommissionEntry(mine.name(), theirs.progress()));
            }
         }
         return;
      }
      commissions = parsed;
   }

   /** The Commissions widget: its header line, then the indented body. */
   private static List<String> commissionWidgetLines(List<String> tab) {
      for (int i = 0; i < tab.size(); i++) {
         if (!COMMISSIONS_HEADER.matcher(tab.get(i)).matches()) {
            continue;
         }
         List<String> body = new ArrayList<>();
         for (int j = i + 1; j < tab.size() && body.size() < 10; j++) {
            String line = tab.get(j);
            String noReset = line.startsWith("§r") ? line.substring(2) : line;
            if (!noReset.startsWith(" ")) {
               break;
            }
            String clean = FORMATTING.matcher(line).replaceAll("").trim();
            if (!clean.isEmpty()) {
               body.add(clean);
            }
         }
         return body;
      }
      return null;
   }

   /** The tab list as displayed, colour codes intact, in tab order. */
   private static List<String> readTabRaw(Minecraft mc) {
      if (mc.getConnection() == null || mc.gui == null) {
         return List.of();
      }
      List<PlayerInfo> infos = new ArrayList<>(mc.getConnection().getListedOnlinePlayers());
      infos.sort(TAB_ORDER);
      PlayerTabOverlay overlay = mc.gui.hud.getTabList();
      List<String> out = new ArrayList<>(infos.size());
      for (PlayerInfo info : infos) {
         Component name = overlay.getNameForDisplay(info);
         out.add(name == null ? "" : name.getString());
      }
      return out;
   }

   // ===== Data: Royal Pigeon menu =====

   static boolean isCommissionMenuOpen(Minecraft mc) {
      Screen screen = mc.gui.screen();
      if (screen == null || screen.getTitle() == null) {
         return false;
      }
      Component title = screen.getTitle();
      if (title != lastTitle) {
         lastTitleIsCommissions = FORMATTING.matcher(title.getString()).replaceAll("").toLowerCase(Locale.ROOT).contains("commission");
         lastTitle = title;
      }
      return lastTitleIsCommissions;
   }

   /** The Filter item first (it gates the rest), then the commission items in slot order. */
   private static void readWholeMenu(Minecraft mc, AbstractContainerMenu menu) {
      if (menu == null || mc.player == null) {
         return;
      }
      List<Slot> commissionSlots = new ArrayList<>();
      for (Slot slot : menu.slots) {
         // The menu's own slots only; the bottom 36 are your inventory.
         if (slot.container == mc.player.getInventory()) {
            continue;
         }
         ItemStack stack = slot.getItem();
         if (stack.isEmpty()) {
            continue;
         }
         String label = cleanName(stack);
         List<String> lore = loreOf(stack);
         if ("Filter".equalsIgnoreCase(label)) {
            readFilter(lore);
         } else if (isCommissionItem(label, lore)) {
            commissionSlots.add(slot);
         }
      }
      // A slot can be briefly empty mid-swap; reading then would shift every later index by one.
      if (commissionSlots.size() < commissions.size()) {
         return;
      }
      for (int i = 0; i < commissionSlots.size(); i++) {
         ItemStack stack = commissionSlots.get(i).getItem();
         applyMenuSlot(loreOf(stack), i);
      }
   }

   private static boolean isCommissionItem(String label, List<String> lore) {
      if (label.toLowerCase(Locale.ROOT).contains("milestone")) {
         return false;
      }
      for (String line : lore) {
         for (String known : KNOWN_COMMISSIONS) {
            if (line.equalsIgnoreCase(known)) {
               return true;
            }
         }
      }
      boolean rewards = false;
      boolean progress = false;
      for (String line : lore) {
         String lower = line.toLowerCase(Locale.ROOT);
         if (lower.endsWith("rewards.")) rewards = true;
         if (lower.contains("progress") || lower.contains("completed")) progress = true;
      }
      return rewards && progress;
   }

   private static String cleanName(ItemStack stack) {
      return stack.getHoverName() == null ? "" : FORMATTING.matcher(stack.getHoverName().getString()).replaceAll("").trim();
   }

   private static List<String> loreOf(ItemStack stack) {
      List<String> out = new ArrayList<>();
      ItemLore lore = stack.get(DataComponents.LORE);
      if (lore != null) {
         for (Component line : lore.lines()) {
            out.add(FORMATTING.matcher(line.getString()).replaceAll("").trim());
         }
      }
      return out;
   }

   private static void readFilter(List<String> lore) {
      for (String line : lore) {
         if (line.startsWith("▶")) {
            menuFilterArea = line.substring(1).trim();
            return;
         }
      }
   }

   /**
    * One menu item into the list, replacing the entry at its index. A finished entry giving way
    * to a fresh one of a different type is a claim: the pre-claim list is snapshotted so the tab
    * list cannot undo it.
    */
   private static void applyMenuSlot(List<String> lore, int index) {
      // Only a filter definitely showing another area blocks the update.
      if (menuFilterArea != null && equalsAnyIgnoreCase(menuFilterArea, "Dwarven Mines", "Crystal Hollows") && c().glaciteOnly) {
         return;
      }
      String name = findCommissionName(lore);
      if (name == null) {
         return;
      }
      String progressText = findProgressText(lore);
      CommissionEntry updated = parseCommission(name + ": " + (progressText == null ? "0%" : progressText));
      if (updated == null) {
         return;
      }
      if (index < commissions.size()) {
         CommissionEntry current = commissions.get(index);
         if (current.equals(updated)) {
            return;
         }
         if (current.progress() >= 100.0 && updated.progress() <= 0.0 && !current.name().equalsIgnoreCase(updated.name())) {
            ignoredStates.add(IgnoredState.of(commissions, System.currentTimeMillis()));
         }
         commissions.set(index, updated);
      } else if (index == commissions.size()) {
         commissions.add(updated);
      }
   }

   private static String findCommissionName(List<String> lore) {
      for (String line : lore) {
         String trimmed = line.trim();
         if (trimmed.isEmpty()) {
            continue;
         }
         for (String known : KNOWN_COMMISSIONS) {
            if (trimmed.equalsIgnoreCase(known)) {
               return known;
            }
         }
      }
      // Fallback for a commission the list does not know: the line after the rewards blurb.
      for (int i = 0; i < lore.size(); i++) {
         if (!lore.get(i).endsWith("rewards.")) {
            continue;
         }
         for (int j = i + 1; j < lore.size(); j++) {
            if (!lore.get(j).isEmpty()) {
               return lore.get(j);
            }
         }
         return null;
      }
      return null;
   }

   /** COMPLETED first (a finished commission drops the percentage), then a % on or just after "Progress". */
   private static String findProgressText(List<String> lore) {
      for (String line : lore) {
         if (line.toLowerCase(Locale.ROOT).contains("completed")) {
            return "100%";
         }
      }
      for (int i = 0; i < lore.size(); i++) {
         if (!lore.get(i).toLowerCase(Locale.ROOT).contains("progress")) {
            continue;
         }
         for (int j = i; j <= Math.min(i + 2, lore.size() - 1); j++) {
            Matcher matcher = PROGRESS_PATTERN.matcher(lore.get(j));
            if (matcher.find()) {
               return matcher.group();
            }
         }
      }
      return null;
   }

   // ===== Data: chat =====

   /** Marks a commission complete the moment chat says so. */
   private static void onCommissionComplete(String message) {
      if (message == null) {
         return;
      }
      String clean = FORMATTING.matcher(message).replaceAll("").trim();
      String lower = clean.toLowerCase(Locale.ROOT);
      int idx = lower.indexOf("commission complete");
      // A colon before it means a player typed it in chat.
      if (idx < 0 || lower.lastIndexOf(':', idx) >= 0) {
         return;
      }
      // Hypixel writes this both ways round: "Mithril Miner Commission Complete!" and "COMMISSION COMPLETE! Mithril Miner".
      String before = clean.substring(0, idx).trim();
      String after = clean.substring(idx + "commission complete".length()).trim();
      String name = !before.isEmpty() ? before : after;
      name = RX_TRAILING_SYMBOLS.matcher(RX_LEADING_SYMBOLS.matcher(name).replaceAll("")).replaceAll("").trim();
      if (name.isEmpty()) {
         return;
      }
      String key = name.toLowerCase(Locale.ROOT);
      for (int i = 0; i < commissions.size(); i++) {
         CommissionEntry entry = commissions.get(i);
         String entryKey = entry.name().toLowerCase(Locale.ROOT);
         if (entryKey.equals(key) || key.contains(entryKey) || entryKey.contains(key)) {
            if (entry.progress() < 100.0) {
               commissions.set(i, new CommissionEntry(entry.name(), 100.0));
            }
            return;
         }
      }
   }

   // ===== Data: shared helpers =====

   private static void refreshLocation(Minecraft mc) {
      long now = System.currentTimeMillis();
      if (now - lastLocationRefreshAt < LOCATION_REFRESH_INTERVAL_MS) {
         return;
      }
      lastLocationRefreshAt = now;
      cachedAllowedLocation = c().glaciteOnly ? isGlaciteArea(mc) : Skyblock.inSkyblock();
   }

   private static void expireIgnoredStates() {
      long now = System.currentTimeMillis();
      ignoredStates.removeIf(s -> now - s.at() > IGNORED_STATE_MS);
   }

   private static boolean isGlaciteArea(Minecraft mc) {
      boolean sawAllowedArea = false;
      for (String clean : sidebarLines(mc)) {
         String areaLine = normalizeAreaLine(clean);
         if (areaLine == null) {
            continue;
         }
         if (equalsAnyIgnoreCase(areaLine, "Dwarven Mines", "Crystal Hollows", "Fairy Grotto")) {
            return false;
         }
         if (equalsAnyIgnoreCase(areaLine, "Dwarven Base Camp", "Glacite Tunnels", "Great Glacite Lake",
               "Glacite Mineshaft", "Glacite Mineshafts", "Vanguard")) {
            sawAllowedArea = true;
         }
      }
      return sawAllowedArea;
   }

   private static List<String> sidebarLines(Minecraft mc) {
      List<String> result = new ArrayList<>();
      if (mc.level == null) {
         return result;
      }
      Scoreboard scoreboard = mc.level.getScoreboard();
      Objective sidebar = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
      if (sidebar == null) {
         return result;
      }
      for (PlayerTeam team : scoreboard.getPlayerTeams()) {
         for (String member : team.getPlayers()) {
            String line = team.getPlayerPrefix().getString() + member + team.getPlayerSuffix().getString();
            String clean = FORMATTING.matcher(line).replaceAll("").trim();
            if (!clean.isEmpty()) {
               result.add(clean);
            }
         }
      }
      return result;
   }

   /** "Name: 12.5%" / "Name: DONE" to an entry, or null if the line is not a commission. */
   private static CommissionEntry parseCommission(String raw) {
      if (raw == null || raw.isBlank()) {
         return null;
      }
      String clean = FORMATTING.matcher(raw).replaceAll("").trim();
      if (!looksLikeCommissionLine(clean.toLowerCase(Locale.ROOT))) {
         return null;
      }
      Double progress = parseProgress(clean);
      if (progress == null) {
         return null;
      }
      String name = clean;
      int colon = name.indexOf(':');
      if (colon >= 0) {
         name = name.substring(0, colon);
      }
      name = STRIP_PROGRESS_SUFFIX.matcher(name.trim()).replaceAll("").trim();
      if (name.isEmpty() || textureKey(name) == null) {
         return null;
      }
      return new CommissionEntry(name, progress);
   }

   private static boolean looksLikeCommissionLine(String lower) {
      boolean hasProgressToken = lower.contains("%") || lower.contains("done") || lower.contains("completed")
         || lower.contains("claimable") || lower.contains("click to claim") || FRACTION_PROGRESS_PATTERN.matcher(lower).find();
      if (!hasProgressToken) {
         return false;
      }
      for (String known : KNOWN_COMMISSIONS) {
         if (lower.startsWith(known.toLowerCase(Locale.ROOT))) {
            return true;
         }
      }
      for (String hint : COMMISSION_NAME_HINTS) {
         if (lower.contains(hint)) {
            return true;
         }
      }
      return false;
   }

   private static Double parseProgress(String clean) {
      String lower = clean.toLowerCase(Locale.ROOT);
      if (lower.contains("done") || lower.contains("completed") || lower.contains("claimable") || lower.contains("click to claim")) {
         return 100.0;
      }
      Matcher matcher = PROGRESS_PATTERN.matcher(clean);
      if (matcher.find()) {
         try {
            return Double.parseDouble(matcher.group(1));
         } catch (NumberFormatException e) {
            return null;
         }
      }
      Matcher fraction = FRACTION_PROGRESS_PATTERN.matcher(clean);
      if (fraction.find()) {
         try {
            double current = Double.parseDouble(fraction.group(1).replace(",", ""));
            double total = Double.parseDouble(fraction.group(2).replace(",", ""));
            return total <= 0.0 ? null : Math.max(0.0, Math.min(100.0, current / total * 100.0));
         } catch (NumberFormatException e) {
            return null;
         }
      }
      return null;
   }

   private static String normalizeAreaLine(String line) {
      String stripped = RX_LEADING_SYMBOLS.matcher(line).replaceAll("").trim();
      if (stripped.isEmpty()) {
         return null;
      }
      String lower = stripped.toLowerCase(Locale.ROOT);
      if (lower.contains("commission") || lower.contains("done") || stripped.contains("%")) {
         return null;
      }
      return RX_SPACES.matcher(stripped).replaceAll(" ").trim();
   }

   private static boolean equalsAnyIgnoreCase(String value, String... options) {
      for (String option : options) {
         if (value.equalsIgnoreCase(option)) {
            return true;
         }
      }
      return false;
   }

   private record CommissionEntry(String name, double progress) {
   }

   /** Names of the list just before a claim, plus when. */
   private record IgnoredState(List<String> names, long at) {
      static IgnoredState of(List<CommissionEntry> entries, long at) {
         return new IgnoredState(entries.stream().map(e -> e.name().toLowerCase(Locale.ROOT)).toList(), at);
      }

      boolean sameNames(List<CommissionEntry> entries) {
         if (entries.size() != this.names.size()) {
            return false;
         }
         for (int i = 0; i < this.names.size(); i++) {
            if (!this.names.get(i).equals(entries.get(i).name().toLowerCase(Locale.ROOT))) {
               return false;
            }
         }
         return true;
      }
   }
}
