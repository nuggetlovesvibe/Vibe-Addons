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
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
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
      HudElementRegistry.attachElementAfter(VanillaHudElements.SCOREBOARD, VibeAddons.id("custom_scoreboard"), (g, delta) -> {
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
      return live == null ? SAMPLE : live;
   }

   /** Title then the sidebar lines (top to bottom) as §-formatted strings, or null when there is no sidebar. */
   private static List<String> lines(Minecraft mc) {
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
         String plain = Skyblock.strip(line).trim();
         if (c.hideServerAd && plain.equalsIgnoreCase("www.hypixel.net")) {
            continue;
         }
         if (c.numbers) {
            line = line + " §c" + e.value();
         }
         out.add(line);
      }
      // Drop trailing blank lines left after hiding the ad line.
      while (out.size() > 1 && Skyblock.strip(out.get(out.size() - 1)).isBlank()) {
         out.remove(out.size() - 1);
      }
      return out;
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

   /** Left x for the live box: left edge fixed, or right edge fixed when the box was placed on the right half. */
   private static int liveX(Config c, int w, int boxW) {
      return c.rightAnchor ? Math.round(c.rightEdge * w - boxW * c.pos.scale) : c.pos.x(w);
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

   /** {@code sz} is {@link #size} of these lines, when the caller already has it. */
   private static void draw(GuiGraphicsExtractor g, List<String> lines, int[] sz) {
      Config c = c();
      Font font = Minecraft.getInstance().font;
      int a = Math.round(Math.max(0, Math.min(100, c.opacity)) * 2.55F);
      if (com.vibeaddons.core.hud.HudStyle.wabi()) {
         com.vibeaddons.core.hud.HudStyle.box(g, sz[0], sz[1], c.background ? c.opacity : 0, c.outline);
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

   public static final class Config {
      private static Config instance;
      public boolean background = true;
      public int opacity = 55;
      public boolean outline = true;
      public int radius = 6;
      public boolean centerTitle = true;
      public int align = 0;
      /** Set from the HUD editor: pin the right edge instead of the left. */
      public boolean rightAnchor = false;
      public float rightEdge = 1.0F;
      public int titleGap = 4;
      public boolean numbers = false;
      public boolean hideServerAd = false;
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

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Custom Scoreboard", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Header("Panel"));
         this.rows.add(new Toggle("Background", () -> c.background, v -> c.background = v));
         this.rows.add(new Slider("Background opacity", 0.0, 100.0, 5.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
         this.rows.add(new Slider("Corner roundness", 0.0, 10.0, 1.0, () -> c.radius, v -> c.radius = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Header("Text"));
         this.rows.add(new Toggle("Centre title", () -> c.centerTitle, v -> c.centerTitle = v));
         this.rows.add(new Dropdown("Line alignment", ALIGN, () -> c.align, v -> c.align = v));
         this.rows.add(new Slider("Gap under title", 0.0, 10.0, 1.0, () -> c.titleGap, v -> c.titleGap = (int)Math.round(v), v -> Math.round(v) + "px"));
         this.rows.add(new Toggle("Red score numbers", () -> c.numbers, v -> c.numbers = v));
         this.rows.add(new Toggle("Hide www.hypixel.net", () -> c.hideServerAd, v -> c.hideServerAd = v));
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
