package com.vibeaddons.features.itemtools;

import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.PacketHooks;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.core.util.Ticks;
import com.vibeaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Item Pickup Log: a HUD list of what just entered or left your inventory and sacks, with its value. */
public final class PickupLog extends Feature {
   public static final PickupLog INSTANCE = new PickupLog();
   /** Slots watched: 36 inventory slots plus the item on the cursor. Slot 8 is the SkyBlock Menu. */
   private static final int SLOTS = 37;
   private static final int CURSOR = 36;
   private static final Pattern SACK_LINE = Pattern.compile("^\\s*([+-])([\\d,]+) (.+?) \\(.+\\)\\s*$");

   /** One HUD line; the same item again within its time adds up. */
   static final class Entry {
      final String key;
      final String name;
      long delta;
      long at;

      Entry(String key, String name) {
         this.key = key;
         this.name = name;
      }
   }

   private final Map<String, Entry> log = new LinkedHashMap<>();
   private final ItemStack[] refs = new ItemStack[SLOTS];
   private final int[] counts = new int[SLOTS];
   private final String[] keys = new String[SLOTS];
   private final String[] names = new String[SLOTS];
   private final SackPickups sackPickups = new SackPickups();
   private Object level;
   private long quietUntil;
   private boolean baseline;

   private PickupLog() {
      super("pickuplog", "Item Pickup Log", "A HUD list of the items you just gained or lost, with their value. Includes sacks", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "±";
   }

   @Override
   public int iconColor() {
      return 0xFF51CF66;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.log.clear();
      this.baseline = false;
   }

   @Override
   public void init() {
      Config.get();
      TextHud.register("Item Pickup Log", "pickuplog", () -> c().pos, new HudPos(0.01F, 0.35F), this::isEnabled, () -> c().save(),
         () -> c().box, () -> c().opacity, this::lines);
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable ignored) {
         }
      });
      ChatBus.listen((msg, overlay) -> {
         if (!overlay && this.isEnabled() && c().sacks) {
            this.sacks(msg);
         }
      });
      PacketHooks.register(packet -> {
         if (packet instanceof ClientboundTakeItemEntityPacket t && this.isEnabled() && this.baseline && c().sacks) {
            this.taken(t);
         }
         return false;
      });
   }

   /** An item on the ground was picked up: the packet comes before the inventory changes. */
   private void taken(ClientboundTakeItemEntityPacket t) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null || t.getPlayerId() != mc.player.getId() || !(mc.level.getEntity(t.getItemId()) instanceof ItemEntity e)) {
         return;
      }
      String key = ItemValue.priceKey(e.getItem());
      // Sacks only hold Bazaar items. Others that vanish on pickup, like dungeon blessings, didn't go to one.
      if (key != null && t.getAmount() > 0 && ItemValue.onBazaar(key)) {
         this.sackPickups.taken(key, ItemData.formatted(e.getItem().getHoverName()), t.getAmount(), Ticks.now());
      }
   }

   private void tick(Minecraft mc) {
      if (!this.isEnabled() || mc.player == null || !Skyblock.inSkyblock()) {
         this.baseline = false;
         this.sackPickups.clear();
         return;
      }
      long now = System.currentTimeMillis();
      if (mc.level != this.level) {
         // Joining a server or island refills the inventory: not a pickup.
         this.level = mc.level;
         this.quietUntil = now + 3000L;
         this.baseline = false;
         this.sackPickups.clear();
      }
      Inventory inv = mc.player.getInventory();
      Map<String, long[]> diff = null;
      Map<String, String> diffNames = null;
      for (int i = 0; i < SLOTS; i++) {
         if (i == 8) {
            continue;
         }
         ItemStack st = i == CURSOR ? mc.player.containerMenu.getCarried() : inv.getItem(i);
         if (st == this.refs[i] && st.getCount() == this.counts[i]) {
            continue;
         }
         String key = null;
         String name = null;
         if (!st.isEmpty()) {
            name = ItemData.formatted(st.getHoverName());
            key = ItemValue.priceKey(st);
            if (key == null) {
               key = "name:" + Skyblock.strip(name).trim();
            }
         }
         if (diff == null) {
            diff = new LinkedHashMap<>();
            diffNames = new LinkedHashMap<>();
         }
         if (this.keys[i] != null) {
            diff.computeIfAbsent(this.keys[i], k -> new long[1])[0] -= this.counts[i];
            diffNames.putIfAbsent(this.keys[i], this.names[i]);
         }
         if (key != null) {
            diff.computeIfAbsent(key, k -> new long[1])[0] += st.getCount();
            diffNames.put(key, name);
         }
         this.refs[i] = st;
         this.counts[i] = st.getCount();
         this.keys[i] = key;
         this.names[i] = name;
      }
      boolean count = this.baseline && now > this.quietUntil && (c().menus || !(mc.gui.screen() instanceof AbstractContainerScreen<?>) || mc.player.containerMenu == mc.player.inventoryMenu);
      if (diff != null && this.baseline) {
         diff.forEach((key, n) -> {
            if (n[0] > 0) {
               this.sackPickups.gained(key, n[0], Ticks.now());
            }
         });
      }
      this.baseline = true;
      for (SackPickups.Pickup p : this.sackPickups.sacked(Ticks.now(), now)) {
         this.add("sack:" + p.key(), p.name() + " §8(sack)", p.amount());
      }
      if (diff != null && count) {
         for (Map.Entry<String, long[]> e : diff.entrySet()) {
            this.add(e.getKey(), diffNames.get(e.getKey()), e.getValue()[0]);
         }
      }
   }

   void add(String key, String name, long delta) {
      if (delta == 0) {
         return;
      }
      Entry e = this.log.remove(key);
      long now = System.currentTimeMillis();
      if (e == null || now - e.at > c().seconds * 1000L) {
         e = new Entry(key, name);
      }
      e.delta += delta;
      e.at = now;
      // Moved from one slot to another over two ticks adds up to nothing.
      if (e.delta != 0) {
         this.log.put(key, e);
      }
   }

   private void sacks(Component msg) {
      if (!Skyblock.strip(msg.getString()).startsWith("[Sacks]")) {
         return;
      }
      List<Component> hovers = new ArrayList<>();
      hovers(msg, hovers);
      for (Component h : hovers) {
         for (String line : Skyblock.strip(h.getString()).split("\n")) {
            Matcher m = SACK_LINE.matcher(line);
            if (m.find()) {
               String name = m.group(3).trim();
               String id = ItemValue.idByName(name);
               long n = Long.parseLong(m.group(2).replace(",", ""));
               String key = id == null ? name : id;
               boolean plus = m.group(1).equals("+");
               this.add("sack:" + key, "§f" + name + " §8(sack)", plus ? this.sackPickups.unseen(key, n, System.currentTimeMillis()) : -n);
            }
         }
      }
   }

   private static void hovers(Component c, List<Component> out) {
      if (c.getStyle().getHoverEvent() instanceof HoverEvent.ShowText st && !out.contains(st.value())) {
         out.add(st.value());
      }
      for (Component s : c.getSiblings()) {
         hovers(s, out);
      }
   }

   private List<String> lines(boolean preview) {
      if (preview) {
         return List.of("§a+64 §9Enchanted Diamond §680K", "§c-1 §fEnder Pearl", "§a+320 §fMithril §8(sack) §63.2K");
      }
      if (this.log.isEmpty()) {
         return List.of();
      }
      long now = System.currentTimeMillis();
      long life = c().seconds * 1000L;
      this.log.values().removeIf(e -> now - e.at > life);
      List<String> out = new ArrayList<>();
      double total = 0;
      List<Entry> all = new ArrayList<>(this.log.values());
      for (int i = all.size() - 1; i >= 0; i--) {
         Entry e = all.get(i);
         if (e.delta < 0 && !c().losses) {
            continue;
         }
         double v = c().value ? ItemValue.unitPrice(e.key.startsWith("sack:") ? e.key.substring(5) : e.key, false) * e.delta : 0;
         total += v;
         if (out.size() < c().max) {
            out.add((e.delta > 0 ? "§a+" : "§c") + String.format(Locale.ROOT, "%,d", e.delta) + " §r" + e.name + (Math.abs(v) >= 1 ? " §6" + ItemValue.shortNum(v) : ""));
         }
      }
      if (c().total && out.size() > 1 && Math.abs(total) >= 1) {
         out.add("§7Total: " + (total < 0 ? "§c" : "§6") + ItemValue.shortNum(total));
      }
      return out;
   }

   public static final class Config {
      private static Config instance;
      public int seconds = 6;
      public int max = 10;
      public boolean value = true;
      public boolean total = false;
      public boolean losses = true;
      public boolean sacks = true;
      /** Also log items moved to and from chests, trades and shops. */
      public boolean menus = false;
      public boolean box = true;
      public int opacity = 60;
      public HudPos pos = new HudPos(0.01F, 0.35F);

      static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("pickuplog", Config.class, Config::new);
            if (instance.pos == null) {
               instance.pos = new Config().pos;
            }
         }
         return instance;
      }

      void save() {
         JsonConfig.save("pickuplog", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Item Pickup Log", parent);
      }

      @Override
      protected void buildRows() {
         Config c = c();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Slider("Show each item for", 2, 30, 1, () -> c.seconds, v -> c.seconds = (int)Math.round(v), v -> Math.round(v) + "s"));
         this.rows.add(new Slider("Most items shown", 3, 25, 1, () -> c.max, v -> c.max = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Toggle("Show value", () -> c.value, v -> c.value = v));
         this.rows.add(new Toggle("Show total", () -> c.total, v -> c.total = v));
         this.rows.add(new Toggle("Show items you lose", () -> c.losses, v -> c.losses = v));
         this.rows.add(new Toggle("Include sacks", () -> c.sacks, v -> c.sacks = v));
         this.rows.add(new Toggle("Include chests, trades and shops", () -> c.menus, v -> c.menus = v));
         this.rows.add(new Toggle("Background box", () -> c.box, v -> c.box = v));
         this.rows.add(new Slider("Box opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      }

      @Override
      protected void save() {
         c().save();
      }
   }
}
