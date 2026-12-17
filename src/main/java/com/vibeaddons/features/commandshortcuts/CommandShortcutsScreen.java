package com.vibeaddons.features.commandshortcuts;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Add / edit your own shortcuts (name, folder, shortcut, command, optional key) and turn presets on and off. */
public class CommandShortcutsScreen extends VibeScreen {
   private boolean showPresets = true;
   /** Shortcuts whose settings are shown; a new one starts open. */
   private final Set<CommandShortcuts.Shortcut> open = Collections.newSetFromMap(new IdentityHashMap<>());

   public CommandShortcutsScreen(Screen parent) {
      super("Command Shortcuts", parent);
   }

   @Override
   protected void buildRows() {
      CommandShortcuts.Config c = CommandShortcuts.c();
      this.rows.add(new Toggle("Enabled", CommandShortcuts.INSTANCE::isEnabled, CommandShortcuts.INSTANCE::setEnabled));
      this.rows.add(new Header("Your shortcuts"));
      for (CommandShortcuts.Folder f : c.folders) {
         int count = (int)c.custom.stream().filter(s -> s.folder == f.id).count();
         this.rows.add(new Expander(true, () -> folderName(f), () -> count + (count == 1 ? " shortcut" : " shortcuts"), () -> f.open, v -> f.open = v));
         if (!f.open) {
            continue;
         }
         this.rows.add(new TextInput("  Folder name", "My folder", 32, () -> f.name, v -> f.name = v));
         for (CommandShortcuts.Shortcut s : c.custom) {
            if (s.folder == f.id) {
               this.addShortcut(c, s, "  ");
            }
         }
         this.rows.add(new Link("  Add a shortcut here", () -> "+", () -> {
            this.add(c, f.id);
            return null;
         }));
         this.rows.add(new Link("  Delete folder (keeps its shortcuts)", () -> "Delete", () -> {
            for (CommandShortcuts.Shortcut s : c.custom) {
               if (s.folder == f.id) {
                  s.folder = 0;
               }
            }
            c.folders.remove(f);
            this.rebuild();
            return null;
         }));
      }
      for (CommandShortcuts.Shortcut s : c.custom) {
         if (s.folder == 0) {
            this.addShortcut(c, s, "");
         }
      }
      this.rows.add(new Link("Add a shortcut", () -> "+", () -> {
         this.add(c, 0);
         return null;
      }));
      this.rows.add(new Link("New folder", () -> "+", () -> {
         CommandShortcuts.Folder f = new CommandShortcuts.Folder();
         f.id = c.nextFolderId++;
         f.name = "Folder " + (c.folders.size() + 1);
         c.folders.add(f);
         this.rebuild();
         return null;
      }));
      this.rows.add(new Header("Presets (custom ones override them)"));
      this.rows.add(new Toggle("Show presets", () -> this.showPresets, v -> {
         this.showPresets = v;
         this.rebuild();
      }));
      if (this.showPresets) {
         this.rows.add(new Toggle("All presets on", () -> c.disabledPresets.isEmpty(), v -> {
            c.disabledPresets.clear();
            if (!v) {
               c.disabledPresets.addAll(CommandShortcuts.PRESETS.keySet());
            }
         }));
         for (Map.Entry<String, String> e : CommandShortcuts.PRESETS.entrySet()) {
            String key = e.getKey();
            String shown = "/" + key + " = /" + e.getValue().replace("joininstance ", "").replace("catacombs_floor_", "floor ").replace("master_", "M ");
            if (shown.length() > 30) {
               shown = shown.substring(0, 28) + "..";
            }
            this.rows.add(new Toggle(shown, () -> !c.disabledPresets.contains(key), v -> {
               c.disabledPresets.remove(key);
               if (!v) {
                  c.disabledPresets.add(key);
               }
            }));
         }
      }
   }

   private void add(CommandShortcuts.Config c, int folder) {
      CommandShortcuts.Shortcut s = new CommandShortcuts.Shortcut();
      s.folder = folder;
      c.custom.add(s);
      this.open.add(s);
      this.rebuild();
   }

