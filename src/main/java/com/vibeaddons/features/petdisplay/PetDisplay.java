package com.vibeaddons.features.petdisplay;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.HudStyle;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Pet Display: your active SkyBlock pet ("[Lvl 200] Golden Dragon" in its rarity colour) as a movable HUD.
 * Reads the tab list Pet widget, pet chat messages (summon, despawn, Autopet, level up) and the Pets menu.
 */
public final class PetDisplay extends Feature {
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_TRAILING_SYMBOLS = java.util.regex.Pattern.compile("[^A-Za-z0-9')\\]]+$");
   public static final PetDisplay INSTANCE = new PetDisplay();

   private static final Pattern LVL = Pattern.compile("^\\s*\\[Lvl (\\d+)]\\s+(?:\\[[^]]*]\\s+)?(.+?)\\s*$");
   private static final Pattern SUMMON = Pattern.compile("You summoned your (?:\\[Lvl (\\d+)]\\s+)?(.+?)!");
   private static final Pattern DESPAWN = Pattern.compile("You despawned your (.+?)!");
   private static final Pattern AUTOPET = Pattern.compile("Autopet equipped your \\[Lvl (\\d+)] (.+?)!");
   private static final Pattern LEVEL_UP = Pattern.compile("^Your (.+?) leveled up to level (\\d+)!$");
   private static final String SAMPLE = "§6Golden Dragon";
   /** After chat names a new pet, the tab list keeps showing the old one for a few seconds: ignore it meanwhile. */
   private static final long TAB_HOLD_MS = 6000L;
   private static final java.util.Comparator<PlayerInfo> TAB_ORDER = java.util.Comparator
      .comparingInt((PlayerInfo info) -> info.getGameMode() == net.minecraft.world.level.GameType.SPECTATOR ? 1 : 0)
      .thenComparing(info -> info.getTeam() == null ? "" : info.getTeam().getName())
      .thenComparing(info -> info.getProfile().name(), String.CASE_INSENSITIVE_ORDER);
   private static long chatChangeAt;

   private int tick;

