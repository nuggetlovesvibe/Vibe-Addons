package com.vibeaddons.features.partyslayer;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.Bubble;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.PartyTracker;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Party Slayer Alert: scans entities for slayer bosses, reads the boss's name tags (boss name, tier, "<Name>'s SLAYER BOSS" or "Spawned by"),
 * and when the owner is in your party (or on your name list) alerts you and highlights the boss with ESP and a
 * tracer (direct line or a walking path).
 */
public final class PartySlayer extends Feature {
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_NON_NAME = java.util.regex.Pattern.compile("[^A-Za-z0-9_]+");
   public static final PartySlayer INSTANCE = new PartySlayer();
   /** "INinoI's SLAYER BOSS", possibly with a rank: everything before "'s SLAYER BOSS". */
   private static final Pattern OWNER_TAG = Pattern.compile("^(.{1,40}?)['’]s\\s+SLAYER BOSS", Pattern.CASE_INSENSITIVE);
   private static final Pattern TIER = Pattern.compile("\\b([IVX]{1,4})\\b");
   private static final String[] BOSSES = {
      "Revenant Horror", "Atoned Horror", "Tarantula Broodfather", "Conjoined Brood", "Sven Packmaster", "Voidgloom Seraph",
      "Inferno Demonlord", "Riftstalker Bloodfiend", "Bloodfiend"
   };
   /** Slayer minibosses for every slayer, all tiers. */
   private static final String[] MINIBOSSES = {
      "Revenant Sycophant", "Revenant Champion", "Deformed Revenant", "Atoned Champion", "Atoned Revenant",
      "Tarantula Vermin", "Tarantula Beast", "Mutant Tarantula",
      "Pack Enforcer", "Sven Follower", "Sven Alpha",
      "Voidling Devotee", "Voidling Radical", "Voidcrazed Maniac",
      "Flare Demon", "Kindleheart Demon", "Burningsoul Demon"
   };
   /** Party chat coords from another Vibe Addons user: "x: 1 y: 2 z: 3 | Revenant Horror 4". */
   private static final Pattern SHARED = Pattern.compile(
      "^Party > (?:\\[[^]]+] ?)?(\\w{1,16}): x: (-?\\d+),? y: (-?\\d+),? z: (-?\\d+) \\| (.+)$");
   static final String[] WHOSE = {"Mine + party", "Party only", "Everyone's"};
   static final int WHOSE_ME_AND_PARTY = 0;
   static final int WHOSE_PARTY = 1;
   static final int WHOSE_EVERYONE = 2;
   static final String[] TRACER = {"Off", "Direct", "Path finding"};
   static final int TRACER_OFF = 0;
   static final int TRACER_DIRECT = 1;
   static final int TRACER_PATH = 2;

   static final class Boss {
      final int standId;
      final String owner;
      String name;
      Entity mob;
      Vec3 last;
      List<Vec3> path;
      long expires;
      BlockPos pathFrom;
      BlockPos pathTo;

      Boss(int standId, String owner) {
         this.standId = standId;
         this.owner = owner;
      }
   }

   private final Map<Integer, Boss> bosses = new HashMap<>();
   /** Bosses a party member shared in party chat, by lower-case owner (may be out of render distance). */
   private final Map<String, Boss> remote = new HashMap<>();
   private final Set<Integer> shared = new HashSet<>();
   private final List<Entity> minis = new ArrayList<>();
   private final Set<Integer> announced = new HashSet<>();
   private final Set<Integer> debugged = new HashSet<>();
   private String[] extraSplit = new String[0];
   private String extraSplitFor;
   private final Bubble bubble = new Bubble("☠", () -> c().bubble, () -> c().bubblePos);

   private PartySlayer() {
      super("partyslayer", "Party Slayer Alert", "Alert, ESP and tracer for your party's slayer bosses", Category.SLAYERS, false);
   }

