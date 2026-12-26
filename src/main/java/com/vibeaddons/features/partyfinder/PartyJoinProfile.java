package com.vibeaddons.features.partyfinder;

import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.HudStyle;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.PartyTracker;
import com.vibeaddons.features.partyfinder.FinderParty.Member;
import com.vibeaddons.features.profileviewer.ProfileViewer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Party Join Profile: a small card when someone joins your group through Party Finder. Class and level always; times,
 * magical power, secrets, armor and hotbar with a Hypixel API key. Without one it shows what they wear if they're near you.
 */
public final class PartyJoinProfile extends Feature {
   public static final PartyJoinProfile INSTANCE = new PartyJoinProfile();
   private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
   private static final int WIDTH = 176;
   private Member shown;
   private long until;

   private PartyJoinProfile() {
      super("partyjoinprofile", "Party Join Profile", "When someone joins your group from Party Finder, shows a mini profile: class, S and S+ times, magical power, secrets, armor and hotbar (stats need your own Hypixel API key)", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "☺";
   }

   @Override
   public int iconColor() {
      return 0xFF51CF66;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      PartyQueue.register();
      PartyQueue.JOINED.add(this::onJoin);
      HudLayout.register(new PosElement("Party Join Profile", () -> Config.get().pos, new Config().pos, () -> WIDTH, () -> height(sampleLines(), true),
         g -> this.card(g, sampleLines(), sampleItems(), sampleItems()), () -> Config.get().save(), this::isEnabled));
      SafeEvents.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("party_join_profile"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (this.shown == null || !this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         if (System.currentTimeMillis() > this.until) {
            this.shown = null;
            return;
         }
         try {
            this.draw(mc, g);
         } catch (Throwable t) {
            this.shown = null;
         }
      });
   }

   private void onJoin(Member m) {
      if (!this.isEnabled()) {
         return;
      }
      this.shown = m;
      this.until = System.currentTimeMillis() + Config.get().seconds * 1000L;
      if (Config.get().chat) {
         Component line = Component.empty().append(ProfileViewer.clickableName("§f", m.name())).append(" " + PartyQueueDisplay.code(m.clazz()) + m.clazz() + " §7" + m.level() + " ");
         if (PartyTracker.isLeader()) {
            line = line.copy().append(button("§c[Kick]", "/party kick " + m.name())).append(" ").append(button("§8[Blacklist]", "/vibe blacklist add " + m.name()));
         }
         Chat.mod(line);
      }
   }

   private static Component button(String text, String command) {
      return Component.literal(text).withStyle(s -> s.withClickEvent(new ClickEvent.RunCommand(command)));
   }

   private void draw(Minecraft mc, GuiGraphicsExtractor g) {
      HypixelStats.Result r = HypixelStats.peek(this.shown.name());
      PlayerStats st = r == null ? null : r.stats();
      List<ItemStack> armor = st != null && st.inventoryApi() ? st.armor() : nearby(mc, this.shown.name());
      List<ItemStack> hotbar = st != null ? st.hotbar() : List.of();
      HudPos p = Config.get().pos;
      g.pose().pushMatrix();
      g.pose().translate(p.x(mc.getWindow().getGuiScaledWidth()), p.y(mc.getWindow().getGuiScaledHeight()));
      g.pose().scale(p.scale, p.scale);
      this.card(g, lines(this.shown, r, PartyQueue.floor(), PartyQueue.master()), armor, hotbar);
      g.pose().popMatrix();
   }

   /** What a player near you wears and holds, for when there are no API stats. */
   private static List<ItemStack> nearby(Minecraft mc, String name) {
      List<ItemStack> out = new ArrayList<>();
      if (mc.level != null) {
         for (Player p : mc.level.players()) {
            if (p.getGameProfile().name().equalsIgnoreCase(name)) {
               for (EquipmentSlot s : ARMOR) {
                  out.add(p.getItemBySlot(s));
               }
               out.add(p.getMainHandItem());
            }
         }
      }
      return out;
   }

   /** The card's text. Shared with the Party Finder overlay's member details. */
   static List<String> lines(Member m, HypixelStats.Result r, int floor, boolean master) {
      List<String> out = new ArrayList<>();
      out.add("§f§l" + m.name() + " §r" + PartyQueueDisplay.code(m.clazz()) + m.clazz() + " §7" + (m.level() > 0 ? m.level() : ""));
      out.addAll(statLines(r, floor, master));
      if (PartyBlacklist.INSTANCE.isEnabled() && PartyBlacklist.listed(m.name())) {
         out.add("§c§lBlacklisted" + PartyBlacklist.reasonSuffix(m.name()));
      }
      return out;
   }

   static List<String> statLines(HypixelStats.Result r, int floor, boolean master) {
      if (r == null) {
         return List.of("§8No Hypixel API key: /vibe hypixelkey");
      }
      if (r.loading()) {
         return List.of("§7Loading stats...");
      }
      if (r.stats() == null) {
         return List.of("§cNo stats: " + r.error());
      }
      PlayerStats s = r.stats();
      List<String> out = new ArrayList<>();
      out.add(String.format(Locale.ROOT, "§7Cata §e%.1f §8| §7Avg §e%.1f §8| §7MP %s", s.cata(), s.classAverage(), s.magicalPower() < 0 ? "§8?" : "§d" + s.magicalPower()));
      if (floor >= 0) {
         out.add("§7" + FinderParty.floorName(floor, master) + " S+ §a" + PlayerStats.time(s.sPlusOn(floor, master)) + " §8| §7S §e" + PlayerStats.time(s.sOn(floor, master)));
      }
      out.add(String.format(Locale.ROOT, "§7Secrets §b%,d §8(§b%.1f§8/run)", s.secrets(), s.secretsPerRun()));
      if (!s.inventoryApi()) {
         out.add("§cInventory API off");
      }
      return out;
   }

   private static int height(List<String> lines, boolean items) {
      return HudStyle.padY() * 2 + lines.size() * 10 - 2 + (items ? 40 : 0);
   }

   private void card(GuiGraphicsExtractor g, List<String> lines, List<ItemStack> armor, List<ItemStack> hotbar) {
      Font f = Minecraft.getInstance().font;
      boolean items = !armor.isEmpty() || !hotbar.isEmpty();
      int w = WIDTH;
      for (String l : lines) {
         w = Math.max(w, Fonts.width(f, l) + HudStyle.padX() * 2);
      }
      HudStyle.box(g, w, height(lines, items), Config.get().opacity, true, Config.get().transparent);
      int x = HudStyle.padX();
      int y = HudStyle.padY();
      for (String l : lines) {
         HudStyle.text(g, f, l, x, y, 0xFFFFFFFF);
         y += 10;
      }
      row(g, armor, x, y);
      row(g, hotbar, x, y + 19);
   }

   private static void row(GuiGraphicsExtractor g, List<ItemStack> items, int x, int y) {
      for (int i = 0; i < Math.min(9, items.size()); i++) {
         if (!items.get(i).isEmpty()) {
            g.item(items.get(i), x + i * 18, y);
         }
      }
   }

   private static List<String> sampleLines() {
      return List.of("§f§lSteve §r§bMage §750", "§7Cata §e48.2 §8| §7Avg §e45.1 §8| §7MP §d1420", "§7M7 S+ §a4:55 §8| §7S §e4:48", "§7Secrets §b45,120 §8(§b9.8§8/run)");
   }

   private static List<ItemStack> sampleItems() {
      return List.of(new ItemStack(Items.GOLDEN_HELMET), new ItemStack(Items.LEATHER_CHESTPLATE), new ItemStack(Items.LEATHER_LEGGINGS), new ItemStack(Items.LEATHER_BOOTS));
   }

   /** Takes the API key from the clipboard, so it never shows on screen. */
   static void pasteKey() {
      HypixelStats.setKey(Minecraft.getInstance().keyboardHandler.getClipboard());
   }

   public static final class Config {
      private static Config instance;
      public HudPos pos = new HudPos(0.01F, 0.55F);
      public int opacity = 75;
      public boolean transparent = false;
      public int seconds = 12;
      public boolean chat = true;

      static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("partyjoinprofile", Config.class, Config::new);
         }
         return instance;
      }

      void save() {
         JsonConfig.save("partyjoinprofile", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Party Join Profile", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Action("Hypixel API key: " + HypixelStats.keyState() + " (click to paste)", PartyJoinProfile::pasteKey));
         this.rows.add(new Slider("Show for", 3, 60, 1, () -> c.seconds, v -> c.seconds = (int)Math.round(v), v -> Math.round(v) + "s"));
         this.rows.add(new Toggle("Chat line with Kick and Blacklist buttons", () -> c.chat, v -> c.chat = v));
         this.rows.add(new Slider("Background opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Transparent", () -> c.transparent, v -> c.transparent = v));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
