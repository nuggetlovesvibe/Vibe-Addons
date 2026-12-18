package com.vibeaddons.features.fossil;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Keys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/**
 * Get Scrap from Sacks: a panel beside the Fossil Excavator to pull Suspicious Scrap from your sacks (/gfs) with an
 * adjustable amount, plus a Bazaar shortcut. Ported from SkyHanni's ScrapGFS (LGPL-2.1).
 */
public final class ScrapFromSacks extends Feature {
   public static final ScrapFromSacks INSTANCE = new ScrapFromSacks();
   private static final int W = 110, BH = 16, MAX = 2048;

   private ScrapFromSacks() {
      super("scrapgfs", "Get Scrap from Sacks", "Fossil Excavator: a button that pulls Suspicious Scrap from your sacks", Category.MINING, false);
   }

   public static final class Config {
      private static Config instance;
      public int amount = 16;
      public boolean onlyIfNoScrap = true;
      public boolean bazaarButton = true;

      public static Config get() {
         if (instance == null) instance = JsonConfig.load("scrapgfs", Config.class, Config::new);
         return instance;
      }

      public void save() {
         JsonConfig.save("scrapgfs", this);
      }
   }

   private static Config c() {
      return Config.get();
   }

   @Override
   public String icon() {
      return "⛏";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new VibeScreen("Get Scrap from Sacks", parent) {
         @Override
         protected void buildRows() {
            Config c = c();
            this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
            this.rows.add(new Slider("Fetch amount", 1.0, 64.0, 1.0, () -> Math.min(64, c.amount), v -> c.amount = (int) Math.round(v), v -> String.valueOf(Math.round(v))));
            this.rows.add(new Toggle("Only if no scrap in inventory", () -> c.onlyIfNoScrap, v -> c.onlyIfNoScrap = v));
            this.rows.add(new Toggle("Bazaar button", () -> c.bazaarButton, v -> c.bazaarButton = v));
         }

         @Override
         protected void save() {
            c().save();
         }
      };
   }

   private static int scrapInInventory() {
      var p = Minecraft.getInstance().player;
      if (p == null) return 0;
      int n = 0;
      for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
         ItemStack st = p.getInventory().getItem(i);
         if (Excavator.SCRAP.equals(ItemData.id(st))) n += st.getCount();
      }
      return n;
   }

   private boolean shown(Screen s) {
      return this.isEnabled() && Excavator.inStartMenu(s) && (!c().onlyIfNoScrap || scrapInInventory() == 0);
   }

   private static int x(AbstractContainerScreen<?> s) {
      int x = ContainerHooks.left(s) + s.imageWidth + 6;
      return x + W > s.width ? Math.max(2, ContainerHooks.left(s) - W - 6) : x;
   }

   private static int y(AbstractContainerScreen<?> s) {
      return ContainerHooks.top(s);
   }

   /** 0 = fetch, 1 = minus, 2 = plus, 3 = bazaar, -1 = none. */
   private static int hit(AbstractContainerScreen<?> s, double mx, double my) {
      int x = x(s), y = y(s);
      if (mx < x || mx >= x + W) return -1;
      if (my >= y && my < y + BH) return 0;
      if (my >= y + BH + 2 && my < y + BH * 2 + 2) {
         if (mx < x + BH) return 1;
         if (mx >= x + W - BH) return 2;
         return -2; // the amount itself (scrollable)
      }
      if (c().bazaarButton && my >= y + BH * 2 + 4 && my < y + BH * 3 + 4) return 3;
      return -1;
   }

   private static void click() {
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
   }

   private static void change(int delta) {
      Config c = c();
      c.amount = Math.max(1, Math.min(MAX, c.amount + delta));
      c.save();
   }

   @Override
   public void init() {
      ContainerHooks.OVERLAYS.add((s, g, mx, my) -> {
         if (this.shown(s)) this.draw(s, g, mx, my);
      });
      ContainerHooks.CLICKS.add((s, e) -> {
         if (!this.shown(s)) return false;
         int h = hit(s, e.x(), e.y());
         if (h == -1) return false;
         boolean shift = ContainerHooks.shift(e);
         int step = shift ? 16 : 1;
         int button = Keys.button(e);
         switch (h) {
            case 0 -> Chat.command("gfs " + Excavator.SCRAP + " " + c().amount);
            case 1 -> change(-step);
            case 2 -> change(step);
            case 3 -> Chat.command("bz Suspicious Scrap");
            default -> change(button == 1 ? step : -step);
         }
         click();
         return true;
      });
      ContainerHooks.SCROLLS.add((s, mx, my, amount) -> {
         if (!this.shown(s) || hit(s, mx, my) == -1 || amount == 0) return false;
         change(amount > 0 ? 1 : -1);
         return true;
      });
   }

   private void draw(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      var font = Minecraft.getInstance().font;
      int x = x(s), y = y(s);
      int h = hit(s, mx, my);
      button(g, font, x, y, W, "§eGet Scrap from Sacks", h == 0);
      int ry = y + BH + 2;
      button(g, font, x, ry, BH, "§c-", h == 1);
      button(g, font, x + W - BH, ry, BH, "§a+", h == 2);
      Theme.panel(g, x + BH + 2, ry, W - BH * 2 - 4, BH);
      String amt = "§f" + c().amount + "§7 scrap";
      g.text(font, amt, x + (W - font.width(amt)) / 2, ry + 4, 0xFFFFFFFF, true);
      if (c().bazaarButton) button(g, font, x, y + BH * 2 + 4, W, "§6Buy on Bazaar", h == 3);
   }

   private static void button(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, int x, int y, int w, String label, boolean hover) {
      Theme.panel(g, x, y, w, BH);
      if (hover) g.fill(x, y, x + w, y + BH, 0x33FFFFFF);
      g.text(font, label, x + (w - font.width(label)) / 2, y + 4, 0xFFFFFFFF, true);
   }
}
