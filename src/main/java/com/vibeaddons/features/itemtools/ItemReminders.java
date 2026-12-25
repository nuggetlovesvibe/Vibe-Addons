package com.vibeaddons.features.itemtools;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/**
 * Forge & Cake Reminders: tells you when a forge item or Kat upgrade is done and when your Century Cake buffs run out,
 * also if it happened while you were offline. Forge times come from the Forge menu, the rest from chat.
 */
public final class ItemReminders extends Feature {
   public static final ItemReminders INSTANCE = new ItemReminders();
   private static final Pattern REMAINING = Pattern.compile("Time Remaining: (.+)");
   private static final Pattern CAKE = Pattern.compile("^(?:Big )?Yum! You (?:gain|refresh) (.+) for (\\d+) hours!");
   private static final Pattern KAT = Pattern.compile("^\\[NPC] Kat: .*[Cc]ome back in (.+?)(?: to .*)?[.!]?$");
   private int ticks;

   private ItemReminders() {
      super("itemreminders", "Forge & Cake Reminders", "Tells you when forge items and Kat upgrades are done and when Century Cake buffs run out, even across restarts. Open the Forge once to start its timers", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⏰";
   }

   @Override
   public int iconColor() {
      return 0xFFFF922B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      // Timers are kept per profile in the item store.
      ItemStore.use(this::isEnabled);
      TextHud.register("Forge & Cake Reminders", "itemreminders", () -> c().pos, new HudPos(0.01F, 0.55F), () -> this.isEnabled() && c().hud && Skyblock.inSkyblock(), () -> c().save(),
         () -> c().box, () -> c().opacity, this::lines);
      ChatBus.listen((msg, overlay) -> {
         if (!overlay && this.isEnabled() && Skyblock.inSkyblock()) {
            this.chat(Skyblock.strip(msg.getString()).trim());
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (++this.ticks % 20 != 0 || !this.isEnabled() || mc.player == null || !Skyblock.inSkyblock()) {
            return;
         }
         try {
            if (mc.gui.screen() instanceof AbstractContainerScreen<?> s && ItemStore.title(s).equals("The Forge")) {
               this.forge(s);
            }
            this.due(System.currentTimeMillis());
         } catch (Throwable ignored) {
         }
      });
   }

   private static void put(Map<String, ItemStore.Timer> timers, String key, String label, long end) {
      ItemStore.Timer old = timers.get(key);
      // The menu only shows minutes, so small differences aren't a new timer.
      if (old != null && old.label.equals(label) && Math.abs(old.end - end) < 90_000L) {
         return;
      }
      ItemStore.Timer t = new ItemStore.Timer();
      t.label = label;
      t.end = end;
      timers.put(key, t);
      ItemStore.changed();
   }

   private void forge(AbstractContainerScreen<?> s) {
      List<ItemStack> items = ItemStore.menuItems(s);
      if (items.stream().allMatch(ItemStack::isEmpty)) {
         return;
      }
      Map<String, ItemStore.Timer> timers = ItemStore.profile().timers;
      Map<String, ItemStore.Timer> now = new HashMap<>();
      for (int i = 0; i < items.size(); i++) {
         for (String raw : ItemData.lore(items.get(i))) {
            Matcher m = REMAINING.matcher(Skyblock.strip(raw));
            long ms = m.find() ? Durations.parse(m.group(1)) : -1;
            if (ms > 0) {
               put(timers, "forge:" + i, Skyblock.strip(items.get(i).getHoverName().getString()).trim(), System.currentTimeMillis() + ms);
               now.put("forge:" + i, timers.get("forge:" + i));
               break;
            }
         }
      }
      // Slots without a running timer are finished, claimed or empty, and you're looking right at them.
      if (timers.keySet().removeIf(k -> k.startsWith("forge:") && !now.containsKey(k))) {
         ItemStore.changed();
      }
   }

   private void chat(String s) {
      Matcher cake = CAKE.matcher(s);
      if (cake.find()) {
         put(ItemStore.profile().timers, "cake:" + cake.group(1), cake.group(1), System.currentTimeMillis() + Long.parseLong(cake.group(2)) * 3_600_000L);
         return;
      }
      if (s.startsWith("[NPC] Kat:")) {
         Matcher kat = KAT.matcher(s);
         long ms = kat.find() ? Durations.parse(kat.group(1)) : -1;
         if (ms > 0) {
            put(ItemStore.profile().timers, "kat:", "Kat's pet upgrade", System.currentTimeMillis() + ms);
         }
      }
   }

   private void due(long now) {
      Map<String, ItemStore.Timer> timers = ItemStore.profile().timers;
      if (timers.isEmpty()) {
         return;
      }
      List<String> forge = new ArrayList<>();
      boolean cake = false;
      boolean kat = false;
      for (Map.Entry<String, ItemStore.Timer> e : timers.entrySet()) {
         if (e.getValue().end <= now) {
            if (e.getKey().startsWith("forge:")) {
               forge.add(e.getValue().label);
            } else if (e.getKey().startsWith("cake:")) {
               cake = true;
            } else {
               kat = true;
            }
         }
      }
      if (forge.isEmpty() && !cake && !kat) {
         return;
      }
      // Cakes are eaten together, so they run out together: one message for the lot.
      boolean allCakes = cake;
      timers.entrySet().removeIf(e -> e.getValue().end <= (allCakes && e.getKey().startsWith("cake:") ? now + 600_000L : now));
      ItemStore.changed();
      if (!forge.isEmpty() && c().forge) {
         this.alert("§6Forge done: §f" + String.join("§7, §f", forge));
      }
      if (kat && c().kat) {
         this.alert("§6Kat is done with your pet.");
      }
      if (cake && c().cake) {
         this.alert("§dYour Century Cake buffs are running out.");
      }
   }

   private void alert(String text) {
      Chat.mod(text);
      if (c().sound) {
         net.minecraft.client.Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.4F, 0.8F));
      }
   }

