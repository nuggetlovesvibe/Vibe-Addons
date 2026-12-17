package com.vibeaddons.core.update;

import com.vibeaddons.core.ui.Draw;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

public final class UpdatePopup {
   private static long shownAt = -1L;
   private static Updater.State lastState = Updater.State.IDLE;
   private static int bx;
   private static int by;
   private static int bw;
   private static int bh;
   private static boolean buttonVisible;

   private UpdatePopup() {
   }

   public static void register() {
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         ScreenEvents.afterExtract(screen).register(UpdatePopup::draw);
         ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> {
            if (buttonVisible && e.x() >= bx && e.x() < bx + bw && e.y() >= by && e.y() < by + bh) {
               if (Updater.state() == Updater.State.READY) {
                  Updater.restartNow();
               } else {
                  Updater.downloadAndInstallAsync();
               }

               shownAt = System.nanoTime();
               return false;
            } else {
               return true;
            }
         });
      });
   }

   private static void draw(Screen screen, GuiGraphicsExtractor g, int mx, int my, float pt) {
      Updater.State st = Updater.state();
      if (st != lastState) {
         if (st == Updater.State.AVAILABLE
            || st == Updater.State.READY
            || st == Updater.State.FAILED && lastState == Updater.State.DOWNLOADING) {
            shownAt = System.nanoTime();
         }

         lastState = st;
      }

      buttonVisible = false;
      if (shownAt >= 0L) {
         float age = (float)(System.nanoTime() - shownAt) / 1.0E9F;
         boolean busy = st == Updater.State.DOWNLOADING;
         if (!(age > 12.0F) || busy) {
            float in = Math.min(1.0F, age / 0.35F);
            float out = busy ? 1.0F : Math.min(1.0F, (12.0F - age) / 0.35F);
            float k = ease(Math.min(in, out));
            Font font = Minecraft.getInstance().font;
            String title;
            String line2;
            switch (st) {
               case AVAILABLE:
                  title = "Vibe Addons update available";
                  line2 = "New: V" + Updater.latestVersion() + "   You have: V" + Updater.currentVersion();
                  break;
               case DOWNLOADING:
                  title = "Vibe Addons";
                  line2 = "Downloading V" + Updater.latestVersion() + "...";
                  break;
               case READY:
                  title = "Vibe Addons V" + Updater.latestVersion() + " downloaded";
                  line2 = "Restart the game to finish updating";
                  break;
               case FAILED:
                  title = "Vibe Addons";
                  line2 = Updater.message();
                  break;
               default:
                  return;
            }

            title = Draw.title(title);
            line2 = Draw.title(line2);
            int w = Math.max(font.width(title), font.width(line2)) + 20;
            boolean withButton = st == Updater.State.AVAILABLE || st == Updater.State.READY;
            int h = withButton ? 52 : 34;
            int x = screen.width - Math.round((w + 8) * k);
            int y = screen.height - h - 8;
            g.nextStratum();
            Draw.roundFill(g, x, y, w, h, 5, -268435456);
            Draw.roundOutline(g, x, y, w, h, 5, 1624273120);
            g.text(font, title, x + 10, y + 8, -1, false);
            g.text(font, line2, x + 10, y + 20, -4674360, false);
            if (withButton) {
               bw = 60;
               bh = 14;
               bx = x + w - bw - 8;
               by = y + h - bh - 6;
               boolean hover = mx >= bx && mx < bx + bw && my >= by && my < by + bh;
               Draw.roundFill(g, bx, by, bw, bh, 4, hover ? -5223232 : -14015947);
               String label = st == Updater.State.READY ? "Restart" : "Update";
               g.text(font, label, bx + (bw - font.width(label)) / 2, by + 3, -1, false);
               buttonVisible = k > 0.9F;
            }
         }
      }
   }

   private static float ease(float t) {
      t = Math.max(0.0F, Math.min(1.0F, t));
      float u = 1.0F - t;
      return 1.0F - u * u * u;
   }
}
