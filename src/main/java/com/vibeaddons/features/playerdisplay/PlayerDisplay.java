package com.vibeaddons.features.playerdisplay;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.util.Skyblock;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Player Display: hides vanilla bars and Hypixel's action bar stats, and shows them as movable text HUDs instead.
 * Ported from Odin 0.4.2 by odtheking (https://github.com/odtheking/Odin), BSD-3-Clause; see LICENSE-BSD-3-Clause.txt.
 */
public final class PlayerDisplay extends Feature {
   public static final PlayerDisplay INSTANCE = new PlayerDisplay();

   public enum Overlay { ARMOR, HEARTS, FOOD, XP }

   private static final Pattern HEALTH = Pattern.compile("[\\d|,]+/[\\d|,]+\\uE010");
   private static final Pattern MANA = Pattern.compile("[\\d|,]+/[\\d|,]+\\uE003( Mana)?");
   private static final Pattern OVERFLOW = Pattern.compile("§?[\\d|,]+\\uE017");
   private static final Pattern DEFENSE = Pattern.compile("[\\d|,]+(§.)?\\uE008( Defense)?");
   private static final Pattern VITALITY = Pattern.compile("[\\d.,]+/[\\d.,]+(§.)?\\uE028");

   private PlayerDisplay() {
      super("playerdisplay", "Player Display", "Hide vanilla bars and action bar stats, and show health, mana and defense as movable HUDs", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "❤";
   }

   @Override
   public int iconColor() {
      return 0xFFFF6B6B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new PlayerDisplayScreen(parent);
   }

   static PlayerDisplayConfig c() {
      return PlayerDisplayConfig.get();
   }

   private static boolean on() {
      return INSTANCE.isEnabled() && Skyblock.inSkyblock();
   }

   /** Used by the HUD mixin. */
   public static boolean cancel(Overlay type) {
      if (!on()) {
         return false;
      }
      PlayerDisplayConfig c = c();
      return switch (type) {
         case ARMOR -> c.hideArmor;
         case HEARTS -> c.hideHearts;
         case FOOD -> c.hideFood;
         case XP -> c.hideXp;
      };
   }

   // ------------------------------------------------------------------ text

   private static String fmt(int n) {
      return String.format("%,d", n);
   }

   private static String text(int current, int max, String icon) {
      return fmt(current) + "/" + fmt(max) + (c().showIcons ? icon : "");
   }

   private static String text(int current, String icon, boolean hideZero) {
      return hideZero && current == 0 ? "" : fmt(current) + (c().showIcons ? icon : "");
   }

   private record Stat(String name, Supplier<PlayerDisplayConfig.Hud> hud, Supplier<String> live, Supplier<String> example) {
   }

   /** Every supplier reads the live config/action bar, so the list is built once instead of every frame. */
   private static Stat[] stats;

   private static Stat[] stats() {
      if (stats == null) {
         stats = buildStats();
      }
      return stats;
   }

   private static Stat[] buildStats() {
      return new Stat[]{
         new Stat("Health", () -> c().health,
            () -> ActionBar.health != 0 && ActionBar.maxHealth != 0 ? text(ActionBar.health, ActionBar.maxHealth, "❤") : "",
            () -> text(3000, 4000, "❤")),
         new Stat("Mana", () -> c().mana,
            () -> {
               if (ActionBar.maxMana == 0 || ActionBar.mana == 0 && c().separateOverflow) {
                  return "";
               }
               String t = text(ActionBar.mana, ActionBar.maxMana, "✎");
               if (!c().separateOverflow && c().overflow.show) {
                  t = t + " " + text(ActionBar.overflowMana, "ʬ", c().hideZeroOverflow);
               }
               return t;
            },
            () -> text(2000, 20000, "✎")),
         new Stat("Overflow Mana", () -> c().overflow,
            () -> c().separateOverflow ? text(ActionBar.overflowMana, "ʬ", c().hideZeroOverflow) : "",
            () -> text(333, "ʬ", false)),
         new Stat("Defense", () -> c().defense,
            () -> ActionBar.defense != 0 ? text(ActionBar.defense, "❈", true) : "",
            () -> text(1000, "❈", true)),
         new Stat("Vitality", () -> c().vitality,
            () -> ActionBar.vitalityShown && ActionBar.maxVitality != 0 ? text(ActionBar.vitality, ActionBar.maxVitality, "♨") : "",
            () -> text(100, 100, "♨")),
         new Stat("Effective Health", () -> c().ehp,
            () -> ActionBar.effectiveHealth != 0 ? text(ActionBar.effectiveHealth, "", true) : "",
            () -> text(1000000, "", true)),
         new Stat("Speed", () -> c().speed,
            () -> ActionBar.speed != 0 ? text(ActionBar.speed, "✦", true) : "",
            () -> text(100, "✦", true))
      };
   }

   private static void draw(GuiGraphicsExtractor g, HudPos pos, int w, int h, String s, int color) {
      if (s.isEmpty()) {
         return;
      }
      g.pose().pushMatrix();
      g.pose().translate(pos.x(w), pos.y(h));
      g.pose().scale(pos.scale, pos.scale);
      com.vibeaddons.core.ui.Fonts.text(g, Minecraft.getInstance().font, s, 0, 0, Colors.argb(color), true);
      g.pose().popMatrix();
   }

   @Override
   public void init() {
      PlayerDisplayConfig.get();
      ClientTickEvents.END_CLIENT_TICK.register(mc -> ActionBar.tick());
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (overlay) {
            ActionBar.parse(message.getString());
         }
      });
      ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
         if (!overlay) {
            return message;
         }
         String s = message.getString();
         if (!on()) {
            return message;
         }
         PlayerDisplayConfig c = c();
         String out = s;
         if (c.hideHealth) out = HEALTH.matcher(out).replaceAll("");
         if (c.hideMana) out = MANA.matcher(out).replaceAll("");
         if (c.hideOverflow) out = OVERFLOW.matcher(out).replaceAll("");
         if (c.hideDefense) out = DEFENSE.matcher(out).replaceAll("");
         if (c.hideVitality) out = VITALITY.matcher(out).replaceAll("");
         return out.equals(s) ? message : Component.literal(out.trim());
      });
      for (Stat st : stats()) {
         PlayerDisplayConfig.Hud defaults = defaultsFor(st.name());
         HudPos defPos = new HudPos();
         defPos.copy(defaults.pos);
         HudLayout.register(new PosElement(
            st.name(), () -> st.hud().get().pos, defPos,
            () -> com.vibeaddons.core.ui.Fonts.width(Minecraft.getInstance().font, st.example().get()), () -> 9,
            g -> com.vibeaddons.core.ui.Fonts.text(g, Minecraft.getInstance().font, st.example().get(), 0, 0, Colors.argb(st.hud().get().color), true),
            () -> c().save(),
            () -> INSTANCE.isEnabled() && st.hud().get().show
         ));
      }
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("player_display"), (g, delta) -> {
         if (!on()) {
            return;
         }
         Minecraft mc = Minecraft.getInstance();
         if (mc.player == null) {
            return;
         }
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         for (Stat st : stats()) {
            PlayerDisplayConfig.Hud hud = st.hud().get();
            if (hud.show) {
               draw(g, hud.pos, w, h, st.live().get(), hud.color);
            }
         }
      });
   }

   private static PlayerDisplayConfig.Hud defaultsFor(String name) {
      PlayerDisplayConfig d = new PlayerDisplayConfig();
      return switch (name) {
         case "Health" -> d.health;
         case "Mana" -> d.mana;
         case "Overflow Mana" -> d.overflow;
         case "Defense" -> d.defense;
         case "Vitality" -> d.vitality;
         case "Effective Health" -> d.ehp;
         default -> d.speed;
      };
   }
}
