// Alert ported from quoi! by jcnlk (https://github.com/jcnlk/quoi), GPL-3.0. Cooldown HUD is Vibe Addons' own.
package com.vibeaddons.features.abilityalert;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.HudStyle;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/**
 * Mining Ability Alert: a big title and a sound when your pickaxe ability is ready again, plus an optional
 * cooldown HUD. The cooldown starts when chat says you used the ability, its length comes from your pickaxe /
 * drill lore ("Cooldown: 120s"), and Hypixel's "on cooldown for Ns" message re-syncs it.
 */
public final class MiningAbilityAlert extends Feature {
   public static final MiningAbilityAlert INSTANCE = new MiningAbilityAlert();
   private static final Pattern USED = Pattern.compile("You used your (.+?) Pickaxe Ability!");
   private static final Pattern ON_COOLDOWN = Pattern.compile("on cooldown for (\\d+)s");
   private static final Pattern LORE_ABILITY = Pattern.compile("Ability: (.+?)(?:\\s{2,}|\\s+RIGHT CLICK|$)");
   private static final Pattern LORE_COOLDOWN = Pattern.compile("Cooldown: (\\d+)s");
   /** Tab widget line under "Pickaxe Ability:", e.g. "Mining Speed Boost: Available" or "Pickobulus: 1m 4s". */
   private static final Pattern TAB_ABILITY = Pattern.compile("^\\s*([A-Za-z' ]+?):\\s*(Available|READY|(?:\\d+\\s*[hms]\\s*)+)\\s*$", Pattern.CASE_INSENSITIVE);
   private static final Pattern TIME_PART = Pattern.compile("(\\d+)\\s*([hms])", Pattern.CASE_INSENSITIVE);
   private static final Pattern TAB_AREA = Pattern.compile("^\\s*Area:\\s*(.+)$");
   private static final List<String> ABILITIES = List.of(
      "Mining Speed Boost", "Pickobulus", "Maniac Miner", "Gemstone Infusion", "Sheer Force", "Anomalous Desire", "Hazardous Miner", "Vein Seeker", "Mining Fiesta"
   );
   /** Sidebar sub-zones of the Dwarven Mines, Crystal Hollows, Glacite Tunnels and Mineshafts that don't name their island. */
   private static final List<String> MINING_ZONES = List.of(
      "mines", "crystal", "deep caverns", "glacite", "mineshaft", "dwarven", "base camp", "fossil research", "forge", "cliffside veins",
      "rampart", "far reserve", "goblin", "lava springs", "aristocrat passage", "palace bridge", "grand library", "hanging court",
      "divan", "great ice wall", "barracks of heroes", "miner's guild", "gates to the", "royal", "upper mines", "lava fields",
      "jungle", "magma fields", "precursor", "mithril deposits", "fairy grotto", "khazad", "dragon's lair", "crystal nucleus",
      "obsidian sanctuary", "lift", "gunpowder", "pigs' learning", "diamond reserve", "corpse"
   );
   private static final List<String> MINING_ISLANDS = List.of("Dwarven Mines", "Crystal Hollows", "Mineshaft", "Glacite", "Deep Caverns", "Gold Mine");
   private static final List<String> MINING_ISLANDS_LOWER = MINING_ISLANDS.stream().map(s -> s.toLowerCase(Locale.ROOT)).toList();

   /** Vanilla tab-list ordering, so widget headers come right before their lines. */
   private static final Comparator<PlayerInfo> TAB_ORDER = Comparator
      .comparingInt((PlayerInfo info) -> info.getGameMode() == GameType.SPECTATOR ? 1 : 0)
      .thenComparing(info -> info.getTeam() == null ? "" : info.getTeam().getName())
      .thenComparing(info -> info.getProfile().name(), String.CASE_INSENSITIVE_ORDER);

   /** Island from the tab list's "Area:" line, e.g. "Dwarven Mines", "Crystal Hollows", "Mineshaft". */
   private static String tabIsland = "";

   private String ability = "";
   private int cooldownSec;
   /** System time the ability is ready again; 0 = ready / unknown. */
   private long readyAt;
   private long usedAt;
   /** Bubble notification: ability name and when it was shown (nanoTime), -1 = none. */
   private String bubbleName = "";
   private long bubbleAt = -1L;
   private long lastAlertAt;
   /** Tab widget showed a cooldown last read, so its flip to "Available" means the ability just came back. */
   private boolean tabCooling;
   /** Ability that became ready while no mining tool was held. */
   private String pendingAlert;

