package com.vibeaddons.features.raredrops;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.features.itemlist.ItemRepo;
import com.vibeaddons.features.itemvalue.ItemValue;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Rare Drop Animation: a rare drop spins up on screen like a totem of undying, with its name and price. */
public final class RareDrops extends Feature {
   public static final RareDrops INSTANCE = new RareDrops();
   private static final String ID = "raredropanimation";
   private static final String[] FROM = {"Every rare drop", "Very rare and up", "Crazy rare and up", "Insane and up"};
   private static final Pattern CODES = Pattern.compile("§.");
   /** "RARE DROP! Beating Heart (+120% ✯ Magic Find!)", "VERY RARE DROP!  (3x Revenant Viscera) (+80% ✯ Magic Find)", "PET DROP! Ammonite (...)". */
   private static final Pattern DROP = Pattern.compile(
      "^(?:✪ )?(VERY RARE|CRAZY RARE|RARE|INSANE|PET|PRAY TO RNGESUS|PRAY RNGESUS|RNGESUS INCARNATE) DROP!\\s+(?:You dug out an? )?(.+?)(?:\\s+\\([+\\d][^()]*Magic Find[^()]*\\))?!?$");
   private static final Pattern AMOUNT = Pattern.compile("^(\\d+)x |\\s+x(\\d+)$");
   private static Map<String, ItemRepo.Entry> byName;
   private static int byNameSize = -1;
   private static long lastAt;

   /** A drop read from chat. */
   record Drop(int tier, int amount, String name) {
   }

   private RareDrops() {
      super(ID, "Rare Drop Animation", "Rare drops spin up on your screen like a totem, with the item's name and price", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "✹";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD166;
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (enabled) {
         ItemRepo.load(false);
      }
   }

   static Drop parse(String line) {
      Matcher m = DROP.matcher(CODES.matcher(line).replaceAll("").strip());
      if (!m.matches()) {
         return null;
      }
      int tier = switch (m.group(1)) {
         case "RARE", "PET" -> 0;
         case "VERY RARE" -> 1;
         case "CRAZY RARE" -> 2;
         default -> 3;
      };
      String name = m.group(2).strip();
      if (name.startsWith("(") && name.endsWith(")")) {
         name = name.substring(1, name.length() - 1).strip();
      }
      int amount = 1;
      Matcher a = AMOUNT.matcher(name);
      if (a.find()) {
         try {
            amount = Integer.parseInt(a.group(1) != null ? a.group(1) : a.group(2));
         } catch (NumberFormatException ignored) {
         }
         name = a.replaceFirst("").strip();
      }
      return name.isEmpty() ? null : new Drop(tier, amount, name);
   }

   @Override
   public void init() {
      if (this.isEnabled()) {
         ItemRepo.load(false);
      }
      ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) {
            return;
         }
         String text = message.getString();
         // Most lines stop here, before any pattern runs.
         if (!text.contains("DROP!")) {
            return;
         }
         Drop d = parse(text);
         if (d != null && d.tier() >= Opts.i(ID, "from", 0)) {
            show(d);
         }
      });
   }

   private static double price(Drop d) {
      String id = ItemValue.idByName(d.name());
      double p = id == null ? 0.0 : ItemValue.unitPrice(id, true);
      return Double.isFinite(p) && p > 0.0 ? p * d.amount() : 0.0;
   }

   private static ItemStack icon(Drop d) {
      int size = ItemRepo.all().size();
      if (byName == null || byNameSize != size) {
         Map<String, ItemRepo.Entry> m = new HashMap<>();
         for (ItemRepo.Entry e : ItemRepo.all()) {
            m.putIfAbsent(e.plainName.toLowerCase(Locale.ROOT), e);
         }
         byName = m;
         byNameSize = size;
      }
      String name = d.name().toLowerCase(Locale.ROOT);
      ItemRepo.Entry e = byName.get(name);
      if (e == null) {
         // Runes and pets carry a symbol or level the item list doesn't.
         e = byName.get(name.replaceAll("[^a-z0-9' -]", "").strip());
      }
      if (e == null) {
         String id = ItemValue.idByName(d.name());
         e = id == null ? null : ItemRepo.get(id);
      }
      ItemStack s = e == null ? ItemStack.EMPTY : e.stack();
      return s == null || s.isEmpty() ? new ItemStack(Items.NETHER_STAR) : s.copy();
   }

   static void show(Drop d) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) {
         return;
      }
      double price = price(d);
      double min = Opts.n(ID, "min", 0.0) * 1000.0;
      // An unknown price still shows: new items have none yet and they're the ones you want to see.
      if (min > 0.0 && price > 0.0 && price < min) {
         return;
      }
      long now = System.currentTimeMillis();
      if (now - lastAt < 300L) {
         return;
      }
      lastAt = now;
      //#if MC >= 26.3
      //$$ mc.player.displayItemActivation(icon(d));
      //#else
      mc.gameRenderer.displayItemActivation(icon(d));
      //#endif
      if (Opts.b(ID, "sound", true)) {
         mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.TOTEM_USE, 1.0F, 0.6F));
      }
      if (Opts.b(ID, "title", true)) {
         String color = new String[]{"§b", "§9", "§d", "§6"}[d.tier()];
         mc.gui.hud.setSubtitle(Component.literal(price > 0.0 && Opts.b(ID, "price", true) ? "§6" + ItemValue.shortNum(price) + " coins" : ""));
         mc.gui.hud.setTitle(Component.literal(color + (d.amount() > 1 ? d.amount() + "x " : "") + d.name()));
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .dropdown("from", "Show for", FROM, 0)
         .slider("min", "Only drops worth", 0.0, 10000.0, 50.0, 0.0, v -> v < 1.0 ? "Any price" : ItemValue.shortNum(v * 1000.0) + "+")
         .toggle("title", "Show the item's name", true)
         .toggle("price", "Show its price", true)
         .toggle("sound", "Totem sound", true));
   }
}
