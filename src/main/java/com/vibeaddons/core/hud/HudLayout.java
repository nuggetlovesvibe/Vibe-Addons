package com.vibeaddons.core.hud;

import com.vibeaddons.core.Feature;
import com.vibeaddons.core.FeatureManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Every movable on-screen element, for the Edit GUI screen, with the module that registered it. */
public final class HudLayout {
   private static final List<Movable> ELEMENTS = new ArrayList<>();
   private static final Map<Movable, Feature> OWNERS = new IdentityHashMap<>();

   private HudLayout() {
   }

   /** Registers an element; when called from a module's init() the element belongs to that module. */
   public static void register(Movable m) {
      register(m, FeatureManager.initializing());
   }

   public static void register(Movable m, Feature owner) {
      ELEMENTS.add(m);
      if (owner != null) {
         OWNERS.put(m, owner);
      }
   }

   /** The module an element belongs to, or null for core elements. */
   public static Feature owner(Movable m) {
      return OWNERS.get(m);
   }

   /** Every registered element, shown or not. */
   public static List<Movable> registered() {
      return Collections.unmodifiableList(ELEMENTS);
   }

   public static List<Movable> all() {
      List<Movable> out = new ArrayList<>();
      for (Movable m : ELEMENTS) {
         if (m.visible()) {
            out.add(m);
         }
      }
      return Collections.unmodifiableList(out);
   }
}
