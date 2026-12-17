package com.vibeaddons.features.itemrename;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ItemData;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.google.common.collect.ImmutableMultimap;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ResolvableProfile;

/** Item Customizer: client-side names, leather colours, item models and head skins for your items. Only you see them. */
public final class ItemRename extends Feature {
   public static final ItemRename INSTANCE = new ItemRename();
   private int tick;
   private static boolean openNext;

   private ItemRename() {
      super("itemrename", "Item Rename & Dyes", "Rename, dye, re-model or re-skin any item (armour too), only on your screen. /itemrename opens the menu", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "✎";
   }

   /** One item's look. Empty fields are left alone. */
   public static final class Look {
      public String name = "";
      public String dye = "";
      public String model = "";
      public String skin = "";

      boolean empty() {
         return name.isBlank() && dye.isBlank() && model.isBlank() && skin.isBlank();
      }
   }

   /** Saved looks by item key (SkyBlock UUID, or "id:" + SkyBlock id). */
   public static final class Cfg {
      private static Cfg instance;
      public Map<String, Look> items = new HashMap<>();
      // 1.16.07 format, moved into items on load.
      public Map<String, String> names = new HashMap<>();
      public Map<String, Integer> dyes = new HashMap<>();

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load("itemrename", Cfg.class, Cfg::new);
            if (!instance.names.isEmpty() || !instance.dyes.isEmpty()) {
               instance.names.forEach((k, v) -> instance.items.computeIfAbsent(k, x -> new Look()).name = v);
               instance.dyes.forEach((k, v) -> instance.items.computeIfAbsent(k, x -> new Look()).dye = String.format("#%06x", v));
               instance.names.clear();
               instance.dyes.clear();
               instance.save();
            }
         }
         return instance;
      }

