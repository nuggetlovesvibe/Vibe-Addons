package com.vibeaddons.features.croesus;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The runs waiting at Croesus, newest first, and which of them had a Kismet Feather used. Croesus's own list doesn't say
 * that, so it is remembered from the chests you open. Runs carry no id: the stored list is lined up with the menu by floor.
 */
final class RunLog {
   static final class Run {
      /** Name and floor, or null while Croesus hasn't shown this run yet. */
      String floor;
      boolean opened;
      boolean kismet;
   }

   record Seen(String floor, boolean opened) {
   }

   List<Run> runs = new ArrayList<>();

   /** A run just ended: it goes on top of the list. */
   void finished() {
      this.runs.add(0, new Run());
   }

   boolean kismet(int index) {
      return index >= 0 && index < this.runs.size() && this.runs.get(index).kismet;
   }

   /** Returns true when that is news. */
   boolean markKismet(int index) {
      if (index < 0 || this.kismet(index)) {
         return false;
      }
      while (this.runs.size() <= index) {
         this.runs.add(new Run());
      }
      this.runs.get(index).kismet = true;
      return true;
   }

   /**
    * Lines the list up with a page of the menu (position in the whole list → run). Returns true if anything changed.
    *
    * @param last no pages after this one, so older stored runs have expired
    */
   boolean sync(Map<Integer, Seen> page, boolean last) {
      if (page.isEmpty()) {
         return false;
      }
      TreeMap<Integer, Seen> seen = new TreeMap<>(page);
      int shift = this.shift(seen);
      boolean changed = shift != 0;
      for (int i = 0; i < shift; i++) {
         this.runs.add(0, new Run());
      }
      for (int i = 0; i > shift; i--) {
         this.runs.remove(0);
      }
      for (Map.Entry<Integer, Seen> e : seen.entrySet()) {
         while (this.runs.size() <= e.getKey()) {
            this.runs.add(new Run());
            changed = true;
         }
         Run r = this.runs.get(e.getKey());
         if (!e.getValue().floor().equals(r.floor) || r.opened != e.getValue().opened()) {
            r.floor = e.getValue().floor();
            r.opened = e.getValue().opened();
            changed = true;
         }
      }
      int size = seen.lastKey() + 1;
      if (last && this.runs.size() > size) {
         this.runs.subList(size, this.runs.size()).clear();
         changed = true;
      }
      return changed;
   }

   /** How many runs were added on top since the list was stored; negative when counted runs never reached Croesus. */
   private int shift(TreeMap<Integer, Seen> seen) {
      if (this.fits(seen, 0)) {
         return 0;
      }
      for (int k = 1; k <= this.runs.size() && this.runs.get(k - 1).floor == null; k++) {
         if (this.fits(seen, -k)) {
            return -k;
         }
      }
      int k = 1;
      while (!this.fits(seen, k)) {
         k++; // ends at the latest when nothing overlaps any more
      }
      return k;
   }

   private boolean fits(TreeMap<Integer, Seen> seen, int shift) {
      for (Map.Entry<Integer, Seen> e : seen.entrySet()) {
         int i = e.getKey() - shift;
         if (i < 0 || i >= this.runs.size()) {
            continue;
         }
         Run r = this.runs.get(i);
         if (r.floor != null && (!r.floor.equals(e.getValue().floor()) || r.opened && !e.getValue().opened())) {
            return false;
         }
      }
      return true;
   }
}
