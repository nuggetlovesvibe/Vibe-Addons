package com.vibeaddons.features.petdisplay;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.Bubble;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * Pet Rule Notification: a bubble (or title) with the pet's name, in its rarity colour, whenever a Hypixel
 * Autopet rule swaps your pet ("Autopet equipped your [Lvl 100] Golden Dragon! VIEW RULE").
 */
public final class PetRuleNotification extends Feature {
   public static final PetRuleNotification INSTANCE = new PetRuleNotification();
   private static final Pattern AUTOPET = Pattern.compile("Autopet equipped your \\[Lvl (\\d+)] (.+?)! ?(?:VIEW RULE)?\\s*$");
   private static final Pattern TRAILING_SYMBOLS = Pattern.compile("[^A-Za-z0-9')\\]]+$");
   private static final Pattern COLOR = Pattern.compile("§[0-9a-fA-F]");
   private final Bubble bubble = new Bubble("❖", () -> c().bubble, () -> c().bubblePos);

   private PetRuleNotification() {
      super("petrulenotify", "Pet Rule Notification", "Shows the pet name when an Autopet rule swaps your pet", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "❖";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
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
      this.bubble.register("Pet Rule Notification", "pet_rule_bubble", () -> this.isEnabled() && c().style == Config.BUBBLE, () -> c().save(),
         "§6Golden Dragon", "§7Autopet §8· §7Lvl 200", new HudPos(0.42F, 0.18F));
      ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) {
            return;
         }
         try {
            this.onChat(message);
         } catch (Exception ignored) {
         }
      });
   }

   private void onChat(Component message) {
      String plain = Skyblock.strip(message.getString()).trim();
      Matcher m = AUTOPET.matcher(plain);
      if (!m.find()) {
         return;
      }
      String name = TRAILING_SYMBOLS.matcher(m.group(2)).replaceAll("").trim();
      if (name.isEmpty()) {
         return;
      }
      this.notify(rarityColor(ItemData.formatted(message), name) + name, Integer.parseInt(m.group(1)));
   }

   private void notify(String coloredName, int level) {
      Config c = c();
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         String sub = c.showLevel ? "§7Autopet §8· §7Lvl " + level : "§7Autopet";
         if (c.style == Config.TITLE) {
            mc.gui.hud.setTimes(0, Math.round(c.bubble.seconds * 20.0F), 10);
            mc.gui.hud.setTitle(Component.literal(coloredName));
            mc.gui.hud.setSubtitle(Component.literal(sub));
         } else {
            this.bubble.show(coloredName, sub);
         }
         if (c.sound) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2F, 0.6F));
         }
      });
   }

   /** Last colour code before the pet name in the formatted chat line (Hypixel colours it by rarity). */
   private static String rarityColor(String formatted, String name) {
      int at = formatted.indexOf(name.substring(0, Math.min(3, name.length())));
      String head = at < 0 ? formatted : formatted.substring(0, at);
      Matcher m = COLOR.matcher(head);
      String color = "§f";
      while (m.find()) {
         color = m.group();
      }
      return color;
   }

   public static final class Config {
      private static Config instance;
      public static final int BUBBLE = 0;
      public static final int TITLE = 1;
      public static final String[] STYLES = {"Bubble", "Title"};
      public int style = BUBBLE;
      public boolean showLevel = true;
      public boolean sound = true;
      public Bubble.Style bubble = new Bubble.Style();
      public HudPos bubblePos = new HudPos(0.42F, 0.18F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("petrulenotify", Config.class, Config::new);
            Config d = new Config();
            if (instance.bubble == null) instance.bubble = d.bubble;
            if (instance.bubblePos == null) instance.bubblePos = d.bubblePos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("petrulenotify", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Pet Rule Notification", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Dropdown("Style", Config.STYLES, () -> c.style, v -> c.style = v));
         this.rows.add(new Toggle("Show pet level", () -> c.showLevel, v -> c.showLevel = v));
         this.rows.add(new Toggle("Sound", () -> c.sound, v -> c.sound = v));
         this.rows.add(new Link("Move / resize bubble", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Link("Preview", () -> "Close menu & show", () -> {
            Config.get().save();
            Minecraft.getInstance().gui.setScreen(null);
            INSTANCE.notify("§6Golden Dragon", 200);
            return null;
         }));
         Bubble.rows(this, this.rows, c.bubble);
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
