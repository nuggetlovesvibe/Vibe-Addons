package com.vibeaddons.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

public final class FeatureManager {
   private static final List<Feature> FEATURES = new ArrayList<>();

   private FeatureManager() {
   }

   public static void register(Feature feature) {
      BY_CATEGORY.clear();
      if (byId(feature.id).isPresent()) {
         throw new IllegalStateException("Duplicate feature id: " + feature.id);
      }
      FEATURES.add(feature);
   }

   /** The feature whose init() is running, so things it registers (HUD elements) know their module. */
   private static Feature initializing;

   public static Feature initializing() {
      return initializing;
   }

   public static void init() {
      FeatureConfig.get().migrateDefaults(FEATURES);
      for (Feature f : FEATURES) {
         initializing = f;
         try {
            f.init();
         } finally {
            initializing = null;
         }
      }
   }

   public static List<Feature> all() {
      return Collections.unmodifiableList(FEATURES);
   }

   private static final java.util.Map<Category, List<Feature>> BY_CATEGORY = new java.util.EnumMap<>(Category.class);

   private static final java.util.Comparator<Feature> BY_NAME = java.util.Comparator.comparing(f -> f.name, String.CASE_INSENSITIVE_ORDER);

   /** Modules in a category (ALL = every module), sorted alphabetically. Cached; the menu asks for these every frame. */
   public static List<Feature> in(Category category) {
      List<Feature> l = BY_CATEGORY.get(category);
      if (l == null || (category == Category.ALL && l.size() != FEATURES.size())) {
         l = FEATURES.stream().filter(f -> category == Category.ALL || f.category == category).sorted(BY_NAME).toList();
         BY_CATEGORY.put(category, l);
      }
      return l;
   }

   public static Optional<Feature> byId(String id) {
      return FEATURES.stream().filter(f -> f.id.equals(id)).findFirst();
   }
}
