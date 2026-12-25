package com.vibeaddons.features.blazeslayer;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.HudStyle;
import com.vibeaddons.core.hud.Movable;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.gummybear.GummyBear;
import com.vibeaddons.features.tunnelmaps.Area;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Blaze Slayer (Inferno Demonlord): one organised HUD for your own boss (tier, HP, timer, Hellion Shield attunement and
 * hits left, the next attunement, your daggers, demons, fire pillar, Gummy Bear time) plus a big centre-screen popup naming
 * the attunement / dagger to switch to.
 *
 * Hellion Shield: the boss's name tag stack has "ASHEN ♨8" (attunement + correct hits left). The boss cycles
 * Ashen → Spirit → Auric → Crystal every 8 correct hits; Quazii swaps Spirit ↔ Crystal and Typhoeus Ashen ↔ Auric (wiki).
 * Twilight-line daggers (Twilight / Mawdredge / Deathripper) hold Spirit or Crystal, Firedust-line daggers (Firedust /
 * Kindlebane / Pyrochaos) hold Ashen or Auric; right-click swaps between the two. A dagger's lore says "Attuned: X".
 */
public final class BlazeSlayer extends Feature {
   public static final BlazeSlayer INSTANCE = new BlazeSlayer();

   public enum Att {
      ASHEN("§8", "Ashen"),
      SPIRIT("§f", "Spirit"),
      AURIC("§e", "Auric"),
      CRYSTAL("§b", "Crystal");

      final String color;
      final String nice;

      Att(String color, String nice) {
         this.color = color;
         this.nice = nice;
      }

      /** Twilight line (Spirit/Crystal) = 0, Firedust line (Ashen/Auric) = 1. */
      int line() {
         return this == SPIRIT || this == CRYSTAL ? 0 : 1;
      }

      /** The other attunement on the same dagger. */
      Att partner() {
         return switch (this) {
            case ASHEN -> AURIC;
            case AURIC -> ASHEN;
            case SPIRIT -> CRYSTAL;
            case CRYSTAL -> SPIRIT;
         };
      }

      /** The boss's fixed cycle. */
      Att cycle() {
         return values()[(this.ordinal() + 1) % 4];
      }

      String bold() {
         return this.color + "§l" + this.name();
      }

      static Att parse(String s) {
         for (Att a : values()) {
            if (s.equalsIgnoreCase(a.name())) {
               return a;
            }
         }
         return null;
      }
   }

   static final String[][] DAGGERS = {
      {"Twilight Dagger", "Mawdredge Dagger", "Deathripper Dagger"},
      {"Firedust Dagger", "Kindlebane Dagger", "Pyrochaos Dagger"}
   };
   static final String[] LINE_NAMES = {"Twilight", "Firedust"};
   private static final Pattern SHIELD = Pattern.compile("\\b(ASHEN|SPIRIT|AURIC|CRYSTAL)\\b\\s*♨\\s*(\\d+)");
   private static final Pattern OWNER_TAG = Pattern.compile("^(.{1,40}?)['’]s\\s+SLAYER BOSS", Pattern.CASE_INSENSITIVE);
   private static final Pattern BOSS = Pattern.compile("Inferno Demonlord\\s+([IVX]{1,4})?.*?([\\d.,]+[kKmMbB]?)(?:/([\\d.,]+[kKmMbB]?))?❤");
   private static final Pattern TIMER = Pattern.compile("^(\\d{1,2}:\\d{2})$");
   /** "SPIRIT ♨8 04:09" / "IMMUNE 03:54": the timer at the end of the shield line. */
   private static final Pattern TIMER_TAIL = Pattern.compile("(\\d{1,2}:\\d{2})$");
   private static final Pattern PILLAR = Pattern.compile("^(\\d+)s\\s+(\\d+)\\s+hits?$");
   private static final Pattern ATTUNED = Pattern.compile("Attuned:\\s*(Ashen|Spirit|Auric|Crystal)", Pattern.CASE_INSENSITIVE);
   private static final String[] DEMONS = {"Quazii", "Typhoeus"};
   /** "Strike using the SPIRIT attunement on your dagger!" */
   private static final Pattern STRIKE = Pattern.compile("Strike using the (ASHEN|SPIRIT|AURIC|CRYSTAL) attunement on your dagger");
   private static final String REDUCED = "Your hit was reduced by Hellion Shield";

   /** A shielded target: the boss or a demon. */
   static final class Target {
      final String name;
      final boolean boss;
      Att att;
      int hits;
      Entity at;

      Target(String name, boolean boss) {
         this.name = name;
         this.boss = boss;
      }
   }

   // Boss state (client thread only).
   private boolean inQuest;
   private boolean bossFound;
   private String tier = "";
   private String hp = "";
   private String maxHp = "";
   private double hpFrac = -1.0;
   private String timer = "";
   private Target boss;
   private final List<Target> demons = new ArrayList<>();
   private String pillar = "";
   private int pillarSecs = -1;
   private double lastFrac = -1.0;
   private long chatPopAt;
   private volatile long nearBossAt;
   // Daggers: attunement and item name per line.
   private final Att[] daggerAtt = new Att[2];
   private final String[] daggerName = {"Twilight Dagger", "Firedust Dagger"};
   private int heldLine = -1;
   // Learnt shield transitions (overrides the wiki cycle if Hypixel's order differs).
   private final Map<Att, Att> learnt = new EnumMap<>(Att.class);
   private Att lastBossAtt;
   // Popup tracking.
   private Target lastNearest;
   private Att lastNearestAtt;
   private boolean preWarned;
   private int tick;