      void save() {
         JsonConfig.save("itemrename", this);
      }
   }

   /** Key for a stack, or null if it can't be told apart from others. */
   static String key(ItemStack st) {
      if (st == null || st.isEmpty()) return null;
      String u = ItemData.uuid(st);
      if (u != null && !u.isBlank()) return u;
      String id = ItemData.id(st);
      if (id != null && !id.isBlank()) return "id:" + id;
      return null;
   }

   static Look look(ItemStack st) {
      String k = key(st);
      return k == null ? null : Cfg.get().items.get(k);
   }

   static void put(ItemStack st, Look l) {
      String k = key(st);
      if (k == null) return;
      if (l == null || l.empty()) Cfg.get().items.remove(k);
      else Cfg.get().items.put(k, l);
      Cfg.get().save();
   }

   /** "minecraft_stick", "stick" and "minecraft:stick" all mean minecraft:stick. */
   static Identifier modelId(String raw) {
      String s = raw.trim().toLowerCase();
      if (s.isEmpty()) return null;
      if (!s.contains(":")) s = s.startsWith("minecraft_") ? "minecraft:" + s.substring(10) : "minecraft:" + s;
      return Identifier.tryParse(s);
   }

   /** Current colour of a dye value: "#rrggbb", or "#a-#b" which fades between the two (animated dyes). -1 if invalid. */
   static int dyeNow(String raw) {
      if (raw == null) return -1;
      String[] parts = raw.split("-");
      if (parts.length < 2) return dye(raw);
      int a = dye(parts[0]), b = dye(parts[1]);
      if (a < 0 || b < 0) return -1;
      double t = (Math.sin(System.currentTimeMillis() / 3000.0 * Math.PI * 2) + 1) / 2;
      int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
      int gg = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
      int bb = (int) ((a & 255) * (1 - t) + (b & 255) * t);
      return r << 16 | gg << 8 | bb;
   }

   static int dye(String raw) {
      try {
         return Integer.parseInt(raw.trim().replace("#", ""), 16) & 0xFFFFFF;
      } catch (Exception e) {
         return -1;
      }
   }

   static ResolvableProfile profile(String skin) {
      String s = skin.trim();
      if (s.length() > 40) {
         return ResolvableProfile.createResolved(new GameProfile(UUID.nameUUIDFromBytes(s.getBytes(StandardCharsets.UTF_8)), "VibeSkin",
            new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", s)))));
      }
      return ResolvableProfile.createUnresolved(s);
   }

   private static final Map<String, ResolvableProfile> PROFILES = new HashMap<>();

   /** The item's real name, dye, model and skin from before we changed it, by key, so Reset can put them back at once. */
   private static final Map<String, Object[]> ORIGINAL = new HashMap<>();

   static void apply(ItemStack st) {
      Look l = look(st);
      if (l == null) return;
      if (key(st) != null) ORIGINAL.computeIfAbsent(key(st), k -> new Object[]{st.get(DataComponents.CUSTOM_NAME), st.get(DataComponents.DYED_COLOR), st.get(DataComponents.ITEM_MODEL), st.get(DataComponents.PROFILE)});
      if (!l.name.isBlank()) {
         Component want = Component.literal("§r" + l.name.replace('&', '§'));
         Component has = st.get(DataComponents.CUSTOM_NAME);
         if (has == null || !has.getString().equals(want.getString())) st.set(DataComponents.CUSTOM_NAME, want);
      }
      int d = l.dye.isBlank() ? -1 : dyeNow(l.dye);
      if (d >= 0) {
         DyedItemColor has = st.get(DataComponents.DYED_COLOR);
         if (has == null || has.rgb() != d) st.set(DataComponents.DYED_COLOR, new DyedItemColor(d));
      }
      Identifier m = l.model.isBlank() ? (l.skin.isBlank() ? null : Identifier.parse("minecraft:player_head")) : modelId(l.model);
      if (m != null && !m.equals(st.get(DataComponents.ITEM_MODEL))) st.set(DataComponents.ITEM_MODEL, m);
      if (!l.skin.isBlank()) {
         ResolvableProfile p = PROFILES.computeIfAbsent(l.skin.trim(), ItemRename::profile);
         if (st.get(DataComponents.PROFILE) != p) st.set(DataComponents.PROFILE, p);
      }
   }

   private static <T> void restore(ItemStack st, net.minecraft.core.component.DataComponentType<T> type, Object v) {
      @SuppressWarnings("unchecked") T t = (T) v;
      if (t != null) st.set(type, t);
      else st.set(type, st.getItem().components().get(type));
   }

   /** Puts the real look back on every copy of this item you can see, right now. */
   static void restoreNow(String k) {
      Object[] o = ORIGINAL.remove(k);
      if (o == null || k == null) return;
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return;
      java.util.List<ItemStack> all = new java.util.ArrayList<>();
      var inv = mc.player.getInventory();
      for (int i = 0; i < inv.getContainerSize(); i++) all.add(inv.getItem(i));
      for (ItemStack st : all) {
         if (!k.equals(key(st))) continue;
         restore(st, DataComponents.CUSTOM_NAME, o[0]);
         restore(st, DataComponents.DYED_COLOR, o[1]);
         restore(st, DataComponents.ITEM_MODEL, o[2]);
         restore(st, DataComponents.PROFILE, o[3]);
      }
   }

   @Override
   public void init() {
      ClientCommandRegistrationCallback.EVENT.register((disp, c) -> {
         disp.register(ClientCommands.literal("itemrename").executes(ctx -> {
            openNext = true;
            return 1;
         }));
         disp.register(ClientCommands.literal("itemcustomize").executes(ctx -> {
            openNext = true;
            return 1;
         }));
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (openNext) {
            openNext = false;
            if (!this.isEnabled()) Chat.mod("§7Turn on §fItem Rename & Dyes §7in /vibe to see your changes.");
            mc.gui.setScreen(new ItemRenameScreen());
         }
         if (!this.isEnabled() || mc.player == null || ++this.tick % 2 != 0) return;
         if (Cfg.get().items.isEmpty()) return;
         try {
            var inv = mc.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) apply(inv.getItem(i));
            if (mc.gui.screen() instanceof AbstractContainerScreen<?> cs) {
               for (Slot s : cs.getMenu().slots) apply(s.getItem());
            }
         } catch (Throwable ignored) {
         }
      });
   }
}
