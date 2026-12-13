package com.vibeaddons.features.partyfinder;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

/**
 * Party Finder helper: shows which classes each listed party is missing, and highlights parties that need your class
 * and that you meet the requirements for.
 */
public final class PartyFinderHelper extends Feature {
   public static final PartyFinderHelper INSTANCE = new PartyFinderHelper();
   public static final String[] CLASSES = {"Archer", "Berserk", "Healer", "Mage", "Tank"};
   private static final String[] CLASS_COLORS = {"§6", "§4", "§d", "§b", "§2"};
   private static final Pattern MEMBER = Pattern.compile("^ ?(\\w{1,16}): (\\w+) \\((\\d+)\\)");

   private PartyFinderHelper() {
      super("partyfinderhelper", "Party Finder Helper", "Shows missing classes on each party and highlights ones that need your class", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "⚑";
   }

   @Override
   public int iconColor() {
      return 0xFF51CF66;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   record Party(Set<String> missing, boolean canJoin, boolean isParty) {
   }

   static Party read(ItemStack st) {
      List<String> lore = ItemData.lore(st);
      boolean party = false;
      boolean blocked = false;
      Set<String> present = new LinkedHashSet<>();
      int members = 0;
      for (String raw : lore) {
         String s = Skyblock.strip(raw);
         if (s.startsWith("Members:") || s.startsWith("Dungeon:")) {
            party = true;
         }
         if (s.startsWith("Requires ") || s.contains("You do not meet") || s.contains("don't meet the requirements") || s.startsWith("Party is full")) {
            blocked = true;
         }
         Matcher m = MEMBER.matcher(s);
         if (m.find()) {
            members++;
            for (String c : CLASSES) {
               if (c.equalsIgnoreCase(m.group(2))) {
                  present.add(c);
               }
            }
         }
      }
      Set<String> missing = new LinkedHashSet<>();
      for (String c : CLASSES) {
         if (!present.contains(c)) {
            missing.add(c);
         }
      }
      if (members >= 5) {
         blocked = true;
      }
      return new Party(missing, !blocked, party && members > 0);
   }

   @Override
   public void init() {
      Config.get();
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> {
         if (!this.isEnabled() || !screen.getTitle().getString().contains("Party Finder") || !slot.hasItem()) {
            return;
         }
         Party p = read(slot.getItem());
         if (!p.isParty()) {
            return;
         }
         Config c = Config.get();
         String mine = CLASSES[Math.max(0, Math.min(CLASSES.length - 1, c.myClass))];
         boolean good = p.canJoin() && p.missing().contains(mine);
         if (good && c.highlight) {
            int rgb = Palette.rgb(c.color, 0.0F);
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, Math.round(c.alpha * 2.55F) << 24 | rgb);
         } else if (!p.canJoin() && c.dimBlocked) {
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x90000000);
         }
         if (c.letters && !p.missing().isEmpty()) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < CLASSES.length; i++) {
               if (p.missing().contains(CLASSES[i])) {
                  b.append(CLASS_COLORS[i]).append(CLASSES[i].charAt(0));
               }
            }
            g.pose().pushMatrix();
            g.pose().translate(slot.x, slot.y);
            g.pose().scale(0.5F, 0.5F);
            g.text(Minecraft.getInstance().font, b.toString(), 1, 1, 0xFFFFFFFF, true);
            g.pose().popMatrix();
         }
      });
   }

   public static final class Config {
      private static Config instance;
      public int myClass = 3;
      public boolean highlight = true;
      public int color = 10;
      public int alpha = 45;
      public boolean letters = true;
      public boolean dimBlocked = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("partyfinderhelper", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("partyfinderhelper", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Party Finder Helper", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Dropdown("Your class", CLASSES, () -> c.myClass, v -> c.myClass = v));
         this.rows.add(new Toggle("Highlight parties that need you", () -> c.highlight, v -> c.highlight = v));
         this.rows.add(new ColorPicker("Highlight colour", () -> c.color, v -> c.color = v));
         this.rows.add(new Slider("Highlight opacity", 0, 100, 1, () -> c.alpha, v -> c.alpha = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Missing class letters", () -> c.letters, v -> c.letters = v));
         this.rows.add(new Toggle("Dim parties you can't join", () -> c.dimBlocked, v -> c.dimBlocked = v));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
