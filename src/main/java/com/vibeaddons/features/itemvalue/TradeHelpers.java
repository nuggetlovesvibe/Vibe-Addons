package com.vibeaddons.features.itemvalue;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Player trade helpers (the "You     Name" trade menu). Your offer is the 4x4 grid on the left (columns 0-3), theirs
 * the 4x4 grid on the right (columns 5-8); slot 39 is your accept button.
 * <ul>
 * <li>Trade Value: a panel on each side with the worth of what you give and what you get (same prices as Storage
 * Value, coins counted at face value), and the difference.</li>
 * <li>Sell Protection: you can't accept while either side of the trade is empty.</li>
 * </ul>
 */
public final class TradeHelpers {
   private static final Pattern TITLE = Pattern.compile("^You {2,}\\S");
   private static final Pattern NUMBER = Pattern.compile("([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([kKmMbB])?");
   static final int ACCEPT = 39;
   private static boolean hooked;
   private static Object snapScreen;
   private static long snapAt;
   private static Side mine;
   private static Side theirs;
   private static long warnedAt;

   /** One side of the trade: its items by value and the total. */
   record Side(List<ContainerValue.Line> lines, double total, int stacks) {
   }

   private TradeHelpers() {
   }

   static boolean isTrade(AbstractContainerScreen<?> s) {
      return Skyblock.inSkyblock() && TITLE.matcher(Skyblock.strip(s.getTitle().getString())).find();
   }

   private static boolean mySlot(int idx) {
      return idx < 36 && idx % 9 <= 3;
   }

   private static boolean theirSlot(int idx) {
      return idx < 36 && idx % 9 >= 5;
   }

   /** Items (and coins) placed on one side; glass panes and empty slots don't count. */
   private static Side side(AbstractContainerScreen<?> s, boolean me) {
      ContainerValue.Cfg c = ContainerValue.Cfg.get();
      Map<String, ContainerValue.Line> merged = new LinkedHashMap<>();
      double total = 0;
      int stacks = 0;
      for (Slot slot : s.getMenu().slots) {
         if (slot.container instanceof Inventory) {
            continue;
         }
         int idx = slot.index;
         if (me ? !mySlot(idx) : !theirSlot(idx)) {
            continue;
         }
         ItemStack st = slot.getItem();
         if (st.isEmpty() || isFiller(st)) {
            continue;
         }
         stacks++;
         double coins = coins(st);
         String name = ItemData.formatted(st.getHoverName());
         double value;
         long count;
         if (coins >= 0) {
            value = coins;
            count = 1;
            name = "§6Coins";
         } else {
            String key = ItemValue.priceKey(st);
            double each = key == null ? 0 : ContainerValue.price(st, key, c);
            value = each * st.getCount();
            count = st.getCount();
         }
         total += value;
         String k = name + "|" + (coins >= 0 ? "c" : Math.round(count == 0 ? 0 : value / count));
         ContainerValue.Line old = merged.get(k);
         merged.put(k, old == null ? new ContainerValue.Line(name, count, value) : new ContainerValue.Line(name, old.count() + count, old.value() + value));
      }
      List<ContainerValue.Line> out = new ArrayList<>(merged.values());
      out.sort((a, b) -> Double.compare(b.value(), a.value()));
      return new Side(out, total, stacks);
   }

   private static boolean isFiller(ItemStack st) {
      String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
      return path.endsWith("stained_glass_pane") && Skyblock.strip(st.getHoverName().getString()).isBlank();
   }

   /** Coins put into the trade (gold nugget whose lore says "Lump-sum amount"), else -1. */
   static double coins(ItemStack st) {
      List<String> lore = ItemData.lore(st);
      boolean lump = false;
      for (String l : lore) {
         if (Skyblock.strip(l).contains("Lump-sum amount")) {
            lump = true;
            break;
         }
      }
      if (!lump) {
         return -1;
      }
      // the exact amount is the last number in the lore, e.g. "(1,500,000)"; the name has the short form ("1.5M coins")
      for (int i = lore.size() - 1; i >= 0; i--) {
         double v = parse(Skyblock.strip(lore.get(i)));
         if (v >= 0) {
            return v;
         }
      }
      double v = parse(Skyblock.strip(st.getHoverName().getString()));
      return Math.max(0, v);
   }

