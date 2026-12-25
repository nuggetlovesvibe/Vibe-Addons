package com.vibeaddons.features.itemlist;

import com.vibeaddons.core.ui.HudMessage;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemvalue.ItemValue;
import com.vibeaddons.features.itemvalue.SearchSuggestions;
import net.minecraft.client.Minecraft;

/** Opens an item where it is sold: the Bazaar if it's a Bazaar product, else an Auction House search. */
final class Market {
   private Market() {
   }

   /** Mobs, NPCs and coins aren't sold anywhere. */
   static boolean sold(ItemRepo.Entry e) {
      return e != null && e.kind != ItemRepo.Kind.MOB && e.kind != ItemRepo.Kind.NPC && !e.id.equals("SKYBLOCK_COIN");
   }

   static String label(ItemRepo.Entry e) {
      return !ItemValue.bazaarLoaded() ? "Open Bazaar / AH" : ItemValue.onBazaar(e.id) ? "Open on Bazaar" : "Search Auction House";
   }

   static void open(ItemRepo.Entry e) {
      Minecraft mc = Minecraft.getInstance();
      if (!sold(e) || mc.player == null) {
         HudMessage.show("§7That isn't sold on the Bazaar or Auction House");
         return;
      }
      if (!ItemValue.bazaarLoaded()) {
         HudMessage.show("§7Bazaar items are still loading, try again in a moment");
         return;
      }
      String command = (ItemValue.onBazaar(e.id) ? "bz " : "ahs ") + searchName(e);
      if (mc.player.containerMenu != mc.player.inventoryMenu) {
         mc.player.closeContainer();
      }
      mc.gui.setScreen(null);
      Chat.command(command);
   }

   /** What to type in the search: a book's enchantment, a pet without its level, else the plain name. */
   static String searchName(ItemRepo.Entry e) {
      String name = e.name;
      if (e.kind == ItemRepo.Kind.ENCHANT) {
         String book = SearchSuggestions.bookName(e.lore);
         if (book != null) name = book;
      }
      return Skyblock.strip(name).replaceFirst("^\\s*\\[Lvl [^]]*]\\s*", "")
         .replaceAll("[^\\p{L}\\p{N}\\p{Punct} ]", "").trim(); // gemstones and runes start with a symbol the search doesn't know
   }
}