   // Popup.
   private volatile String popTop;
   private volatile String popSub = "";
   private volatile long popAt = -1L;

   private BlazeSlayer() {
      super("blazeslayer", "Blaze Slayer", "Inferno Demonlord HUD with Hellion Shield attunements, the next attunement and a big switch-dagger popup",
         Category.SLAYERS, true);
   }

   @Override
   public String icon() {
      return "♨";
   }

   @Override
   public int iconColor() {
      return 0xFFFF7A1A;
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
      HudLayout.register(new PosElement("Blaze Slayer", () -> c().pos, def, () -> this.size(this.lines(true))[0], () -> this.size(this.lines(true))[1],
         g -> this.draw(g, this.lines(true)), () -> c().save(), () -> this.isEnabled() && c().hud));
      HudLayout.register(new PopupElement());
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("blaze_slayer_hud"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         Config c = c();
         if (c.hud && this.shouldShow()) {
            List<String> lines = this.lines(false);
            if (!lines.isEmpty()) {
               g.pose().pushMatrix();
               g.pose().translate(c.pos.x(w), c.pos.y(h));
               g.pose().scale(c.pos.scale, c.pos.scale);
               this.draw(g, lines);
               g.pose().popMatrix();
            }
         }
         this.renderPopup(g, w, h);
      });
      // Detection runs before any hider; hiding is separate so other modules still see the warnings.
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled() || this.demonWarning()) {
            return;
         }
         Matcher m = STRIKE.matcher(Skyblock.strip(message.getString()));
         if (m.find()) {
            this.onStrikeWarning(Att.parse(m.group(1)));
         }
      });
      ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
         if (overlay || !this.isEnabled() || !c().hideWarnings || this.demonWarning()) {
            return true;
         }
         String plain = Skyblock.strip(message.getString());
         return !(STRIKE.matcher(plain).find() || plain.contains(REDUCED));
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.player == null || mc.level == null) {
            return;
         }
         this.tick++;
         if (this.tick % 10 == 0) {
            this.readQuest();
            this.scanDaggers(mc.player);
         }
         this.readHeld(mc.player);
         if (this.tick % 2 == 0 && (this.inQuest || this.bossFound)) {
            this.scanWorld(mc);
            this.checkPopup(mc.player);
         }
         if (this.inQuest || this.bossFound) {
            this.autoDagger(mc);
         } else if (!this.inQuest) {
            this.clearBoss();
         }
      });
   }

   // ---------------------------------------------------------------- detection

   private void readQuest() {
      boolean quest = false;
      boolean blaze = false;
      for (String raw : Area.sidebarLines()) {
         String l = Skyblock.strip(raw).trim();
         if (l.equalsIgnoreCase("Slayer Quest")) {
            quest = true;
         } else if (l.contains("Inferno Demonlord")) {
            blaze = true;
         }
      }
      this.inQuest = quest && blaze;
   }

   private void clearBoss() {
      this.bossFound = false;
      this.boss = null;
      this.demons.clear();
      this.pillar = "";
      this.tier = "";
      this.hp = "";
      this.maxHp = "";
      this.hpFrac = -1.0;
      this.timer = "";
      this.lastNearest = null;
      this.lastNearestAtt = null;
      this.lastBossAtt = null;
      this.pillarSecs = -1;
      this.lastFrac = -1.0;
   }

   /** Demons up and the boss immune: the attunement warnings are about a demon. */
   private boolean demonWarning() {
      return !c().demonAttunements && !this.demons.isEmpty() && (this.boss == null || this.boss.att == null);
   }

   private void onStrikeWarning(Att a) {
      if (a == null || !c().popup) {
         return;
      }
      long now = System.currentTimeMillis();
      if (now - this.popAt < 1500L || now - this.chatPopAt < 1500L) {
         return;
      }
      this.chatPopAt = now;
      String act = this.action(a);
      this.pop("§lSWITCH TO " + a.bold(), act == null ? "§7Hit with §f" + this.daggerName[a.line()] : act, c().popupSound);
   }

   /** Clear View: hide particles near your boss. */
   public static boolean clearView() {
      return INSTANCE.isEnabled() && c().clearView && System.currentTimeMillis() - INSTANCE.nearBossAt < 3000L;
   }

   /** Boss phase: T1/T2 split at 50%, T3/T4 at 66% and 33%. */
   private String phase() {
      if (this.hpFrac < 0) {
         return "";
      }
      boolean three = this.tier.equals("III") || this.tier.equals("IV");
      int n = three ? 3 : 2;
      int ph = three ? (this.hpFrac > 2.0 / 3.0 ? 1 : this.hpFrac > 1.0 / 3.0 ? 2 : 3) : (this.hpFrac > 0.5 ? 1 : 2);
      return (ph == n ? "§a" : ph == 1 ? "§c" : "§e") + ph + "/" + n;
   }

   private static String tagText(Entity e) {
      try {
         if (e instanceof ArmorStand s && s.hasCustomName()) {
            return plain(s.getName().getString());
         }
         if (e instanceof Display.TextDisplay t && t.textRenderState() != null) {
            return plain(t.textRenderState().text().getString());
         }
         if (e.hasCustomName() && e.isCustomNameVisible()) {
            return plain(e.getCustomName().getString());
         }
      } catch (Throwable ignored) {
      }
      return null;
   }

   /** Strips colours and turns circled letters ("ⓆⓊⒶⓏⒾⒾ", the demons' names) into plain ones ("QUAZII"). */
   static String plain(String raw) {
      String t = Skyblock.strip(raw);
      StringBuilder sb = new StringBuilder(t.length());
      for (int i = 0; i < t.length(); i++) {
         char ch = t.charAt(i);
         if (ch >= '\u24B6' && ch <= '\u24CF') {
            sb.append((char)('A' + (ch - '\u24B6')));
         } else if (ch >= '\u24D0' && ch <= '\u24E9') {
            sb.append((char)('A' + (ch - '\u24D0')));
         } else {
            sb.append(ch);
         }
      }
      return sb.toString().trim();
   }

   /** The demon a name tag names ("Quazii" / "Typhoeus"), or null. */
   private static String demonName(String t) {
      String up = t.toUpperCase(Locale.ROOT);
      for (String d : DEMONS) {
         if (up.contains(d.toUpperCase(Locale.ROOT))) {
            return d;
         }
      }
      return null;
   }

   /** True when tag e sits closer to a demon's name tag than to the boss's owner tag. */
   private static boolean closerToDemon(Entity e, Entity owner, List<Entity> demonTags) {
      double d = e.distanceToSqr(owner);
      for (Entity dt : demonTags) {
         if (e.distanceToSqr(dt) < d) {
            return true;
         }
      }
      return false;
   }

   private static boolean near(Entity a, Entity b, double horiz2, double dyMin, double dyMax) {
      double dx = a.getX() - b.getX();
      double dz = a.getZ() - b.getZ();
      double dy = a.getY() - b.getY();
      return dx * dx + dz * dz < horiz2 && dy > dyMin && dy < dyMax;
   }

   private void scanWorld(Minecraft mc) {
      LocalPlayer p = mc.player;
      String self = p.getName().getString();
      List<Entity> tags = new ArrayList<>();
      List<String> texts = new ArrayList<>();
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e.distanceToSqr(p) > 48 * 48) {
            continue;
         }
         String t = tagText(e);
         if (t != null && !t.isEmpty()) {
            tags.add(e);
            texts.add(t);
         }
      }
      // Own boss: the "<you>'s SLAYER BOSS" tag, then the tags stacked with it.
      Entity owner = null;
      Entity fallback = null;
      List<Entity> demonTags = new ArrayList<>();
      for (int i = 0; i < tags.size(); i++) {
         String dn = OWNER_TAG.matcher(texts.get(i)).find() ? null : demonName(texts.get(i));
         if (dn != null) {
            demonTags.add(tags.get(i));
         }
      }
      for (int i = 0; i < tags.size(); i++) {
         Matcher m = OWNER_TAG.matcher(texts.get(i));
         String names = null;
         if (m.find()) {
            names = m.group(1);
         } else if (texts.get(i).toLowerCase(Locale.ROOT).contains("spawned by")) {
            names = texts.get(i).substring(texts.get(i).toLowerCase(Locale.ROOT).indexOf("spawned by") + 10);
         }
         if (names != null && names.matches("(?s).*\\b" + Pattern.quote(self) + "\\b.*")) {
            Entity o = tags.get(i);
            boolean demon = false;
            boolean lord = false;
            for (int j = 0; j < tags.size(); j++) {
               if (j != i && near(tags.get(j), o, 1.0, -1.5, 1.5)) {
                  lord |= texts.get(j).contains("Inferno Demonlord");
                  demon |= demonName(texts.get(j)) != null;
               }
            }
            if (lord) {
               owner = o;
               break;
            }
            if (!demon && fallback == null) {
               fallback = o;
            }
         }
      }
      if (owner == null) {
         owner = fallback;
      }
      Target newBoss = null;
      double shieldD = Double.MAX_VALUE;
      if (owner != null) {
         for (int i = 0; i < tags.size(); i++) {
            Entity e = tags.get(i);
            if (e == owner || !near(e, owner, 4.0, -4.0, 3.0)) {
               continue;
            }
            String t = texts.get(i);
            Matcher tl = TIMER_TAIL.matcher(t);
            if ((t.contains("♨") || t.contains("IMMUNE")) && tl.find() && !closerToDemon(e, owner, demonTags)) {
               this.timer = tl.group(1);
            }
            Matcher bm = BOSS.matcher(t);
            if (bm.find()) {
               this.tier = bm.group(1) == null ? "" : bm.group(1);
               this.hp = bm.group(2);
               this.maxHp = bm.group(3) == null ? "" : bm.group(3);
               double cur = num(this.hp);
               double max = num(this.maxHp);
               this.hpFrac = cur >= 0 && max > 0 ? Math.min(1.0, cur / max) : -1.0;
               boolean three = this.tier.equals("III") || this.tier.equals("IV");
               if (three && c().firePits && this.lastFrac > 1.0 / 3.0 && this.hpFrac >= 0 && this.hpFrac <= 1.0 / 3.0) {
                  this.pop("§c§lFIRE PITS!", "§7Get out of the fire", true);
               }
               if (this.hpFrac >= 0) {
                  this.lastFrac = this.hpFrac;
               }
               continue;
            }
            Matcher tm = TIMER.matcher(t);
            if (tm.find()) {
               this.timer = tm.group(1);
               continue;
            }
            Matcher sm = SHIELD.matcher(t);
            if (sm.find()) {
               double d = e.distanceToSqr(owner);
               if (d >= shieldD || closerToDemon(e, owner, demonTags)) {
                  continue;
               }
               shieldD = d;
               if (newBoss == null) {
                  newBoss = new Target("Boss", true);
               }
               newBoss.att = Att.parse(sm.group(1));
               newBoss.hits = parseInt(sm.group(2));
               newBoss.at = findMob(mc, e);
               if (newBoss.at == null) {
                  newBoss.at = e;
               }
            }
         }
      }
      this.bossFound = owner != null;
      if (owner != null && owner.distanceToSqr(p) < 15 * 15) {
         this.nearBossAt = System.currentTimeMillis();
      }
      if (!this.bossFound) {
         this.tier = "";
         this.hp = "";
         this.maxHp = "";
         this.hpFrac = -1.0;
         this.timer = "";
      }
      // Learn the shield order from what actually happens.
      if (newBoss != null && newBoss.att != null) {
         if (this.lastBossAtt != null && this.lastBossAtt != newBoss.att) {
            this.learnt.put(this.lastBossAtt, newBoss.att);
         }
         this.lastBossAtt = newBoss.att;
      }
      this.boss = newBoss;
      // Demons (T3/T4 split): their own name tag plus a shield tag stacked with it.
      this.demons.clear();
      if (this.bossFound) {
         for (int i = 0; i < tags.size(); i++) {
            String t = texts.get(i);
            for (String d : DEMONS) {
               if (!d.equals(demonName(t)) || t.contains("SLAYER BOSS")) {
                  continue;
               }
               Entity de = tags.get(i);
               Target target = new Target(d, false);
               double bestD = Double.MAX_VALUE;
               for (int j = 0; j < tags.size(); j++) {
                  if (j == i || !near(tags.get(j), de, 4.0, -3.0, 3.0)) {
                     continue;
                  }
                  Matcher sm = SHIELD.matcher(texts.get(j));
                  double dd = tags.get(j).distanceToSqr(de);
                  if (sm.find() && dd < bestD) {
                     bestD = dd;
                     target.att = Att.parse(sm.group(1));
                     target.hits = parseInt(sm.group(2));
                  }
               }
               target.at = findMob(mc, de);
               if (target.at == null) {
                  target.at = de;
               }
               boolean dup = false;
               for (Target o : this.demons) {
                  dup |= o.name.equals(d);
               }
               if (!dup) {
                  this.demons.add(target);
               }
            }
         }
      }
      // Fire pillar: "2s 8 hits".
      String pil = "";
      int secs = -1;
      double best = Double.MAX_VALUE;
      for (int i = 0; i < tags.size(); i++) {
         Matcher pm = PILLAR.matcher(texts.get(i));
         if (pm.find()) {
            double d = tags.get(i).distanceToSqr(p);
            if (d < best && d < 30 * 30) {
               best = d;
               pil = pm.group(1) + "s §7(" + pm.group(2) + " hits)";
               secs = parseInt(pm.group(1));
            }
         }
      }
      this.pillar = pil;
      this.pillarSecs = secs;
   }

   private static Entity findMob(Minecraft mc, Entity tag) {
      Entity best = null;
      double bestD = 4.0;
      for (Entity e : mc.level.entitiesForRendering()) {
         if (!(e instanceof LivingEntity) || e instanceof ArmorStand || e instanceof Player || e.isRemoved()) {
            continue;
         }
         double dy = tag.getY() - e.getY();
         if (dy < -1.0 || dy > 4.0) {
            continue;
         }
         double dx = e.getX() - tag.getX();
         double dz = e.getZ() - tag.getZ();
         double d = dx * dx + dz * dz;
         if (d < bestD) {
            bestD = d;
            best = e;
         }
      }
      return best;
   }

   private static int parseInt(String s) {
      try {
         return Integer.parseInt(s);
      } catch (NumberFormatException e) {
         return 0;
      }
   }

   private static double num(String s) {
      if (s == null || s.isEmpty()) {
         return -1.0;
      }
      try {
         String t = s.replace(",", "");
         char last = Character.toLowerCase(t.charAt(t.length() - 1));
         double mul = switch (last) {
            case 'k' -> 1e3;
            case 'm' -> 1e6;
            case 'b' -> 1e9;
            default -> 1.0;
         };
         if (mul != 1.0) {
            t = t.substring(0, t.length() - 1);
         }
         return Double.parseDouble(t) * mul;
      } catch (RuntimeException e) {
         return -1.0;
      }
   }

   /** Line (0 Twilight, 1 Firedust) of a dagger stack, or -1. */
   private int lineOf(ItemStack st) {
      if (st == null || st.isEmpty()) {
         return -1;
      }
      String name = Skyblock.strip(st.getHoverName().getString());
      for (int l = 0; l < 2; l++) {
         for (String d : DAGGERS[l]) {
            if (name.contains(d)) {
               this.daggerName[l] = d;
               return l;
            }
         }
      }
      return -1;
   }

   private void readDagger(ItemStack st, int line) {
      for (String raw : ItemData.lore(st)) {
         Matcher m = ATTUNED.matcher(Skyblock.strip(raw));
         if (m.find()) {
            Att a = Att.parse(m.group(1));
            if (a != null && a.line() == line) {
               this.daggerAtt[line] = a;
            }
            return;
         }
      }
   }

   private void scanDaggers(LocalPlayer p) {
      var inv = p.getInventory();
      for (int i = 0; i < inv.getContainerSize(); i++) {
         ItemStack st = inv.getItem(i);
         int l = this.lineOf(st);
         if (l >= 0) {
            this.readDagger(st, l);
         }
      }
   }

   private void readHeld(LocalPlayer p) {
      ItemStack st = p.getMainHandItem();
      this.heldLine = this.lineOf(st);
      if (this.heldLine >= 0) {
         this.readDagger(st, this.heldLine);
      }
   }

   /** The attunement a target moves to next. */
   Att next(Target t) {
      if (t == null || t.att == null) {
         return null;
      }
      if (!t.boss) {
         return t.att.partner();
      }
      Att l = this.learnt.get(t.att);
      return l != null ? l : t.att.cycle();
   }

   /** What to do to hit attunement a: null when you're already set. */
   String action(Att a) {
      int line = a.line();
      boolean attuned = this.daggerAtt[line] == a;
      if (this.heldLine == line) {
         return attuned ? null : "§7Right-click §f" + this.daggerName[line];
      }
      return "§7Swap to §f" + this.daggerName[line] + (attuned || this.daggerAtt[line] == null ? "" : " §7+ right-click");
   }

   /** The shielded target closest to you (within 12 blocks), or the boss. */
   private Target nearest(LocalPlayer p) {
      Target best = null;
      double bestD = 12 * 12;
      List<Target> all = new ArrayList<>();
      if (c().demonAttunements) {
         all.addAll(this.demons);
      }
      if (this.boss != null) {
         all.add(this.boss);
      }
      for (Target t : all) {
         if (t.att == null || t.at == null) {
            continue;
         }
         double d = t.at.distanceToSqr(p);
         if (d < bestD) {
            bestD = d;
            best = t;
         }
      }
      if (best == null && this.boss != null && this.boss.att != null) {
         best = this.boss;
      }
      return best;
   }

   /**
    * The Hellion Shield of the mob you are aiming at (within 6 blocks): the shield tag closest to that mob. Works on the
    * boss and on the demons alike, however their tags are stacked. Same idea as NoammAddons' AutoBlazeDagger.
    */
   private static Att aimedShield(Minecraft mc, LocalPlayer p) {
      net.minecraft.world.phys.Vec3 eye = p.getEyePosition();
      net.minecraft.world.phys.Vec3 end = eye.add(p.getViewVector(1.0F).scale(6.0));
      Entity hit = null;
      double hitD = Double.MAX_VALUE;
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e == p || !(e instanceof LivingEntity) || e instanceof ArmorStand || e instanceof Player || e.distanceToSqr(p) > 64.0) {
            continue;
         }
         var clip = e.getBoundingBox().inflate(0.3).clip(eye, end);
         if (clip.isPresent()) {
            double d = clip.get().distanceToSqr(eye);
            if (d < hitD) {
               hitD = d;
               hit = e;
            }
         }
      }
      if (hit == null) {
         return null;
      }
      Att best = null;
      double bestD = 42.0;
      for (Entity e : mc.level.entitiesForRendering()) {
         double d = e.distanceToSqr(hit);
         if (d > bestD) {
            continue;
         }
         String t = tagText(e);
         if (t == null) {
            continue;
         }
         Matcher m = SHIELD.matcher(t);
         if (m.find()) {
            Att a = Att.parse(m.group(1));
            if (a != null) {
               best = a;
               bestD = d;
            }
         }
      }
      return best;
   }

   private long autoSwapAt;
   private long autoClickAt;

   /**
    * Auto Dagger: while holding a Blaze dagger near a shielded target, swaps to the right dagger in your hotbar and
    * right-clicks to the right attunement. Based on NoammAddons' AutoBlazeDagger (https://github.com/Noamm9/NoammAddons, CC0).
    */
   private void autoDagger(Minecraft mc) {
      Config c = c();
      LocalPlayer p = mc.player;
      if (!c.autoDagger || p == null || mc.gui.screen() != null || this.heldLine < 0) {
         return;
      }
      // The mob under your crosshair first (boss, Quazii or Typhoeus): its own shield tag says what it needs.
      Att want = aimedShield(mc, p);
      if (want == null) {
         Target t = this.nearest(p);
         if (t == null || t.att == null || t.at == null || t.at.distanceToSqr(p) > c.autoDaggerRange * c.autoDaggerRange) {
            return;
         }
         want = t.att;
      }
      long now = System.currentTimeMillis();
      if (now - this.autoSwapAt < c.autoDaggerDelay) {
         return;
      }
      int line = want.line();
      if (this.heldLine != line) {
         var inv = p.getInventory();
         for (int i = 0; i < 9; i++) {
            if (this.lineOf(inv.getItem(i)) == line) {
               inv.setSelectedSlot(i);
               this.heldLine = line;
               this.autoSwapAt = now;
               return;
            }
         }
         return;
      }
      // Wait for the lore to show the new attunement before clicking again.
      if (this.daggerAtt[line] != want && now - this.autoClickAt > 600L) {
         net.minecraft.client.KeyMapping.click(mc.options.keyUse.key);
         this.autoClickAt = now;
         this.autoSwapAt = now;
      }
   }

   private void checkPopup(LocalPlayer p) {
      Config c = c();
      Target t = this.nearest(p);
      if (t == null || t.att == null) {
         this.lastNearest = null;
         this.lastNearestAtt = null;
         return;
      }
      boolean sameTarget = this.lastNearest != null && this.lastNearest.name.equals(t.name);
      boolean changed = !sameTarget || this.lastNearestAtt != t.att;
      this.lastNearest = t;
      if (changed) {
         this.lastNearestAtt = t.att;
         this.preWarned = false;
         String act = this.action(t.att);
         if (c.popup && act != null) {
            this.pop("§lSWITCH TO " + t.att.bold(), act, c.popupSound);
         }
         return;
      }
      if (c.popup && c.earlyHits > 0 && !this.preWarned && t.hits > 0 && t.hits <= c.earlyHits) {
         this.preWarned = true;
         Att n = this.next(t);
         String act = n == null ? null : this.action(n);
         if (n != null && act != null) {
            this.pop("§7§lNEXT: " + n.bold(), act + " §7in §f" + t.hits + " §7hit" + (t.hits == 1 ? "" : "s"), c.earlySound);
         }
      }
   }

   void pop(String top, String sub, boolean sound) {
      this.popTop = top;
      this.popSub = sub == null ? "" : sub;
      this.popAt = System.currentTimeMillis();
      if (sound) {
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.6F, 0.8F));
      }
   }

   // ---------------------------------------------------------------- HUD

   private boolean shouldShow() {
      return this.inQuest || this.bossFound;
   }

   private static String hpColor(double f) {
      return f < 0 ? "§a" : f > 0.66 ? "§a" : f > 0.33 ? "§e" : "§c";
   }

   private String shieldLine(String label, Att a, int hits, Att next) {
      StringBuilder sb = new StringBuilder("§7").append(label).append(" ").append(a.bold()).append(" §7♨").append(hits);
      String act = this.action(a);
      sb.append(act == null ? " §a✔" : " §c✘");
      if (next != null && c().showNext) {
         sb.append(" §8→ ").append(next.color).append(next.nice);
      }
      return sb.toString();
   }

   List<String> lines(boolean preview) {
      Config c = c();
      List<String> out = new ArrayList<>();
      if (preview && !this.bossFound) {
         out.add("§6§lInferno Demonlord IV" + (c.showTimer ? "  §e02:41" : ""));
         if (c.showHp) {
            out.add("§7HP §e18.2M§7/§a50M §8(36%)" + (c.showPhase ? " §7Phase §e2/3" : ""));
         }
         out.add("§7Shield §e§lAURIC §7♨5 §c✘" + (c.showNext ? " §8→ §bCrystal" : ""));
         if (c.showNext) {
            out.add("§7Next §b§lCRYSTAL §8- §7Swap to §fDeathripper Dagger");
         }
         out.add("§7Do §7Right-click §fFiredust Dagger");
         if (c.showDaggers) {
            out.add("§7Daggers §fTwilight §8[§bCrystal§8] §fFiredust §8[§8Ashen§8]");
         }
         if (c.showDemons) {
            out.add("§7Quazii §f§lSPIRIT §7♨3  §7Typhoeus §8§lASHEN §7♨8");
         }
         if (c.showPillar) {
            out.add("§6Fire Pillar §e3s §7(8 hits)");
         }
         if (c.showGummy) {
            out.add("§7Gummy Bear §a42:10");
         }
         return out;
      }
      if (this.bossFound) {
         out.add("§6§lInferno Demonlord" + (this.tier.isEmpty() ? "" : " " + this.tier) + (c.showTimer && !this.timer.isEmpty() ? "  §e" + this.timer : ""));
         if (c.showHp && !this.hp.isEmpty()) {
            String col = hpColor(this.hpFrac);
            out.add("§7HP " + col + this.hp + (this.maxHp.isEmpty() ? "" : "§7/§a" + this.maxHp)
               + (this.hpFrac >= 0 ? String.format(Locale.ROOT, " §8(%d%%)", Math.round(this.hpFrac * 100)) : "")
               + (c.showPhase && !this.phase().isEmpty() ? " §7Phase " + this.phase() : ""));
         }
      } else {
         out.add("§6§lInferno Demonlord §7- spawn the boss");
      }
      Target b = this.boss;
      if (b != null && b.att != null) {
         Att n = this.next(b);
         out.add(this.shieldLine("Shield", b.att, b.hits, n));
         if (c.showNext && n != null) {
            String na = this.action(n);
            out.add("§7Next " + n.bold() + (na == null ? " §8- §aready" : " §8- " + na));
         }
      }
      Target t = this.lastNearest;
      if (t != null && t.att != null) {
         String act = this.action(t.att);
         out.add(act == null ? "§a§l✔ §aAttuned to " + t.att.color + t.att.nice : "§7Do " + act);
      }
      if (c.showDaggers && (this.daggerAtt[0] != null || this.daggerAtt[1] != null)) {
         StringBuilder sb = new StringBuilder("§7Daggers");
         for (int l = 0; l < 2; l++) {
            if (this.daggerAtt[l] != null) {
               Att a = this.daggerAtt[l];
               sb.append(this.heldLine == l ? " §f§n" : " §f").append(LINE_NAMES[l]).append("§r §8[").append(a.color).append(a.nice).append("§8]");
            }
         }
         out.add(sb.toString());
      }
      if (c.showDemons && !this.demons.isEmpty()) {
         StringBuilder sb = new StringBuilder();
         for (Target d : this.demons) {
            if (sb.length() > 0) {
               sb.append("  ");
            }
            sb.append("§7").append(d.name);
            if (!c.demonAttunements) {
               continue;
            } else if (d.att != null) {
               sb.append(" ").append(d.att.bold()).append(" §7♨").append(d.hits);
            } else {
               sb.append(" §8immune");
            }
         }
         out.add(sb.toString());
      }
      if (c.showPillar && !this.pillar.isEmpty()) {
         out.add("§6Fire Pillar §e" + this.pillar);
      }
      if (c.showGummy && GummyBear.INSTANCE.isEnabled()) {
         long ms = GummyBear.INSTANCE.remainingMs();
         out.add("§7Gummy Bear " + (ms > 0 ? (ms < 5 * 60_000L ? "§c" : "§a") + GummyBear.fmt(ms) : "§cNone active"));
      }
      return out;
   }

   private int[] size(List<String> lines) {
      Font f = Minecraft.getInstance().font;
      int w = 0;
      for (String l : lines) {
         w = Math.max(w, Fonts.width(f, l));
      }
      return new int[]{w + HudStyle.padX() * 2, Math.max(1, lines.size()) * 10 + HudStyle.padY() * 2 - 1};
   }

   private void draw(GuiGraphicsExtractor g, List<String> lines) {
      Config c = c();
      Font f = Minecraft.getInstance().font;
      int[] sz = this.size(lines);
      if (c.background || HudStyle.themed()) {
         HudStyle.box(g, sz[0], sz[1], c.background ? c.opacity : 0, c.outline, c.transparent);
      }
      int y = HudStyle.padY();
      boolean first = true;
      for (String l : lines) {
         if (HudStyle.themed()) {
            HudStyle.text(g, f, l, HudStyle.padX(), y, 0xFFFFFFFF);
         } else {
            Fonts.text(g, f, l, HudStyle.padX(), y, 0xFFFFFFFF, c.textShadow);
         }
         if (first && c.divider && lines.size() > 1) {
            g.fill(HudStyle.padX(), y + 9, sz[0] - HudStyle.padX(), y + 10, 0x40FFFFFF);
         }
         first = false;
         y += 10;
      }
   }

   // ---------------------------------------------------------------- popup

   private static final String SAMPLE_TOP = "§lSWITCH TO §b§lCRYSTAL";
   private static final String SAMPLE_SUB = "§7Swap to §fDeathripper Dagger";

   private static int popW(String top, String sub) {
      Font f = Minecraft.getInstance().font;
      return Math.max(Fonts.width(f, top), (Fonts.width(f, sub) + 1) / 2);
   }

   private static final int POP_H = 15;

   private static int popDefX(int w, float s) {
      return Math.round((w - popW(SAMPLE_TOP, SAMPLE_SUB) * s) / 2.0F);
   }

   private static int popDefY(int h, float s) {
      return Math.round(h / 2.0F - 22 - POP_H * s);
   }

   private static void drawPop(GuiGraphicsExtractor g, String top, String sub, float a) {
      Font f = Minecraft.getInstance().font;
      int box = popW(SAMPLE_TOP, SAMPLE_SUB);
      int col = Math.max(8, Math.round(a * 255.0F)) << 24 | 0xFFFFFF;
      int tw = Fonts.width(f, top);
      Fonts.text(g, f, top, (box - tw) / 2, 0, col, true);
      if (!sub.isEmpty()) {
         g.pose().pushMatrix();
         g.pose().translate(box / 2.0F, 10.0F);
         g.pose().scale(0.5F, 0.5F);
         Fonts.text(g, f, sub, -Fonts.width(f, sub) / 2, 0, col, true);
         g.pose().popMatrix();
      }
   }

   private void renderPopup(GuiGraphicsExtractor g, int w, int h) {
      String top = this.popTop;
      if (top == null || this.popAt < 0L || !c().popup) {
         if (c().bigPillar && this.pillarSecs >= 0 && this.shouldShow()) {
            Config c = c();
            float s = c.popupScale;
            g.pose().pushMatrix();
            g.pose().translate(popDefX(w, s) + c.popupOffsetX, popDefY(h, s) + c.popupOffsetY);
            g.pose().scale(s, s);
            drawPop(g, "§6§lFIRE PILLAR §e§l" + this.pillarSecs + "s", "§7Pillar explodes - break it or move", 1.0F);
            g.pose().popMatrix();
         }
         return;
      }
      long dur = Math.round(c().popupSeconds * 1000.0);
      long age = System.currentTimeMillis() - this.popAt;
      if (age > dur) {
         this.popAt = -1L;
         return;
      }
      float a = Math.min(1.0F, Math.min(age, dur - age) / 200.0F);
      Config c = c();
      float s = c.popupScale;
      int x = popDefX(w, s) + c.popupOffsetX;
      int y = popDefY(h, s) + c.popupOffsetY;
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().scale(s, s);
      drawPop(g, top, this.popSub, a);
      g.pose().popMatrix();
   }

   private final class PopupElement implements Movable {
      @Override
      public String name() {
         return "Blaze Attunement Popup";
      }

      @Override
      public int x(int w, int h) {
         return popDefX(w, this.scale()) + c().popupOffsetX;
      }

      @Override
      public int y(int w, int h) {
         return popDefY(h, this.scale()) + c().popupOffsetY;
      }

      @Override
      public float scale() {
         return c().popupScale;
      }

      @Override
      public int baseWidth() {
         return popW(SAMPLE_TOP, SAMPLE_SUB);
      }

      @Override
      public int baseHeight() {
         return POP_H;
      }

      @Override
      public void set(int x, int y, float scale, int w, int h) {
         Config c = c();
         c.popupScale = scale;
         c.popupOffsetX = x - popDefX(w, scale);
         c.popupOffsetY = y - popDefY(h, scale);
      }

      @Override
      public void drawPreview(GuiGraphicsExtractor g) {
         drawPop(g, SAMPLE_TOP, SAMPLE_SUB, 1.0F);
      }

      @Override
      public void reset() {
         Config d = new Config();
         Config c = c();
         c.popupScale = d.popupScale;
         c.popupOffsetX = d.popupOffsetX;
         c.popupOffsetY = d.popupOffsetY;
      }

      @Override
      public void save() {
         c().save();
      }

      @Override
      public boolean visible() {
         return BlazeSlayer.this.isEnabled() && c().popup;
      }
   }

   // ---------------------------------------------------------------- config

   public static final class Config {
      private static Config instance;
      public boolean hud = true;
      public boolean showTimer = true;
      public boolean showHp = true;
      public boolean showNext = true;
      public boolean showDaggers = true;
      public boolean showDemons = true;
      public boolean showPillar = true;
      public boolean showGummy = true;
      public boolean showPhase = true;
      public boolean firePits = true;
      public boolean bigPillar = true;
      public boolean hideWarnings = true;
      /** Attunement popups / HUD for the boss's demons (Quazii / Typhoeus); off: main boss only. */
      public boolean demonAttunements = true;
      public boolean clearView = false;
      public boolean divider = true;
      public boolean background = true;
      public int opacity = 60;
      public boolean outline = true;
      /** No box or outline, just the content. */
      public boolean transparent = false;
      public boolean textShadow = true;
      public HudPos pos = new HudPos(0.02F, 0.30F);
      public boolean popup = true;
      public boolean popupSound = true;
      public int earlyHits = 2;
      public boolean earlySound = false;
      public float popupSeconds = 1.5F;
      public float popupScale = 3.0F;
      public int popupOffsetX = 0;
      public int popupOffsetY = 0;
      public boolean autoDagger = false;
      public int autoDaggerDelay = 150;
      public double autoDaggerRange = 6.0;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("blazeslayer", Config.class, Config::new);
            if (instance.pos == null) {
               instance.pos = new Config().pos;
            }
            if (instance.popupScale <= 0.0F) {
               instance.popupScale = 3.0F;
            }
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("blazeslayer", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Blaze Slayer", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Attunement Popup"));
         this.rows.add(new Toggle("Centre-screen switch popup", () -> c.popup, v -> c.popup = v));
         this.rows.add(new Toggle("Popup sound", () -> c.popupSound, v -> c.popupSound = v));
         this.rows.add(new Toggle("Demon attunements (Quazii / Typhoeus)", () -> c.demonAttunements, v -> c.demonAttunements = v));
         this.rows.add(new Slider("Early warning at hits left", 0.0, 7.0, 1.0, () -> c.earlyHits, v -> c.earlyHits = (int)Math.round(v),
            v -> Math.round(v) == 0 ? "Off" : String.valueOf(Math.round(v))));
         this.rows.add(new Toggle("Early warning sound", () -> c.earlySound, v -> c.earlySound = v));
         this.rows.add(new Slider("Popup time", 0.5, 5.0, 0.25, () -> c.popupSeconds, v -> c.popupSeconds = (float)v, v -> String.format(Locale.ROOT, "%.2fs", v)));
         this.rows.add(new Link("Move / resize popup", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Link("Test popup", () -> "Test", () -> {
            INSTANCE.pop("§lSWITCH TO " + Att.AURIC.bold(), "§7Right-click §f" + INSTANCE.daggerName[1], c.popupSound);
            return null;
         }));
         this.rows.add(new Header("Auto Dagger"));
         this.rows.add(new Toggle("Auto swap / attune dagger", () -> c.autoDagger, v -> c.autoDagger = v));
         this.rows.add(new Slider("Swap delay", 0.0, 400.0, 10.0, () -> c.autoDaggerDelay, v -> c.autoDaggerDelay = (int)Math.round(v), v -> Math.round(v) + "ms"));
         this.rows.add(new Slider("Range", 2.0, 12.0, 0.5, () -> c.autoDaggerRange, v -> c.autoDaggerRange = v, v -> String.format(Locale.ROOT, "%.1f blocks", v)));
         this.rows.add(new Header("Fight helpers"));
         this.rows.add(new Toggle("Fire Pits warning (T3/T4)", () -> c.firePits, v -> c.firePits = v));
         this.rows.add(new Toggle("Big Fire Pillar timer", () -> c.bigPillar, v -> c.bigPillar = v));
         this.rows.add(new Toggle("Hide wrong-attunement chat", () -> c.hideWarnings, v -> c.hideWarnings = v));
         this.rows.add(new Toggle("Clear view (hide particles near boss)", () -> c.clearView, v -> c.clearView = v));
         this.rows.add(new Header("Blaze Slayer HUD"));
         this.rows.add(new Toggle("Show HUD", () -> c.hud, v -> c.hud = v));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Toggle("Boss timer", () -> c.showTimer, v -> c.showTimer = v));
         this.rows.add(new Toggle("Boss HP", () -> c.showHp, v -> c.showHp = v));
         this.rows.add(new Toggle("Boss phase", () -> c.showPhase, v -> c.showPhase = v));
         this.rows.add(new Toggle("Next attunement", () -> c.showNext, v -> c.showNext = v));
         this.rows.add(new Toggle("Dagger attunements", () -> c.showDaggers, v -> c.showDaggers = v));
         this.rows.add(new Toggle("Demons (Quazii / Typhoeus)", () -> c.showDemons, v -> c.showDemons = v));
         this.rows.add(new Toggle("Fire Pillar timer", () -> c.showPillar, v -> c.showPillar = v));
         this.rows.add(new Toggle("Gummy Bear time", () -> c.showGummy, v -> c.showGummy = v));
         this.rows.add(new Toggle("Title divider", () -> c.divider, v -> c.divider = v));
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
