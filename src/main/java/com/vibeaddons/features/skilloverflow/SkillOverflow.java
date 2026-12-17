package com.vibeaddons.features.skilloverflow;

import com.vibeaddons.core.Api;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.Http;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.profileviewer.PvLevels;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

/**
 * Skill Overflow: in SkyBlock's "Your Skills" menu, maxed skills get their overflow level and overflow XP added to the
 * tooltip (every level past the cap costs the same XP as the last real level). XP comes from your own profile through
 * the Vibe Addons server, refreshed at most every 5 minutes.
 */
public final class SkillOverflow extends Feature {
   public static final SkillOverflow INSTANCE = new SkillOverflow();
   private static final String[] SKILLS = {"farming", "mining", "combat", "foraging", "fishing", "enchanting", "alchemy", "taming",
      "carpentry", "runecrafting", "social", "hunting"};
   private JsonObject member;
   private long fetched;
   private boolean loading;

   private SkillOverflow() {
      super("skilloverflow", "Skill Overflow", "Shows overflow levels and XP past the skill cap in the SkyBlock Your Skills menu", Category.MISC, true);
   }

   @Override
   public String icon() {
      return "⇮";
   }

   @Override
   public void init() {
      ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> {
         try {
            if (this.isEnabled() && Skyblock.inSkyblock() && Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> s
               && Skyblock.strip(s.getTitle().getString()).contains("Skills")) {
               this.add(Skyblock.strip(stack.getHoverName().getString()).trim(), lines);
            }
         } catch (Throwable ignored) {
         }
      });
   }

   private void add(String name, java.util.List<Component> lines) {
      String skill = null;
      for (String s : SKILLS) {
         if (name.toLowerCase(Locale.ROOT).startsWith(s + " ") || name.equalsIgnoreCase(s)) {
            skill = s;
         }
      }
      if (skill == null) {
         return;
      }
      this.refresh();
      if (this.member == null) {
         lines.add(Component.literal("§8Overflow: loading..."));
         return;
      }
      double xp = num(this.member, "player_data.experience.SKILL_" + skill.toUpperCase(Locale.ROOT));
      int cap = PvLevels.skillCap(skill);
      long[] table = PvLevels.skillTable(skill);
      double lvl = PvLevels.overflowLevel(xp, table, cap);
      if (lvl < cap) {
         return;
      }
      double over = PvLevels.overflowXp(xp, table, cap);
      double perLevel = table[Math.min(cap, table.length) - 1];
      double into = over % perLevel;
      lines.add(Component.literal(""));
      lines.add(Component.literal("§d§lOverflow"));
      lines.add(Component.literal("§7Overflow Level: §d" + String.format(Locale.ROOT, "%.2f", lvl) + " §8(+" + ((int) lvl - cap) + ")"));
      lines.add(Component.literal("§7Overflow XP: §d" + String.format(Locale.ROOT, "%,.0f", over)));
      lines.add(Component.literal("§7Next overflow level: §f" + String.format(Locale.ROOT, "%,.0f", into) + "§8/§f" + String.format(Locale.ROOT, "%,.0f", perLevel)));
   }

   private static double num(JsonObject o, String path) {
      JsonElement e = o;
      for (String k : path.split("\\.")) {
         if (e == null || !e.isJsonObject()) {
            return 0;
         }
         e = e.getAsJsonObject().get(k);
      }
      try {
         return e != null && e.isJsonPrimitive() ? e.getAsDouble() : 0;
      } catch (Exception ex) {
         return 0;
      }
   }

   private void refresh() {
      if (this.loading || System.currentTimeMillis() - this.fetched < 300_000L) {
         return;
      }
      this.loading = true;
      String name = Minecraft.getInstance().getUser().getName();
      HttpRequest req = HttpRequest.newBuilder(Api.uri("/v1/pv?name=" + URLEncoder.encode(name, StandardCharsets.UTF_8))).timeout(Duration.ofSeconds(20)).GET().build();
      Http.CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         try {
            JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
            for (JsonElement p : o.getAsJsonArray("profiles")) {
               JsonObject po = p.getAsJsonObject();
               if (po.get("selected").getAsBoolean() && po.get("member").isJsonObject()) {
                  this.member = po.getAsJsonObject("member");
               }
            }
         } catch (Exception ignored) {
         }
         this.fetched = System.currentTimeMillis();
         this.loading = false;
      });
   }
}
