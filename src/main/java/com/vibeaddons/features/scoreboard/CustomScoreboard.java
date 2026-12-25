package com.vibeaddons.features.scoreboard;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * Custom Scoreboard: replaces the vanilla sidebar with a rounded dark panel, centred title, no red numbers,
 * movable and scalable in Edit GUI.
 */
public final class CustomScoreboard extends Feature {
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_NUMBER = java.util.regex.Pattern.compile("\\d[\\d,]*(\\.\\d+)?");
   private static final java.util.regex.Pattern RX_AMP_CODE = java.util.regex.Pattern.compile("&([0-9a-fk-orA-FK-OR])");
   public static final CustomScoreboard INSTANCE = new CustomScoreboard();
   static final String[] ALIGN = {"Left", "Centre", "Right"};
   private static final int PAD_X = 8;
   private static final int PAD_Y = 7;
   private static final int LINE = 10;
   private static final List<String> SAMPLE = List.of(
      "§e§lSKYBLOCK", "§712/11/26 §8m103CB", "", "§fSummer 17th", "§710:10am §e☀", "§7⏣ §aYour Island", "",
      "§fPurse: §6167,928,441", "§fBits: §b29,514", "", "§fObjective", "§eCraft a workbench", "", "§ewww.hypixel.net");

   private CustomScoreboard() {
      super("customscoreboard", "Custom Scoreboard", "A cleaner sidebar: rounded dark panel, centred title, no red numbers, movable", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "☰";
   }

   @Override
   public int iconColor() {
      return 0xFFFFFF55;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   /** Called from the Hud mixin: true hides the vanilla sidebar. */
   public static boolean replacesVanilla() {
      return INSTANCE.isEnabled();
   }

   @Override
   public void init() {
      Config.get();
      HudPos def = new HudPos();
      def.copy(new Config().pos);
      HudLayout.register(new PosElement("Scoreboard", () -> c().pos, def,
         () -> size(preview())[0], () -> size(preview())[1],
         g -> draw(g, preview()), CustomScoreboard::savePos, this::isEnabled));
      SafeEvents.attachElementAfter(VanillaHudElements.SCOREBOARD, VibeAddons.id("custom_scoreboard"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.level == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         List<String> lines = lines(mc);
         if (lines == null) {
            return;
         }
         Config c = c();
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         int[] sz = size(lines);
         migrate(c, w, sz[0]);
         int lx = liveX(c, w, sz[0]);
         if (c.rightAnchor && w > 0) {
            c.pos.fx = com.vibeaddons.core.hud.HudPos.fraction(lx, w); // keep the Edit GUI box where it is drawn
         }
         g.pose().translate(lx, c.pos.y(h));
         g.pose().scale(c.pos.scale, c.pos.scale);
         draw(g, lines, sz);
         g.pose().popMatrix();
      });
   }

   /** Vanilla sidebar order, built once instead of every frame. */
   private static final Comparator<PlayerScoreEntry> SIDEBAR_ORDER =
      Comparator.comparingInt(PlayerScoreEntry::value).reversed().thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER);

   private static List<String> preview() {
      List<String> live = lines(Minecraft.getInstance());
      return live == null ? custom(new ArrayList<>(SAMPLE)) : live;
   }

   /** "&" colour codes typed in settings become "§" codes. */
   private static String colours(String s) {
      return RX_AMP_CODE.matcher(s).replaceAll("§$1");
   }

   private static boolean isUrl(String line) {
      return Skyblock.strip(line).trim().toLowerCase(java.util.Locale.ROOT).endsWith("hypixel.net");
   }

   /** Applies the custom title and URL line text (blank = keep Hypixel's) and the hide-URL option. */
   private static List<String> custom(List<String> out) {
      Config c = c();
      if (!out.isEmpty() && c.customTitle != null && !c.customTitle.isBlank()) {
         out.set(0, colours(c.customTitle));
      }
      for (int i = out.size() - 1; i >= 1; i--) {
         if (c.compactNumbers) {
            String p = Skyblock.strip(out.get(i)).trim();
            if (p.startsWith("Purse:") || p.startsWith("Piggy:") || p.startsWith("Bits:")) {
               // Hypixel splits the line into team prefix/suffix, so colour codes can sit inside the number: read the
               // digits from the stripped text and rebuild the line around them.
               String raw = out.get(i);
               java.util.regex.Matcher m = RX_NUMBER.matcher(p);
               int first = -1;
               for (int k = 0; k < raw.length(); k++) {
                  if (Character.isDigit(raw.charAt(k)) && (k == 0 || raw.charAt(k - 1) != '\u00a7')) {
                     first = k;
                     break;
                  }
               }
               if (m.find() && first >= 0) {
                  double v = Double.parseDouble(m.group().replace(",", ""));
                  out.set(i, raw.substring(0, first) + compact(v) + p.substring(m.end()));
               }
            }
         }
         if (isUrl(out.get(i))) {
            if (c.hideServerAd) {
               out.remove(i);
            } else if (c.customFooter != null && !c.customFooter.isBlank()) {
               out.set(i, colours(c.customFooter));
            }
         }
      }
      while (out.size() > 1 && Skyblock.strip(out.get(out.size() - 1)).isBlank()) {
         out.remove(out.size() - 1);
      }
      return out;
   }

   /** Title then the sidebar lines (top to bottom) as §-formatted strings, or null when there is no sidebar. */
   private static List<String> lines(Minecraft mc) {
      long now = com.vibeaddons.core.util.Ticks.now();
      if (now != linesTick || mc.level != linesLevel) {
         lines = readLines(mc);
         linesTick = now;
         linesLevel = mc.level;
      }
      return lines;
   }

   /** The built lines, kept for the rest of the client tick (at most one tick old). */
   private static List<String> lines;
   private static long linesTick = -1L;
   private static Object linesLevel;

   private static List<String> readLines(Minecraft mc) {
      if (mc.level == null) {
         return null;
      }
      Scoreboard sb = mc.level.getScoreboard();
      Objective obj = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
      if (obj == null) {
         return null;
      }
      Config c = c();
      List<PlayerScoreEntry> entries = new ArrayList<>(sb.listPlayerScores(obj));
      entries.removeIf(PlayerScoreEntry::isHidden);
      entries.sort(SIDEBAR_ORDER);
      List<String> out = new ArrayList<>();
      out.add(ItemData.formatted(obj.getDisplayName()));
      int n = 0;
      for (PlayerScoreEntry e : entries) {
         if (n++ >= 15) {
            break;
         }
         PlayerTeam team = sb.getPlayersTeam(e.owner());
         Component name = e.display() != null ? e.display() : PlayerTeam.formatNameForTeam(team, e.ownerName());
         String line = ItemData.formatted(name);
         if (c.numbers && !isUrl(line)) {
            line = line + " §c" + e.value();
         }
         out.add(line);
      }
      return custom(out);
   }

   /** On save, remember which screen edge the box sits nearest so it stays pinned to it when it resizes. */
   private static void savePos() {
      Config c = c();
      int w = Minecraft.getInstance().getWindow().getGuiScaledWidth();
      float bw = size(preview())[0] * c.pos.scale;
      float left = c.pos.x(w);
      c.rightAnchor = left + bw / 2.0F > w / 2.0F;
      c.rightEdge = w <= 0 ? 1.0F : (left + bw) / w;
      c.save();
   }

   /**
    * Left x for the live box: left edge fixed, or right edge fixed when the box was placed on the right half, so it
    * grows to the left like Hypixel's sidebar when a line (e.g. "Purse: 1,222,335,420 (+5)") gets longer. Never runs
    * off the screen: a box that would cross the right edge is pushed left instead.
    */
   private static int liveX(Config c, int w, int boxW) {
      int x = c.rightAnchor ? Math.round(c.rightEdge * w - boxW * c.pos.scale) : c.pos.x(w);
      int maxX = w - Math.round(boxW * c.pos.scale);
      return Math.max(0, Math.min(x, maxX));
   }

   /**
    * One-time update of older settings: lines centred (Akame's default) and a box sitting on the right half of the
    * screen pinned by its right edge, so it widens leftwards.
    */
   private static void migrate(Config c, int w, int boxW) {
      if (c.version >= 1 || w <= 0) {
         return;
      }
      c.version = 1;
      c.align = 1;
      if (!c.rightAnchor) {
         float left = c.pos.x(w);
         float bw = boxW * c.pos.scale;
         if (left + bw / 2.0F > w / 2.0F) {
            c.rightAnchor = true;
            c.rightEdge = Math.min(1.0F, (left + bw) / w);
         }
      }
      c.save();
   }

   private static int[] size(List<String> lines) {
      Font font = Minecraft.getInstance().font;
      int w = 0;
      for (String l : lines) {
         w = Math.max(w, Fonts.width(font, l));
      }
      int body = Math.max(0, lines.size() - 1) * LINE;
      return new int[]{w + PAD_X * 2, PAD_Y + 9 + c().titleGap + body + PAD_Y - 2};
   }

   private static void draw(GuiGraphicsExtractor g, List<String> lines) {
      draw(g, lines, size(lines));
   }

   /** Corner radius for the colour backgrounds: the scoreboard's own Corner Roundness setting, whatever the HUD style. */
   private static int styleRadius(Config c, int w, int h) {
      return Math.max(0, Math.min(c.radius, Math.min(w, h) / 2));
   }

   /** Solid colour or gradient background, in the shape of the current HUD style. */
   private static void colourBox(GuiGraphicsExtractor g, Config c, int w, int h) {
      int op = com.vibeaddons.core.hud.HudStyle.opacity(c.opacity);
      float a = Math.max(0, Math.min(100, op)) / 100.0F;
      int r = styleRadius(c, w, h);
      if (com.vibeaddons.core.hud.HudStyle.wabi()) {
         // Wabi's soft drop shadow.
         for (int i = 5; i >= 1; i--) {
            int s = i * 2;
            int sa = Math.round(0x50 * a * (6 - i) / 15.0F);
            if (sa > 0) {
               Draw.roundFill(g, -s / 2, -s / 2 + 1, w + s, h + s, r + s / 2, sa << 24);
            }
         }
      }
      int c1 = Palette.argb(c.bgColor1, 0.0F, a);
      if (c.bgMode == 2) {
         Draw.roundFill(g, 0, 0, w, h, r, c1);
      } else {
         int c2 = Palette.argb(c.bgColor2, 0.5F, a);
         if (c.gradDir == 1) {
            Draw.sidewaysGradient(g, w, h, r, c1, c2);
         } else {
            Draw.roundGradient(g, 0, 0, w, h, r, c1, c2);
         }
      }
      if (c.outline) {
         int oc = com.vibeaddons.core.hud.HudStyle.wabi() ? 0x66EBEBEB : 0x30FFFFFF;
         Draw.roundOutline(g, 0, 0, w, h, r, oc);
      }
   }

   /** {@code sz} is {@link #size} of these lines, when the caller already has it. */
   private static void draw(GuiGraphicsExtractor g, List<String> lines, int[] sz) {
      Config c = c();
      Font font = Minecraft.getInstance().font;
      int a = Math.round(Math.max(0, Math.min(100, c.opacity)) * 2.55F);
      if (com.vibeaddons.core.ui.Theme.syncs(com.vibeaddons.core.ui.Theme.Sync.SCOREBOARD)) {
         com.vibeaddons.core.hud.HudStyle.menuBox(g, sz[0], sz[1], 1.0F);
      } else if (com.vibeaddons.core.hud.HudStyle.clear(c.bgMode == TRANSPARENT)) {
         // Text only: no box, no outline.
      } else if (c.bgMode == 1 && ScoreboardBackground.ready()) {
         ScoreboardBackground.draw(g, sz[0], sz[1], c.bgFit, Math.round(Math.max(0, Math.min(100, c.bgOpacity)) * 2.55F));
         int dim = Math.round(Math.max(0, Math.min(90, c.bgDim)) * 2.55F);
         if (dim > 0) {
            g.fill(0, 0, sz[0], sz[1], dim << 24);
         }
         if (c.outline) {
            Draw.roundOutline(g, 0, 0, sz[0], sz[1], 0, 0x30FFFFFF);
         }
      } else if (c.bgMode == 2 || c.bgMode == 3) {
         colourBox(g, c, sz[0], sz[1]);
      } else if (com.vibeaddons.core.hud.HudStyle.themed()) {
         com.vibeaddons.core.hud.HudStyle.box(g, 0, 0, sz[0], sz[1], c.background ? c.opacity : 0, c.outline, c.radius);
      } else {
      if (c.background) {
         Draw.roundFill(g, 0, 0, sz[0], sz[1], c.radius, a << 24 | 0x0E0E12);
      }
      if (c.outline) {
         Draw.roundOutline(g, 0, 0, sz[0], sz[1], c.radius, 0x30FFFFFF);
      }
      }
      int inner = sz[0] - PAD_X * 2;
      String title = lines.get(0);
      int tw = Fonts.width(font, title);
      Fonts.text(g, font, title, PAD_X + (c.centerTitle ? (inner - tw) / 2 : 0), PAD_Y, 0xFFFFFFFF, c.textShadow);
      int y = PAD_Y + 9 + c.titleGap;
      for (int i = 1; i < lines.size(); i++) {
         String l = lines.get(i);
         int lw = Fonts.width(font, l);
         int x = switch (c.align) {
            case 1 -> PAD_X + (inner - lw) / 2;
            case 2 -> PAD_X + inner - lw;
            default -> PAD_X;
         };
         Fonts.text(g, font, l, x, y, 0xFFFFFFFF, c.textShadow);
         y += LINE;
      }
   }

   static String compact(double v) {
      if (v >= 1e9) return trim(v / 1e9) + "B";
      if (v >= 1e6) return trim(v / 1e6) + "M";
      if (v >= 1e3) return trim(v / 1e3) + "k";
      return trim(v);
   }

   private static String trim(double v) {
      String s = String.format(java.util.Locale.ROOT, "%.1f", v);
      return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
   }

   public static final class Config {
      private static Config instance;
      public boolean background = true;
      public int opacity = 55;
      public boolean outline = true;
      public int radius = 6;
      public boolean centerTitle = true;
      /** Line alignment: 0 left, 1 centre (default), 2 right. */
      public int align = 1;
      /** Settings format (missing in old files = 0): 1 = lines centred and right-half boxes pinned right (see migrate). */
      public int version = 0;
      /** Background type (BG_TYPES): 0 colour panel, 1 the player's own picture, 2 solid colour, 3 gradient, 4 transparent. */
      public int bgMode = 0;
      /** Solid colour / gradient start (Palette value: index, Chroma or custom RGB). */
      public int bgColor1 = Palette.custom(0x1A1028);
      /** Gradient end colour. */
      public int bgColor2 = Palette.custom(0x6A3A9A);
      /** Gradient direction: 0 top to bottom, 1 left to right. */
      public int gradDir = 0;
      /** Picture file in config/vibeaddons/ ("" = none). */
      public String bgImage = "";
      /** 0 fill (crop), 1 stretch, 2 fit. */
      public int bgFit = 0;
      public int bgOpacity = 100;
      /** Darkens the picture so the text stays readable, 0-90 %. */
      public int bgDim = 30;
      /** Set from the HUD editor: pin the right edge instead of the left. */
      public boolean rightAnchor = true;
      public float rightEdge = 1.0F;
      public int titleGap = 4;
      public boolean numbers = false;
      public boolean hideServerAd = false;
      /** Purse / Piggy / Bits as 167.9M instead of 167,928,441. */
      public boolean compactNumbers = false;
      /** Text in place of the "SKYBLOCK" title, "&" colour codes allowed ("" = Hypixel's own). */
      public String customTitle = "";
      /** Text in place of the www.hypixel.net line, "&" colour codes allowed ("" = Hypixel's own). */
      public String customFooter = "";
      public boolean textShadow = true;
      public HudPos pos = new HudPos(0.84F, 0.30F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("customscoreboard", Config.class, Config::new);
            if (instance.pos == null) instance.pos = new Config().pos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("customscoreboard", this);
      }
   }

   private static final int TRANSPARENT = 4;
   static final String[] BG_TYPES = {"Default", "Picture", "Solid colour", "Gradient", "Transparent"};
   static final String[] GRAD_DIRS = {"Top to bottom", "Left to right"};

   static final class SettingsScreen extends VibeScreen {
      /** Typed / pasted picture path, not saved. */
      private String path = "";

      SettingsScreen(Screen parent) {
         super("Custom Scoreboard", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Header("Panel"));
         if (com.vibeaddons.core.ui.Theme.syncs(com.vibeaddons.core.ui.Theme.Sync.SCOREBOARD)) {
            this.rows.add(com.vibeaddons.core.ui.PanelBackground.syncRow(this));
         } else {
            this.panelRows(c);
         }
         this.rows.add(new Header("Text"));
         this.rows.add(new Toggle("Centre title", () -> c.centerTitle, v -> c.centerTitle = v));
         this.rows.add(new Dropdown("Line alignment", ALIGN, () -> c.align, v -> c.align = v));
         this.rows.add(new Slider("Gap under title", 0.0, 10.0, 1.0, () -> c.titleGap, v -> c.titleGap = (int)Math.round(v), v -> Math.round(v) + "px"));
         this.rows.add(new Toggle("Red score numbers", () -> c.numbers, v -> c.numbers = v));
         this.rows.add(new TextInput("Title text", "SKYBLOCK", 64, () -> c.customTitle, v -> c.customTitle = v).codes());
         this.rows.add(new TextInput("Bottom line text", "www.hypixel.net", 64, () -> c.customFooter, v -> c.customFooter = v).codes());
         this.rows.add(new Link("Colour & format codes", () -> "&a &l ...", () -> new com.vibeaddons.core.ui.FormatCodesScreen(this)));
         this.rows.add(new Toggle("Compact purse & bits (1.2M)", () -> c.compactNumbers, v -> c.compactNumbers = v));
         this.rows.add(new Toggle("Hide bottom line", () -> c.hideServerAd, v -> c.hideServerAd = v));
         this.rows.add(new Toggle("Text shadow", () -> c.textShadow, v -> c.textShadow = v));
      }

      /** The scoreboard's own background, hidden while it follows the menu's look. */
      private void panelRows(Config c) {
         this.rows.add(new Dropdown("Background type", BG_TYPES, () -> c.bgMode, v -> {
            c.bgMode = v;
            this.rebuild();
         }));
         if (c.bgMode == 1) {
            this.rows.add(new Link("Background picture", ScoreboardBackground::status, () -> {
               ScoreboardBackground.choose();
               return null;
            }));
            this.rows.add(new TextInput("Or paste file path", "C:\\...\\picture.gif", 400, () -> this.path, v -> this.path = v));
            this.rows.add(new Link("Use pasted path", () -> "", () -> {
               ScoreboardBackground.importFile(this.path);
               this.path = "";
               return null;
            }));
            this.rows.add(new Dropdown("Picture fit", ScoreboardBackground.FIT, () -> c.bgFit, v -> c.bgFit = v));
            this.rows.add(new Slider("Picture opacity", 0.0, 100.0, 5.0, () -> c.bgOpacity, v -> c.bgOpacity = (int)Math.round(v), v -> Math.round(v) + "%"));
            this.rows.add(new Slider("Picture darkness", 0.0, 90.0, 5.0, () -> c.bgDim, v -> c.bgDim = (int)Math.round(v), v -> Math.round(v) + "%"));
            this.rows.add(new Link("Remove picture", () -> "", () -> {
               ScoreboardBackground.clear();
               this.rebuild();
               return null;
            }));
         }
         if (c.bgMode == 2 || c.bgMode == 3) {
            this.rows.add(new ColorPicker(c.bgMode == 2 ? "Background colour" : "Gradient start", () -> c.bgColor1, v -> c.bgColor1 = v));
            if (c.bgMode == 3) {
               this.rows.add(new ColorPicker("Gradient end", () -> c.bgColor2, v -> c.bgColor2 = v));
               this.rows.add(new Dropdown("Gradient direction", GRAD_DIRS, () -> c.gradDir, v -> c.gradDir = v));
            }
         }
         if (c.bgMode != TRANSPARENT) {
            this.rows.add(new Toggle("Background", () -> c.background, v -> c.background = v));
            this.rows.add(new Slider("Background opacity", 0.0, 100.0, 5.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
            this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
            this.rows.add(new Slider("Corner roundness", 0.0, 10.0, 1.0, () -> c.radius, v -> c.radius = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         }
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         ScoreboardBackground.clear();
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
