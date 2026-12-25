package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.F7;
import com.vibeaddons.core.util.SecretEvents;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.dungeons.map.DungeonScan;
import com.vibeaddons.features.dungeons.map.RoomDb;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/**
 * Dungeon Recap: a chat summary when the run ends. Rooms each player cleared (alone or together), puzzles, deaths, your
 * secrets against the team's, your best room times and the time the server lost to lag.
 */
public final class DungeonRecap extends Feature {
   public static final DungeonRecap INSTANCE = new DungeonRecap();
   private static final String ID = "dungeonrecap";
   private static final Pattern START = Pattern.compile("^\\[NPC] Mort: Here, I found this map when I first entered the dungeon\\.$");
   private static final Pattern END = Pattern.compile("^☠ Defeated .+ in 0?[\\dhms ]+?\\s*(?:\\(NEW RECORD!\\))?$");
   private static final Pattern DEATH = Pattern.compile("^☠ (?:You were|(\\w{1,16})) .+?(?: and became a ghost)?\\.$");
   private static final Pattern SOLVED = Pattern.compile("^PUZZLE SOLVED! (\\w{1,16}) .+$");
   private static final Pattern ROOM_SECRETS = Pattern.compile("(\\d+)/(\\d+) Secrets");
   private static final Pattern TEAM_SECRETS = Pattern.compile("^Secrets Found: (\\d+)$");
   /** The map shows a checkmark a little late, so someone who just left the room still counts. */
   private static final long LEAVE_GRACE_MS = 3000L;
   /** The action bar's secret count follows the pickup by at most this. */
   private static final long SECRET_MS = 2000L;

   static final class Stats {
      final List<String> solo = new ArrayList<>();
      final List<String> together = new ArrayList<>();
      int puzzles;
      int deaths;
   }

   private record Best(String room, long ms, long before) {
   }

   private final Map<String, Stats> players = new LinkedHashMap<>();
   /** Room -> player -> last time they were seen in it. */
   private final Map<DungeonScan.Unique, Map<String, Long>> seen = new IdentityHashMap<>();
   private final Map<DungeonScan.Unique, Long> entered = new IdentityHashMap<>();
   private final Set<DungeonScan.Unique> cleared = new HashSet<>();
   private final List<Best> bests = new ArrayList<>();
   private Object level;
   private long startMs;
   /** Server tick the run began at, -1 when you joined it late (the lag can't be known then). */
   private long startTicks;
   private long printAt = -1L;
   private long endMs;
   private long endTicks;
   private int mySecrets;
   private int teamSecrets;
   private long mySecretAt;
   private DungeonScan.Unique secretRoom;
   private int secretCount = -1;

   private DungeonRecap() {
      super(ID, "Dungeon Recap", "Chat summary after a run: who cleared which rooms, secrets, deaths, best room times and lag", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "☰";
   }

   @Override
   public int iconColor() {
      return 0xFFFFA94D;
   }

   /** Who died in this chat line ("You" for yourself), or null. */
   static String died(String line) {
      Matcher m = DEATH.matcher(line);
      return !m.matches() ? null : m.group(1) == null ? "You" : m.group(1);
   }

   static boolean isEnd(String line) {
      return END.matcher(line).matches();
   }

   /** Milliseconds the server fell behind 20 ticks a second. */
   static long lagMs(long ms, long ticks) {
      return Math.max(0L, ms - ticks * 50L);
   }

   static String time(long ms) {
      double s = ms / 1000.0;
      return s < 60 ? String.format(Locale.ROOT, "%.1fs", s) : String.format(Locale.ROOT, "%dm %02ds", (long)s / 60, (long)s % 60);
   }

   private static String me() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player == null ? "" : mc.player.getGameProfile().name();
   }

   private Stats stats(String name) {
      return this.players.computeIfAbsent(name, k -> new Stats());
   }

   private void reset() {
      this.players.clear();
      this.seen.clear();
      this.entered.clear();
      this.cleared.clear();
      this.bests.clear();
      this.startMs = 0L;
      this.printAt = -1L;
      this.mySecrets = 0;
      this.teamSecrets = 0;
      this.mySecretAt = 0L;
      this.secretRoom = null;
      this.secretCount = -1;
   }

   @Override
   public void init() {
      SecretEvents.listen((kind, pos) -> this.mySecretAt = System.currentTimeMillis());
      ChatBus.listen((msg, overlay) -> {
         if (!this.isEnabled() || !Dungeon.inDungeon()) {
            return;
         }
         String s = Skyblock.strip(msg.getString()).trim();
         if (overlay) {
            this.secretBar(s);
         } else {
            this.chat(s);
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable ignored) {
         }
      });
   }

