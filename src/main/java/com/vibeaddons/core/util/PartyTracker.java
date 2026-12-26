package com.vibeaddons.core.util;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/** Tracks your Hypixel party from chat. Ported from Odin's PartyUtils (odtheking), BSD-3-Clause. */
public final class PartyTracker {
   private static final String RANK = "((?:\\[[^]]*?])? ?)?";
   private static final Pattern JOINED_SELF = Pattern.compile("^You have joined " + RANK + "(\\w{1,16})'s? party!$");
   private static final Pattern JOINED_OTHER = Pattern.compile("^" + RANK + "(\\w{1,16}) joined the party\\.$");
   private static final Pattern LEFT = Pattern.compile("^" + RANK + "(\\w{1,16}) has left the party\\.$");
   private static final Pattern KICKED = Pattern.compile("^" + RANK + "(\\w{1,16}) has been removed from the party\\.$");
   private static final Pattern KICKED_OFFLINE = Pattern.compile("^Kicked " + RANK + "(\\w{1,16}) because they were offline\\.$");
   private static final Pattern KICKED_DC = Pattern.compile("^" + RANK + "(\\w{1,16}) was removed from your party because they disconnected\\.$");
   private static final Pattern TRANSFER_LEAVE = Pattern.compile("^The party was transferred to " + RANK + "(\\w{1,16}) because " + RANK + "(\\w{1,16}) left$");
   private static final Pattern TRANSFER_BY = Pattern.compile("^The party was transferred to " + RANK + "(\\w{1,16}) by " + RANK + "(\\w{1,16})$");
   private static final Pattern PARTY_CHAT = Pattern.compile("^Party > " + RANK + "(\\w{1,16}): (.+)$");
   private static final Pattern INVITE = Pattern.compile("^" + RANK + "(\\w{1,16}) invited " + RANK + "(\\w{1,16}) to the party! They have 60 seconds to accept.$");
   private static final Pattern LEADER_DC = Pattern.compile("^The party leader, " + RANK + "(\\w{1,16}) has disconnected, they have 5 minutes to rejoin before the party is disbanded\\.$");
   private static final Pattern LEADER_BACK = Pattern.compile("^The party leader " + RANK + "(\\w{1,16}) has rejoined\\.$");
   private static final Pattern MEMBER = Pattern.compile("^" + RANK + "(\\w{1,16})$");
   private static final Pattern PARTY_WITH = Pattern.compile("^You'll be partying with: (.+)$");
   private static final Pattern QUEUED = Pattern.compile("^Party Finder > Your party has been queued in the dungeon finder!$");
   private static final Pattern DUNGEON_JOIN = Pattern.compile("^Party Finder > (\\w{1,16}) joined the dungeon group! \\((\\w+) Level (\\d+)\\)$");
   private static final Pattern KUUDRA_JOIN = Pattern.compile("^Party Finder > " + RANK + "(\\w{1,16}) joined the group! \\(Combat Level (\\d+)\\)$");
   private static final Pattern LIST = Pattern.compile("^Party (Leader|Moderators|Members): (.+)$");
   private static final Pattern LIST_HEAD = Pattern.compile("^Party Members \\((\\d+)\\)$");
   private static final Pattern NOT_IN_PARTY = Pattern.compile("^You are not (?:currently )?in a party(?: right now)?\\.$");
   private static final Pattern[] DISBAND = {
      Pattern.compile("^" + RANK + "(\\w{1,16}) has disbanded the party!$"),
      Pattern.compile("^You have been kicked from the party by " + RANK + "(\\w{1,16})$"),
      Pattern.compile("^The party was disbanded because all invites expired and the party was empty.$"),
      Pattern.compile("^The party was disbanded because the party leader disconnected.$"),
      Pattern.compile("^You left the party.$"),
      NOT_IN_PARTY
   };

   public static final List<String> MEMBERS = new ArrayList<>();
   /** Who left or was removed from this party, yourself included once you leave, until they're back. */
   public static final Set<String> GONE = new HashSet<>();
   /** Counts everyone who left or was removed, so others can tell that someone did. */
   public static int departures;
   public static String leader;
   public static boolean inParty;

   /** Set by features that need the party list (Party Slayer, Party ESP): enables the quiet /p list on world join. */
   public static volatile boolean wanted;
   private static boolean registered;
   private static ClientLevel lastLevel;
   private static int refreshIn = -1;
   private static long lastRefresh;
   private static long hideUntil;
   /** When your party last ended. Hypixel still announces the new leader right after you leave. */
   private static long endedAt;
   /** A /p list being read: how many people it said there are, and who it named so far. */
   private static int listSize;
   private static final Set<String> LISTED = new HashSet<>();

   private PartyTracker() {
   }