   /** One shortcut: a row with its name that opens its settings (name, on, shortcut, command, key, folder). */
   private void addShortcut(CommandShortcuts.Config c, CommandShortcuts.Shortcut s, String indent) {
      boolean isOpen = this.open.contains(s);
      this.rows.add(new Expander(false, () -> indent + shortcutName(s), () -> s.enabled ? "" : "off", () -> this.open.contains(s), v -> {
         if (v) {
            this.open.add(s);
         } else {
            this.open.remove(s);
         }
      }));
      if (!isOpen) {
         return;
      }
      String in = indent + "  ";
      this.rows.add(new TextInput(in + "Name", "My shortcut", 32, () -> s.name, v -> s.name = v));
      this.rows.add(new Toggle(in + "On", () -> s.enabled, v -> s.enabled = v));
      this.rows.add(new TextInput(in + "Type", "d", 24, () -> s.alias, v -> s.alias = v.replace("/", "").replace(" ", "")));
      this.rows.add(new TextInput(in + "Runs", "warp dungeon_hub", 120, () -> s.command, v -> s.command = v));
      this.rows.add(new KeyCapture(in + "Key (optional)", () -> s.key, v -> s.key = v));
      this.rows.add(new Dropdown(in + "Folder", () -> {
         String[] o = new String[c.folders.size() + 1];
         o[0] = "No folder";
         for (int i = 0; i < c.folders.size(); i++) {
            o[i + 1] = folderName(c.folders.get(i));
         }
         return o;
      }, () -> {
         for (int i = 0; i < c.folders.size(); i++) {
            if (c.folders.get(i).id == s.folder) {
               return i + 1;
            }
         }
         return 0;
      }, i -> {
         s.folder = i <= 0 || i > c.folders.size() ? 0 : c.folders.get(i - 1).id;
         CommandShortcuts.Folder f = c.folder(s.folder);
         if (f != null) {
            f.open = true;
         }
         this.rebuild();
      }));
      this.rows.add(new Link(in + "Remove", () -> "Delete", () -> {
         c.custom.remove(s);
         this.open.remove(s);
         this.rebuild();
         return null;
      }));
   }

   static String folderName(CommandShortcuts.Folder f) {
      return f.name == null || f.name.isBlank() ? "Unnamed folder" : f.name;
   }

   static String shortcutName(CommandShortcuts.Shortcut s) {
      if (s.name != null && !s.name.isBlank()) {
         return s.name;
      }
      if (s.alias != null && !s.alias.isBlank()) {
         return "/" + s.alias;
      }
      return "New shortcut";
   }

   /** Row with a live name that opens and closes the rows under it. */
   private class Expander extends Row {
      private final Supplier<String> name;
      private final Supplier<String> info;
      private final BooleanSupplier get;
      private final Consumer<Boolean> set;
      private final boolean folder;

      Expander(boolean folder, Supplier<String> name, Supplier<String> info, BooleanSupplier get, Consumer<Boolean> set) {
         super("");
         this.folder = folder;
         this.name = name;
         this.info = info;
         this.get = get;
         this.set = set;
      }

      @Override
      protected String value() {
         String i = this.info.get();
         return (i.isEmpty() ? "" : i + "  ") + (this.get.getAsBoolean() ? "▾" : "▸");
      }

      @Override
      protected void click(double mx, double my) {
         this.set.accept(!this.get.getAsBoolean());
         CommandShortcutsScreen.this.rebuild();
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         super.draw(g);
         int ty = this.y + (this.h - 8) / 2;
         String v = Draw.title(this.value());
         int room = this.w - 21 - Fonts.width(CommandShortcutsScreen.this.font, v);
         String n = this.name.get();
         while (n.length() > 1 && Fonts.width(CommandShortcutsScreen.this.font, n) > room) {
            n = n.substring(0, n.length() - 1);
         }
         Fonts.text(g, CommandShortcutsScreen.this.font, n, this.x + 7, ty, this.folder ? ACCENT : TEXT, false);
      }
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
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      CommandShortcuts.c().save();
   }
}
