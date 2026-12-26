package com.vibeaddons.features.partyfinder;

import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** One party in Hypixel's Party Finder menu, read from its head's lore. floor: 0 Entrance, 1-7, -1 unknown. */
public record FinderParty(String leader, int floor, boolean master, String note, int classReq, int cataReq, List<Member> members, boolean requirementsNotMet) {
   /** clazz is "" and level 0 when unknown. */
   public record Member(String name, String clazz, int level) {
   }

   private static final Pattern MEMBER = Pattern.compile("^\\s*(\\w{1,16}):?\\s+(Archer|Tank|Berserk|Healer|Mage)\\s*\\((\\d+)\\)\\s*$");
   private static final Pattern NUMBER = Pattern.compile("(\\d+)\\s*$");
   private static final Pattern LEADER = Pattern.compile("(\\w{1,16})'s? Party");
   private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII"};

   /** The party a menu item stands for, or null when it isn't one. */
   static FinderParty read(ItemStack st) {
      return st.is(Items.PLAYER_HEAD) ? parse(Skyblock.strip(st.getHoverName().getString()).trim(), ItemData.lore(st).stream().map(Skyblock::strip).toList()) : null;
   }

   /** Parses colour-stripped lines, or returns null when the item isn't a dungeon party. */
   static FinderParty parse(String title, List<String> lore) {
      int floor = -1;
      boolean dungeon = false;
      boolean master = false;
      boolean blocked = false;
      int classReq = 0;
      int cataReq = 0;
      StringBuilder note = new StringBuilder();
      boolean inNote = false;
      List<Member> members = new ArrayList<>();
      for (String raw : lore) {
         String l = raw.trim();
         if (inNote) {
            // Long notes wrap over several lines and end at a blank line or right at the requirements.
            if (!l.isEmpty() && !l.startsWith("Class Level Required:") && !l.startsWith("Dungeon Level Required:") && !l.startsWith("Members:")) {
               note.append(note.isEmpty() ? "" : " ").append(l);
               continue;
            }
            inNote = false;
         }
         if (l.startsWith("Dungeon:")) {
            dungeon = true;
            master = master(l.substring(8));
         } else if (l.startsWith("Floor:")) {
            floor = floor(l.substring(6));
         } else if (l.startsWith("Note:")) {
            inNote = true;
            note.append(l.substring(5).trim());
         } else if (l.startsWith("Class Level Required:")) {
            classReq = number(l);
         } else if (l.startsWith("Dungeon Level Required:")) {
            cataReq = number(l);
         } else if (l.startsWith("Requires ") || l.contains("You do not meet") || l.contains("don't meet the requirement") || l.startsWith("Complete previous floor")) {
            blocked = true;
         } else {
            Matcher m = MEMBER.matcher(l);
            if (m.matches()) {
               members.add(new Member(m.group(1), m.group(2), Integer.parseInt(m.group(3))));
            }
         }
      }
      if (!dungeon) {
         return null;
      }
      Matcher m = LEADER.matcher(title);
      String leader = m.find() ? m.group(1) : members.isEmpty() ? title.trim() : members.get(0).name();
      return new FinderParty(leader, floor, master, note.toString(), classReq, cataReq, List.copyOf(members), blocked);
   }

   /**
    * Hypixel's menu can keep listing your party the way it was before someone left. Corrects the parties you're in from
    * what chat said. The result lines up with the input, with null for an old listing to drop: your party also shows
    * under its new leader, or it was yours and you left. Parties without you are untouched.
    */
   static List<FinderParty> withoutLeavers(List<FinderParty> parties, String self, String leader, Collection<String> gone) {
      List<FinderParty> out = new ArrayList<>(parties);
      if (gone.isEmpty()) {
         return out;
      }
      boolean relisted = parties.stream().anyMatch(p -> p.lists(self) && !gone.contains(p.leader));
      out.replaceAll(p -> !p.lists(self) ? p
         : gone.contains(p.leader) && (relisted || p.leader.equals(self)) ? null : p.without(gone, leader));
      return out;
   }

   private boolean lists(String name) {
      return this.leader.equals(name) || this.members.stream().anyMatch(m -> m.name().equals(name));
   }

   private FinderParty without(Collection<String> gone, String newLeader) {
      List<Member> left = this.members.stream().filter(m -> !gone.contains(m.name())).toList();
      String lead = !gone.contains(this.leader) ? this.leader : newLeader != null ? newLeader : left.isEmpty() ? this.leader : left.get(0).name();
      return new FinderParty(lead, this.floor, this.master, this.note, this.classReq, this.cataReq, left, this.requirementsNotMet);
   }

   /** Hypixel writes both "Master Mode The Catacombs" and "MM The Catacombs". */
   static boolean master(String dungeon) {
      return dungeon.contains("Master Mode") || dungeon.trim().startsWith("MM ");
   }

   private static int number(String l) {
      Matcher m = NUMBER.matcher(l);
      return m.find() ? Integer.parseInt(m.group(1)) : 0;
   }

   /** "Floor VII", "Floor 7", "VII" or "Entrance" to 0-7, -1 when unknown. */
   static int floor(String text) {
      String s = text.trim();
      if (s.startsWith("Entrance") || s.endsWith("Entrance")) {
         return 0;
      }
      String last = s.substring(s.lastIndexOf(' ') + 1);
      for (int i = 0; i < ROMAN.length; i++) {
         if (last.equals(ROMAN[i]) || last.equals(String.valueOf(i + 1))) {
            return i + 1;
         }
      }
      return -1;
   }

   static String floorName(int floor, boolean master) {
      return floor < 0 ? "?" : floor == 0 ? "E" : (master ? "M" : "F") + floor;
   }

   boolean full() {
      return this.members.size() >= 5;
   }

   boolean has(String clazz) {
      for (Member m : this.members) {
         if (m.clazz().equals(clazz)) {
            return true;
         }
      }
      return false;
   }

   boolean needs(String clazz) {
      return !this.full() && !this.has(clazz);
   }

   /** myCata 0 = unknown, so the level requirement isn't checked. */
   boolean joinable(int myCata) {
      return !this.full() && !this.requirementsNotMet && (myCata <= 0 || this.cataReq <= myCata);
   }
}
