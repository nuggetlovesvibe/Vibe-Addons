package com.vibeaddons.features.partyfinder;

import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.PartyTracker;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.core.util.Ticks;
import com.vibeaddons.features.partyfinder.FinderParty.Member;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

/** The dungeon group you're in through Party Finder: who has which class, the floor, and whether it's queued. */
public final class PartyQueue {
   private static final Pattern JOIN = Pattern.compile("^Party Finder > (?:\\[[^]]*] ?)?(\\w{1,16}) joined the dungeon group! \\((\\w+) Level (\\d+)\\)$");
   private static final Pattern SET_CLASS = Pattern.compile("^Party Finder > (?:\\[[^]]*] ?)?(\\w{1,16}) set their class to (\\w+) Level (\\d+)!$");

   /** Called on the client thread when someone else joins your group. */
   static final List<Consumer<Member>> JOINED = new ArrayList<>();
   private static final Map<String, Member> CLASSES = new LinkedHashMap<>();
   /** When chat last told us someone's class, which beats a Party Finder listing for a while. */
   private static final Map<String, Long> CHAT_AT = new HashMap<>();
   private static final Map<String, Long> KICKED = new HashMap<>();
   private static boolean registered;
   private static boolean queued;
   /** Hypixel said the group is full, and how many people had left by then: one more and it isn't full any more. */
   private static boolean full;
   private static int fullAt;
   private static long since;
   private static FinderParty clicked;
   private static long clickedAt;

   /** The floor last picked in Group Builder, kept across restarts because requirements depend on it. */
   public static final class Saved {
      private static Saved instance;
      public int floor = -1;
      public boolean master;
      /** Your class as Hypixel last showed it, "" until then. */
      public String clazz = "";

      static Saved get() {
         if (instance == null) {
            instance = JsonConfig.load("partyqueue", Saved.class, Saved::new);
            if (instance.clazz == null) instance.clazz = "";
         }
         return instance;
      }
   }

   private PartyQueue() {
   }