   /** Last number in the text, with an optional k / m / b suffix. -1 when there is none. */
   static double parse(String text) {
      Matcher m = NUMBER.matcher(text);
      double last = -1;
      while (m.find()) {
         try {
            double v = Double.parseDouble(m.group(1).replace(",", ""));
            String suf = m.group(2);
            if (suf != null) {
               char c = Character.toLowerCase(suf.charAt(0));
               v *= c == 'k' ? 1e3 : c == 'm' ? 1e6 : 1e9;
            }
            last = v;
         } catch (NumberFormatException ignored) {
         }
      }
      return last;
   }

   private static void refresh(AbstractContainerScreen<?> s) {
      long now = System.currentTimeMillis();
      if (snapScreen != s || now - snapAt > 300L || mine == null) {
         snapScreen = s;
         snapAt = now;
         mine = side(s, true);
         theirs = side(s, false);
      }
   }

   static synchronized void hook() {
      if (hooked) {
         return;
      }
      hooked = true;
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (screen instanceof AbstractContainerScreen<?> cs) {
            ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
               try {
                  if (Value.INSTANCE.isEnabled() && isTrade(cs)) {
                     refresh(cs);
                     drawPanels(cs, g);
                  }
               } catch (Throwable ignored) {
               }
            });
         }
      });
      // Sell Protection: swallow every kind of click on the accept button while a side is empty
      ContainerHooks.SLOT_INPUTS.add((screen, slot, button, input) -> {
         if (slot != ACCEPT || !Protection.INSTANCE.isEnabled() || !isTrade(screen)) {
            return false;
         }
         if (Opts.b(Protection.ID, "ctrl", false) && (com.vibeaddons.core.util.Compat.keyDown(com.mojang.blaze3d.platform.InputConstants.KEY_LCONTROL) || com.vibeaddons.core.util.Compat.keyDown(com.mojang.blaze3d.platform.InputConstants.KEY_RCONTROL))) {
            return false;
         }
         refresh(screen);
         snapAt = 0;
         if (mine.stacks > 0 && theirs.stacks > 0) {
            return false;
         }
         long now = System.currentTimeMillis();
         if (now - warnedAt > 1500L) {
            warnedAt = now;
            Chat.mod("§cSell Protection: " + (theirs.stacks == 0 ? "they haven't put anything in the trade" : "you haven't put anything in the trade")
               + "§c, accept blocked.");
         }
         return true;
      });
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> {
         if (slot.index != ACCEPT || slot.container instanceof Inventory || !Protection.INSTANCE.isEnabled() || !isTrade(screen)) {
            return;
         }
         refresh(screen);
         if (mine.stacks == 0 || theirs.stacks == 0) {
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0xA0FF2020);
            Fonts.text(g, Minecraft.getInstance().font, "§l✖", slot.x + 5, slot.y + 4, 0xFFFFFFFF, true);
         }
      });
   }

   private static void drawPanels(AbstractContainerScreen<?> s, GuiGraphicsExtractor g) {
      int left = ContainerHooks.left(s);
      int top = ContainerHooks.top(s);
      int right = left + s.imageWidth;
      String diff = null;
      if (mine.stacks > 0 && theirs.stacks > 0) {
         double d = theirs.total - mine.total;
         diff = (d >= 0 ? "§aProfit: +" : "§cLoss: -") + ItemValue.shortNum(Math.abs(d));
      }
      panel(s, g, "§c§lYou give", mine, left, top, true, null);
      panel(s, g, "§a§lYou get", theirs, right, top, false, diff);
   }

   private static void panel(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, String head, Side side, int edge, int top, boolean leftOfGui, String extra) {
      Font font = Minecraft.getInstance().font;
      List<String> l = new ArrayList<>();
      List<String> r = new ArrayList<>();
      int maxRows = Math.max(1, Math.min(ContainerValue.Cfg.get().maxRows, (s.height - top - 44) / 10));
      int shown = Math.min(side.lines.size(), side.lines.size() > maxRows ? maxRows - 1 : maxRows);
      for (int i = 0; i < shown; i++) {
         ContainerValue.Line line = side.lines.get(i);
         String name = line.name();
         String plain = Skyblock.strip(name);
         if (plain.length() > 24) {
            name = (name.startsWith("§") && name.length() > 1 ? name.substring(0, 2) : "§f") + plain.substring(0, 23) + "…";
         }
         l.add(name.equals("§6Coins") ? name : "§7" + line.count() + "x " + name);
         r.add("§6" + ItemValue.shortNum(line.value()));
      }
      if (shown < side.lines.size()) {
         double rest = 0;
         for (int i = shown; i < side.lines.size(); i++) {
            rest += side.lines.get(i).value();
         }
         l.add("§8+" + (side.lines.size() - shown) + " more");
         r.add("§7" + ItemValue.shortNum(rest));
      }
      if (l.isEmpty()) {
         l.add("§8nothing yet");
         r.add("");
      }
      String total = "§eTotal: §6" + ItemValue.shortNum(side.total);
      int lw = 0;
      int rw = 0;
      for (int i = 0; i < l.size(); i++) {
         lw = Math.max(lw, Fonts.width(font, l.get(i)));
         rw = Math.max(rw, Fonts.width(font, r.get(i)));
      }
      int w = Math.max(Math.max(Fonts.width(font, head), Fonts.width(font, total)), lw + 10 + rw);
      if (extra != null) {
         w = Math.max(w, Fonts.width(font, extra));
      }
      w += 12;
      int h = 28 + l.size() * 10 + 4 + (extra != null ? 12 : 0);
      int x = leftOfGui ? edge - w - 6 : edge + 6;
      if (x < 2) {
         x = 2;
      }
      if (x + w > s.width - 2) {
         x = s.width - 2 - w;
      }
      Theme.panel(g, x, top, w, h);
      Fonts.text(g, font, head, x + 6, top + 5, 0xFFFFFFFF, true);
      Fonts.text(g, font, total, x + 6, top + 16, 0xFFFFFFFF, true);
      g.fill(x + 6, top + 27, x + w - 6, top + 28, 0x30FFFFFF);
      int y = top + 31;
      for (int i = 0; i < l.size(); i++, y += 10) {
         Fonts.text(g, font, l.get(i), x + 6, y, 0xFFFFFFFF, true);
         Fonts.text(g, font, r.get(i), x + w - 6 - Fonts.width(font, r.get(i)), y, 0xFFFFFFFF, true);
      }
      if (extra != null) {
         g.fill(x + 6, y + 1, x + w - 6, y + 2, 0x30FFFFFF);
         Fonts.text(g, font, extra, x + 6, y + 4, 0xFFFFFFFF, true);
      }
   }

   /** Trade Value: what each side of a player trade is worth. */
   public static final class Value extends Feature {
      public static final Value INSTANCE = new Value();

      private Value() {
         super("tradevalue", "Trade Value", "In a player trade, shows the total value of what you give and what you get (like Storage Value) and your profit or loss", Category.MISC, true);
      }

      @Override
      public String icon() {
         return "⇄";
      }

      @Override
      public int iconColor() {
         return 0xFFFFD700;
      }

      @Override
      public void init() {
         ContainerValue.Cfg.get();
         hook();
      }
   }

   /** Sell Protection: blocks accepting a trade unless both players have put something in. */
   public static final class Protection extends Feature {
      public static final Protection INSTANCE = new Protection();
      static final String ID = "sellprotection";

      private Protection() {
         super(ID, "Sell Protection", "Player trades: you can't accept until both you and the other player have put items (or coins) in the trade", Category.MISC, true);
      }

      @Override
      public String icon() {
         return "⛨";
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> s.toggle("ctrl", "Hold Ctrl to accept anyway", false));
      }

      @Override
      public void init() {
         hook();
      }
   }
}