   private PetDisplay() {
      super("petdisplay", "Pet Display", "Shows your active pet and its level in a HUD", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "❖";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new PetDisplayScreen(parent);
   }

   static PetDisplayConfig c() {
      return PetDisplayConfig.get();
   }

   @Override
   public void init() {
      PetDisplayConfig.get();
      HudPos def = new HudPos();
      def.copy(new PetDisplayConfig().pos);
      HudLayout.register(new PosElement(
         "Pet Display", () -> c().pos, def,
         () -> width(label(true)), () -> HudStyle.lineBoxH(),
         g -> draw(g, label(true)),
         () -> c().save(),
         this::isEnabled
      ));
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("pet_display"), (g, delta) -> {
         if (!this.isEnabled()) {
            return;
         }
         Minecraft mc = Minecraft.getInstance();
         PetDisplayConfig c = c();
         if (mc.gui.screen() instanceof HudEditorScreen || c.onlyInSkyblock && !Skyblock.inSkyblock()) {
            return;
         }
         String text = label(false);
         if (text == null) {
            return;
         }
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c.pos.x(w), c.pos.y(h));
         g.pose().scale(c.pos.scale, c.pos.scale);
         draw(g, text);
         g.pose().popMatrix();
      });
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) {
            onChat(message);
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.player == null || ++this.tick % 10 != 0) {
            return;
         }
         if (mc.gui.screen() instanceof AbstractContainerScreen<?> s && Skyblock.strip(s.getTitle().getString()).startsWith("Pets")) {
            scanMenu(s);
         } else if (Skyblock.inSkyblock() && System.currentTimeMillis() - chatChangeAt > TAB_HOLD_MS) {
            scanTab(mc);
         }
      });
   }

   /** Text shown, or null when there is nothing to show. */
   private static String label(boolean preview) {
      PetDisplayConfig c = c();
      if (c.petName.isEmpty()) {
         if (preview) {
            return (c.showLevel ? "§7[Lvl 200] " : "") + SAMPLE;
         }
         return c.hideWhenNone ? null : "§7No pet";
      }
      return (c.showLevel && c.petLevel > 0 ? "§7[Lvl " + c.petLevel + "] " : "") + c.petName;
   }

   private static int width(String text) {
      return Fonts.width(Minecraft.getInstance().font, text) + HudStyle.padX() * 2;
   }

   private static void draw(GuiGraphicsExtractor g, String text) {
      PetDisplayConfig c = c();
      int w = width(text);
      int h = HudStyle.lineBoxH();
      HudStyle.box(g, w, h, c.background, c.outline, c.transparent);
      HudStyle.centered(g, Minecraft.getInstance().font, text, w, h, 0xFFFFFFFF);
   }

   private static void set(String name, int level) {
      PetDisplayConfig c = c();
      if (!name.equals(c.petName) || level != c.petLevel) {
         c.petName = name;
         c.petLevel = level;
         c.save();
      }
   }

   /** "§6Golden Dragon" from a formatted line: the last colour code before the name, then the name. */
   private static String colored(String formatted, String name) {
      int at = formatted.indexOf(name.isEmpty() ? " " : name.substring(0, Math.min(3, name.length())));
      String color = "§f";
      for (int i = (at < 0 ? formatted.length() : at) - 2; i >= 0; i--) {
         if (formatted.charAt(i) == '§' && "0123456789abcdef".indexOf(Character.toLowerCase(formatted.charAt(i + 1))) >= 0) {
            color = formatted.substring(i, i + 2);
            break;
         }
      }
      return color + name;
   }

   /** Pet name without trailing skin/held-item symbols such as " ✦". */
   private static String cleanName(String name) {
      return RX_TRAILING_SYMBOLS.matcher(name).replaceAll("").trim();
   }

   private static void onChat(Component message) {
      String plain = Skyblock.strip(message.getString()).trim();
      Matcher m;
      if ((m = AUTOPET.matcher(plain)).find()) {
         chatChangeAt = System.currentTimeMillis();
         set(colored(ItemData.formatted(message), cleanName(m.group(2))), Integer.parseInt(m.group(1)));
      } else if ((m = SUMMON.matcher(plain)).find()) {
         chatChangeAt = System.currentTimeMillis();
         String name = cleanName(m.group(2));
         PetDisplayConfig c = c();
         // Level from the message if it has one, else keep the known level if it's the same pet.
         int level = m.group(1) != null ? Integer.parseInt(m.group(1)) : Skyblock.strip(c.petName).equals(name) ? c.petLevel : -1;
         set(colored(ItemData.formatted(message), name), level);
      } else if ((m = DESPAWN.matcher(plain)).find()) {
         chatChangeAt = System.currentTimeMillis();
         set("", -1);
      } else if ((m = LEVEL_UP.matcher(plain)).matches()) {
         PetDisplayConfig c = c();
         if (Skyblock.strip(c.petName).equals(m.group(1))) {
            set(c.petName, Integer.parseInt(m.group(2)));
         }
      }
   }

   /** Tab list Pet widget line: " [Lvl 200] Golden Dragon". */
   private static void scanTab(Minecraft mc) {
      if (mc.getConnection() == null) {
         return;
      }
      // In tab order (the player map is unordered), and only the line under the "Pet:" header.
      java.util.List<PlayerInfo> infos = new java.util.ArrayList<>(mc.getConnection().getListedOnlinePlayers());
      infos.sort(TAB_ORDER);
      boolean underPet = false;
      for (PlayerInfo p : infos) {
         Component name = p.getTabListDisplayName();
         if (name == null) {
            continue;
         }
         String plain = Skyblock.strip(name.getString());
         if (plain.trim().equals("Pet:")) {
            underPet = true;
            continue;
         }
         if (!underPet) {
            continue;
         }
         if (plain.trim().isEmpty() || !plain.startsWith(" ")) {
            // End of the Pet widget without a pet line: no pet summoned.
            if (plain.contains("No pet")) {
               set("", -1);
            }
            return;
         }
         Matcher m = LVL.matcher(plain);
         if (m.matches()) {
            set(colored(ItemData.formatted(name), cleanName(m.group(2))), Integer.parseInt(m.group(1)));
            return;
         }
         if (plain.contains("No pet")) {
            set("", -1);
            return;
         }
      }
   }

   /** Pets menu: the active pet is the one whose lore says "Click to despawn!". */
   private static void scanMenu(AbstractContainerScreen<?> s) {
      for (Slot slot : s.getMenu().slots) {
         ItemStack stack = slot.getItem();
         if (stack.isEmpty()) {
            continue;
         }
         boolean active = false;
         for (String line : ItemData.lore(stack)) {
            if (Skyblock.strip(line).contains("Click to despawn")) {
               active = true;
               break;
            }
         }
         if (active) {
            Component hover = stack.getHoverName();
            Matcher m = LVL.matcher(Skyblock.strip(hover.getString()));
            if (m.matches()) {
               set(colored(ItemData.formatted(hover), m.group(2)), Integer.parseInt(m.group(1)));
            }
            return;
         }
      }
   }
}
