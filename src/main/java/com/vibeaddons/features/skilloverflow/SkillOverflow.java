package com.vibeaddons.features.skilloverflow;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.profileviewer.PvLevels;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

/**
 * Skill Overflow: in SkyBlock's "Your Skills" menu, every skill shows its total XP, and maxed skills get their overflow
 * level added to the title ("Mining LX (63)") plus overflow XP lines. Every level past the cap costs the same XP as the
 * last real level. Everything is read from the menu itself: the progress line under each skill (maxed skills show their
 * total XP there), so no API is needed.
 */
public final class SkillOverflow extends Feature {
   public static final SkillOverflow INSTANCE = new SkillOverflow();
   private static final String[] SKILLS = {"farming", "mining", "combat", "foraging", "fishing", "enchanting", "alchemy", "taming",
      "carpentry", "runecrafting", "social", "hunting"};

   private SkillOverflow() {
      super("skilloverflow", "Skill Overflow", "Your Skills menu: overflow level in the skill's title, plus Total XP and overflow XP lines", Category.MISC, true);
   }

   @Override
   public String icon() {
      return "⇮";
   }

   @Override
   public void init() {
      ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> {
         try {
            if (this.isEnabled() && Skyblock.inSkyblock() && Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> s
               && Skyblock.strip(s.getTitle().getString()).contains("Skills")) {
               add(Skyblock.strip(stack.getHoverName().getString()).trim(), ItemData.lore(stack), lines);
            }
         } catch (Throwable ignored) {
         }
      });
   }

   /** Parsed skill state from a Your Skills item. */
   record Info(String skill, int level, boolean maxed, double totalXp) {
   }

   static Info parse(String name, List<String> lore) {
      String skill = null;
      String lower = name.toLowerCase(Locale.ROOT);
      for (String s : SKILLS) {
         if (lower.startsWith(s + " ") || lower.equals(s)) {
            skill = s;
         }
      }
      if (skill == null) {
         return null;
      }
      String[] parts = name.trim().split("\\s+");
      int level = parts.length > 1 ? number(parts[parts.length - 1]) : 0;
      if (level < 0) {
         return null;
      }
      boolean maxed = false;
      String progress = null;
      for (int i = 0; i < lore.size(); i++) {
         String l = Skyblock.strip(lore.get(i));
         if (l.contains("Max Skill level reached")) {
            maxed = true;
            // the progress bar line right under it ends with your total XP
            if (i + 1 < lore.size()) {
               progress = lastToken(Skyblock.strip(lore.get(i + 1)));
            }
            break;
         }
         if (progress == null && l.matches(".*\\s[0-9.,]+[kKmMbB]?/[0-9.,]+[kKmMbB]?\\s*$")) {
            progress = lastToken(l);
         }
      }
      if (progress == null) {
         return null;
      }
      long[] table = PvLevels.skillTable(skill);
      double total;
      if (maxed) {
         total = amount(progress);
      } else {
         int slash = progress.indexOf('/');
         if (slash < 0) {
            return null;
         }
         total = cumulative(table, level) + amount(progress.substring(0, slash));
      }
      return total < 0 ? null : new Info(skill, level, maxed, total);
   }

   private static void add(String name, List<String> lore, List<Component> lines) {
      Info info = parse(name, lore);
      if (info == null) {
         return;
      }
      long[] table = PvLevels.skillTable(info.skill);
      int cap = info.maxed ? Math.max(info.level, 1) : PvLevels.skillCap(info.skill);
      double lvl = PvLevels.overflowLevel(info.totalXp, table, cap);
      boolean over = info.maxed && lvl >= cap;
      if (over && !lines.isEmpty()) {
         lines.set(0, lines.get(0).copy().append(Component.literal(" §d(" + (int) lvl + ")")));
      }
      lines.add(Component.literal(""));
      lines.add(Component.literal("§7Total XP: §e" + String.format(Locale.ROOT, "%,.0f", info.totalXp)));
      if (!over) {
         return;
      }
      double overXp = PvLevels.overflowXp(info.totalXp, table, cap);
      double perLevel = table[Math.min(cap, table.length) - 1];
      double into = overXp % perLevel;
      lines.add(Component.literal("§d§lOverflow"));
      lines.add(Component.literal("§7Overflow Level: §d" + String.format(Locale.ROOT, "%.2f", lvl) + " §8(+" + ((int) lvl - cap) + ")"));
      lines.add(Component.literal("§7Overflow XP: §d" + String.format(Locale.ROOT, "%,.0f", overXp)));
      lines.add(Component.literal("§7Next overflow level: §f" + String.format(Locale.ROOT, "%,.0f", into) + "§8/§f"
         + String.format(Locale.ROOT, "%,.0f", perLevel) + " §8(" + String.format(Locale.ROOT, "%.1f", into * 100 / perLevel) + "%)"));
   }

   static double cumulative(long[] table, int level) {
      double sum = 0;
      for (int i = 0; i < level && i < table.length; i++) {
         sum += table[i];
      }
      return sum;
   }

   private static String lastToken(String line) {
      String t = line.trim();
      int sp = t.lastIndexOf(' ');
      return sp < 0 ? t : t.substring(sp + 1);
   }

   /** "1,234.5", "75k", "3.5M" to a number; -1 when unreadable. */
   static double amount(String s) {
      String t = s.replace(",", "").trim();
      if (t.isEmpty()) {
         return -1;
      }
      double mul = 1;
      char last = Character.toLowerCase(t.charAt(t.length() - 1));
      if (last == 'k' || last == 'm' || last == 'b') {
         mul = last == 'k' ? 1e3 : last == 'm' ? 1e6 : 1e9;
         t = t.substring(0, t.length() - 1);
      }
      try {
         return Double.parseDouble(t) * mul;
      } catch (NumberFormatException e) {
         return -1;
      }
   }

   /** Roman numeral or plain number; -1 when neither. */
   static int number(String s) {
      if (s.matches("\\d+")) {
         return Integer.parseInt(s);
      }
      int total = 0;
      int prev = 0;
      for (int i = s.length() - 1; i >= 0; i--) {
         int v = switch (s.charAt(i)) {
            case 'I' -> 1;
            case 'V' -> 5;
            case 'X' -> 10;
            case 'L' -> 50;
            case 'C' -> 100;
            default -> -1;
         };
         if (v < 0) {
            return -1;
         }
         total += v < prev ? -v : v;
         prev = Math.max(prev, v);
      }
      return total;
   }
}
