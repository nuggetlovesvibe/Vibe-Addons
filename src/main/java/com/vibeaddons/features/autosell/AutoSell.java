/*
 * Ported from quoi! (AutoSell module, quoi by jcnlk, https://github.com/jcnlk/quoi), GPL-3.0; see LICENSE-GPL-3.0.txt.
 */
package com.vibeaddons.features.autosell;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.ui.HudMessage;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Keys;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Auto Sell: shift-clicks listed items from your inventory into NPC shop, trades and Booster Cookie menus. */
public final class AutoSell extends Feature {
   public static final AutoSell INSTANCE = new AutoSell();
   public static KeyMapping toggleKey;

   private static final Pattern UPGRADES = Pattern.compile("[✪➊➋➌➍➎⚚◆]");
   private static final Pattern STACK_SIZE = Pattern.compile(
      "^(?:[1-9]|[1-5]\\d|6[0-4])(?:\\s*[xX×])?\\s+|\\s+(?:[xX×]\\s*(?:[1-9]|[1-5]\\d|6[0-4])|(?:[1-9]|[1-5]\\d|6[0-4])\\s*[xX×])$");
   private static final Pattern SPACES = Pattern.compile("\\s+");

   private int containerId = -1;
   private int wait;
   private final Set<Integer> sold = new HashSet<>();

   private AutoSell() {
      super("autosell", "Auto Sell", "Sells listed items in NPC shops, trades and the Booster Cookie menu. /autosell", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "$";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD84A;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new AutoSellScreen(parent);
   }

   private static AutoSellConfig c() {
      return AutoSellConfig.get();
   }

   @Override
   public void init() {
      AutoSellConfig.get();
      toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.vibeaddons.autosell", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), VibeAddons.KEY_CATEGORY));
      ContainerHooks.KEYS.add((screen, e) -> this.isEnabled() && Keys.matches(toggleKey, e.key(), false) && this.toggleHovered(screen));
      ContainerHooks.CLICKS.add((screen, e) -> this.isEnabled() && Keys.matches(toggleKey, e.button(), true) && this.toggleHovered(screen));
      ClientTickEvents.END_CLIENT_TICK.register(this::tick);

      ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> dispatcher.register(
         ClientCommands.literal("autosell")
            .executes(cc -> help())
            .then(ClientCommands.literal("add")
               .executes(cc -> set(heldName(), true))
               .then(ClientCommands.argument("item", StringArgumentType.greedyString())
                  .executes(cc -> set(arg(cc), true))))
            .then(ClientCommands.literal("remove")
               .executes(cc -> set(heldName(), false))
               .then(ClientCommands.argument("item", StringArgumentType.greedyString())
                  .suggests((cc, b) -> {
                     c().items.forEach(b::suggest);
                     return b.buildFuture();
                  })
                  .executes(cc -> set(arg(cc), false))))
            .then(ClientCommands.literal("clear").executes(cc -> {
               c().items.clear();
               c().save();
               Chat.mod("§7Auto Sell list cleared.");
               return 1;
            }))
            .then(ClientCommands.literal("list").executes(cc -> {
               List<String> items = entries();
               Chat.mod(items.isEmpty() ? "§7Auto Sell list is empty." : "§dAuto Sell list §7(" + items.size() + "): §f" + String.join("§7, §f", items));
               return 1;
            }))
      ));
   }

   private static int help() {
      Chat.mod("§d/autosell add|remove [item] §7(held item if no name), §d/autosell list§7, §d/autosell clear");
      return 1;
   }

   private static String arg(CommandContext<FabricClientCommandSource> cc) {
      return StringArgumentType.getString(cc, "item");
   }