   private void chat(String s) {
      if (START.matcher(s).matches()) {
         this.startMs = System.currentTimeMillis();
         this.startTicks = F7.serverTicks();
         return;
      }
      if (this.startMs == 0L) {
         return;
      }
      if (isEnd(s)) {
         if (this.printAt < 0L) {
            this.endMs = System.currentTimeMillis();
            this.endTicks = F7.serverTicks();
            // After Hypixel's own summary.
            this.printAt = this.endMs + 2000L;
         }
         return;
      }
      String dead = died(s);
      if (dead != null) {
         this.stats(dead.equals("You") ? me() : dead).deaths++;
         return;
      }
      Matcher m = SOLVED.matcher(s);
      if (m.matches()) {
         this.stats(m.group(1)).puzzles++;
      }
   }

   /** Counts a step of the room's "3/5 Secrets" as yours when you're alone in the room or just collected one. */
   private void secretBar(String s) {
      Matcher m = ROOM_SECRETS.matcher(s);
      if (!m.find()) {
         return;
      }
      int found = Integer.parseInt(m.group(1));
      DungeonScan.Unique room = DungeonScan.currentRoom;
      if (room == null || room != this.secretRoom) {
         this.secretRoom = room;
         this.secretCount = room == null ? -1 : found;
         return;
      }
      if (this.secretCount >= 0 && found > this.secretCount) {
         // Without the map there's no telling who else is in the room.
         boolean alone = DungeonScan.calibrated && this.present(room, 500L).size() <= 1;
         if (alone) {
            this.mySecrets += found - this.secretCount;
         } else if (System.currentTimeMillis() - this.mySecretAt < SECRET_MS) {
            this.mySecrets++;
            this.mySecretAt = 0L;
         }
      }
      this.secretCount = found;
   }

   /** Players seen in the room within the last maxAge ms. */
   private List<String> present(DungeonScan.Unique room, long maxAge) {
      long now = System.currentTimeMillis();
      List<String> out = new ArrayList<>();
      for (Map.Entry<String, Long> e : this.seen.getOrDefault(room, Map.of()).entrySet()) {
         if (now - e.getValue() <= maxAge) {
            out.add(e.getKey());
         }
      }
      return out;
   }

   private void tick(Minecraft mc) {
      if (mc.level != this.level) {
         this.level = mc.level;
         this.reset();
      }
      if (mc.level == null || mc.player == null || !this.isEnabled()) {
         return;
      }
      long now = System.currentTimeMillis();
      if (this.printAt > 0L && now >= this.printAt) {
         this.printAt = Long.MAX_VALUE;
         this.print();
         return;
      }
      if (mc.player.tickCount % 4 != 0 || !Dungeon.inDungeon()) {
         return;
      }
      if (this.startMs == 0L) {
         if (Dungeon.runStart() <= 0L) {
            return;
         }
         this.startMs = Dungeon.runStart();
         this.startTicks = -1L;
      }
      if (mc.player.tickCount % 20 == 0) {
         this.readTeamSecrets(mc);
      }
      if (Dungeon.inBoss()) {
         return;
      }
      if (DungeonScan.calibrated) {
         String self = me();
         float sx = DungeonScan.cornerX == 5 ? 6 : DungeonScan.cornerX;
         float sz = DungeonScan.cornerZ == 5 ? 6 : DungeonScan.cornerZ;
         for (DungeonScan.MapPlayer p : DungeonScan.PLAYERS) {
            // 0, 0 = not placed on the map yet.
            if (p.dead || p.mapX == 0 && p.mapZ == 0) {
               continue;
            }
            // Back from map coordinates to the world (DungeonScan.toMap).
            double x = (p.mapX - sx) / DungeonScan.mult + DungeonScan.START_X - 15;
            double z = (p.mapZ - sz) / DungeonScan.mult + DungeonScan.START_Z - 15;
            DungeonScan.Unique u = DungeonScan.roomAt(x, z);
            if (u != null) {
               this.seen.computeIfAbsent(u, k -> new HashMap<>()).put(p.name, now);
               if (p.name.equals(self)) {
                  this.entered.putIfAbsent(u, now);
               }
            }
         }
      }
      for (DungeonScan.Unique u : DungeonScan.uniques()) {
         if (u.main == null || !done(u.main.state) || !this.cleared.add(u) || u.data == null || u.data.type() == RoomDb.Type.FAIRY
            || u.data.type() == RoomDb.Type.ENTRANCE || u.data.type() == RoomDb.Type.BLOOD) {
            continue;
         }
         this.credit(u, now);
      }
   }

