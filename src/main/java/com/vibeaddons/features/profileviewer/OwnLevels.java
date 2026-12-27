package com.vibeaddons.features.profileviewer;

import com.vibeaddons.features.partyfinder.HypixelStats;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;

/** Your own slayer and Heart of the Mountain levels, looked up now and then. Needs a Hypixel API key (/vibe hypixelkey). */
public final class OwnLevels {
   private static final long AGAIN_MS = 5 * 60_000L;
   private static final Map<String, Map<String, Integer>> BY_PROFILE = new HashMap<>();
   private static String account = "";
   private static long askedAt;

   private OwnLevels() {
   }

   /** Levels on this SkyBlock profile ("Mango"), keyed as items print them ("Zombie Slayer"); empty until they're known. */
   public static Map<String, Integer> get(String profile) {
      String name = Minecraft.getInstance().getUser().getName();
      long now = System.currentTimeMillis();
      if (!name.equals(account)) {
         account = name;
         askedAt = 0;
         BY_PROFILE.clear();
      }
      if (now - askedAt > AGAIN_MS && HypixelStats.hasKey()) {
         askedAt = now;
         load(name);
      }
      return BY_PROFILE.getOrDefault(profile, Map.of());
   }

   private static void load(String name) {
      HypixelStats.profiles(name, (root, realName, uuid, error) -> {
         if (root == null) {
            return;
         }
         Map<String, Map<String, Integer>> found = new HashMap<>();
         PvData.parse(root, realName, uuid).profiles().forEach(p -> found.put(p.cute, levels(p)));
         Minecraft.getInstance().execute(() -> {
            if (name.equals(account)) {
               BY_PROFILE.clear();
               BY_PROFILE.putAll(found);
            }
         });
      });
   }

   static Map<String, Integer> levels(PvProfile p) {
      Map<String, Integer> out = new HashMap<>();
      if (!p.obj("slayer.slayer_bosses").isEmpty()) {
         for (String boss : new String[]{"zombie", "spider", "wolf", "enderman", "blaze", "vampire"}) {
            out.put(Character.toUpperCase(boss.charAt(0)) + boss.substring(1) + " Slayer", PvLevels.slayerLevel(boss, p.num("slayer.slayer_bosses." + boss + ".xp")));
         }
      }
      double mining = Math.max(p.num("skill_tree.experience.mining"), p.num("mining_core.experience"));
      if (mining > 0) {
         out.put("Heart of the Mountain", (int) PvLevels.level(mining, PvLevels.HOTM, PvLevels.HOTM.length, 0));
      }
      return out;
   }
}