   private MiningAbilityAlert() {
      super("abilityalert", "Mining Ability Alert", "Bubble popup or title, sound and an optional cooldown HUD when your mining ability is ready", Category.MINING, false);
   }

   @Override
   public String icon() {
      return "⛏";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      HudPos def = new HudPos();
      def.copy(new Config().pos);
      HudLayout.register(new PosElement("Ability Cooldown", () -> c().pos, def, () -> this.size()[0], () -> this.size()[1],
         g -> this.draw(g, true), () -> c().save(), () -> this.isEnabled() && c().hud));
      SafeEvents.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("ability_cooldown"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || !c().hud || mc.player == null || mc.gui.screen() instanceof HudEditorScreen || !this.shouldShow()) {
            return;
         }
         Config c = c();
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c.pos.x(w), c.pos.y(h));
         g.pose().scale(c.pos.scale, c.pos.scale);
         this.draw(g, false);
         g.pose().popMatrix();
      });
      HudPos bdef = new HudPos();
      bdef.copy(new Config().bubblePos);
      HudLayout.register(new PosElement("Ability Ready Bubble", () -> c().bubblePos, bdef, () -> this.bubbleSize()[0], () -> this.bubbleSize()[1],
         g -> this.drawBubble(g, "Mining Speed Boost", 1.0F), () -> c().save(), () -> this.isEnabled() && c().title && c().alertStyle == Config.BUBBLE));
      SafeEvents.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("ability_bubble"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (this.bubbleAt < 0L || !this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         Config c = c();
         float age = (System.nanoTime() - this.bubbleAt) / 1.0E9F;
         float hold = Math.max(0.5F, c.bubbleSeconds);
         float slide = 0.35F;
         if (age > hold + slide * 2) {
            this.bubbleAt = -1L;
            return;
         }
         // 0 -> 1 sliding in, 1 while held, 1 -> 0 swiping out.
         float k = age < slide ? ease(age / slide) : age > hold + slide ? 1.0F - easeIn((age - hold - slide) / slide) : 1.0F;
         int sw = mc.getWindow().getGuiScaledWidth();
         int sh = mc.getWindow().getGuiScaledHeight();
         int[] sz = this.bubbleSize();
         float sc = c.bubblePos.scale;
         float bx = c.bubblePos.x(sw);
         float by = c.bubblePos.y(sh);
         float off = 1.0F - k;
         switch (c.slideFrom) {
            case 1 -> bx -= off * (bx + sz[0] * sc + 4);          // left
            case 2 -> by -= off * (by + sz[1] * sc + 4);          // top
            case 3 -> by += off * (sh - by + 4);                  // bottom
            default -> bx += off * (sw - bx + 4);                 // right
         }
         g.pose().pushMatrix();
         g.pose().translate(bx, by);
         g.pose().scale(sc, sc);
         this.drawBubble(g, this.bubbleName, Math.max(0.05F, k));
         g.pose().popMatrix();
      });
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         if (this.isEnabled() && mc.player != null && this.pendingAlert != null && isMiningTool(mc.player.getMainHandItem())) {
            if (this.remaining() == 0) {
               this.alert(this.pendingAlert);
            } else {
               this.pendingAlert = null;
            }
         }
         if (this.isEnabled() && mc.player != null && mc.player.tickCount % 10 == 0) {
            if (mc.player.tickCount % 20 == 0) {
               this.readTool(mc.player);
            }
            this.readTab(mc);
         }
      });
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) {
            this.onChat(message);
         }
      });
   }

   private void onChat(Component message) {
      String plain = Skyblock.strip(message.getString()).trim();
      Matcher used = USED.matcher(plain);
      if (used.find()) {
         this.ability = used.group(1);
         int secs = this.cooldownSec > 0 ? this.cooldownSec : 120;
         this.usedAt = System.currentTimeMillis();
         this.readyAt = this.usedAt + secs * 1000L;
         return;
      }
      Matcher cd = ON_COOLDOWN.matcher(plain);
      if (cd.find()) {
         this.readyAt = System.currentTimeMillis() + Integer.parseInt(cd.group(1)) * 1000L;
         return;
      }
      if (plain.endsWith(" is now available!")) {
         String name = plain.substring(0, plain.length() - " is now available!".length()).trim();
         String fmt = ItemData.formatted(message);
         // Hypixel's own line is gold name + green text; also accept any known ability name in case the colours change.
         if (!name.isEmpty() && (fmt.startsWith("§6") || ABILITIES.stream().anyMatch(n -> n.equalsIgnoreCase(name)))) {
            this.ability = name;
            this.readyAt = 0L;
            this.alert(name);
         }
      }
   }

   /** Title or bubble + sound, once per ready event (chat and the tab widget can both report it). */
   private void alert(String name) {
      Minecraft mc0 = Minecraft.getInstance();
      if (c().toolOnly && (mc0.player == null || !isMiningTool(mc0.player.getMainHandItem()))) {
         // Ready while holding something else: alert the moment a mining tool is back in hand.
         this.pendingAlert = name;
         return;
      }
      this.pendingAlert = null;
      long now = System.currentTimeMillis();
      if (now - this.lastAlertAt < 5000L) {
         return;
      }
      this.lastAlertAt = now;
      if (!c().title) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         if (c().alertStyle == Config.TITLE) {
            mc.gui.hud.setTimes(0, 50, 10);
            mc.gui.hud.setTitle(Component.literal("§6" + name.toUpperCase(Locale.ROOT) + "!"));
         } else {
            this.bubbleName = name;
            this.bubbleAt = System.nanoTime();
         }
         if (c().sound) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.5F, 1.0F));
         }
      });
   }

   /**
    * Hypixel's tab list has the island ("Area: Crystal Hollows") and, on mining islands, a "Pickaxe Ability:" widget with the
    * selected ability and its live cooldown. That is the source of truth: abilities are picked in HOTM, not on the tool.
    */
   private void readTab(Minecraft mc) {
      if (mc.getConnection() == null) {
         return;
      }
      List<PlayerInfo> infos = new ArrayList<>(mc.getConnection().getListedOnlinePlayers());
      infos.sort(TAB_ORDER);
      List<String> lines = new ArrayList<>();
      for (PlayerInfo info : infos) {
         Component name = info.getTabListDisplayName();
         if (name != null) {
            lines.add(Skyblock.strip(name.getString()));
         }
      }
      String island = "";
      String abilityLine = null;
      for (int i = 0; i < lines.size(); i++) {
         String l = lines.get(i);
         Matcher a = TAB_AREA.matcher(l);
         if (island.isEmpty() && a.find()) {
            island = a.group(1).trim();
         }
         if (abilityLine == null && l.trim().toLowerCase(Locale.ROOT).startsWith("pickaxe ability") && i + 1 < lines.size()) {
            abilityLine = lines.get(i + 1);
         }
      }
      tabIsland = island;
      if (abilityLine == null) {
         // Widget header not found (tab sorted differently): take any line naming a known ability with a timer.
         for (String l : lines) {
            Matcher m = TAB_ABILITY.matcher(l);
            if (m.find() && ABILITIES.stream().anyMatch(n -> n.equalsIgnoreCase(m.group(1).trim()))) {
               abilityLine = l;
               break;
            }
         }
      }
      if (abilityLine == null) {
         return;
      }
      Matcher m = TAB_ABILITY.matcher(abilityLine);
      if (!m.find()) {
         return;
      }
      String name = m.group(1).trim();
      String state = m.group(2).trim();
      this.ability = name;
      if (state.equalsIgnoreCase("Available") || state.equalsIgnoreCase("READY")) {
         if (this.tabCooling) {
            this.tabCooling = false;
            this.alert(name);
         }
         // Keep a chat-started timer for a few seconds while the tab catches up.
         if (System.currentTimeMillis() - this.usedAt > 3000L) {
            this.readyAt = 0L;
         }
         return;
      }
      this.tabCooling = true;
      long secs = 0;
      Matcher t = TIME_PART.matcher(state);
      while (t.find()) {
         int n = Integer.parseInt(t.group(1));
         switch (Character.toLowerCase(t.group(2).charAt(0))) {
            case 'h' -> secs += n * 3600L;
            case 'm' -> secs += n * 60L;
            default -> secs += n;
         }
      }
      // Tab updates about once a second; only correct drift larger than that so the HUD counts down smoothly.
      if (secs > 0 && Math.abs(secs - this.remaining()) > 1) {
         this.readyAt = System.currentTimeMillis() + secs * 1000L;
      }
   }

   /** Ability name and cooldown from the held tool, or any mining tool on the hotbar. */
   private void readTool(LocalPlayer p) {
      if (this.scan(p.getMainHandItem())) {
         return;
      }
      for (int i = 0; i < 9; i++) {
         if (this.scan(p.getInventory().getItem(i))) {
            return;
         }
      }
   }

   private boolean scan(ItemStack st) {
      if (st.isEmpty()) {
         return false;
      }
      String name = null;
      int cd = -1;
      for (String line : ItemData.lore(st)) {
         String l = Skyblock.strip(line).trim();
         Matcher a = LORE_ABILITY.matcher(l);
         if (name == null && a.find()) {
            name = a.group(1).trim();
         }
         Matcher m = LORE_COOLDOWN.matcher(l);
         if (cd < 0 && m.find()) {
            cd = Integer.parseInt(m.group(1));
         }
      }
      if (name == null || cd < 0) {
         return false;
      }
      if (this.ability.isEmpty() || this.readyAt == 0L) {
         this.ability = name;
      }
      this.cooldownSec = cd;
      return true;
   }

   /** Pickaxe, drill or gauntlet: anything with Breaking Power or a pickaxe ability in its lore, or a vanilla pickaxe. */
   static boolean isMiningTool(ItemStack st) {
      if (st == null || st.isEmpty()) {
         return false;
      }
      String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
      if (path.endsWith("_pickaxe")) {
         return true;
      }
      String id = ItemData.id(st);
      if (id != null && (id.contains("DRILL") || id.contains("GAUNTLET") || id.contains("PICKAXE") || id.contains("PICKONIMBUS"))) {
         return true;
      }
      for (String line : ItemData.lore(st)) {
         String l = Skyblock.strip(line);
         if (l.contains("Breaking Power") || LORE_ABILITY.matcher(l).find() && l.contains("Pickaxe")) {
            return true;
         }
      }
      return false;
   }

   private int remaining() {
      long left = this.readyAt - System.currentTimeMillis();
      return left <= 0 ? 0 : (int)Math.ceil(left / 1000.0);
   }

   private boolean shouldShow() {
      Config c = c();
      if (c.miningOnly && !inMiningArea()) {
         return false;
      }
      return !(c.hideWhenReady && this.remaining() == 0);
   }

   /** Dwarven Mines (incl. Base Camp and Glacite Tunnels), Crystal Hollows and every Mineshaft. */
   private static boolean inMiningArea() {
      if (Skyblock.inIsland(MINING_ISLANDS.toArray(new String[0]))) {
         return true;
      }
      if (!tabIsland.isEmpty()) {
         String lower = tabIsland.toLowerCase(Locale.ROOT);
         for (String island : MINING_ISLANDS_LOWER) {
            if (lower.contains(island)) {
               return true;
            }
         }
         return false;
      }
      String a = Skyblock.area().toLowerCase(Locale.ROOT);
      if (a.isEmpty()) {
         return false;
      }
      for (String z : MINING_ZONES) {
         if (a.contains(z)) {
            return true;
         }
      }
      return false;
   }

   private String[] parts(boolean preview) {
      String name = this.ability.isEmpty() ? (preview ? "Mining Speed Boost" : "Pickaxe Ability") : this.ability;
      int left = preview && this.ability.isEmpty() ? 42 : this.remaining();
      // No ability seen yet (tab widget off, not used yet): state is unknown, not ready.
      String state = left > 0 ? left + "s" : !preview && this.ability.isEmpty() ? "?" : "READY";
      return new String[]{c().showName ? name + ": " : "", state};
   }

   private int[] size() {
      Font f = Minecraft.getInstance().font;
      String[] p = this.parts(true);
      return new int[]{Fonts.width(f, p[0] + p[1]) + HudStyle.padX() * 2, HudStyle.lineBoxH()};
   }

   private void draw(GuiGraphicsExtractor g, boolean preview) {
      Config c = c();
      Font f = Minecraft.getInstance().font;
      String[] p = this.parts(preview);
      int w = Fonts.width(f, p[0] + p[1]) + HudStyle.padX() * 2;
      int h = HudStyle.lineBoxH();
      if (c.background || HudStyle.themed()) {
         HudStyle.box(g, w, h, c.background ? c.opacity : 0, c.outline, c.transparent);
      }
      int x = HudStyle.padX();
      int y = HudStyle.textY(h);
      boolean ready = p[1].equals("READY");
      if (!p[0].isEmpty()) {
         text(g, f, p[0], x, y, Colors.argb(c.nameColor), c.textShadow);
         x += Fonts.width(f, p[0]);
      }
      text(g, f, p[1], x, y, Colors.argb(ready ? c.readyColor : c.cooldownColor), c.textShadow);
   }

   private static float ease(float t) {
      t = Math.max(0.0F, Math.min(1.0F, t));
      float u = 1.0F - t;
      return 1.0F - u * u * u;
   }

   private static float easeIn(float t) {
      t = Math.max(0.0F, Math.min(1.0F, t));
      return t * t * t;
   }

   private static final int BUBBLE_ICON = 16;

   private String[] bubbleLines(String name) {
      Config c = c();
      String top = name.isEmpty() ? "Pickaxe Ability" : name;
      return new String[]{c.bubbleUpper ? top.toUpperCase(Locale.ROOT) : top, c.bubbleSubtitle};
   }

   private int[] bubbleSize() {
      Font f = Minecraft.getInstance().font;
      String[] l = this.bubbleLines("Mining Speed Boost");
      String name = this.bubbleName.isEmpty() ? l[0] : this.bubbleLines(this.bubbleName)[0];
      int text = Math.max(Fonts.width(f, name), Fonts.width(f, l[1]));
      int pad = HudStyle.padX() + 2;
      int iconW = c().bubbleIcon ? BUBBLE_ICON + 6 : 0;
      int bar = c().bubbleAccent ? 3 : 0;
      boolean two = !l[1].isEmpty();
      return new int[]{bar + pad + iconW + text + pad, two ? 30 : 20};
   }

   /** Pill-shaped bubble in the HUD style: accent stripe, round icon badge, ability name and a subtitle. {@code alpha} fades it. */
   private void drawBubble(GuiGraphicsExtractor g, String name, float alpha) {
      Config c = c();
      Font f = Minecraft.getInstance().font;
      String[] l = this.bubbleLines(name);
      int[] sz = this.bubbleSize();
      int w = sz[0];
      int h = sz[1];
      int a = Math.round(alpha * 255.0F);
      if (HudStyle.menuLook() && c.opacity > 0 && !c.transparent) {
         HudStyle.menuBox(g, w, h, alpha);
      } else {
         HudStyle.box(g, w, h, Math.round(c.opacity * alpha), c.outline, c.transparent);
      }
      int accent = Theme.accent();
      int x = 0;
      if (c.bubbleAccent) {
         Draw.roundFill(g, 0, 2, 3, h - 4, 1, withAlpha(accent, a));
         x = 3;
      }
      x += HudStyle.padX() + 2;
      if (c.bubbleIcon) {
         int iy = (h - BUBBLE_ICON) / 2;
         Draw.roundFill(g, x, iy, BUBBLE_ICON, BUBBLE_ICON, BUBBLE_ICON / 2, withAlpha(accent, Math.round(a * 0.35F)));
         String ic = "⛏";
         text(g, f, ic, x + (BUBBLE_ICON - Fonts.width(f, ic)) / 2 + 1, iy + 4, withAlpha(Colors.argb(c.nameColor), a), c.textShadow);
         x += BUBBLE_ICON + 6;
      }
      boolean two = !l[1].isEmpty();
      int ty = two ? 6 : HudStyle.textY(h);
      text(g, f, l[0], x, ty, withAlpha(Colors.argb(c.nameColor), a), c.textShadow);
      if (two) {
         text(g, f, l[1], x, ty + 11, withAlpha(Colors.argb(c.readyColor), a), c.textShadow);
      }
   }

   private static int withAlpha(int argb, int a) {
      int base = argb >>> 24;
      if (base == 0) {
         base = 255;
      }
      return (Math.max(4, a * base / 255) << 24) | (argb & 0xFFFFFF);
   }

   private static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color, boolean shadow) {
      if (HudStyle.themed()) {
         HudStyle.text(g, f, s, x, y, color);
      } else {
         Fonts.text(g, f, s, x, y, color, shadow);
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean title = true;
      public boolean sound = true;
      public boolean hud = true;
      public boolean showName = true;
      public boolean hideWhenReady = false;
      public boolean miningOnly = true;
      /** Only alert while a pickaxe / drill / gauntlet is in hand (otherwise waits until you hold one). */
      public boolean toolOnly = true;
      public int nameColor = 6;
      public int cooldownColor = 12;
      public int readyColor = 10;
      public boolean background = true;
      public int opacity = 60;
      public boolean outline = true;
      /** No box or outline, just the content. */
      public boolean transparent = false;
      public boolean textShadow = true;
      public HudPos pos = new HudPos(0.45F, 0.62F);
      public static final int BUBBLE = 0;
      public static final int TITLE = 1;
      public static final String[] STYLES = {"Bubble", "Title"};
      public static final String[] SLIDES = {"Right", "Left", "Top", "Bottom"};
      public int alertStyle = BUBBLE;
      public int slideFrom = 0;
      public float bubbleSeconds = 3.0F;
      public boolean bubbleIcon = true;
      public boolean bubbleAccent = true;
      public boolean bubbleUpper = false;
      public String bubbleSubtitle = "is ready!";
      public HudPos bubblePos = new HudPos(0.42F, 0.18F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("abilityalert", Config.class, Config::new);
            if (instance.pos == null) instance.pos = new Config().pos;
            if (instance.bubblePos == null) instance.bubblePos = new Config().bubblePos;
            if (instance.bubbleSubtitle == null) instance.bubbleSubtitle = "";
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("abilityalert", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Mining Ability Alert", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Alert"));
         this.rows.add(new Toggle("Alert when ready", () -> c.title, v -> c.title = v));
         this.rows.add(new Dropdown("Alert style", Config.STYLES, () -> c.alertStyle, v -> c.alertStyle = v));
         this.rows.add(new Toggle("Sound", () -> c.sound, v -> c.sound = v));
         this.rows.add(new Toggle("Only while holding a mining tool", () -> c.toolOnly, v -> c.toolOnly = v));
         this.rows.add(new Header("Bubble"));
         this.rows.add(new Link("Move / resize bubble", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Dropdown("Slide in from", Config.SLIDES, () -> c.slideFrom, v -> c.slideFrom = v));
         this.rows.add(new Slider("Show for", 1.0, 10.0, 0.5, () -> c.bubbleSeconds, v -> c.bubbleSeconds = (float)v, v -> String.format(Locale.ROOT, "%.1fs", v)));
         this.rows.add(new TextInput("Subtitle", "is ready!", 32, () -> c.bubbleSubtitle, v -> c.bubbleSubtitle = v));
         this.rows.add(new Toggle("Icon", () -> c.bubbleIcon, v -> c.bubbleIcon = v));
         this.rows.add(new Toggle("Accent stripe", () -> c.bubbleAccent, v -> c.bubbleAccent = v));
         this.rows.add(new Toggle("Uppercase name", () -> c.bubbleUpper, v -> c.bubbleUpper = v));
         this.rows.add(new Link("Preview bubble", () -> "Close menu & show", () -> {
            Config.get().save();
            INSTANCE.bubbleName = INSTANCE.ability.isEmpty() ? "Mining Speed Boost" : INSTANCE.ability;
            INSTANCE.bubbleAt = System.nanoTime();
            Minecraft.getInstance().gui.setScreen(null);
            return null;
         }));
         this.rows.add(new Header("Cooldown HUD"));
         this.rows.add(new Toggle("Show cooldown HUD", () -> c.hud, v -> c.hud = v));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Toggle("Show ability name", () -> c.showName, v -> c.showName = v));
         this.rows.add(new Toggle("Hide when ready", () -> c.hideWhenReady, v -> c.hideWhenReady = v));
         this.rows.add(new Toggle("Only in mining areas", () -> c.miningOnly, v -> c.miningOnly = v));
         this.rows.add(new ColorPicker("Name colour", () -> c.nameColor, v -> c.nameColor = v));
         this.rows.add(new ColorPicker("Cooldown colour", () -> c.cooldownColor, v -> c.cooldownColor = v));
         this.rows.add(new ColorPicker("Ready colour", () -> c.readyColor, v -> c.readyColor = v));
         this.rows.add(new Toggle("Transparent", () -> c.transparent, v -> c.transparent = v));
         this.rows.add(new Toggle("Background", () -> c.background, v -> c.background = v));
         this.rows.add(new Slider("Background opacity", 0.0, 100.0, 5.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
         this.rows.add(new Toggle("Text shadow", () -> c.textShadow, v -> c.textShadow = v));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
