package com.vibeaddons.features.fancytab;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;

/**
 * Fancy Tab List: redraws SkyBlock's tab list as tidy themed panels, one per section (Info, Players, Skills, ...),
 * with the empty filler lines dropped.
 */
public final class FancyTabList extends Feature {
   public static final FancyTabList INSTANCE = new FancyTabList();
   private static final Comparator<PlayerInfo> ORDER = Comparator
      .comparingInt((PlayerInfo i) -> i.getGameMode() == GameType.SPECTATOR ? 1 : 0)
      .thenComparing(i -> i.getTeam() == null ? "" : i.getTeam().getName())
      .thenComparing(i -> i.getProfile().name(), String.CASE_INSENSITIVE_ORDER);

   private FancyTabList() {
      super("fancytab", "Fancy Tab List", "Shows the SkyBlock tab list as clean themed panels without the empty lines", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "☰";
   }

   @Override
   public net.minecraft.client.gui.screens.Screen createSettingsScreen(net.minecraft.client.gui.screens.Screen parent) {
      return new FancyTabScreen(parent);
   }

   @Override
   public void init() {
      FancyTabConfig.get();
      HudElementRegistry.replaceElement(VanillaHudElements.PLAYER_LIST, old -> (HudElement) (g, d) -> {
         Minecraft mc = Minecraft.getInstance();
         if (this.isEnabled() && Skyblock.inSkyblock() && mc.options.keyPlayerList.isDown() && mc.getConnection() != null) {
            try {
               this.draw(g, mc);
               return;
            } catch (Throwable ignored) {
            }
         }
         old.extractRenderState(g, d);
      });
   }

   private static final java.util.regex.Pattern KNOWN_HEADER = java.util.regex.Pattern.compile("Info|Players \\(\\d+\\)|Account Info|Area|Server Info");
   private static final java.util.Set<String> FOOTER_HEADERS = java.util.Set.of("Active Effects", "Cookie Buff", "Mixins", "Effects", "Booster Cookie", "Potions");

   /** What the tab list says, with its text widths. Read once per client tick instead of every frame. */
   private record Content(List<Component> players, List<List<Component>> blocks, int colW, int nameW) {
   }

   private static Content content;
   private static long contentTick = -1L;

   private static Content content(Minecraft mc) {
      long now = com.vibeaddons.core.util.Ticks.now();
      if (content == null || now != contentTick) {
         content = readContent(mc);
         contentTick = now;
      }
      return content;
   }

   /** Sections: a header line followed by its lines. Sections with the same header (Hypixel repeats "Players (n)" per column) are merged. */
   private static List<List<Component>> sections(Minecraft mc) {
      List<PlayerInfo> infos = new ArrayList<>(mc.getConnection().getListedOnlinePlayers());
      // Hypixel's real tab lines are fake profiles named "!A-a", "!B-b"... in column order; everything else (NPCs, real entities) is skipped
      infos.removeIf(i -> !i.getProfile().name().startsWith("!"));
      infos.sort(Comparator.comparing(i -> i.getProfile().name()));
      java.util.LinkedHashMap<String, List<Component>> out = new java.util.LinkedHashMap<>();
      // A line is only dropped as a duplicate when an EARLIER run of the same header already had it (Hypixel repeats
      // headers per column). Repeats inside one run are real, e.g. two "Tungsten: NOT LOOTED" Frozen Corpses.
      java.util.Set<String> seen = new java.util.HashSet<>();
      java.util.List<String> run = new ArrayList<>();
      List<Component> cur = null;
      String curKey = null;
      for (PlayerInfo info : infos) {
         Component c = mc.gui.hud.getTabList().getNameForDisplay(info);
         if (c == null) continue;
         String plain = Skyblock.strip(c.getString()).trim();
         if (plain.isEmpty()) continue;
         boolean known = KNOWN_HEADER.matcher(plain).matches();
         boolean bold = (c.getString().contains("§l") || c.getStyle().isBold()) && !plain.startsWith("[");
         if (known || bold || cur == null) {
            seen.addAll(run);
            run.clear();
            curKey = plain;
            cur = out.computeIfAbsent(curKey, k -> new ArrayList<>(List.of(c)));
            continue;
         }
         String key = curKey + "\u0000" + plain;
         if (seen.contains(key)) continue;
         run.add(key);
         cur.add(c);
      }
      return new ArrayList<>(out.values());
   }

   private static boolean isPlayers(List<Component> s) {
      return Skyblock.strip(s.get(0).getString()).trim().startsWith("Players");
   }

   /** Footer blocks: Cookie Buff, Active Effects (potions, mixins, god splash...) and any other footer heading. */
   private static List<List<Component>> footerBlocks(Minecraft mc) {
      List<List<Component>> out = new ArrayList<>();
      Component footer = ((com.vibeaddons.mixin.fancytab.TabOverlayAccessor) mc.gui.hud.getTabList()).vibe$footer();
      if (footer == null) return out;
      List<Component> cur = null;
      for (String rawLine : footer.getString().split("\n")) {
         String l = Skyblock.strip(rawLine).trim();
         if (l.isEmpty() || l.toLowerCase().contains("hypixel.net") || l.toLowerCase().contains("store.")) continue;
         boolean head = FOOTER_HEADERS.contains(l) || l.endsWith(":") && !l.contains(" ");
         if (head || cur == null) {
            cur = new ArrayList<>();
            out.add(cur);
            cur.add(Component.literal(l.endsWith(":") ? l : l + ":").withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD));
            if (head) continue;
         }
         cur.add(Component.literal(" " + l).withStyle(net.minecraft.ChatFormatting.GRAY));
      }
      return out;
   }