   @Override
   public String icon() {
      return "☠";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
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
      HudPos bdef = new HudPos();
      bdef.copy(new Config().bubblePos);
      this.bubble.register("Party Slayer Bubble", "party_slayer_bubble", () -> this.isEnabled() && c().bubbleOn, () -> c().save(),
         "Steve's boss spawned!", "Revenant Horror V", bdef);
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         PartyTracker.wanted = this.isEnabled() && c().whose != WHOSE_EVERYONE || com.vibeaddons.features.dungeons.AutoRequeue.INSTANCE.isEnabled()
            || com.vibeaddons.features.partyfinder.PartyRequirements.INSTANCE.isEnabled() || com.vibeaddons.features.partyfinder.PartyBlacklist.INSTANCE.isEnabled()
            || com.vibeaddons.features.partyfinder.PartyQueueDisplay.INSTANCE.isEnabled();
         if (!this.isEnabled() || mc.player == null || mc.level == null) {
            this.bosses.clear();
            this.remote.clear();
            this.minis.clear();
            return;
         }
         if (mc.player.tickCount % 5 == 0) {
            // No slayer bosses in dungeons, only a lot of name tags to read.
            if (com.vibeaddons.core.util.Dungeon.inDungeon()) {
               this.bosses.clear();
               this.minis.clear();
            } else {
               this.scan(mc);
            }
            long now = System.currentTimeMillis();
            this.remote.values().removeIf(b -> now > b.expires);
         }
         if (c().tracerMode == TRACER_PATH && mc.player.tickCount % 10 == 0) {
            for (Boss b : this.bosses.values()) {
               this.updatePath(mc, b);
            }
            for (Boss b : this.remote.values()) {
               this.updatePath(mc, b);
            }
         }
      });
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled() && c().readShared) {
            String plain = Skyblock.strip(message.getString()).trim();
            if (plain.startsWith("Party > ")) {
               this.onShared(plain);
            }
         }
      });
      SafeEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
   }

   // ---------------------------------------------------------------- detection

   boolean tracked(String name, String self) {
      Config c = c();
      if (c.whose == WHOSE_EVERYONE) {
         return true;
      }
      if (name.equalsIgnoreCase(self)) {
         return c.whose == WHOSE_ME_AND_PARTY;
      }
      for (String m : PartyTracker.MEMBERS) {
         if (m.equalsIgnoreCase(name)) {
            return true;
         }
      }
      if (!c.extraNames.equals(this.extraSplitFor)) {
         this.extraSplit = c.extraNames.trim().split("[,\\s]+");
         this.extraSplitFor = c.extraNames;
      }
      for (String n : this.extraSplit) {
         if (!n.isEmpty() && n.equalsIgnoreCase(name)) {
            return true;
         }
      }
      return false;
   }

   /** Name-tag text of an entity: armor stand names, text displays, or visible custom names. */
   private static String tagText(Entity e) {
      try {
         if (e instanceof ArmorStand s && s.hasCustomName()) {
            return com.vibeaddons.core.util.PlainText.name(s);
         }
         if (e instanceof Display.TextDisplay t && t.textRenderState() != null) {
            return com.vibeaddons.core.util.PlainText.tag(t);
         }
         if (e.hasCustomName() && e.isCustomNameVisible()) {
            return com.vibeaddons.core.util.PlainText.name(e);
         }
      } catch (Throwable ignored) {
      }
      return null;
   }

   private void scan(Minecraft mc) {
      String self = mc.player.getName().getString();
      Set<Integer> alive = new HashSet<>();
      List<Entity> tags = new ArrayList<>();
      List<String> texts = new ArrayList<>();
      for (Entity e : mc.level.entitiesForRendering()) {
         String t = tagText(e);
         if (t != null && !t.isEmpty()) {
            tags.add(e);
            texts.add(t);
         }
      }
      for (int i = 0; i < tags.size(); i++) {
         String text = texts.get(i);
         String lower = text.toLowerCase(Locale.ROOT);
         // Owner tag: "<Name>'s SLAYER BOSS" (current Hypixel) or "Spawned by: <Name>" (older).
         String names;
         Matcher m;
         if ((m = OWNER_TAG.matcher(text)).find()) {
            names = m.group(1);
         } else if (lower.contains("spawned by")) {
            names = text.substring(lower.indexOf("spawned by") + 10);
         } else {
            continue;
         }
         Entity s = tags.get(i);
         // Any word that is a tracked name (survives ranks, symbols and odd formatting), else the last word (the name after any rank).
         String owner = null;
         boolean track = false;
         for (String word : RX_NON_NAME.split(names)) {
            if (word.isEmpty()) {
               continue;
            }
            if (this.tracked(word, self)) {
               owner = word;
               track = true;
               break;
            }
            owner = word;
         }
         final String ownerName = owner == null ? "?" : owner;
         String bossName = bossName(tags, texts, s);
         if (c().debug && this.debugged.add(s.getId())) {
            Chat.mod("§7Found §f" + (bossName == null ? "boss" : bossName) + " §7of §f" + ownerName
               + (track ? " §a(tracked)" : " §c(not tracked, party: "
                  + (PartyTracker.MEMBERS.isEmpty() ? "empty" : String.join(", ", PartyTracker.MEMBERS)) + ")"));
         }
         if (ownerName.equalsIgnoreCase(self) && bossName != null && c().shareCoords && PartyTracker.inParty
            && PartyTracker.MEMBERS.size() > 1 && this.shared.add(s.getId())) {
            Entity mob = findMob(mc, s);
            BlockPos at = mob != null ? mob.blockPosition() : BlockPos.containing(s.position().add(0.0, -2.0, 0.0));
            Chat.command("pc x: " + at.getX() + " y: " + at.getY() + " z: " + at.getZ() + " | " + arabicTier(bossName));
         }
         if (!track) {
            continue;
         }
         this.remote.remove(ownerName.toLowerCase(Locale.ROOT));
         alive.add(s.getId());
         Boss b = this.bosses.computeIfAbsent(s.getId(), id -> new Boss(id, ownerName));
         if (b.name == null) {
            b.name = bossName;
         }
         if (b.mob == null || b.mob.isRemoved()) {
            b.mob = findMob(mc, s);
         }
         b.last = s.position();
         if (this.announced.add(s.getId())) {
            this.announce(b);
         }
      }
      this.bosses.keySet().retainAll(alive);
      this.minis.clear();
      if (c().miniTracers) {
         for (int i = 0; i < tags.size(); i++) {
            String t = texts.get(i);
            for (String mini : MINIBOSSES) {
               if (t.contains(mini)) {
                  Entity mob = findMob(mc, tags.get(i));
                  if (mob != null && !this.minis.contains(mob)) {
                     this.minis.add(mob);
                  }
                  break;
               }
            }
         }
      }
      if (this.shared.size() > 64) {
         this.shared.retainAll(alive);
      }
      if (this.announced.size() > 256) {
         this.announced.retainAll(alive);
      }
      if (this.debugged.size() > 256) {
         this.debugged.clear();
      }
   }

   private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};

   /** "Revenant Horror IV" -> "Revenant Horror 4". */
   static String arabicTier(String name) {
      int sp = name.lastIndexOf(' ');
      if (sp > 0) {
         String t = name.substring(sp + 1);
         for (int i = 0; i < ROMAN.length; i++) {
            if (ROMAN[i].equals(t)) {
               return name.substring(0, sp + 1) + (i + 1);
            }
         }
      }
      return name;
   }

   /** A party member's shared boss coords: waypoint, tracer and alert even when it's out of render distance. */
   private void onShared(String line) {
      Matcher m = SHARED.matcher(line);
      Minecraft mc = Minecraft.getInstance();
      if (!m.find() || mc.player == null) {
         return;
      }
      String owner = m.group(1);
      if (owner.equalsIgnoreCase(mc.player.getName().getString())) {
         return;
      }
      for (Boss local : this.bosses.values()) {
         if (local.owner.equalsIgnoreCase(owner)) {
            return;
         }
      }
      int x = Integer.parseInt(m.group(2));
      int y = Integer.parseInt(m.group(3));
      int z = Integer.parseInt(m.group(4));
      Boss b = new Boss(-1, owner);
      b.name = m.group(5).trim();
      b.last = new Vec3(x + 0.5, y + 2.5, z + 0.5);
      b.expires = System.currentTimeMillis() + 240000L;
      boolean fresh = this.remote.put(owner.toLowerCase(Locale.ROOT), b) == null;
      if (fresh) {
         this.announce(b);
      }
   }

   /** /vibe slayerdebug: every name tag within 20 blocks, the party list, and what the module makes of it. */
   public static void dump() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null) {
         return;
      }
      Chat.mod("§7Enabled: §f" + INSTANCE.isEnabled() + " §7Whose: §f" + WHOSE[c().whose] + " §7Party: §f"
         + (PartyTracker.MEMBERS.isEmpty() ? "empty" : String.join(", ", PartyTracker.MEMBERS)) + " §7Tracked bosses: §f" + INSTANCE.bosses.size());
      int n = 0;
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e == mc.player || e.distanceToSqr(mc.player) > 400.0) {
            continue;
         }
         String t = tagText(e);
         String raw = e.hasCustomName() ? Skyblock.strip(e.getCustomName().getString()) : null;
         if ((t == null || t.isEmpty()) && raw == null) {
            continue;
         }
         String line = "§8" + e.getClass().getSimpleName() + " §7" + (int)Math.sqrt(e.distanceToSqr(mc.player)) + "m §f" + (t != null ? t : raw);
         Chat.mod(line);
         if (++n >= 25) {
            Chat.mod("§7(stopped at 25)");
            break;
         }
      }
      if (n == 0) {
         Chat.mod("§7No name tags within 20 blocks.");
      }
   }

   /** The boss's own name tag ("☠ Revenant Horror IV 2M❤") sits within a couple of blocks of the "Spawned by" tag. */
   private static String bossName(List<Entity> tags, List<String> texts, Entity spawnedBy) {
      for (int i = 0; i < tags.size(); i++) {
         Entity o = tags.get(i);
         if (o == spawnedBy) {
            continue;
         }
         double dx = o.getX() - spawnedBy.getX();
         double dz = o.getZ() - spawnedBy.getZ();
         double dy = o.getY() - spawnedBy.getY();
         if (dx * dx + dz * dz < 4.0 && dy > -1.0 && dy < 2.5) {
            String n = texts.get(i);
            for (String b : BOSSES) {
               int at = n.indexOf(b);
               if (at >= 0) {
                  Matcher tier = TIER.matcher(n.substring(at + b.length()));
                  return tier.lookingAt() || tier.find() ? b + " " + tier.group(1) : b;
               }
            }
         }
      }
      return null;
   }

   /** The boss mob: the nearest living non-player entity just below the name tags. */
   private static Entity findMob(Minecraft mc, Entity tag) {
      Entity best = null;
      double bestD = 9.0;
      for (Entity e : mc.level.entitiesForRendering()) {
         if (!(e instanceof LivingEntity) || e instanceof ArmorStand || e instanceof Player || e.isRemoved()) {
            continue;
         }
         double dx = e.getX() - tag.getX();
         double dz = e.getZ() - tag.getZ();
         double dy = tag.getY() - e.getY();
         if (dy < -1.0 || dy > 4.0) {
            continue;
         }
         double d = dx * dx + dz * dz;
         if (d < bestD) {
            bestD = d;
            best = e;
         }
      }
      return best;
   }

   private void announce(Boss b) {
      Config c = c();
      Minecraft mc = Minecraft.getInstance();
      String boss = b.name == null ? "Slayer boss" : b.name;
      if (c.bubbleOn) {
         this.bubble.show(b.owner + "'s boss spawned!", boss);
      }
      if (c.title) {
         mc.gui.hud.setTimes(0, 40, 10);
         mc.gui.hud.setTitle(Component.literal("§c§l" + b.owner + "'s boss!"));
         mc.gui.hud.setSubtitle(Component.literal("§f" + boss));
      }
      if (c.chat) {
         Chat.mod("§c" + b.owner + "§7's §f" + boss + " §7spawned" + (mc.player == null || b.last == null ? "" :
            " §8(" + (b.standId < 0 ? (int)Math.floor(b.last.x) + ", " + (int)Math.floor(b.last.y - 2.5) + ", " + (int)Math.floor(b.last.z) + ", " : "")
            + (int)Math.sqrt(mc.player.position().distanceToSqr(b.last)) + "m away)"));
      }
      if (c.sound) {
         mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.4F, 0.8F));
      }
   }

   // ---------------------------------------------------------------- path finding

   private void updatePath(Minecraft mc, Boss b) {
      Vec3 target = b.mob != null && !b.mob.isRemoved() ? b.mob.position() : b.last == null ? null : b.last.add(0.0, -2.0, 0.0);
      if (target == null) {
         b.path = null;
         return;
      }
      BlockPos from = mc.player.blockPosition();
      BlockPos to = BlockPos.containing(target);
      if (b.path != null && from.equals(b.pathFrom) && to.closerThan(b.pathTo, 1.5)) {
         return;
      }
      b.pathFrom = from;
      b.pathTo = to;
      b.path = PathFinder.find(mc.level, from, to, 3000);
   }

   /** Small A* over walkable blocks: 8 directions, step up 1, drop up to 3. */
   static final class PathFinder {
      private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

      static final class Node implements Comparable<Node> {
         final long key;
         final int x;
         final int y;
         final int z;
         final double g;
         final double f;
         final Node parent;

         Node(int x, int y, int z, double g, double h, Node parent) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.key = BlockPos.asLong(x, y, z);
            this.g = g;
            this.f = g + h;
            this.parent = parent;
         }

         @Override
         public int compareTo(Node o) {
            return Double.compare(this.f, o.f);
         }
      }

      static boolean solid(ClientLevel l, BlockPos.MutableBlockPos p) {
         return !l.getBlockState(p).getCollisionShape(l, p).isEmpty();
      }

      static boolean open(ClientLevel l, BlockPos.MutableBlockPos p, int x, int y, int z) {
         return !solid(l, p.set(x, y, z)) && !solid(l, p.set(x, y + 1, z));
      }

      static boolean standable(ClientLevel l, BlockPos.MutableBlockPos p, int x, int y, int z) {
         return open(l, p, x, y, z) && solid(l, p.set(x, y - 1, z));
      }

      static double h(int x, int y, int z, BlockPos t) {
         double dx = x - t.getX();
         double dy = y - t.getY();
         double dz = z - t.getZ();
         return Math.sqrt(dx * dx + dy * dy + dz * dz);
      }

      /** Path as block-centre points, or the best partial path toward the target; null if nothing found. */
      static List<Vec3> find(ClientLevel l, BlockPos from, BlockPos to, int limit) {
         BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
         PriorityQueue<Node> open = new PriorityQueue<>();
         Map<Long, Double> best = new HashMap<>();
         Node start = new Node(from.getX(), from.getY(), from.getZ(), 0.0, h(from.getX(), from.getY(), from.getZ(), to), null);
         open.add(start);
         best.put(start.key, 0.0);
         Node closest = start;
         double closestH = start.f;
         int n = 0;
         while (!open.isEmpty() && n++ < limit) {
            Node cur = open.poll();
            if (cur.g > best.getOrDefault(cur.key, Double.MAX_VALUE)) {
               continue;
            }
            double ch = h(cur.x, cur.y, cur.z, to);
            if (ch < closestH) {
               closestH = ch;
               closest = cur;
            }
            if (ch < 1.8) {
               return points(cur);
            }
            for (int[] d : DIRS) {
               int nx = cur.x + d[0];
               int nz = cur.z + d[1];
               if (d[0] != 0 && d[1] != 0 && (!open(l, p, cur.x + d[0], cur.y, cur.z) || !open(l, p, cur.x, cur.y, cur.z + d[1]))) {
                  continue;
               }
               int ny = Integer.MIN_VALUE;
               if (standable(l, p, nx, cur.y, nz)) {
                  ny = cur.y;
               } else if (open(l, p, cur.x, cur.y + 1, cur.z) && standable(l, p, nx, cur.y + 1, nz)) {
                  ny = cur.y + 1;
               } else if (open(l, p, nx, cur.y, nz)) {
                  for (int drop = 1; drop <= 3; drop++) {
                     if (standable(l, p, nx, cur.y - drop, nz)) {
                        ny = cur.y - drop;
                        break;
                     }
                  }
               }
               if (ny == Integer.MIN_VALUE) {
                  continue;
               }
               double g = cur.g + (d[0] != 0 && d[1] != 0 ? 1.414 : 1.0) + (ny != cur.y ? 0.5 : 0.0);
               long key = BlockPos.asLong(nx, ny, nz);
               if (g < best.getOrDefault(key, Double.MAX_VALUE)) {
                  best.put(key, g);
                  open.add(new Node(nx, ny, nz, g, h(nx, ny, nz, to), cur));
               }
            }
         }
         return closest == start ? null : points(closest);
      }

      private static List<Vec3> points(Node end) {
         List<Vec3> out = new ArrayList<>();
         for (Node n = end; n != null; n = n.parent) {
            out.add(0, new Vec3(n.x + 0.5, n.y + 0.1, n.z + 0.5));
         }
         return out;
      }
   }

   // ---------------------------------------------------------------- rendering

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      Config c = c();
      if (!this.isEnabled() || mc.player == null || this.bosses.isEmpty() && this.remote.isEmpty() && this.minis.isEmpty()) {
         return;
      }
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      int espColor = Palette.argb(c.color);
      int fillColor = Palette.argb(c.fillColor, 0.0F, c.fillOpacity / 100.0F);
      int tracerColor = Palette.argb(c.tracerColor);
      Vec3 eye = mc.player.getEyePosition(pt);
      Vec3 start = eye.add(mc.player.getViewVector(pt).scale(0.6));
      if (c.miniTracers) {
         int mc2 = Palette.argb(c.miniColor);
         for (Entity e : this.minis) {
            if (e.isRemoved()) {
               continue;
            }
            Vec3 p = e.getPosition(pt);
            AABB box = e.getBoundingBox().move(p.subtract(e.position()));
            WorldBoxes.outline(ctx, box, mc2, c.lineWidth, c.throughWalls);
            WorldBoxes.line(ctx, start, box.getCenter(), mc2, c.tracerWidth, true);
         }
      }
      List<Boss> all = new ArrayList<>(this.bosses.values());
      all.addAll(this.remote.values());
      for (Boss b : all) {
         AABB box;
         if (b.mob != null && !b.mob.isRemoved()) {
            Vec3 p = b.mob.getPosition(pt);
            box = b.mob.getBoundingBox().move(p.subtract(b.mob.position()));
         } else if (b.last != null) {
            Vec3 t = b.last.add(0.0, -1.5, 0.0);
            box = new AABB(t.add(-0.4, -0.9, -0.4), t.add(0.4, 0.9, 0.4));
         } else {
            continue;
         }
         if (c.filled) {
            WorldBoxes.filled(ctx, box, fillColor, c.throughWalls);
         }
         if (c.box) {
            WorldBoxes.outline(ctx, box, espColor, c.lineWidth, c.throughWalls);
         }
         if (c.wires) {
            wires(ctx, box, espColor, Math.max(0.5F, c.lineWidth * 0.6F), c.throughWalls);
         }
         Vec3 target = box.getCenter();
         if (c.tracerMode == TRACER_DIRECT || c.tracerMode == TRACER_PATH && b.path == null) {
            WorldBoxes.line(ctx, start, target, tracerColor, c.tracerWidth, true);
         } else if (c.tracerMode == TRACER_PATH) {
            List<Vec3> path = b.path;
            Vec3 prev = null;
            for (Vec3 pnt : path) {
               if (prev != null) {
                  WorldBoxes.line(ctx, prev, pnt, tracerColor, c.tracerWidth, c.throughWalls);
               }
               prev = pnt;
            }
            if (prev != null && prev.distanceToSqr(box.getCenter()) > 4.0) {
               WorldBoxes.line(ctx, prev, new Vec3(target.x, box.minY + 0.1, target.z), tracerColor, c.tracerWidth, c.throughWalls);
            }
         }
      }
   }

   /** Wireframe: a vertical and horizontal grid over every face of the box. */
   private static void wires(LevelRenderContext ctx, AABB box, int argb, float width, boolean xray) {
      int sx = Math.max(1, (int)Math.round(box.getXsize() / 0.5));
      int sy = Math.max(1, (int)Math.round(box.getYsize() / 0.5));
      int sz = Math.max(1, (int)Math.round(box.getZsize() / 0.5));
      for (int i = 1; i < sy; i++) {
         double y = box.minY + box.getYsize() * i / sy;
         WorldBoxes.outline(ctx, new AABB(box.minX, y, box.minZ, box.maxX, y, box.maxZ), argb, width, xray);
      }
      for (int i = 1; i < sx; i++) {
         double x = box.minX + box.getXsize() * i / sx;
         WorldBoxes.line(ctx, new Vec3(x, box.minY, box.minZ), new Vec3(x, box.maxY, box.minZ), argb, width, xray);
         WorldBoxes.line(ctx, new Vec3(x, box.minY, box.maxZ), new Vec3(x, box.maxY, box.maxZ), argb, width, xray);
      }
      for (int i = 1; i < sz; i++) {
         double z = box.minZ + box.getZsize() * i / sz;
         WorldBoxes.line(ctx, new Vec3(box.minX, box.minY, z), new Vec3(box.minX, box.maxY, z), argb, width, xray);
         WorldBoxes.line(ctx, new Vec3(box.maxX, box.minY, z), new Vec3(box.maxX, box.maxY, z), argb, width, xray);
      }
   }

   static void test() {
      Boss b = new Boss(-1, "Steve");
      b.name = "Revenant Horror V";
      INSTANCE.announce(b);
   }

   // ---------------------------------------------------------------- config + settings

   public static final class Config {
      private static Config instance;
      /** 0 = mine + party, 1 = party only, 2 = everyone's. */
      public int whose = 0;
      public String extraNames = "";
      public boolean debug = false;
      // ESP
      public boolean box = true;
      public boolean filled = false;
      public boolean wires = false;
      public boolean throughWalls = true;
      public int color = 12;
      public int fillColor = 12;
      public int fillOpacity = 30;
      public float lineWidth = 2.0F;
      // Tracer
      public int tracerMode = TRACER_DIRECT;
      public int tracerColor = 12;
      public float tracerWidth = 2.0F;
      // Alerts
      public boolean title = true;
      public boolean chat = true;
      public boolean bubbleOn = true;
      public boolean sound = true;
      // Party sharing + minibosses
      public boolean shareCoords = true;
      public boolean readShared = true;
      public boolean miniTracers = true;
      public int miniColor = 6;
      public Bubble.Style bubble = defaultStyle();
      public HudPos bubblePos = new HudPos(0.42F, 0.12F);

      private static Bubble.Style defaultStyle() {
         Bubble.Style s = new Bubble.Style();
         s.titleColor = 12;
         s.subColor = 15;
         return s;
      }

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("partyslayer", Config.class, Config::new);
            if (instance.bubble == null) instance.bubble = defaultStyle();
            if (instance.bubblePos == null) instance.bubblePos = new Config().bubblePos;
            if (instance.extraNames == null) instance.extraNames = "";
            if (instance.tracerMode < 0 || instance.tracerMode >= TRACER.length) instance.tracerMode = TRACER_DIRECT;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("partyslayer", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Party Slayer Alert", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Whose bosses"));
         this.rows.add(new Dropdown("Whose bosses", WHOSE, () -> c.whose, v -> c.whose = v));
         this.rows.add(new TextInput("Extra player names", "Name1, Name2", 200, () -> c.extraNames, v -> c.extraNames = v));
         this.rows.add(new Link("Party right now", () -> PartyTracker.MEMBERS.isEmpty() ? "none" : String.join(", ", PartyTracker.MEMBERS), () -> null));
         this.rows.add(new Link("Check party list", () -> "Refresh", () -> {
            Chat.command("party list");
            return null;
         }));
         this.rows.add(new Header("ESP"));
         this.rows.add(new Toggle("Box outline", () -> c.box, v -> c.box = v));
         this.rows.add(new Toggle("Filled in", () -> c.filled, v -> c.filled = v));
         this.rows.add(new Toggle("Wires", () -> c.wires, v -> c.wires = v));
         this.rows.add(new Toggle("Through walls", () -> c.throughWalls, v -> c.throughWalls = v));
         this.rows.add(new ColorPicker("Outline colour", () -> c.color, v -> c.color = v));
         this.rows.add(new ColorPicker("Fill colour", () -> c.fillColor, v -> c.fillColor = v));
         this.rows.add(new Slider("Fill opacity", 5.0, 100.0, 5.0, () -> c.fillOpacity, v -> c.fillOpacity = (int)v, v -> (int)v + "%"));
         this.rows.add(new Slider("Outline thickness", 0.5, 6.0, 0.5, () -> c.lineWidth, v -> c.lineWidth = (float)v, v -> String.format("%.1f", v)));
         this.rows.add(new Header("Tracer"));
         this.rows.add(new Dropdown("Tracer", TRACER, () -> c.tracerMode, v -> c.tracerMode = v));
         this.rows.add(new ColorPicker("Tracer colour", () -> c.tracerColor, v -> c.tracerColor = v));
         this.rows.add(new Slider("Tracer thickness", 0.5, 6.0, 0.5, () -> c.tracerWidth, v -> c.tracerWidth = (float)v, v -> String.format("%.1f", v)));
         this.rows.add(new Header("Alerts"));
         this.rows.add(new Toggle("Title on screen", () -> c.title, v -> c.title = v));
         this.rows.add(new Toggle("Chat message", () -> c.chat, v -> c.chat = v));
         this.rows.add(new Toggle("Bubble notification", () -> c.bubbleOn, v -> c.bubbleOn = v));
         this.rows.add(new Toggle("Sound", () -> c.sound, v -> c.sound = v));
         this.rows.add(new Header("Party coords"));
         this.rows.add(new Toggle("Post my boss coords in party chat", () -> c.shareCoords, v -> c.shareCoords = v));
         this.rows.add(new Toggle("Waypoint from party coords", () -> c.readShared, v -> c.readShared = v));
         this.rows.add(new Header("Minibosses"));
         this.rows.add(new Toggle("Miniboss tracers", () -> c.miniTracers, v -> c.miniTracers = v));
         this.rows.add(new ColorPicker("Miniboss colour", () -> c.miniColor, v -> c.miniColor = v));
         this.rows.add(new Link("Test alert", () -> "Test", () -> {
            PartySlayer.test();
            return null;
         }));
         this.rows.add(new Link("Move / resize bubble", () -> "Edit GUI", () -> new com.vibeaddons.core.hud.HudEditorScreen(this)));
         Bubble.rows(this, this.rows, c.bubble);
         this.rows.add(new Header("Troubleshooting"));
         this.rows.add(new Toggle("Say in chat when a boss is found", () -> c.debug, v -> c.debug = v));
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
