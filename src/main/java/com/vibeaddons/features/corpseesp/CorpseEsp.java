package com.vibeaddons.features.corpseesp;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.slf4j.LoggerFactory;

/**
 * Corpse ESP: Glacite Mineshaft corpses glow through walls in their type's colour, with a name and distance label.
 * Corpses are found by the helmet they wear.
 */
public final class CorpseEsp extends Feature {
   public static final CorpseEsp INSTANCE = new CorpseEsp();

   private record Type(String name, Function<CorpseEspConfig, CorpseEspConfig.Kind> kind) {
   }

   private static final Map<String, Type> CORPSES = Map.of(
      "LAPIS_ARMOR_HELMET", new Type("Lapis", c -> c.lapis),
      "MINERAL_HELMET", new Type("Tungsten", c -> c.tungsten),
      "ARMOR_OF_YOG_HELMET", new Type("Umber", c -> c.umber),
      "VANGUARD_HELMET", new Type("Vanguard", c -> c.vanguard)
   );

   private final Map<Entity, Type> found = new WeakHashMap<>();
   /** Whether anything is in found: asked several times per entity and frame, where even isEmpty() of a weak map adds up. */
   private static boolean any;
   private int tick;
   private boolean broken;
   /** True while the game draws a corpse's name tag, so its background can be made solid. */
   public static volatile boolean drawingCorpseLabel;

   private CorpseEsp() {
      super("corpseesp", "Corpse ESP", "Highlights Glacite Mineshaft corpses through walls with their type and distance", Category.MINING, true);
   }

   @Override
   public String icon() {
      return "☠";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new CorpseEspScreen(parent);
   }

   private static CorpseEspConfig c() {
      return CorpseEspConfig.get();
   }

   public static boolean isCorpse(Entity e) {
      try {
         return any && INSTANCE.isEnabled() && INSTANCE.found.containsKey(e);
      } catch (Throwable t) {
         return false;
      }
   }

   /** RGB glow colour for a corpse, or -1. */
   public static int glowColor(Entity e) {
      try {
         if (!any || !INSTANCE.isEnabled()) {
            return -1;
         }
         Type t = INSTANCE.found.get(e);
         return t == null ? -1 : com.vibeaddons.core.ui.Palette.rgb(t.kind().apply(c()).color);
      } catch (Throwable t) {
         return -1;
      }
   }

   public static boolean isCorpseLabel(Component label) {
      try {
         if (label == null || !any || !INSTANCE.isEnabled() || !c().solidLabelBackground) {
            return false;
         }
         String s = com.vibeaddons.core.util.Skyblock.strip(label.getString());
         for (Type t : CORPSES.values()) {
            if (s.equals(t.name()) || s.startsWith(t.name() + " [")) {
               return true;
            }
         }
         return false;
      } catch (Throwable t) {
         return false;
      }
   }

   @Override
   public void init() {
      CorpseEspConfig.get();
      SafeEvents.END_CLIENT_TICK.register(this::onTick);
   }

   private void onTick(Minecraft mc) {
      if (mc.level == null || mc.player == null) {
         this.found.clear();
         any = false;
         return;
      }
      if (!this.isEnabled()) {
         this.clearAll();
         return;
      }
      if (this.broken || ++this.tick % 2 != 0) {
         return;
      }
      CorpseEspConfig c = c();
      if (c.onlyInMineshafts && !Skyblock.inMineshaft()) {
         this.clearAll();
         return;
      }
      try {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity living) || e instanceof Player) {
               continue;
            }
            Type t = corpseType(living);
            if (t == null) {
               continue;
            }
            CorpseEspConfig.Kind kind = t.kind().apply(c);
            if (!kind.show) {
               if (this.found.remove(e) != null) {
                  reset(e);
               }
               continue;
            }
            if (!this.found.containsKey(e)) {
               e.setGlowingTag(true);
            }
            this.found.put(e, t);
            any = true;
            if (c.showLabel) {
               String code = "§" + Integer.toHexString(kind.color);
               String label = code + "§l" + t.name();
               if (c.showDistance) {
                  label += " §b[" + Math.round(mc.player.position().distanceTo(e.position())) + "m]";
               }
               e.setCustomName(Component.literal(label));
               e.setCustomNameVisible(true);
            } else {
               e.setCustomNameVisible(false);
               e.setCustomName(null);
            }
         }
      } catch (Throwable t) {
         this.broken = true;
         LoggerFactory.getLogger("vibeaddons").error("Corpse ESP disabled after error", t);
      }
   }

   private static Type corpseType(LivingEntity e) {
      ItemStack head = e.getItemBySlot(EquipmentSlot.HEAD);
      if (head == null || head.isEmpty()) {
         return null;
      }
      CustomData data = head.get(DataComponents.CUSTOM_DATA);
      // Read-only lookup: no need to copy the tag.
      return data == null ? null : CORPSES.get(data.tag.getStringOr("id", ""));
   }

   private static void reset(Entity e) {
      e.setGlowingTag(false);
      e.setCustomNameVisible(false);
      e.setCustomName(null);
   }

   private void clearAll() {
      try {
         for (Entity e : this.found.keySet()) {
            reset(e);
         }
      } catch (Throwable ignored) {
      }
      this.found.clear();
      any = false;
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (!enabled) {
         this.clearAll();
      }
   }
}
