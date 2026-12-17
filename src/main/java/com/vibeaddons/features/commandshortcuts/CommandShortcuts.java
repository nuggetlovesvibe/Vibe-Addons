package com.vibeaddons.features.commandshortcuts;

import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.util.Chat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Command Shortcuts: short commands that expand into long ones (/d = /warp dungeon_hub), anything typed after the
 * shortcut is passed along (/pt Steve = /party transfer Steve). Any shortcut can also have a key (G = /storage).
 * Comes with SkyBlock presets you can turn on and off one by one.
 */
public final class CommandShortcuts extends Feature {
   public static final CommandShortcuts INSTANCE = new CommandShortcuts();

   /** Preset shortcut → command. Order is how they're listed. */
   static final Map<String, String> PRESETS = new LinkedHashMap<>();

   static {
      // Warps
      PRESETS.put("d", "warp dungeon_hub");
      PRESETS.put("dm", "warp mines");
      PRESETS.put("dc", "warp deep");
      PRESETS.put("ch", "warp crystals");
      PRESETS.put("gt", "warp basecamp");
      PRESETS.put("ci", "warp crimson");
      PRESETS.put("end", "warp end");
      PRESETS.put("park", "warp park");
      PRESETS.put("barn", "warp barn");
      PRESETS.put("gd", "warp garden");
      PRESETS.put("mu", "warp museum");
      PRESETS.put("jer", "warp jerry");
      // Menus
      PRESETS.put("wd", "wardrobe");
      PRESETS.put("eq", "equipment");
      PRESETS.put("st", "storage");
      PRESETS.put("sbm", "sbmenu");
      PRESETS.put("acc", "accessories");
      PRESETS.put("pb", "potionbag");
      PRESETS.put("trd", "trades");
      // Party
      PRESETS.put("pw", "party warp");
      PRESETS.put("pt", "party transfer");
      PRESETS.put("pk", "party kick");
      PRESETS.put("pl", "party list");
      PRESETS.put("pd", "party disband");
      PRESETS.put("pa", "party accept");
      PRESETS.put("rp", "reparty");
      // Dungeons and Kuudra
      String[] floors = {"one", "two", "three", "four", "five", "six", "seven"};
      for (int i = 0; i < 7; i++) {
         PRESETS.put("f" + (i + 1), "joininstance catacombs_floor_" + floors[i]);
      }
      for (int i = 0; i < 7; i++) {
         PRESETS.put("m" + (i + 1), "joininstance master_catacombs_floor_" + floors[i]);
      }
      String[] tiers = {"normal", "hot", "burning", "fiery", "infernal"};
      for (int i = 0; i < 5; i++) {
         PRESETS.put("t" + (i + 1), "joininstance kuudra_" + tiers[i]);
      }
   }

   private final Map<Integer, Boolean> wasDown = new HashMap<>();

   private CommandShortcuts() {
      super("commandshortcuts", "Command Shortcuts", "Short commands (/d = /warp dungeon_hub) and keys for commands (G = /storage), with SkyBlock presets", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⌘";
   }

   @Override
   public int iconColor() {
      return 0xFF7FD4FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new CommandShortcutsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      ClientSendMessageEvents.MODIFY_COMMAND.register(cmd -> this.isEnabled() ? expand(cmd) : cmd);
      ClientTickEvents.END_CLIENT_TICK.register(this::tickKeys);
   }

   /** "pt Steve" → "party transfer Steve" when "pt" is a shortcut; otherwise unchanged. */
   static String expand(String cmd) {
      String trimmed = cmd.trim();
      int sp = trimmed.indexOf(' ');
      String head = (sp < 0 ? trimmed : trimmed.substring(0, sp)).toLowerCase(Locale.ROOT);
      String rest = sp < 0 ? "" : trimmed.substring(sp);
      String target = lookup(head);
      if (target == null) {
         return cmd;
      }
      target = strip(target);
      // A shortcut named after a real command (warp → warp hub) only applies when typed on its own, so
      // "/warp garden" still goes to the garden.
      int tsp = target.indexOf(' ');
      String tHead = tsp < 0 ? target : target.substring(0, tsp);
      if (!rest.isBlank() && tHead.equalsIgnoreCase(head)) {
         return cmd;
      }
      return target + rest;
   }

   private static String strip(String s) {
      s = s.trim();
      return s.startsWith("/") ? s.substring(1) : s;
   }

   /** Lower-case shortcut → command, custom ones over presets. Rebuilt after the config changes. */
   private static Map<String, String> table;

   static void invalidate() {
      table = null;
   }

   private static String lookup(String head) {
      Map<String, String> t = table;
      if (t == null) {
         Config c = c();
         t = new HashMap<>();
         for (Map.Entry<String, String> e : PRESETS.entrySet()) {
            if (c.presets && !c.disabledPresets.contains(e.getKey())) {
               t.put(e.getKey(), e.getValue());
            }
         }
         for (Shortcut s : c.custom) {
            String a = s.alias == null ? "" : strip(s.alias).toLowerCase(Locale.ROOT);
            if (s.enabled && !a.isEmpty() && s.command != null && !strip(s.command).isEmpty()) {
               t.put(a, s.command);
            }
         }
         table = t;
      }
      return t.get(head);
   }

   private void tickKeys(Minecraft mc) {
      if (!this.isEnabled() || mc.player == null) {
         this.wasDown.clear();
         return;
      }
      boolean free = mc.gui.screen() == null;
      for (Shortcut s : c().custom) {
         if (!s.enabled || s.key <= 0 || s.command == null || s.command.isBlank()) {
            continue;
         }
         //#if MC >= 26.3
         //$$ boolean down = free && InputConstants.isKeyDown(s.key);
         //#else
         boolean down = free && InputConstants.isKeyDown(mc.getWindow(), s.key);
         //#endif
         boolean before = this.wasDown.getOrDefault(s.key, false);
         if (down && !before) {
            Chat.command(expand(strip(s.command)));
         }
         this.wasDown.put(s.key, down);
      }
   }

   public static final class Shortcut {
      public String alias = "";
      public String command = "";
      /** GLFW key code, -1 = no key. */
      public int key = -1;
      public boolean enabled = true;
   }

   public static final class Config {
      private static Config instance;
      public List<Shortcut> custom = new ArrayList<>();
      public List<String> disabledPresets = new ArrayList<>();
      /** All SkyBlock presets on or off at once. */
      public boolean presets = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("commandshortcuts", Config.class, Config::new);
            if (instance.custom == null) instance.custom = new ArrayList<>();
            if (instance.disabledPresets == null) instance.disabledPresets = new ArrayList<>();
         }
         return instance;
      }

      public void save() {
         invalidate();
         JsonConfig.save("commandshortcuts", this);
      }
   }
}
