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
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Player trade helpers (the "You     Name" trade menu). Your offer is the 4x4 grid on the left (columns 0-3), theirs
 * the 4x4 grid on the right (columns 5-8); slot 39 is your accept button.
 * <ul>
 * <li>Trade Value: a panel on each side with the worth of what you give and what you get, and the difference. Auction
 * House items are valued by their full breakdown (clean item lowest BIN + stars, recombobulator, gemstones, enchants,
 * books, scrolls, reforge, ...) from SkyCofl; Bazaar items at Bazaar price, coins at face value.</li>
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
   record Side(List<Line> lines, double total, int stacks) {
   }

   /** Items of one kind on a side; breakdown is per item (null for coins, Bazaar items and items still loading). */
   record Line(String name, long count, double value, ValueBreakdown breakdown) {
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
      Map<String, Line> merged = new LinkedHashMap<>();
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
         ValueBreakdown bd = null;
         if (coins >= 0) {
            value = coins;
            count = 1;
            name = "§6Coins";
         } else {
            String key = ItemValue.priceKey(st);
            double each = key == null ? 0 : ContainerValue.price(st, key, c);
            if (key != null && Opts.b(Value.ID, "breakdown", true)) {
               bd = breakdown(st);
               if (bd != null) {
                  each = fullValue(bd, key, each);
               }
            }
            value = each * st.getCount();
            count = st.getCount();
         }
         total += value;
         String k = name + "|" + (coins >= 0 ? "c" : Math.round(count == 0 ? 0 : value / count));
         Line old = merged.get(k);
         merged.put(k, old == null ? new Line(name, count, value, bd) : new Line(name, old.count() + count, old.value() + value, old.breakdown()));
      }
      List<Line> out = new ArrayList<>(merged.values());
      out.sort((a, b) -> Double.compare(b.value(), a.value()));
      return new Side(out, total, stacks);
   }

   /** SkyCofl breakdown of an Auction House item (null for Bazaar items or while loading). */
   static ValueBreakdown breakdown(ItemStack st) {
      if (!CoflPrices.tagsLoaded()) {
         CoflPrices.start();
         return null;
      }
      String tag = ItemValue.coflTag(st);
      if (tag == null || CoflPrices.onBazaar(tag)) {
         return null;
      }
      CoflPrices.Ah ah = CoflPrices.ah(st, tag);
      return ah == null ? null : ah.breakdown();
   }

   /** Clean lowest BIN + every modifier. Falls back to the raw lowest BIN (or the other price) when Cofl has no base price. */
   static double fullValue(ValueBreakdown bd, String key, double fallback) {
      double base = bd.base();
      if (base <= 0) {
         base = ItemValue.unitPrice(key, false);
      }
      if (base <= 0) {
         return Math.max(fallback, bd.modifiers());
      }
      return base + bd.modifiers();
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
                     drawPanels(cs, g, mx, my);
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

   private static void drawPanels(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      int left = ContainerHooks.left(s);
      int top = ContainerHooks.top(s);
      int right = left + s.imageWidth;
      String diff = null;
      if (mine.stacks > 0 && theirs.stacks > 0) {
         double d = theirs.total - mine.total;
         diff = (d >= 0 ? "§aProfit: +" : "§cLoss: -") + ItemValue.shortNum(Math.abs(d));
      }
      Line h1 = panel(s, g, "§c§lYou give", mine, left, top, true, null, mx, my);
      Line h2 = panel(s, g, "§a§lYou get", theirs, right, top, false, diff, mx, my);
      Line hovered = h1 != null ? h1 : h2;
      if (hovered != null) {
         breakdownPopup(s, g, hovered, mx, my, h1 != null);
      }
   }

   /** Draws one side's panel (one row per item); returns the item row under the mouse, if it has a breakdown. */
   private static Line panel(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, String head, Side side, int edge, int top, boolean leftOfGui, String extra, int mx, int my) {
      Font font = Minecraft.getInstance().font;
      List<String> l = new ArrayList<>();
      List<String> r = new ArrayList<>();
      List<Line> rowLine = new ArrayList<>();
      int maxRows = Math.max(1, Math.min(Math.max(ContainerValue.Cfg.get().maxRows, 12), (s.height - top - 44) / 10));
      boolean hoverBreakdown = Opts.b(Value.ID, "lines", true);
      int shown = 0;
      for (; shown < side.lines.size(); shown++) {
         boolean last = shown == side.lines.size() - 1;
         if (l.size() + 1 > (last ? maxRows : maxRows - 1)) {
            break;
         }
         Line line = side.lines.get(shown);
         String name = line.name();
         String plain = Skyblock.strip(name);
         if (plain.length() > 24) {
            name = (name.startsWith("§") && name.length() > 1 ? name.substring(0, 2) : "§f") + plain.substring(0, 23) + "…";
         }
         boolean hasBd = hoverBreakdown && line.breakdown() != null && !line.breakdown().groups().isEmpty();
         l.add(name.equals("§6Coins") ? name : "§7" + line.count() + "x " + name);
         r.add((hasBd ? "§8▸ " : "") + "§6" + ItemValue.shortNum(line.value()));
         rowLine.add(hasBd ? line : null);
      }
      if (shown < side.lines.size()) {
         double rest = 0;
         for (int i = shown; i < side.lines.size(); i++) {
            rest += side.lines.get(i).value();
         }
         l.add("§8+" + (side.lines.size() - shown) + " more");
         r.add("§7" + ItemValue.shortNum(rest));
         rowLine.add(null);
      }
      if (l.isEmpty()) {
         l.add("§8nothing yet");
         r.add("");
         rowLine.add(null);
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
      Line hovered = null;
      int y = top + 31;
      for (int i = 0; i < l.size(); i++, y += 10) {
         if (rowLine.get(i) != null && mx >= x + 3 && mx < x + w - 3 && my >= y - 1 && my < y + 9) {
            hovered = rowLine.get(i);
            g.fill(x + 3, y - 1, x + w - 3, y + 9, 0x20FFFFFF);
         }
         Fonts.text(g, font, l.get(i), x + 6, y, 0xFFFFFFFF, true);
         Fonts.text(g, font, r.get(i), x + w - 6 - Fonts.width(font, r.get(i)), y, 0xFFFFFFFF, true);
      }
      if (extra != null) {
         g.fill(x + 6, y + 1, x + w - 6, y + 2, 0x30FFFFFF);
         Fonts.text(g, font, extra, x + 6, y + 4, 0xFFFFFFFF, true);
      }
      return hovered;
   }

   /** The hovered item's breakdown, beside the mouse on the side away from the trade GUI so it never covers item tooltips. */
   private static void breakdownPopup(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Line line, int mx, int my, boolean leftSide) {
      Font font = Minecraft.getInstance().font;
      ValueBreakdown bd = line.breakdown();
      long n = Math.max(1, line.count());
      double base = line.value() / n - bd.modifiers();
      List<String[]> rows = new ArrayList<>();
      rows.add(new String[]{"§7Base (lbin)", "§6" + ItemValue.shortNum(base * n)});
      for (ValueBreakdown.Part p : bd.groups()) {
         rows.add(new String[]{"§7" + p.label(), "§6" + ItemValue.shortNum(p.price() * (double) n)});
      }
      String head = "§f" + Skyblock.strip(line.name()) + (n > 1 ? " §7x" + n : "");
      String total = "§eTotal: §6" + ItemValue.shortNum(line.value());
      int lw = 0;
      int rw = 0;
      for (String[] row : rows) {
         lw = Math.max(lw, Fonts.width(font, row[0]));
         rw = Math.max(rw, Fonts.width(font, row[1]));
      }
      int w = Math.max(Math.max(Fonts.width(font, head), Fonts.width(font, total)), lw + 10 + rw) + 12;
      int h = 18 + rows.size() * 10 + 14;
      int x = leftSide ? mx - w - 10 : mx + 10;
      if (x < 2) {
         x = 2;
      }
      if (x + w > s.width - 2) {
         x = s.width - 2 - w;
      }
      int y = Math.max(2, Math.min(my - 8, s.height - h - 2));
      Theme.panel(g, x, y, w, h);
      Fonts.text(g, font, head, x + 6, y + 5, 0xFFFFFFFF, true);
      g.fill(x + 6, y + 15, x + w - 6, y + 16, 0x30FFFFFF);
      int ry = y + 19;
      for (String[] row : rows) {
         Fonts.text(g, font, row[0], x + 6, ry, 0xFFFFFFFF, true);
         Fonts.text(g, font, row[1], x + w - 6 - Fonts.width(font, row[1]), ry, 0xFFFFFFFF, true);
         ry += 10;
      }
      g.fill(x + 6, ry, x + w - 6, ry + 1, 0x30FFFFFF);
      Fonts.text(g, font, total, x + 6, ry + 3, 0xFFFFFFFF, true);
   }

   /** Trade Value: what each side of a player trade is worth. */
   public static final class Value extends Feature {
      public static final Value INSTANCE = new Value();
      static final String ID = "tradevalue";

      private Value() {
         super(ID, "Trade Value", "In a player trade, shows the full value of what you give and what you get (lowest BIN + stars, recomb, gemstones, enchants, books...) and your profit or loss", Category.MISC, true);
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> s
            .toggle("breakdown", "Value AH items by full breakdown (off = lowest BIN)", true)
            .toggle("lines", "Hover an item in the panel to see its breakdown", true)
            .toggle("tooltip", "Full breakdown in item tooltips while trading", true));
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
         ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            try {
               if (this.isEnabled() && Opts.b(ID, "tooltip", true) && Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> cs && isTrade(cs)) {
                  tooltip(stack, lines);
               }
            } catch (Throwable ignored) {
            }
         });
      }
   }

   /** Every priced part of the item, one per line, under its tooltip. */
   private static void tooltip(ItemStack stack, List<Component> lines) {
      ValueBreakdown bd = breakdown(stack);
      String key = ItemValue.priceKey(stack);
      if (bd == null || key == null) {
         return;
      }
      double total = fullValue(bd, key, 0);
      if (total <= 0) {
         return;
      }
      lines.add(Component.empty());
      lines.add(Component.literal("§6§lValue Breakdown"));
      lines.add(Component.literal("§7Base (lbin): §6" + ItemValue.shortNum(total - bd.modifiers())));
      for (ValueBreakdown.Part p : bd.detail()) {
         lines.add(Component.literal("§7" + p.label() + ": §6" + ItemValue.shortNum(p.price())));
      }
      int n = Math.max(1, stack.getCount());
      lines.add(Component.literal("§eTotal: §6" + ItemValue.shortNum(total * n) + (n > 1 ? " §7(" + ItemValue.shortNum(total) + " each)" : "")));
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