   private List<String> lines(boolean preview) {
      if (preview) {
         return List.of("§6Refined Diamond §f3h 20m", "§6Kat's pet upgrade §f1d 4h", "§dCentury Cakes §f31h 5m");
      }
      long now = System.currentTimeMillis();
      List<ItemStore.Timer> shown = new ArrayList<>();
      ItemStore.Timer cake = null;
      for (Map.Entry<String, ItemStore.Timer> e : ItemStore.profile().timers.entrySet()) {
         ItemStore.Timer t = e.getValue();
         if (e.getKey().startsWith("cake:")) {
            cake = cake == null || t.end < cake.end ? t : cake;
         } else if (e.getKey().startsWith("forge:") ? c().forge : c().kat) {
            shown.add(t);
         }
      }
      shown.sort(Comparator.comparingLong(t -> t.end));
      List<String> out = new ArrayList<>();
      for (ItemStore.Timer t : shown) {
         out.add("§6" + t.label + " §f" + Durations.shortText(t.end - now));
      }
      if (cake != null && c().cake) {
         out.add("§dCentury Cakes §f" + Durations.shortText(cake.end - now));
      }
      return out;
   }

   public static final class Config {
      private static Config instance;
      public boolean forge = true;
      public boolean kat = true;
      public boolean cake = true;
      public boolean sound = true;
      public boolean hud = true;
      public boolean box = true;
      public int opacity = 60;
      public HudPos pos = new HudPos(0.01F, 0.55F);

      static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("itemreminders", Config.class, Config::new);
            if (instance.pos == null) {
               instance.pos = new Config().pos;
            }
         }
         return instance;
      }

      void save() {
         JsonConfig.save("itemreminders", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Forge & Cake Reminders", parent);
      }

      @Override
      protected void buildRows() {
         Config c = c();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Forge items", () -> c.forge, v -> c.forge = v));
         this.rows.add(new Toggle("Kat pet upgrades", () -> c.kat, v -> c.kat = v));
         this.rows.add(new Toggle("Century Cake buffs", () -> c.cake, v -> c.cake = v));
         this.rows.add(new Toggle("Play a sound", () -> c.sound, v -> c.sound = v));
         this.rows.add(new Toggle("Show timers on screen", () -> c.hud, v -> c.hud = v));
         this.rows.add(new Toggle("Background box", () -> c.box, v -> c.box = v));
         this.rows.add(new Slider("Box opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      }

      @Override
      protected void save() {
         c().save();
      }
   }
}