   private static boolean done(DungeonScan.State s) {
      return s == DungeonScan.State.CLEARED || s == DungeonScan.State.GREEN;
   }

   private void credit(DungeonScan.Unique u, long now) {
      List<String> in = this.present(u, LEAVE_GRACE_MS);
      for (String n : in) {
         (in.size() == 1 ? this.stats(n).solo : this.stats(n).together).add(u.name);
      }
      Long from = this.entered.get(u);
      if (from != null && in.contains(me()) && u.data != null && !u.data.isUnknown()) {
         long ms = now - from;
         Long before = Times.get().rooms.get(u.name);
         if (before == null || ms < before) {
            Times.get().rooms.put(u.name, ms);
            Times.get().save();
            if (before != null) {
               this.bests.add(new Best(u.name, ms, before));
            }
         }
      }
   }

   private void readTeamSecrets(Minecraft mc) {
      if (mc.getConnection() == null) {
         return;
      }
      for (PlayerInfo p : mc.getConnection().getOnlinePlayers()) {
         Component n = p.getTabListDisplayName();
         if (n == null) {
            continue;
         }
         Matcher m = TEAM_SECRETS.matcher(Skyblock.strip(n.getString()).trim());
         if (m.find()) {
            this.teamSecrets = Integer.parseInt(m.group(1));
            return;
         }
      }
   }

   private static Component hover(String text, Collection<String> lines) {
      return Component.literal(text).withStyle(s -> s.withHoverEvent(new HoverEvent.ShowText(Component.literal(String.join("\n", lines)))));
   }

   private void print() {
      long ms = this.endMs - this.startMs;
      Chat.local(Component.literal("§6§lDungeon Recap §7" + time(ms)));
      if (Opts.b(ID, "players", true)) {
         for (Dungeon.Teammate t : Dungeon.teammates()) {
            this.stats(t.name());
         }
         for (Map.Entry<String, Stats> e : this.players.entrySet()) {
            Stats st = e.getValue();
            Dungeon.Teammate t = Dungeon.teammate(e.getKey());
            List<String> rooms = new ArrayList<>();
            st.solo.forEach(r -> rooms.add("§f" + r + " §7(alone)"));
            st.together.forEach(r -> rooms.add("§f" + r + " §7(with others)"));
            int most = st.solo.size() + st.together.size();
            var line = Component.literal(" ").append(Component.literal(e.getKey()).withColor(Dungeon.classColor(t == null ? "" : t.clazz()) & 0xFFFFFF))
               .append("§7: ").append(hover("§e" + (st.together.isEmpty() ? String.valueOf(most) : st.solo.size() + "-" + most) + " rooms",
                  rooms.isEmpty() ? List.of("§7No rooms cleared") : rooms));
            if (st.puzzles > 0) {
               line.append(" §7| §d" + st.puzzles + (st.puzzles == 1 ? " puzzle" : " puzzles"));
            }
            if (st.deaths > 0) {
               line.append(" §7| §c" + st.deaths + (st.deaths == 1 ? " death" : " deaths"));
            }
            Chat.local(line);
         }
      }
      if (Opts.b(ID, "secrets", true) && this.teamSecrets > 0) {
         Chat.local(Component.literal(" §7Secrets: §b" + Math.min(this.mySecrets, this.teamSecrets) + " §7yours, §b" + this.teamSecrets + " §7team"));
      }
      if (Opts.b(ID, "bests", true)) {
         for (Best b : this.bests) {
            Chat.local(Component.literal(" §aBest room time: §f" + b.room() + " " + time(b.ms()) + " §7(was " + time(b.before()) + ")"));
         }
      }
      if (Opts.b(ID, "lag", true) && this.startTicks >= 0L) {
         Chat.local(Component.literal(" §7Lost to lag: §c" + time(lagMs(ms, this.endTicks - this.startTicks))));
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("players", "Rooms, puzzles and deaths per player", true)
         .toggle("secrets", "Your secrets and the team's", true)
         .toggle("bests", "New best room times", true)
         .toggle("lag", "Time lost to lag", true));
   }

   /** Fastest time from entering each room to its checkmark. */
   public static final class Times {
      private static Times instance;
      public Map<String, Long> rooms = new TreeMap<>();

      static Times get() {
         if (instance == null) {
            instance = JsonConfig.load("dungeonroomtimes", Times.class, Times::new);
            if (instance.rooms == null) {
               instance.rooms = new TreeMap<>();
            }
         }
         return instance;
      }

      void save() {
         JsonConfig.save("dungeonroomtimes", this);
      }
   }
}
