package com.vibeaddons.features.partyfinder;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Party Finder helper, ported from NoammAddons (https://github.com/Noamm9/NoammAddons, CC0): missing class letters
 * and the level requirement on each party head, members recoloured by class level and a "Missing:" line in the
 * tooltip, your class read from the Catacombs Gate menu. On top: parties that need your class and that you can join
 * are highlighted, and ones you can't join are dimmed.
 */
public final class PartyFinderHelper extends Feature {
   public static final PartyFinderHelper INSTANCE = new PartyFinderHelper();
   /** NA's order: Archer, Tank, Berserk, Healer, Mage. */
   public static final String[] CLASSES = {"Archer", "Tank", "Berserk", "Healer", "Mage"};
   private static final String[] CODES = {"§6", "§2", "§4", "§d", "§b"};
   private static final Pattern MEMBER = Pattern.compile("^\\s*(\\w{1,16}):?\\s+(Archer|Tank|Berserk|Healer|Mage)\\s*\\((\\d+)\\)\\s*$");
   private static final Pattern LEVEL_REQ = Pattern.compile("Dungeon Level Required:\\s*(\\d+)");
   private static final Pattern SELECTED = Pattern.compile("Currently Selected: (\\w+)");
   private static final Set<Integer> HEAD_SLOTS = Set.of(10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 44);

   private PartyFinderHelper() {
      super("partyfinderhelper", "Party Finder Helper", "Party Finder: missing classes, level requirement, class levels in tooltips, highlights parties that need you", Category.DUNGEONS, false);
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

   static Config c() {
      return Config.get();
   }

   record Party(List<String> missing, int levelReq, boolean blocked) {
   }

   static Party read(ItemStack st) {
      List<String> present = new ArrayList<>();
      int req = 0;
      boolean blocked = false;
      for (String raw : ItemData.lore(st)) {
         String s = Skyblock.strip(raw);
         Matcher m = LEVEL_REQ.matcher(s);
         if (m.find()) {
            req = Integer.parseInt(m.group(1));
         }
         m = MEMBER.matcher(s);
         if (m.matches()) {
            present.add(m.group(2));
         }
         if (s.startsWith("Requires ") || s.contains("You do not meet") || s.contains("don't meet the requirement") || s.startsWith("Complete previous floor")) {
            blocked = true;
         }
      }
      List<String> missing = new ArrayList<>();
      for (String cl : CLASSES) {
         if (!present.contains(cl)) {
            missing.add(cl);
         }
      }
      if (present.size() >= 5) {
         blocked = true;
      }
      int myLevel = c().catacombsLevel;
      if (myLevel > 0 && req > myLevel) {
         blocked = true;
      }
      return new Party(missing, req, blocked);
   }

   private static boolean inFinder(AbstractContainerScreen<?> s) {
      return s.getTitle().getString().equals("Party Finder");
   }

   private static String levelColor(int l) {
      return l >= 50 ? "§c§l" : l >= 45 ? "§c" : l >= 40 ? "§6" : l >= 35 ? "§d" : l >= 30 ? "§9" : l >= 25 ? "§b" : l >= 20 ? "§2" : l >= 15 ? "§a" : l >= 10 ? "§e" : l >= 5 ? "§f" : "§7";
   }

   private static int classIndex(String name) {
      for (int i = 0; i < CLASSES.length; i++) {
         if (CLASSES[i].equalsIgnoreCase(name)) {
            return i;
         }
      }
      return -1;
   }

   @Override
   public void init() {
      Config.get();
      PartyQueue.register();
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> {
         if (!this.isEnabled() || !inFinder(screen) || !HEAD_SLOTS.contains(slot.index) || !slot.getItem().is(Items.PLAYER_HEAD)) {
            return;
         }
         Config c = c();
         Party p = read(slot.getItem());
         String mine = CLASSES[Math.max(0, Math.min(4, c.myClass))];
         if (c.highlight && !p.blocked() && p.missing().contains(mine)) {
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, Math.round(c.alpha * 2.55F) << 24 | Palette.rgb(c.color, 0.0F));
         } else if (c.dimBlocked && p.blocked()) {
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x90000000);
         }
         var font = Minecraft.getInstance().font;
         g.pose().pushMatrix();
         g.pose().translate(slot.x, slot.y);
         if (c.levelReq && p.levelReq() > 0) {
            String s = "§c" + p.levelReq();
            g.pose().pushMatrix();
            g.pose().translate(16.0F - font.width(s) * 0.6F, 0.0F);
            g.pose().scale(0.6F, 0.6F);
            g.text(font, s, 0, 0, 0xFFFFFFFF, true);
            g.pose().popMatrix();
         }
         if (c.missingLetters) {
            List<String> rows = new ArrayList<>();
            StringBuilder b = new StringBuilder();
            int n = 0;
            for (String m : p.missing()) {
               b.append(CODES[classIndex(m)]).append("§l").append(m.charAt(0));
               if (++n % 2 == 0) {
                  rows.add(b.toString());
                  b.setLength(0);
               }
            }
            if (b.length() > 0) {
               rows.add(b.toString());
            }
            for (int i = 0; i < Math.min(2, rows.size()); i++) {
               g.pose().pushMatrix();
               g.pose().translate(0.0F, i == 1 ? 4.0F : 10.0F);
               g.pose().scale(0.65F, 0.65F);
               g.text(font, rows.get(i), 0, 0, 0xFFFFFFFF, true);
               g.pose().popMatrix();
            }
         }
         g.pose().popMatrix();
      });
      ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || !(mc.gui.screen() instanceof AbstractContainerScreen<?> s)) {
            return;
         }
         String title = s.getTitle().getString();
         if (title.equals("Catacombs Gate")) {
            for (Component l : lines) {
               Matcher m = SELECTED.matcher(Skyblock.strip(l.getString()));
               if (m.find() && classIndex(m.group(1)) >= 0 && c().autoClass) {
                  c().myClass = classIndex(m.group(1));
                  c().save();
               }
            }
            return;
         }
         if (!title.equals("Party Finder") || !stack.is(Items.PLAYER_HEAD)) {
            return;
         }
         List<String> left = new ArrayList<>(List.of(CLASSES));
         for (int i = 0; i < lines.size(); i++) {
            Matcher m = MEMBER.matcher(Skyblock.strip(lines.get(i).getString()));
            if (m.matches()) {
               int lvl = Integer.parseInt(m.group(3));
               left.remove(m.group(2));
               if (c().recolor) {
                  int ci = classIndex(m.group(2));
                  lines.set(i, Component.literal(" §b" + m.group(1) + ": " + CODES[ci] + m.group(2) + " " + levelColor(lvl) + lvl));
               }
            }
         }
         if (c().missingTooltip && left.size() < 5) {
            StringBuilder b = new StringBuilder("§cMissing: §7");
            String mine = CLASSES[c().myClass];
            for (int i = 0; i < left.size(); i++) {
               String cl = left.get(i);
               b.append(cl.equals(mine) ? CODES[classIndex(cl)] + "§l" + cl : "§7" + cl);
               if (i < left.size() - 1) {
                  b.append("§7, ");
               }
            }
            lines.add(Component.literal(b.toString()));
         }
      });
   }

   public static final class Config {
      private static Config instance;
      public int myClass = 4;
      /** Class and Catacombs level come from the game or the API (SelfLevels). */
      public boolean autoClass = true;
      public int catacombsLevel = 0;
      public boolean levelReq = true;
      public boolean missingLetters = true;
      public boolean missingTooltip = true;
      public boolean recolor = true;
      public boolean highlight = true;
      public int color = 10;
      public int alpha = 45;
      public boolean dimBlocked = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("partyfinderhelper2", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("partyfinderhelper2", this);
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
         this.rows.add(new Header("You"));
         this.rows.add(new Toggle(SelfLevels.label(), () -> c.autoClass, v -> {
            SelfLevels.setAuto(v);
            this.rebuild();
         }));
         if (!c.autoClass) {
            this.rows.add(new Dropdown("Your class", CLASSES, () -> c.myClass, v -> c.myClass = v));
            this.rows.add(new Slider("Your Catacombs level (0 = ignore)", 0, 60, 1, () -> c.catacombsLevel, v -> c.catacombsLevel = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         }
         this.rows.add(new Header("Menu"));
         this.rows.add(new Toggle("Level requirement on heads", () -> c.levelReq, v -> c.levelReq = v));
         this.rows.add(new Toggle("Missing class letters", () -> c.missingLetters, v -> c.missingLetters = v));
         this.rows.add(new Toggle("Highlight parties that need you", () -> c.highlight, v -> c.highlight = v));
         this.rows.add(new ColorPicker("Highlight colour", () -> c.color, v -> c.color = v));
         this.rows.add(new Slider("Highlight opacity", 0, 100, 1, () -> c.alpha, v -> c.alpha = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Dim parties you can't join", () -> c.dimBlocked, v -> c.dimBlocked = v));
         this.rows.add(new Header("Tooltip"));
         this.rows.add(new Toggle("Colour members by class level", () -> c.recolor, v -> c.recolor = v));
         this.rows.add(new Toggle("Missing classes list", () -> c.missingTooltip, v -> c.missingTooltip = v));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
