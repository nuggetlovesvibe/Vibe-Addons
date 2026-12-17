package com.vibeaddons.features.commandshortcuts;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import java.util.Map;
import net.minecraft.client.gui.screens.Screen;

/** Your shortcuts (click one to edit it) and the SkyBlock presets. */
public class CommandShortcutsScreen extends VibeScreen {
   /** The shortcut being edited, if any. */
   private CommandShortcuts.Shortcut editing;
   private boolean showPresets;

   public CommandShortcutsScreen(Screen parent) {
      super("Command Shortcuts", parent);
   }

   @Override
   protected void buildRows() {
      CommandShortcuts.Config c = CommandShortcuts.c();
      this.rows.add(new Toggle("Enabled", CommandShortcuts.INSTANCE::isEnabled, CommandShortcuts.INSTANCE::setEnabled));
      this.rows.add(new Header("Your shortcuts"));
      for (CommandShortcuts.Shortcut s : c.custom) {
         this.rows.add(new Link(label(s), () -> this.editing == s ? "▾" : "▸", () -> {
            this.editing = this.editing == s ? null : s;
            this.rebuild();
            return null;
         }));
         if (this.editing == s) {
            this.rows.add(new TextInput("   Type", "d", 24, () -> s.alias, v -> s.alias = v.replace("/", "").replace(" ", "")));
            this.rows.add(new TextInput("   Runs", "warp dungeon_hub", 120, () -> s.command, v -> s.command = v));
            this.rows.add(new KeyCapture("   Key (optional)", () -> s.key, v -> s.key = v));
            this.rows.add(new Link("   Delete", () -> "✕", () -> {
               c.custom.remove(s);
               this.editing = null;
               this.rebuild();
               return null;
            }));
         }
      }
      this.rows.add(new Link("Add shortcut", () -> "+", () -> {
         CommandShortcuts.Shortcut s = new CommandShortcuts.Shortcut();
         c.custom.add(s);
         this.editing = s;
         this.rebuild();
         return null;
      }));
      this.rows.add(new Header("SkyBlock presets"));
      this.rows.add(new Toggle("Presets (/d, /f7, /pw ...)", () -> c.presets, v -> c.presets = v));
      this.rows.add(new Link("Pick presets", () -> this.showPresets ? "▾" : "▸", () -> {
         this.showPresets = !this.showPresets;
         this.rebuild();
         return null;
      }));
      if (this.showPresets) {
         for (Map.Entry<String, String> e : CommandShortcuts.PRESETS.entrySet()) {
            String key = e.getKey();
            String shown = "   /" + key + " → /" + e.getValue().replace("joininstance ", "").replace("master_catacombs_floor_", "M")
               .replace("catacombs_floor_", "F").replace("kuudra_", "kuudra ");
            this.rows.add(new Toggle(shown, () -> !c.disabledPresets.contains(key), v -> {
               c.disabledPresets.remove(key);
               if (!v) {
                  c.disabledPresets.add(key);
               }
            }));
         }
      }
   }

   private static String label(CommandShortcuts.Shortcut s) {
      String a = s.alias == null || s.alias.isBlank() ? "?" : s.alias;
      String cmd = s.command == null || s.command.isBlank() ? "..." : s.command.startsWith("/") ? s.command : "/" + s.command;
      String l = "/" + a + " → " + cmd;
      return l.length() > 34 ? l.substring(0, 32) + ".." : l;
   }

   @Override
   protected String headerHint() {
      return "Type the shortcut in chat, e.g. /d";
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      JsonConfig.assign(CommandShortcuts.c(), new CommandShortcuts.Config());
      CommandShortcuts.invalidate();
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      CommandShortcuts.c().save();
   }
}
