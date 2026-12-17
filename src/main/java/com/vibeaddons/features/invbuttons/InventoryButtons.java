package com.vibeaddons.features.invbuttons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.util.Chat;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/** Inventory Buttons: your own command shortcuts as buttons beside the inventory. */
public final class InventoryButtons extends Feature {
   public static final InventoryButtons INSTANCE = new InventoryButtons();
   private static final int BW = 70, BH = 14;

   private InventoryButtons() {
      super("inventorybuttons", "Inventory Buttons", "Buttons beside your inventory that run your own commands. /invbutton add <label> | <command>, /invbutton remove <number>, /invbutton list", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "▦";
   }

   /** Saved buttons. */
   public static final class Cfg {
      private static Cfg instance;
      /** Drag offset from the default spot right of the inventory. */
      public int offsetX;
      public int offsetY;
      public List<Btn> buttons = new ArrayList<>(List.of(new Btn("Ender Chest", "enderchest"), new Btn("Storage", "storage"), new Btn("Wardrobe", "wardrobe"), new Btn("Pets", "pets"), new Btn("Sacks", "sacks")));

      public static final class Btn {
         public String label = "";
         public String command = "";

         public Btn() {
         }

         Btn(String l, String c) {
            this.label = l;
            this.command = c;
         }
      }

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("inventorybuttons", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("inventorybuttons", this);
      }
   }

   /** Mouse x/y and the saved offset when a press started; null = no press. */
   private static double[] drag;
   private static boolean dragMoved;
   private static int pressed = -1;

   private static int bx(InventoryScreen s) {
      int x = s.leftPos + s.imageWidth + 4 + Cfg.get().offsetX;
      return Math.max(0, Math.min(s.width - BW, x));
   }

   private static int by(InventoryScreen s, int i) {
      int total = Cfg.get().buttons.size() * (BH + 2);
      int y0 = Math.max(0, Math.min(s.height - total, s.topPos + Cfg.get().offsetY));
      return y0 + i * (BH + 2);
   }

   @Override
   public net.minecraft.client.gui.screens.Screen createSettingsScreen(net.minecraft.client.gui.screens.Screen parent) {
      return new SettingsScreen(parent);
   }

   static final class SettingsScreen extends com.vibeaddons.core.ui.VibeScreen {
      SettingsScreen(net.minecraft.client.gui.screens.Screen parent) {
         super("Inventory Buttons", parent);
      }

      @Override
      protected void buildRows() {
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Link("Buttons position", () -> "Reset", () -> {
            Cfg.get().offsetX = 0;
            Cfg.get().offsetY = 0;
            Cfg.get().save();
            return null;
         }));
      }
   }

   /** Runs the button under the mouse, if any. Called first by other overlays so they don't swallow the click. */
   public static boolean click(net.minecraft.client.gui.screens.Screen screen, double mx, double my, int button) {
      if (!INSTANCE.isEnabled() || button != 0 || !(screen instanceof InventoryScreen inv)) return false;
      List<Cfg.Btn> l = Cfg.get().buttons;
      for (int i = 0; i < l.size(); i++) {
         int x = bx(inv), y = by(inv, i);
         if (mx >= x && mx < x + BW && my >= y && my < y + BH) {
            // Start a press: a release without moving runs the command, moving drags all buttons.
            drag = new double[]{mx, my, Cfg.get().offsetX, Cfg.get().offsetY};
            dragMoved = false;
            pressed = i;
            return true;
         }
      }
      return false;
   }

   @Override
   public void init() {
      ClientCommandRegistrationCallback.EVENT.register((d, c) -> d.register(ClientCommands.literal("invbutton")
         .then(ClientCommands.literal("add").then(ClientCommands.argument("text", StringArgumentType.greedyString()).executes(ctx -> {
            String t = StringArgumentType.getString(ctx, "text");
            int bar = t.indexOf('|');
            if (bar < 0) {
               Chat.mod("§cUse §f/invbutton add <label> | <command>");
               return 0;
            }
            String cmd = t.substring(bar + 1).trim();
            if (cmd.startsWith("/")) cmd = cmd.substring(1);
            Cfg.get().buttons.add(new Cfg.Btn(t.substring(0, bar).trim(), cmd));
            Cfg.get().save();
            Chat.mod("§aAdded button §f" + t.substring(0, bar).trim() + " §7→ /" + cmd);
            return 1;
         })))
         .then(ClientCommands.literal("remove").then(ClientCommands.argument("n", IntegerArgumentType.integer(1)).executes(ctx -> {
            int n = IntegerArgumentType.getInteger(ctx, "n");
            if (n > Cfg.get().buttons.size()) {
               Chat.mod("§cNo button " + n);
               return 0;
            }
            Cfg.Btn b = Cfg.get().buttons.remove(n - 1);
            Cfg.get().save();
            Chat.mod("§aRemoved §f" + b.label);
            return 1;
         })))
         .then(ClientCommands.literal("list").executes(ctx -> {
            List<Cfg.Btn> l = Cfg.get().buttons;
            if (l.isEmpty()) Chat.mod("§7No buttons. §f/invbutton add <label> | <command>");
            for (int i = 0; i < l.size(); i++) Chat.mod("§e" + (i + 1) + ". §f" + l.get(i).label + " §7→ /" + l.get(i).command);
            return 1;
         }))));
      // Drawn with the container overlays, so item tooltips go on top of the buttons.
      com.vibeaddons.core.util.ContainerHooks.OVERLAYS.add((s, g, mx, my) -> {
         if (!this.isEnabled() || !(s instanceof InventoryScreen inv)) return;
         if (drag != null) {
            double dx = mx - drag[0], dy = my - drag[1];
            if (Math.abs(dx) + Math.abs(dy) > 2) dragMoved = true;
            if (dragMoved) {
               Cfg.get().offsetX = (int) Math.round(drag[2] + dx);
               Cfg.get().offsetY = (int) Math.round(drag[3] + dy);
            }
         }
         List<Cfg.Btn> l = Cfg.get().buttons;
         var font = Minecraft.getInstance().font;
         for (int i = 0; i < l.size(); i++) {
            int x = bx(inv), y = by(inv, i);
            boolean hover = mx >= x && mx < x + BW && my >= y && my < y + BH;
            Theme.panel(g, x, y, BW, BH);
            if (hover) g.fill(x, y, x + BW, y + BH, 0x33FFFFFF);
            String t = font.plainSubstrByWidth(l.get(i).label.replace('&', '§'), BW - 6);
            g.text(font, t, x + (BW - font.width(t)) / 2, y + 3, 0xFFFFFFFF, true);
         }
      });
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!(screen instanceof InventoryScreen inv)) return;
         ScreenMouseEvents.allowMouseRelease(screen).register((s, e) -> {
            if (drag == null) return true;
            if (dragMoved) Cfg.get().save();
            else if (pressed >= 0 && pressed < Cfg.get().buttons.size()) Chat.command(Cfg.get().buttons.get(pressed).command);
            drag = null;
            pressed = -1;
            return false;
         });
         ScreenEvents.remove(screen).register(s -> drag = null);
         ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> !click(s, e.x(), e.y(), com.vibeaddons.core.util.Keys.button(e)));
      });
   }
}
