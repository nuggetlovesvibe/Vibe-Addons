package com.vibeaddons.features.itemtools;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.util.Compat;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.enchantcolors.EnchantColors;
import com.vibeaddons.features.itemlist.ItemRepo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Missing Enchants: hover an item (holding Shift, by default) to see the enchants it lacks and the ones below max level. */
public final class MissingEnchants extends Feature {
   public static final MissingEnchants INSTANCE = new MissingEnchants();
   static final String ID = "missingenchants";
   private static volatile Rules rules;
   private static volatile boolean loading;
   private static ItemStack cachedFor = ItemStack.EMPTY;
   private static List<Component> cached = List.of();
   private static long cachedAt;

   private record Rules(Map<String, List<String>> types, List<Set<String>> pools) {
   }

   private MissingEnchants() {
      super(ID, "Missing Enchants", "Hold Shift over an item to see which enchants it lacks and which aren't max level", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "✪";
   }

   @Override
   public int iconColor() {
      return 0xFF9C6BFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("shift", "Only while holding Shift", true)
         .toggle("max", "Show enchants below max level", true)
         .toggle("ult", "Show ultimates when it has none", true)
         .toggle("empty", "Also on items without any enchant", false));
   }

   @Override
   public void init() {
      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         if (!this.isEnabled() || Opts.b(ID, "shift", true) && !Compat.keyDown(InputConstants.KEY_LSHIFT) && !Compat.keyDown(InputConstants.KEY_RSHIFT)
            || !Skyblock.inSkyblock()) {
            return;
         }
         try {
            // Tooltips are rebuilt every frame: keep the result for the hovered item for a moment.
            long now = System.currentTimeMillis();
            if (stack != cachedFor || now - cachedAt > 1000L) {
               cachedFor = stack;
               cachedAt = now;
               cached = build(stack);
            }
            lines.addAll(cached);
         } catch (Throwable ignored) {
         }
      });
   }

   private static Rules rules() {
      if (rules == null) {
         ItemRepo.load(false);
      }
      if (rules == null && !loading && ItemRepo.ready()) {
         loading = true;
         ItemStore.async(() -> {
            try {
               String json = ItemRepo.constant("enchants.json");
               if (json != null) {
                  rules = load(new Gson().fromJson(json, JsonObject.class));
               }
            } catch (Exception e) {
               org.slf4j.LoggerFactory.getLogger("vibeaddons").warn("Enchant data failed to load", e);
            } finally {
               loading = false;
            }
         });
      }
      return rules;
   }

   private static Rules load(JsonObject o) {
      Map<String, List<String>> types = new HashMap<>();
      for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("enchants").entrySet()) {
         List<String> l = new ArrayList<>();
         e.getValue().getAsJsonArray().forEach(x -> l.add(x.getAsString()));
         types.put(e.getKey(), l);
      }
      List<Set<String>> pools = new ArrayList<>();
      for (JsonElement p : o.getAsJsonArray("enchant_pools")) {
         Set<String> s = new HashSet<>();
         p.getAsJsonArray().forEach(x -> s.add(x.getAsString().toLowerCase(Locale.ROOT)));
         pools.add(s);
      }
      return new Rules(types, pools);
   }

   private static List<Component> build(ItemStack stack) {
      String id = ItemData.id(stack);
      Rules r = id.isEmpty() || id.equals("ENCHANTED_BOOK") || id.equals("PET") ? null : rules();
      if (r == null) {
         return List.of();
      }
      CompoundTag ench = ItemData.tag(stack).getCompoundOrEmpty("enchantments");
      if (ench.isEmpty() && !Opts.b(ID, "empty", false)) {
         return List.of();
      }
      List<String> lore = ItemData.lore(stack);
      String type = null;
      for (int i = lore.size() - 1; i >= 0 && type == null; i--) {
         // Recombobulated items have a glyph on both ends of the rarity line.
         type = EnchantRules.type(Skyblock.cleanName(lore.get(i)).replaceAll(" [a-z]$", ""), r.types.keySet());
      }
      if (type == null) {
         return List.of();
      }
      Map<String, Integer> levels = new HashMap<>();
      for (String k : ench.keySet()) {
         levels.put(k, ench.getIntOr(k, 1));
      }
      List<String> words = new ArrayList<>();
      for (List<String> g : EnchantRules.missing(r.types.get(type), r.pools, levels.keySet())) {
         if (g.get(0).startsWith("ultimate_")) {
            if (Opts.b(ID, "ult", true)) {
               words.add("§dan Ultimate");
            }
         } else {
            words.add("§c" + String.join(" / ", g.stream().map(EnchantColors::displayName).toList()));
         }
      }
      List<Component> out = new ArrayList<>();
      wrap(out, "§7Missing: ", words);
      if (Opts.b(ID, "max", true)) {
         List<String> up = new ArrayList<>();
         EnchantRules.upgradable(levels, EnchantColors.maxLevels()).forEach((k, v) -> up.add("§e" + EnchantColors.displayName(k) + " §7" + v[0] + "→" + v[1]));
         wrap(out, "§7Not max: ", up);
      }
      if (!out.isEmpty()) {
         out.add(0, Component.empty());
      }
      return List.copyOf(out);
   }

   /** Words joined with commas, about 45 characters a line. */
   private static void wrap(List<Component> out, String head, List<String> words) {
      StringBuilder b = new StringBuilder(head);
      int len = head.length();
      for (int i = 0; i < words.size(); i++) {
         String w = words.get(i) + (i < words.size() - 1 ? "§7, " : "");
         int n = Skyblock.strip(w).length();
         if (len + n > 48 && len > head.length()) {
            out.add(Component.literal(b.toString()));
            b = new StringBuilder("  ");
            len = 2;
         }
         b.append(w);
         len += n;
      }
      if (!words.isEmpty()) {
         out.add(Component.literal(b.toString()));
      }
   }
}