   /** Feeds every chat message to the tracker and refreshes the list after joining a world. Safe to call more than once. */
   public static synchronized void register() {
      if (registered) {
         return;
      }
      registered = true;
      ChatBus.listen((message, overlay) -> {
         if (!overlay) {
            onChat(Skyblock.strip(message.getString()));
         }
      });
      ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
         if (overlay) {
            return true;
         }
         String plain = Skyblock.strip(message.getString());
         // Hide the reply to our own automatic /p list.
         return !(System.currentTimeMillis() < hideUntil && isListReply(plain));
      });
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.level != lastLevel) {
            lastLevel = mc.level;
            refreshIn = mc.level == null ? -1 : 60;
         }
         if (refreshIn > 0 && --refreshIn == 0 && wanted && mc.getConnection() != null && Skyblock.inSkyblock()) {
            long now = System.currentTimeMillis();
            long wait = lastRefresh + 30000L - now;
            if (wait > 0) {
               refreshIn = (int)(wait / 50L) + 1; // too soon after the last one: ask later instead of not at all
            } else {
               lastRefresh = now;
               hideUntil = now + 4000L;
               mc.getConnection().sendCommand("party list");
            }
         }
      });
   }

   /** Whether this message is part of the reply to /p list (each line of it is its own message, dashes included). */
   static boolean isListReply(String plain) {
      for (String line : plain.split("\n")) {
         line = line.trim();
         if (!line.isEmpty() && !line.matches("-+") && m(LIST_HEAD, line) == null && m(LIST, line) == null && m(NOT_IN_PARTY, line) == null) {
            return false;
         }
      }
      return !plain.isBlank();
   }

   private static String self() {
      Minecraft mc = Minecraft.getInstance();
      return mc == null || mc.player == null ? null : mc.player.getName().getString();
   }

   public static boolean isLeader() {
      String me = self();
      return me != null && me.equals(leader);
   }

   /** Full name of a party member starting with the given text, or the text itself. */
   public static String find(String partial) {
      for (String m : MEMBERS) {
         if (m.toLowerCase().startsWith(partial.toLowerCase())) {
            return m;
         }
      }
      return partial;
   }

   private static void add(String name) {
      inParty = true;
      GONE.remove(name);
      if (name != null && !MEMBERS.contains(name)) {
         MEMBERS.add(name);
      }
   }

   private static void remove(String name) {
      departures++;
      MEMBERS.remove(name);
      if (MEMBERS.isEmpty()) {
         disband();
      }
      GONE.add(name);
   }

   private static void disband() {
      MEMBERS.clear();
      GONE.clear();
      LISTED.clear();
      listSize = 0;
      leader = null;
      inParty = false;
      departures++;
      endedAt = System.currentTimeMillis();
   }

   private static Matcher m(Pattern p, String s) {
      Matcher m = p.matcher(s);
      return m.find() ? m : null;
   }

   /**
    * Feed every plain (colour-stripped) chat message here. Hypixel wraps party messages in "-----" lines inside one
    * message, so each line is matched on its own.
    */
   public static void onChat(String msg) {
      if (msg.indexOf('\n') < 0) {
         onLine(msg.trim());
         return;
      }
      for (String line : msg.split("\n")) {
         line = line.trim();
         if (!line.isEmpty() && !line.startsWith("---")) {
            onLine(line);
         }
      }
   }

   private static void onLine(String msg) {
      Matcher m;
      if ((m = m(JOINED_OTHER, msg)) != null) { add(m.group(2)); return; }
      if ((m = m(JOINED_SELF, msg)) != null) { add(m.group(2)); leader = m.group(2); add(self()); return; }
      if ((m = m(LEFT, msg)) != null) { remove(m.group(2)); return; }
      if ((m = m(KICKED, msg)) != null) { remove(m.group(2)); return; }
      if ((m = m(KICKED_OFFLINE, msg)) != null) { remove(m.group(2)); return; }
      if ((m = m(KICKED_DC, msg)) != null) { remove(m.group(2)); return; }
      if ((m = m(TRANSFER_BY, msg)) != null) { add(m.group(2)); add(m.group(4)); leader = m.group(2); return; }
      if ((m = m(TRANSFER_LEAVE, msg)) != null) {
         if (m.group(4).equals(self()) || !inParty && System.currentTimeMillis() - endedAt < 5000L) {
            if (inParty) disband();
            return; // it was you who left
         }
         add(m.group(2));
         leader = m.group(2);
         remove(m.group(4));
         return;
      }
      if ((m = m(LEADER_DC, msg)) != null) { leader = m.group(2); return; }
      if ((m = m(LEADER_BACK, msg)) != null) { leader = m.group(2); return; }
      if ((m = m(PARTY_CHAT, msg)) != null) { add(m.group(2)); return; }
      if ((m = m(INVITE, msg)) != null) { add(m.group(2)); if (leader == null) leader = m.group(2); return; }
      if (m(QUEUED, msg) != null) { add(self()); if (leader == null) leader = self(); return; }
      for (Pattern p : DISBAND) {
         if (p.matcher(msg).find()) { disband(); GONE.add(self()); return; }
      }
      if ((m = m(LIST_HEAD, msg)) != null) {
         LISTED.clear();
         listSize = Integer.parseInt(m.group(1));
         return;
      }
      if ((m = m(LIST, msg)) != null) {
         String type = m.group(1);
         for (String seg : m.group(2).split(" ●")) {
            Matcher mm = MEMBER.matcher(seg.trim());
            if (mm.find()) {
               add(mm.group(2));
               LISTED.add(mm.group(2));
               if (type.equals("Leader")) leader = mm.group(2);
            }
         }
         if (listSize > 0 && LISTED.size() >= listSize) {
            // The whole party is known now: anyone else left without us seeing it.
            listSize = 0;
            for (String name : new ArrayList<>(MEMBERS)) {
               if (!LISTED.contains(name)) remove(name);
            }
         }
         return;
      }
      if ((m = m(PARTY_WITH, msg)) != null) {
         for (String name : m.group(1).split(", ")) {
            Matcher mm = MEMBER.matcher(name.trim());
            if (mm.find()) add(mm.group(2));
         }
         return;
      }
      if ((m = m(KUUDRA_JOIN, msg)) != null) { add(m.group(2)); return; }
      if ((m = m(DUNGEON_JOIN, msg)) != null) { add(m.group(1)); }
   }
}