   private static String heldName() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player == null ? null : name(mc.player.getMainHandItem());
   }

   private void tick(Minecraft mc) {
      if (!this.isEnabled() || mc.player == null || mc.gameMode == null
         || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)
         || !(screen.getMenu() instanceof ChestMenu menu) || menu.getRowCount() != 6) {
         this.containerId = -1;
         return;
      }
      if (menu.containerId != this.containerId) {
         this.containerId = menu.containerId;
         this.sold.clear();
         this.wait = c().startDelay;
      }
      if (this.wait > 0) {
         this.wait--;
         return;
      }
      List<String> entries = entries();
      if (entries.isEmpty() || !SELL_MENUS.contains(Skyblock.strip(screen.getTitle().getString()).trim()) || !isSellMenu(menu)) {
         return;
      }
      // Player inventory follows the 54 chest slots: main inventory first, then the hotbar (same order as quoi!).
      for (int i = 54; i < menu.slots.size(); i++) {
         Slot slot = menu.slots.get(i);
         if (this.sold.contains(i) || !shouldSell(slot.getItem(), entries)) {
            continue;
         }
         this.sold.add(i);
         mc.gameMode.handleContainerInput(menu.containerId, i, 0, ContainerInput.QUICK_MOVE, mc.player);
         this.wait = c().clickDelay - 1;
         return;
      }
   }

   private static boolean isSellMenu(ChestMenu menu) {
      ItemStack s = menu.slots.get(49).getItem();
      if (s.isEmpty()) {
         return false;
      }
      if (s.is(Items.HOPPER) && Skyblock.strip(s.getHoverName().getString()).trim().equals("Sell Item")) {
         return true;
      }
      List<String> lore = ItemData.lore(s);
      if (lore.isEmpty()) {
         return false;
      }
      return Skyblock.strip(lore.get(0)).trim().equals("Click items in your inventory to sell")
         || Skyblock.strip(lore.get(lore.size() - 1)).trim().equals("Click to buyback!");
   }

   private static boolean shouldSell(ItemStack stack, List<String> entries) {
      String name = name(stack);
      if (name == null || name.contains("skeleton master chestplate")) {
         return false;
      }
      for (String e : entries) {
         if (name.contains(e)) {
            return true;
         }
      }
      return false;
   }

   private static List<String> entries() {
      List<String> out = new ArrayList<>();
      for (String s : c().items) {
         String n = normalize(s, null);
         if (!n.isEmpty() && !out.contains(n)) {
            out.add(n);
         }
      }
      return out;
   }

   /** The item's name, lowercased, without colours, stars, stack size, apostrophes or its reforge. */
   static String name(ItemStack stack) {
      if (stack == null || stack.isEmpty()) {
         return null;
      }
      String n = normalize(stack.getHoverName().getString(), ItemData.tag(stack).getStringOr("modifier", ""));
      return n.isEmpty() ? null : n;
   }

   static String normalize(String s, String reforge) {
      String n = Skyblock.strip(s);
      n = UPGRADES.matcher(n).replaceAll("").trim();
      n = STACK_SIZE.matcher(n).replaceAll("").trim();
      n = SPACES.matcher(n.replace("'", "").toLowerCase(Locale.ROOT)).replaceAll(" ");
      if (reforge != null && !reforge.isBlank()) {
         String prefix = reforge.replace('_', ' ').toLowerCase(Locale.ROOT).trim() + " ";
         if (n.startsWith(prefix)) {
            n = n.substring(prefix.length());
         }
      }
      return n;
   }

   /** Adds or removes an entry. Returns 1 if the list changed. */
   static int set(String value, boolean add) {
      String name = value == null ? "" : normalize(value, null);
      if (name.isEmpty()) {
         Chat.mod("§cHold an item or write an item name.");
         return 0;
      }
      List<String> items = c().items;
      boolean changed;
      if (add) {
         changed = !entries().contains(name) && items.add(name);
      } else {
         changed = items.removeIf(s -> normalize(s, null).equals(name));
      }
      if (!changed) {
         Chat.mod("§7\"" + name + "\" " + (add ? "is already" : "isn't") + " in the Auto Sell list.");
         return 0;
      }
      c().save();
      String msg = add ? "§aAdded §f\"" + name + "\" §ato Auto Sell" : "§cRemoved §f\"" + name + "\" §cfrom Auto Sell";
      if (c().notify) {
         HudMessage.show(msg, 1500L);
      }
      Chat.mod(msg);
      return 1;
   }

   private boolean toggleHovered(AbstractContainerScreen<?> screen) {
      Slot s = ContainerHooks.hovered(screen);
      String name = s == null ? null : name(s.getItem());
      if (name == null) {
         return false;
      }
      set(name, !entries().contains(name));
      return true;
   }

   // NPC shop and trade menus, from the Hypixel SkyBlock wiki's Shop UI template (list from quoi!).
   private static final Set<String> SELL_MENUS = Set.of(
      "Abiphone Flip", "Abiphone Flip+", "Abiphone X", "Abiphone XI", "Abiphone XII", "Abiphone XIII", "Abiphone XIV",
      "Adventurer", "Agatha's Shop", "Agnes", "Alan", "Albert", "Alchemist", "Alpha Ophelia", "Amaury", "Amelia",
      "An", "Ant", "Armorsmith", "Baker", "Barbarian Shop", "Bartender", "Bea", "Bingo Shop", "Booster Cookie",
      "Booster Upgrades", "Brynmor's Shop", "Bubu", "Bulvar", "Celeste Set", "Chocolate Shop", "Combat Merchant",
      "Drakuu", "Duncan", "Einary's Emporium", "Ezekiel", "Fear Mongerer", "Fish Merchant", "Fishing Merchant",
      "Forge Arrows", "Gold Forger", "Green Thumb", "Gregory", "Grog", "Hilda", "Husbandry Merchant", "Iron Armor",
      "Iron Forger", "Joyful Viking", "Junker Joel", "Kiara", "Legacy Trades", "Librarian", "Liz's Stock Redemption",
      "Lukas the Aquarist", "Lumber Merchant", "Lumina", "Lys", "Mad Redstone Engineer", "Mage Shop", "Malmar",
      "Marthos", "Master Tactician", "Mercenary Armor", "Mine Merchant", "Mining Merchant", "Mino", "Moby", "Nemo",
      "Odawa", "Old Shaman Nyko", "Ophelia", "Oringo - Traveling Zookeeper", "Pat", "Pesthunter's Wares",
      "Plumber Joe", "Rift Bartender", "Rocks & Bricks", "Rosetta's Armor", "Sanger's Shop", "Sherry", "Shifty",
      "SkyMart Barn Skins", "SkyMart Farming Essentials", "SkyMart Farming Tools", "SkyMart Greenhouse Skins",
      "SkyMart Pests", "Smithmonger", "Sorcerer Okron", "Squire Armor", "Starlight Set", "Talbot", "Terry",
      "Tomioka", "Tony's Shop", "Trades", "Trinity", "Ulyn", "Unhinged Kloon", "Vargul", "Variety", "Weaponsmith",
      "Winona", "Woodworking", "Wool Weaver (Cool)", "Wool Weaver (Vibrant)", "Zog"
   );
}
