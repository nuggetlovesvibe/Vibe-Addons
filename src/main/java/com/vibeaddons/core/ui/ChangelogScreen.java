package com.vibeaddons.core.ui;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** The menu's Changelog tab: each release's changes, newest first, read from assets/vibeaddons/changelog.txt. */
public class ChangelogScreen extends VibeScreen {
   private static List<String[]> entries;

   public ChangelogScreen(Screen parent) {
      super("Changelog", parent);
   }

   /** Parsed once: {"h", version} for a release heading, {"-", text} for a change. */
   private static List<String[]> entries() {
      if (entries != null) {
         return entries;
      }
      List<String[]> out = new ArrayList<>();
      try (InputStream in = ChangelogScreen.class.getResourceAsStream("/assets/vibeaddons/changelog.txt")) {
         if (in != null) {
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
               line = line.strip();
               if (line.startsWith("## ")) {
                  out.add(new String[]{"h", line.substring(3).strip()});
               } else if (line.startsWith("- ")) {
                  out.add(new String[]{"-", line.substring(2).strip()});
               }
            }
         }
      } catch (Exception ignored) {
      }
      entries = out;
      return out;
   }

   @Override
   protected void buildRows() {
      List<String[]> es = entries();
      if (es.isEmpty()) {
         this.rows.add(new Note("No changelog found.", false));
         return;
      }
      int width = PANEL_W - 2 * PAD - 14;
      for (String[] e : es) {
         if (e[0].equals("h")) {
            this.rows.add(new Header("V" + e[1]));
            continue;
         }
         boolean first = true;
         for (String part : this.wrap(e[1], width)) {
            this.rows.add(new Note(part, first));
            first = false;
         }
      }
   }

   private List<String> wrap(String text, int width) {
      List<String> out = new ArrayList<>();
      StringBuilder line = new StringBuilder();
      for (String word : text.split(" ")) {
         String next = line.isEmpty() ? word : line + " " + word;
         if (line.isEmpty() || Fonts.width(this.font, next) <= width) {
            line.setLength(0);
            line.append(next);
         } else {
            out.add(line.toString());
            line.setLength(0);
            line.append(word);
         }
      }
      if (!line.isEmpty()) {
         out.add(line.toString());
      }
      return out;
   }

   /** One line of a change: a bullet on its first line, plain text, no background. */
   private class Note extends Row {
      private final boolean bullet;

      Note(String text, boolean bullet) {
         super(text);
         this.bullet = bullet;
      }

      @Override
      protected String value() {
         return "";
      }

      @Override
      protected void tickHover(boolean hover) {
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         int ty = this.y + (this.h - 8) / 2;
         if (this.bullet) {
            Draw.roundFill(g, this.x + 3, ty + 3, 3, 3, 1, Theme.accent());
         }
         Fonts.text(g, ChangelogScreen.this.font, this.label, this.x + 11, ty, TEXT, false);
      }
   }
}
