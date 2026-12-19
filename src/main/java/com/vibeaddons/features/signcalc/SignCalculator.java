package com.vibeaddons.features.signcalc;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.features.itemlist.ItemListCalc;
import java.lang.reflect.Field;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;

/**
 * Sign Calculator: on Hypixel's price / amount signs (auction, bazaar), type maths like "1.5m*3" or "250k+10%" and
 * the result shows under the sign. Press Enter and the sign gets the plain number.
 */
public final class SignCalculator extends Feature {
   public static final SignCalculator INSTANCE = new SignCalculator();
   private static Field lines;

   private SignCalculator() {
      super("signcalc", "Sign Calculator", "Does maths on auction and bazaar price signs (1.5m*3, 250k/4) and fills in the result", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "∑";
   }

   public static String[] lines(AbstractSignEditScreen s) {
      try {
         if (lines == null) {
            for (Field f : AbstractSignEditScreen.class.getDeclaredFields()) {
               if (f.getType() == String[].class) {
                  f.setAccessible(true);
                  lines = f;
                  break;
               }
            }
         }
         return lines == null ? null : (String[]) lines.get(s);
      } catch (Exception e) {
         return null;
      }
   }

   static Double value(AbstractSignEditScreen s) {
      String[] l = lines(s);
      if (l == null || l.length == 0 || l[0].isBlank()) return null;
      return ItemListCalc.eval("=" + l[0]);
   }

   @Override
   public void init() {
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!(screen instanceof AbstractSignEditScreen sign)) return;
         ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
            if (!this.isEnabled()) return;
            Double v = value(sign);
            if (v == null) return;
            String t = "§a= " + ItemListCalc.format(v);
            int tw = Minecraft.getInstance().font.width(t) + 12;
            int x = (w - tw) / 2, y = h / 2 + 50;
            Theme.panel(g, x, y, tw, 16);
            g.text(Minecraft.getInstance().font, t, x + 6, y + 4, 0xFFFFFFFF, true);
         });
         ScreenEvents.remove(screen).register(s -> {
            if (!this.isEnabled()) return;
            Double v = value(sign);
            String[] l = lines(sign);
            if (v != null && l != null) l[0] = v == Math.floor(v) ? String.valueOf(v.longValue()) : String.valueOf(v);
         });
      });
   }
}
