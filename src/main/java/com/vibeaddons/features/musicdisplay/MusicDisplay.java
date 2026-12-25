package com.vibeaddons.features.musicdisplay;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.ui.Draw;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * Music Display: shows what's playing on the PC (cover, song, artist, time played / left) as a movable HUD,
 * plus an optional separate Lyrics HUD. Reads from Windows' media controls, so any player works.
 */
public final class MusicDisplay extends Feature {
   public static final MusicDisplay INSTANCE = new MusicDisplay();

   static final int WIDTH = 180;
   static final int COVER = 40;
   static final int PAD = 4;
   static final int LYRICS_WIDTH = 220;
   static final int LINE = 11;

   private static final NowPlaying.Track SAMPLE = new NowPlaying.Track("", "Song Name", "Artist", "Album", false, 200000L, 80000L, 0L);

   private MusicDisplay() {
      super("musicdisplay", "Music Display", "Shows the song playing on your PC (Spotify, Apple Music, YouTube, etc.) with cover art, time and lyrics", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "♫";
   }

   @Override
   public int iconColor() {
      return 0xFF1ED760;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new MusicDisplayScreen(parent);
   }

   static MusicDisplayConfig c() {
      return MusicDisplayConfig.get();
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (!enabled) {
         NowPlaying.stop();
      }
   }

   @Override
   public void init() {
      MusicDisplayConfig.get();
      Runtime.getRuntime().addShutdownHook(new Thread(NowPlaying::stop, "Vibe Music Display shutdown"));
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         boolean on = this.isEnabled();
         NowPlaying.tick(on);
         Lyrics.tick(NowPlaying.track(), on && c().showLyrics);
         AudioSync.tick(on && c().showLyrics && c().autoSync, NowPlaying.track());
         LyricsTranslation.tick(on && c().showLyrics && c().translate, c().translateTo);
      });
      HudPos defMain = new HudPos();
      defMain.copy(new MusicDisplayConfig().pos);
      HudLayout.register(new PosElement(
         "Music Display", () -> c().pos, defMain,
         () -> WIDTH, () -> height(c()),
         g -> drawMain(g, NowPlaying.track() != null ? NowPlaying.track() : SAMPLE),
         () -> c().save(),
         this::isEnabled
      ));
      HudPos defLyrics = new HudPos();
      defLyrics.copy(new MusicDisplayConfig().lyricsPos);
      HudLayout.register(new PosElement(
         "Lyrics", () -> c().lyricsPos, defLyrics,
         () -> LYRICS_WIDTH, () -> lyricsHeight(c()),
         MusicDisplay::drawLyricsPreview,
         () -> c().save(),
         () -> this.isEnabled() && c().showLyrics
      ));
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("music_display"), (g, delta) -> {
         if (!this.isEnabled()) {
            return;
         }
         Minecraft mc = Minecraft.getInstance();
         if (mc.gui.screen() instanceof HudEditorScreen) {
            return; // the editor draws its own previews
         }
         MusicDisplayConfig c = c();
         NowPlaying.Track t = NowPlaying.track();
         if (t == null && c.hideWhenNothing || t != null && !t.playing() && c.hideWhenPaused) {
            return;
         }
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         place(g, c.pos, w, h, () -> drawMain(g, t));
         if (c.showLyrics && t != null) {
            place(g, c.lyricsPos, w, h, () -> drawLyrics(g, t));
         }
      });
   }

   private static void place(GuiGraphicsExtractor g, HudPos pos, int w, int h, Runnable draw) {
      g.pose().pushMatrix();
      g.pose().translate(pos.x(w), pos.y(h));
      g.pose().scale(pos.scale, pos.scale);
      draw.run();
      g.pose().popMatrix();
   }

   // ------------------------------------------------------------------ helpers

   private static Font font() {
      return Minecraft.getInstance().font;
   }

   /** Cuts text to fit {@code max} pixels, adding "..." when it had to cut. */
   static String fit(String s, int max) {
      Font f = font();
      if (com.vibeaddons.core.ui.Fonts.width(f, s) <= max) {
         return s;
      }
      int end = s.length();
      while (end > 0 && com.vibeaddons.core.ui.Fonts.width(f, s.substring(0, end) + "...") > max) {
         end--;
      }
      return s.substring(0, end).trim() + "...";
   }

   static String time(long ms) {
      long s = Math.max(0L, ms / 1000L);
      long h = s / 3600L;
      return h > 0 ? String.format("%d:%02d:%02d", h, s / 60L % 60L, s % 60L) : String.format("%d:%02d", s / 60L, s % 60L);
   }

   private static int textLines(MusicDisplayConfig c) {
      return 1 + (c.showArtist ? 1 : 0) + (c.showAlbum ? 1 : 0);
   }

   static int height(MusicDisplayConfig c) {
      int content = textLines(c) * 10 + (c.showBar ? 6 : 0) + (c.showTimes ? 10 : 0);
      return Math.max(c.showCover ? COVER : 0, content) + PAD * 2;
   }

   static int lyricsHeight(MusicDisplayConfig c) {
      // Normal size fits one row per line; it grows when long lines wrap onto extra rows.
      return Math.max(baseRows(c), lastRows) * LINE + PAD * 2 - 2;
   }

   /** Normal row count: one per line, two when translations go under each line. */
   private static int baseRows(MusicDisplayConfig c) {
      return (c.lyricsAround * 2 + 1) * (c.translate && c.translateUnder ? 2 : 1);
   }

   // ------------------------------------------------------------------ music HUD

   static void drawMain(GuiGraphicsExtractor g, NowPlaying.Track t) {
      MusicDisplayConfig c = c();
      Font f = font();
      int h = height(c);
      com.vibeaddons.core.hud.HudStyle.box(g, WIDTH, h, c.background, false, c.transparent);
      int x = PAD;
      if (c.showCover) {
         int cy = (h - COVER) / 2;
         if (t != null && t != SAMPLE && NowPlaying.hasCover()) {
            g.blit(RenderPipelines.GUI_TEXTURED, NowPlaying.COVER, x, cy, 0.0F, 0.0F, COVER, COVER,
               NowPlaying.COVER_SIZE, NowPlaying.COVER_SIZE, NowPlaying.COVER_SIZE, NowPlaying.COVER_SIZE);
         } else {
            Draw.roundFill(g, x, cy, COVER, COVER, 3, 0xFF2A2433);
            com.vibeaddons.core.ui.Fonts.text(g, f, "♫", x + (COVER - com.vibeaddons.core.ui.Fonts.width(f, "♫")) / 2, cy + (COVER - 8) / 2, Colors.argb(c.barColor), true);
         }
         x += COVER + 6;
      }
      int tw = WIDTH - x - PAD - 1;
      if (t == null) {
         com.vibeaddons.core.hud.HudStyle.text(g, f, "§7" + NowPlaying.status(), x, com.vibeaddons.core.hud.HudStyle.textY(h), -1);
         return;
      }
      int content = textLines(c) * 10 + (c.showBar ? 6 : 0) + (c.showTimes ? 10 : 0);
      int y = (h - content) / 2 + 1;
      String title = t.playing() ? t.title() : "❚❚ " + t.title();
      com.vibeaddons.core.ui.Fonts.text(g, f, fit(title, tw), x, y, t.playing() ? 0xFFFFFFFF : 0xFFBBBBBB, true);
      y += 10;
      if (c.showArtist) {
         scrolling(g, c, t.artist().isEmpty() ? "Unknown artist" : t.artist(), x, y, tw, 0xFFAAAAAA);
         y += 10;
      }
      if (c.showAlbum) {
         scrolling(g, c, t.album(), x, y, tw, 0xFF777777);
         y += 10;
      }
      long pos = t.position();
      long dur = t.duration();
      if (c.showBar) {
         y += 1;
         Draw.roundFill(g, x, y, tw, 3, 1, 0x60FFFFFF);
         if (dur > 0L) {
            int fill = (int)Math.round(tw * Math.min(1.0, pos / (double)dur));
            Draw.roundFill(g, x, y, Math.max(2, fill), 3, 1, Colors.argb(c.barColor));
         }
         y += 5;
      }
      if (c.showTimes) {
         com.vibeaddons.core.ui.Fonts.text(g, f, time(pos), x, y, 0xFFCCCCCC, true);
         if (dur > 0L) {
            String left = "-" + time(dur - pos);
            com.vibeaddons.core.ui.Fonts.text(g, f, left, x + tw - com.vibeaddons.core.ui.Fonts.width(f, left), y, 0xFFCCCCCC, true);
         }
      }
   }

   private static final float SCROLL_SPEED = 25.0F; // px per second
   private static final long SCROLL_PAUSE = 1500L;   // ms to rest at the start of each loop
   private static final int SCROLL_GAP = 30;

   /** Draws text that fits as-is; longer text slides right-to-left in a seamless loop (or gets "..." if scrolling is off). */
   private static void scrolling(GuiGraphicsExtractor g, MusicDisplayConfig c, String s, int x, int y, int w, int color) {
      Font f = font();
      int sw = com.vibeaddons.core.ui.Fonts.width(f, s);
      if (sw <= w || !c.scrollText) {
         com.vibeaddons.core.ui.Fonts.text(g, f, fit(s, w), x, y, color, true);
         return;
      }
      int loop = sw + SCROLL_GAP;
      long cycle = SCROLL_PAUSE + (long)(loop * 1000.0F / SCROLL_SPEED);
      long tInCycle = System.currentTimeMillis() % cycle;
      int off = tInCycle < SCROLL_PAUSE ? 0 : (int)((tInCycle - SCROLL_PAUSE) * SCROLL_SPEED / 1000.0F);
      g.enableScissor(x, y - 1, x + w, y + 9);
      com.vibeaddons.core.ui.Fonts.text(g, f, s, x - off, y, color, true);
      com.vibeaddons.core.ui.Fonts.text(g, f, s, x - off + loop, y, color, true);
      g.disableScissor();
   }

   // ------------------------------------------------------------------ lyrics HUD

   /** One drawn row of the lyrics box: part of a lyric line. {@code sung} = chars already sung in it (karaoke). */
   private record Row(String text, int color, int rest, float sung) {
   }

   /** Height the lyrics box needed last time it was drawn (it grows when long lines wrap). */
   private static int lastRows;

   private static void lyricsBox(GuiGraphicsExtractor g, MusicDisplayConfig c, int rows) {
      lastRows = rows;
      com.vibeaddons.core.hud.HudStyle.box(g, LYRICS_WIDTH, lyricsHeight(c), c.lyricsBackground, false, c.lyricsTransparent);
   }

   private static final java.util.regex.Pattern WORD = java.util.regex.Pattern.compile("\\S+");

   /** Splits {@code s} into rows that fit {@code max} px, breaking between words. Returns [start, end) char pairs. */
   static List<int[]> wrap(String s, int max) {
      Font f = font();
      List<int[]> out = new ArrayList<>();
      java.util.regex.Matcher m = WORD.matcher(s);
      int start = -1;
      int end = -1;
      while (m.find()) {
         int ws = m.start();
         int we = m.end();
         if (start < 0) {
            start = ws;
         } else if (com.vibeaddons.core.ui.Fonts.width(f, s.substring(start, we)) > max) {
            out.add(new int[]{start, end});
            start = ws;
         }
         // A single word too wide for a row: cut it by characters.
         while (com.vibeaddons.core.ui.Fonts.width(f, s.substring(start, we)) > max) {
            int cut = start + 1;
            while (cut < we && com.vibeaddons.core.ui.Fonts.width(f, s.substring(start, cut + 1)) <= max) {
               cut++;
            }
            out.add(new int[]{start, cut});
            start = cut;
         }
         end = we;
      }
      if (start >= 0) {
         out.add(new int[]{start, end});
      }
      if (out.isEmpty()) {
         out.add(new int[]{0, s.length()});
      }
      return out;
   }

   /** Wraps one lyric line into rows; {@code sungChars} is how much of the whole line is sung (MAX_VALUE = all). */
   private static void addRows(List<Row> rows, String text, int sungColor, int restColor, float sungChars) {
      String s = text.isEmpty() ? "♪" : text;
      for (int[] r : wrap(s, LYRICS_WIDTH - PAD * 2)) {
         float inRow = Math.max(0.0F, Math.min(r[1] - r[0], sungChars - r[0]));
         rows.add(new Row(s.substring(r[0], r[1]), sungColor, restColor, inRow));
      }
   }

   /** Current line index last frame, and when it last changed (for the slide between lines). */
   private static int animIdx = Integer.MIN_VALUE;
   private static long animAt;
   private static float animFrom;
   private static float shift;
   private static final long SLIDE_MS = 320L;

   /** Rows slide up smoothly (ease-out) when the current line moves on, instead of jumping. */
   private static void animate(int idx, int rowsGone) {
      long now = System.currentTimeMillis();
      if (idx != animIdx) {
         float left = shift;
         // Next line: slide up. Going back a line (seeking back): slide down. Bigger jumps just appear.
         animFrom = animIdx == Integer.MIN_VALUE ? 0.0F
            : idx == animIdx + 1 ? left + rowsGone * LINE
            : idx == animIdx - 1 ? left - LINE
            : 0.0F;
         animIdx = idx;
         animAt = now;
      }
      float p = Math.min(1.0F, (now - animAt) / (float)SLIDE_MS);
      float e = 1.0F - (1.0F - p) * (1.0F - p) * (1.0F - p);
      shift = animFrom * (1.0F - e);
   }

   private static void drawRows(GuiGraphicsExtractor g, MusicDisplayConfig c, List<Row> rows) {
      drawRows(g, c, rows, 0.0F);
   }

   private static void drawRows(GuiGraphicsExtractor g, MusicDisplayConfig c, List<Row> rows, float slide) {
      int base = baseRows(c);
      lyricsBox(g, c, rows.size());
      // Centre the rows in the box when there are fewer than its normal size.
      int y = PAD + Math.max(0, base - rows.size()) * LINE / 2 + Math.round(slide);
      if (slide != 0.0F) {
         g.enableScissor(0, 1, LYRICS_WIDTH, lyricsHeight(c) - 1);
      }
      Font f = font();
      for (Row r : rows) {
         String s = r.text();
         int sw = com.vibeaddons.core.ui.Fonts.width(f, s);
         int x = c.lyricsCentered ? (LYRICS_WIDTH - sw) / 2 : PAD;
         if (r.sung() >= s.length()) {
            com.vibeaddons.core.ui.Fonts.text(g, f, s, x, y, r.color(), true);
         } else {
            com.vibeaddons.core.ui.Fonts.text(g, f, s, x, y, r.rest(), true);
            int i = (int)r.sung();
            int split = x + com.vibeaddons.core.ui.Fonts.width(f, s.substring(0, i)) + Math.round((r.sung() - i) * com.vibeaddons.core.ui.Fonts.width(f, s.substring(i, i + 1)));
            if (split > x) {
               // Paint the sung part over it, clipped so the colour sweeps smoothly across letters.
               g.enableScissor(x - 1, y - 1, split, y + 9);
               com.vibeaddons.core.ui.Fonts.text(g, f, s, x, y, r.color(), true);
               g.disableScissor();
            }
         }
         y += LINE;
      }
      if (slide != 0.0F) {
         g.disableScissor();
      }
   }

   private static void message(GuiGraphicsExtractor g, MusicDisplayConfig c, String text) {
      List<Row> rows = new ArrayList<>();
      addRows(rows, text, 0xFFAAAAAA, 0xFFAAAAAA, Float.MAX_VALUE);
      drawRows(g, c, rows);
   }

   private static double clock = -1.0;
   private static long clockAt;
   private static String clockKey = "";

   /**
    * Auto sync's lyric clock. It runs smoothly on its own and is pulled toward where the song says it should be:
    * a big gap closes in big steps, and the steps get smaller as it gets closer, so it hones in instead of jumping
    * past. Tiny gaps (under 15 ms) are left alone. Huge gaps (a seek or song change) snap straight there.
    */
   static long autoClock(NowPlaying.Track t) {
      long now = System.nanoTime();
      double target = t.position();
      double dt = clock < 0.0 ? 0.0 : Math.min(0.25, (now - clockAt) / 1.0E9);
      clockAt = now;
      if (clock < 0.0 || !t.key().equals(clockKey) || Math.abs(target - clock) > 2500.0) {
         clockKey = t.key();
         clock = target;
         return Math.round(clock);
      }
      if (t.playing()) {
         clock += dt * 1000.0;
      }
      double err = target - clock;
      if (Math.abs(err) > 15.0) {
         // Close ~1/3 of the gap per second near the target, faster when far off.
         double speed = Math.abs(err) > 500.0 ? 1.5 : 0.4;
         clock += err * Math.min(1.0, dt * speed);
      }
      return Math.round(clock);
   }

   static void drawLyrics(GuiGraphicsExtractor g, NowPlaying.Track t) {
      MusicDisplayConfig c = c();
      switch (Lyrics.state()) {
         case LOADING, NONE -> message(g, c, "Loading lyrics...");
         case NOT_FOUND -> message(g, c, "No lyrics found");
         case INSTRUMENTAL -> message(g, c, "♪ Instrumental ♪");
         case FAILED -> message(g, c, "Couldn't load lyrics");
         case SYNCED, PLAIN -> {
            List<Lyrics.Line> ls = Lyrics.lines();
            if (ls.isEmpty()) {
               message(g, c, "No lyrics found");
               return;
            }
            int idx;
            // Auto sync only shifts the lyrics (word timing untouched): a little ahead for the audio output delay, plus
            // half the length difference when the lyrics were timed for a slightly longer or shorter cut.
            long raw = c.autoSync ? autoClock(t) + AudioSync.offset() + Lyrics.autoOffset() : t.position();
            long pos = c.autoSync ? raw : raw + Math.round(c.lyricsOffset * 1000.0F);
            if (Lyrics.state() == Lyrics.State.SYNCED) {
               idx = Lyrics.current(ls, pos);
            } else {
               // Not timed: estimate from how far into the song we are.
               idx = t.duration() > 0L ? (int)(ls.size() * (pos / (double)t.duration())) : 0;
               idx = Math.max(0, Math.min(ls.size() - 1, idx));
            }
            float sung = Float.MAX_VALUE;
            if (Lyrics.state() == Lyrics.State.SYNCED && idx >= 0 && (c.karaoke || ls.get(idx).instrumental())) {
               sung = ls.get(idx).sung(pos);
            }
            drawLines(g, c, ls, idx, sung);
         }
      }
   }

   private static void drawLines(GuiGraphicsExtractor g, MusicDisplayConfig c, List<Lyrics.Line> ls, int idx, float sung) {
      int n = c.lyricsAround;
      List<Row> rows = new ArrayList<>();
      int gone = 0;
      for (int r = -n; r <= n; r++) {
         if (r == -n && n > 0 && idx - n - 1 >= 0) {
            // Rows the line that just scrolled off used, so the slide starts exactly where it was.
            List<Row> tmp = new ArrayList<>();
            addRows(tmp, ls.get(idx - n - 1).text(), 0, 0, Float.MAX_VALUE);
            gone = tmp.size();
         }
         int i = idx + r;
         if (i < 0 || i >= ls.size()) {
            continue;
         }
         String tr = !c.translate ? null : ls == SAMPLE_LYRICS ? "Translated line" : LyricsTranslation.get(ls, i);
         // Not under the line: the translation takes the line's place (no karaoke sweep, the timing is the original's).
         String text = tr != null && !c.translateUnder ? tr : ls.get(i).text();
         float lineSung = tr != null && !c.translateUnder ? (sung > 0.0F ? Float.MAX_VALUE : 0.0F) : sung;
         if (r == 0) {
            addRows(rows, text, Colors.argb(c.lyricsColor), 0xFFFFFFFF, lineSung);
         } else {
            int a = Math.max(0x50, 0xC0 - (Math.abs(r) - 1) * 0x40);
            addRows(rows, text, a << 24 | 0xAAAAAA, 0, Float.MAX_VALUE);
         }
         if (tr != null && c.translateUnder) {
            int a = r == 0 ? 0xE0 : Math.max(0x40, 0xA0 - (Math.abs(r) - 1) * 0x30);
            addRows(rows, "(" + tr + ")", a << 24 | 0x88BBFF, 0, Float.MAX_VALUE);
         }
      }
      if (n == 0 || idx - n - 1 < 0) {
         gone = 1;
      }
      if (ls == SAMPLE_LYRICS) {
         drawRows(g, c, rows);
         return;
      }
      animate(idx, gone);
      drawRows(g, c, rows, shift);
   }

   private static final List<Lyrics.Line> SAMPLE_LYRICS = List.of(
      new Lyrics.Line(0L, "Previous line of the song"),
      new Lyrics.Line(1L, "Line being sung right now"),
      new Lyrics.Line(2L, "Next line of the song"),
      new Lyrics.Line(3L, "And the one after that")
   );

   static void drawLyricsPreview(GuiGraphicsExtractor g) {
      MusicDisplayConfig c = c();
      NowPlaying.Track t = NowPlaying.track();
      if (t != null && (Lyrics.state() == Lyrics.State.SYNCED || Lyrics.state() == Lyrics.State.PLAIN)) {
         drawLyrics(g, t);
         return;
      }
      drawLines(g, c, SAMPLE_LYRICS, 1, c.karaoke ? 14.0F : Float.MAX_VALUE);
   }
}