   private static Content readContent(Minecraft mc) {
      Font f = mc.font;
      List<List<Component>> secs = sections(mc);
      List<Component> players = null;
      List<List<Component>> blocks = new ArrayList<>();
      for (List<Component> s : secs) {
         if (players == null && isPlayers(s)) { players = s; continue; }
         String title = Skyblock.strip(s.get(0).getString()).trim();
         boolean generic = title.equals("Info") || title.equals("Account Info") || title.equals("Server Info");
         List<Component> cur = null;
         if (!generic) { cur = new ArrayList<>(); cur.add(s.get(0)); blocks.add(cur); } // e.g. Coop keeps its title
         for (int k = 1; k < s.size(); k++) {
            Component c = s.get(k);
            if (generic && (cur == null || !Skyblock.strip(c.getString()).startsWith(" "))) { cur = new ArrayList<>(); blocks.add(cur); }
            cur.add(c);
         }
      }
      blocks.addAll(footerBlocks(mc));
      blocks.removeIf(List::isEmpty);

      // uniform column width for the category blocks
      int colW = 100;
      for (List<Component> b : blocks) for (Component c : b) colW = Math.max(colW, f.width(c) + 12);
      int nameW = 60;
      if (players != null) {
         for (int i = 1; i < players.size(); i++) nameW = Math.max(nameW, f.width(players.get(i)) + 10);
      }
      return new Content(players, blocks, colW, nameW);
   }

   private void draw(GuiGraphicsExtractor g, Minecraft mc) {
      Font f = mc.font;
      int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
      final int gap = 4, line = 10;
      boolean wide = FancyTabConfig.get().horizontal;
      Content content = content(mc);
      List<Component> players = content.players();
      List<List<Component>> blocks = content.blocks();
      int colW = content.colW(), nameW = content.nameW();
      // players: tall and narrow (max 2 name columns, up to ~ 20 rows)
      int pCols = 0, pRows = 0, pW = 0, pH = 0;
      if (players != null) {
         int n = players.size() - 1;
         int maxRows = wide ? 8 : Math.max(5, (sh - 60) / line - 2);
         pCols = n > 20 ? 2 : 1;
         while (pCols < (wide ? 8 : 4) && (n + pCols - 1) / pCols > maxRows) pCols++;
         pRows = n == 0 ? 0 : (n + pCols - 1) / pCols;
         pW = Math.max(pCols * nameW + 8, f.width(players.get(0)) + 16);
         pH = (pRows + 1) * line + 10;
      }
      // number of block columns next to the players: enough that the area is roughly square
      int area = 0;
      for (List<Component> b : blocks) area += (b.size() * line + 8 + gap) * (colW + gap);
      int side = Math.max(1, (int) Math.round((Math.sqrt(area + (double) pW * pH) - pW) / (colW + gap)));
      if (wide) side = Integer.MAX_VALUE; // as many columns as fit across: short strip along the top
      side = Math.min(side, Math.max(1, blocks.size()));
      while (side > 1 && pW + gap + side * (colW + gap) > sw - 16) side--;
      int totalW = (players == null ? -gap : pW) + gap + side * (colW + gap) - gap;
      int x0 = (sw - totalW) / 2, top = 12;
      // columns: the players panel occupies the left; blocks go to the right, then below when that gets taller
      int pSpan = players == null ? 0 : Math.max(1, (pW + gap + colW / 2) / (colW + gap));
      int nCols = pSpan + side;
      int cW = (totalW - (nCols - 1) * gap) / nCols;
      int[] colY = new int[nCols];
      java.util.Arrays.fill(colY, top);
      if (players != null) {
         int w = pSpan * (cW + gap) - gap;
         Theme.panel(g, x0, top, w, pH);
         Component head = players.get(0);
         g.text(f, head, x0 + (w - f.width(head)) / 2, top + 4, 0xFFFFFFFF, true);
         Draw.roundFill(g, x0 + 4, top + 13, w - 8, 1, 0, 0x40FFFFFF);
         int nw = (w - 8) / pCols;
         for (int i = 1; i < players.size(); i++) {
            int idx = i - 1;
            g.text(f, players.get(i), x0 + 6 + (idx / pRows) * nw, top + 16 + (idx % pRows) * line, 0xFFFFFFFF, true);
         }
         for (int c = 0; c < pSpan; c++) colY[c] = top + pH + gap;
      }
      for (List<Component> b : blocks) {
         int c = 0;
         for (int k = 1; k < nCols; k++) if (colY[k] < colY[c]) c = k;
         int x = x0 + c * (cW + gap), h = b.size() * line + 8;
         Theme.panel(g, x, colY[c], cW, h);
         int ly = colY[c] + 4;
         for (int k = 0; k < b.size(); k++) {
            Component t = b.get(k);
            g.text(f, t, k == 0 && b.size() > 1 && !b.get(0).getString().contains(":") ? x + (cW - f.width(t)) / 2 : x + 6, ly, 0xFFFFFFFF, true);
            if (k == 0 && b.size() > 1) Draw.roundFill(g, x + 4, ly + 9, cW - 8, 1, 0, 0x30FFFFFF);
            ly += line;
         }
         colY[c] += h + gap;
      }
   }
}