   static synchronized void register() {
      if (registered) {
         return;
      }
      registered = true;
      ChatBus.listen((message, overlay) -> {
         if (!overlay) {
            for (String line : Skyblock.strip(message.getString()).split("\n")) {
               onLine(line.trim());
            }
         }
      });
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         try {
            SelfLevels.tick(mc);
            if (mc.player != null && mc.player.tickCount % 5 == 0 && mc.gui.screen() instanceof AbstractContainerScreen<?> s) {
               String title = s.getTitle().getString();
               if (title.equals("Group Builder")) {
                  readBuilder(s);
               } else if (title.equals("Catacombs Gate")) {
                  readClass(s);
               } else if (title.equals("Party Finder")) {
                  readListings(s);
               }
            }
            if (mc.player != null && mc.player.tickCount % 40 == 0 && Dungeon.inDungeon()) {
               // Remembered for when the same group queues again.
               for (Dungeon.Teammate t : Dungeon.teammates()) {
                  learn(new Member(t.name(), t.clazz(), 0));
               }
            }
         } catch (Throwable ignored) {
         }
      });
      // Every way of clicking a party ends here, the overlay's cards included.
      ContainerHooks.SLOT_INPUTS.add((s, slot, button, input) -> {
         if (s.getTitle().getString().equals("Party Finder") && slot >= 0 && slot < s.getMenu().slots.size() - 36) {
            FinderParty p = FinderParty.read(s.getMenu().slots.get(slot).getItem());
            if (p != null) {
               clicked(p);
            }
         }
         return false;
      });
   }

   /**
    * Your own party's listing names everyone's class, also for people who were in the party before it was queued (chat
    * never says theirs).
    */
   private static void readListings(AbstractContainerScreen<?> s) {
      List<Slot> slots = s.getMenu().slots;
      for (Slot slot : slots.subList(0, Math.max(0, slots.size() - 36))) {
         FinderParty p = FinderParty.read(slot.getItem());
         if (p == null || p.members().stream().noneMatch(m -> m.name().equalsIgnoreCase(self()))) {
            continue;
         }
         for (Member m : p.members()) {
            if (System.currentTimeMillis() - CHAT_AT.getOrDefault(m.name(), 0L) > 30_000L) {
               learn(m);
            }
         }
      }
   }

   private static void learn(Member m) {
      if (!List.of(PartyFinderHelper.CLASSES).contains(m.clazz())) {
         return;
      }
      Member had = CLASSES.get(m.name());
      if (m.level() > 0 || had == null || !had.clazz().equals(m.clazz())) {
         CLASSES.put(m.name(), m);
      }
   }

   private static void fromChat(Member m) {
      CLASSES.put(m.name(), m);
      CHAT_AT.put(m.name(), System.currentTimeMillis());
   }

   static String self() {
      return Minecraft.getInstance().getUser().getName();
   }

   static void onLine(String l) {
      if (l.equals("Party Finder > Your party has been queued in the dungeon finder!")) {
         start();
         return;
      }
      if (l.startsWith("Party Finder > Your dungeon group is full!")) {
         full = true;
         fullAt = PartyTracker.departures;
         return;
      }
      if (l.equals("Party Finder > Your group has been de-listed!") || l.equals("Party Finder > Your group has been removed from the party finder!")
         || l.equals("Party Finder > This group has been de-listed.")) {
         queued = false;
         return;
      }
      Matcher m = SET_CLASS.matcher(l);
      if (m.matches()) {
         fromChat(new Member(m.group(1), m.group(2), Integer.parseInt(m.group(3))));
         if (m.group(1).equalsIgnoreCase(self())) {
            setClass(m.group(2));
         }
         return;
      }
      m = JOIN.matcher(l);
      if (!m.matches()) {
         return;
      }
      Member who = new Member(m.group(1), m.group(2), Integer.parseInt(m.group(3)));
      if (who.name().equalsIgnoreCase(self())) {
         // You joined someone's group: the card you clicked says who is in it.
         start();
         CLASSES.clear();
         if (clicked != null && System.currentTimeMillis() - clickedAt < 15_000L) {
            for (Member x : clicked.members()) {
               CLASSES.put(x.name(), x);
            }
            setFloor(clicked.floor(), clicked.master());
            List<Member> there = clicked.members();
            Minecraft.getInstance().execute(() -> PartyBlacklist.INSTANCE.warn(there));
         }
         fromChat(who);
         setClass(who.clazz());
         return;
      }
      fromChat(who);
      KICKED.remove(who.name()); // back again: may be kicked again
      Minecraft.getInstance().execute(() -> {
         for (Consumer<Member> c : JOINED) {
            try {
               c.accept(who);
            } catch (Throwable ignored) {
            }
         }
      });
   }

   private static void start() {
      queued = true;
      full = false;
      since = System.currentTimeMillis();
   }

   private static void setFloor(int floor, boolean master) {
      Saved s = Saved.get();
      if (floor >= 0 && (s.floor != floor || s.master != master)) {
         s.floor = floor;
         s.master = master;
         JsonConfig.save("partyqueue", s);
      }
   }

   static void setClass(String clazz) {
      int i = List.of(PartyFinderHelper.CLASSES).indexOf(clazz);
      if (i < 0) {
         return;
      }
      if (!clazz.equals(Saved.get().clazz)) {
         Saved.get().clazz = clazz;
         JsonConfig.save("partyqueue", Saved.get());
      }
      PartyFinderHelper.Config c = PartyFinderHelper.c();
      if (c.autoClass && c.myClass != i) {
         c.myClass = i;
         c.save();
      }
   }

   private static void readClass(AbstractContainerScreen<?> s) {
      for (Slot slot : s.getMenu().slots) {
         List<String> lore = ItemData.lore(slot.getItem());
         if (!lore.isEmpty() && Skyblock.strip(lore.get(0)).startsWith("View and select a dungeon class")) {
            for (String raw : lore) {
               String l = Skyblock.strip(raw).trim();
               if (l.startsWith("Currently Selected:")) {
                  setClass(l.substring("Currently Selected:".length()).trim());
               }
            }
         }
      }
   }

   private static void readBuilder(AbstractContainerScreen<?> s) {
      int floor = -1;
      Boolean master = null;
      for (Slot slot : s.getMenu().slots) {
         String name = slot.getItem().isEmpty() ? "" : Skyblock.strip(slot.getItem().getHoverName().getString()).trim();
         if (!name.equals("Select Floor") && !name.equals("Select Dungeon Type")) {
            continue;
         }
         for (String raw : ItemData.lore(slot.getItem())) {
            String l = Skyblock.strip(raw).trim();
            if (l.startsWith("Currently Selected:")) {
               String v = l.substring("Currently Selected:".length()).trim();
               if (name.equals("Select Floor")) {
                  floor = FinderParty.floor(v);
               } else {
                  master = FinderParty.master(v);
               }
            }
         }
      }
      if (floor >= 0 && master != null) {
         setFloor(floor, master);
      }
   }

   /** Remembers the party you clicked, so its members' classes are known once you're in. */
   static void clicked(FinderParty p) {
      clicked = p;
      clickedAt = System.currentTimeMillis();
   }

   static boolean queued() {
      if (queued && !PartyTracker.inParty) {
         queued = false;
      }
      return queued;
   }

   static boolean full() {
      return saidFull() || members().size() >= 5;
   }

   static boolean saidFull() {
      return full && fullAt == PartyTracker.departures;
   }

   static long since() {
      return since;
   }

   static int floor() {
      return Saved.get().floor;
   }

   static boolean master() {
      return Saved.get().master;
   }

   /** Everyone in the party, with class and level where known. */
   static List<Member> members() {
      List<Member> out = new ArrayList<>();
      List<String> names = new ArrayList<>(PartyTracker.MEMBERS);
      if (names.stream().noneMatch(n -> n.equalsIgnoreCase(self()))) {
         names.add(0, self());
      }
      for (String n : names) {
         Member m = CLASSES.get(n);
         if (m == null) {
            m = new Member(n, n.equalsIgnoreCase(self()) ? Saved.get().clazz : "", 0);
         }
         out.add(m);
      }
      return out;
   }

   /**
    * Kicks someone if you lead the party. Two modules may both want the same person out, so a second call within a few
    * seconds does nothing.
    */
   static void kick(String name, String why, boolean announce) {
      long now = System.currentTimeMillis();
      if (!PartyTracker.isLeader() || name.equalsIgnoreCase(self()) || now - KICKED.getOrDefault(name, 0L) < 5000L) {
         return;
      }
      KICKED.put(name, now);
      Chat.mod("§cKicking §f" + name + "§c: §7" + why);
      if (announce) {
         Chat.command("pc Kicking " + name + ": " + why);
      }
      Ticks.later(announce ? 10 : 4, () -> {
         if (PartyTracker.isLeader()) {
            Chat.command("party kick " + name);
         }
      });
   }

   static boolean recentlyKicked(String name) {
      return System.currentTimeMillis() - KICKED.getOrDefault(name, 0L) < 5000L;
   }
}
