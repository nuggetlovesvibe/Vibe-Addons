package com.vibeaddons.features.pickobulus;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.breakticks.BreakTicks;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Pickobulus Outline: while holding a mining tool, outlines the ores your Pickobulus would mine where you're looking.
 * The radius comes from your Pickobulus level: 1, +1 at Core of the Mountain 2 (read from the /hotm menu), +1 with a
 * Blue Cheese Goblin Omelette on the held drill.
 */
public final class PickobulusOutline extends Feature {
   public static final PickobulusOutline INSTANCE = new PickobulusOutline();
   static final String[] STYLES = {"Filled", "Outline", "Filled + Outline"};
   /** Explosion radius by Pickobulus level 1-3 (Hypixel SkyBlock wiki: 3 blocks at every level). */
   private static final int[] RADIUS = {3, 3, 3};
   private static final Pattern LEVEL = Pattern.compile("Level (\\d+)");
   private static final Pattern TAB_PICKO = Pattern.compile("^\\s*Pickobulus:\\s*(.+?)\\s*$", Pattern.CASE_INSENSITIVE);
   private static final Pattern TAB_ANY_ABILITY = Pattern.compile("^\\s*(Mining Speed Boost|Maniac Miner|Gemstone Infusion|Sheer Force|Anomalous Desire|Tunnel Vision|Hazardous Miner|Vein Seeker|Mining Fiesta):", Pattern.CASE_INSENSITIVE);

   /** From the tab list: 1 = Pickobulus selected, 0 = another ability, -1 = unknown. */
   private int tabSelected = -1;
   private boolean tabReady = true;
   private int tick;

   private PickobulusOutline() {
      super("pickobulus", "Pickobulus Outline", "Outlines the ores your Pickobulus would mine, sized by your Core of the Mountain level", Category.MINING, false);
   }

   @Override
   public String icon() {
      return "✹";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new PickobulusScreen(parent);
   }

   private static PickobulusConfig c() {
      return PickobulusConfig.get();
   }

   @Override
   public void init() {
      PickobulusConfig.get();
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.onTick(mc);
         } catch (Throwable ignored) {
         }
      });
      SafeEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
   }

   /** Pickobulus level 1-3. */
   int abilityLevel() {
      int lvl = 1;
      if (c().coreLevel >= 2) {
         lvl++;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && ItemData.tag(mc.player.getMainHandItem()).getStringOr("drill_part_upgrade_module", "").toLowerCase(Locale.ROOT).contains("blue_cheese")) {
         lvl++;
      }
      return Math.min(3, lvl);
   }

   int autoRadius() {
      return RADIUS[this.abilityLevel() - 1];
   }

   int radius() {
      return c().radiusOverride > 0 ? c().radiusOverride : this.autoRadius();
   }

   private void onTick(Minecraft mc) {
      if (!this.isEnabled() || mc.player == null) {
         return;
      }
      if (mc.gui.screen() instanceof AbstractContainerScreen<?> s && Skyblock.strip(s.getTitle().getString()).contains("Heart of the Mountain")) {
         this.readHotm(mc, s);
      }
      if (++this.tick % 20 == 0) {
         this.readTab(mc);
      }
   }

   /** Core of the Mountain's level from the HOTM menu ("Peak of the Mountain" before the rework). */
   private void readHotm(Minecraft mc, AbstractContainerScreen<?> s) {
      for (Slot slot : s.getMenu().slots) {
         if (slot.container == mc.player.getInventory()) {
            continue;
         }
         ItemStack st = slot.getItem();
         if (st.isEmpty()) {
            continue;
         }
         String name = Skyblock.strip(st.getHoverName().getString());
         if (!name.contains("Core of the Mountain") && !name.contains("Peak of the Mountain")) {
            continue;
         }
         int level = -1;
         for (String line : ItemData.lore(st)) {
            Matcher m = LEVEL.matcher(Skyblock.strip(line));
            if (m.find()) {
               level = Integer.parseInt(m.group(1));
               break;
            }
         }
         if (level < 0) {
            Matcher m = LEVEL.matcher(name);
            level = m.find() ? Integer.parseInt(m.group(1)) : -1;
         }
         if (level >= 0 && level != c().coreLevel) {
            c().coreLevel = level;
            c().save();
         }
         return;
      }
   }

   private void readTab(Minecraft mc) {
      if (mc.getConnection() == null) {
         return;
      }
      int selected = -1;
      boolean ready = true;
      for (PlayerInfo info : new ArrayList<>(mc.getConnection().getListedOnlinePlayers())) {
         Component name = info.getTabListDisplayName();
         if (name == null) {
            continue;
         }
         String l = Skyblock.strip(name.getString());
         Matcher m = TAB_PICKO.matcher(l);
         if (m.find()) {
            selected = 1;
            String state = m.group(1).toLowerCase(Locale.ROOT);
            ready = state.contains("available") || state.contains("ready");
            break;
         }
         if (TAB_ANY_ABILITY.matcher(l).find()) {
            selected = 0;
         }
      }
      this.tabSelected = selected;
      this.tabReady = ready;
   }

   private static boolean isMiningTool(ItemStack st) {
      if (st.isEmpty()) {
         return false;
      }
      for (String line : ItemData.lore(st)) {
         if (Skyblock.strip(line).contains("Breaking Power")) {
            return true;
         }
      }
      return false;
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      PickobulusConfig c = c();
      if (!this.isEnabled() || mc.gui.screen() != null || mc.player == null || mc.level == null) {
         return;
      }
      LocalPlayer p = mc.player;
      if (!isMiningTool(p.getMainHandItem())) {
         return;
      }
      if (c.onlyWhenSelected && this.tabSelected == 0) {
         return;
      }
      if (c.onlyWhenReady && this.tabSelected == 1 && !this.tabReady) {
         return;
      }
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      HitResult hit = p.pick(c.range, pt, false);
      if (!(hit instanceof BlockHitResult bh) || hit.getType() != HitResult.Type.BLOCK) {
         return;
      }
      BlockPos center = bh.getBlockPos();
      int r = this.radius();
      int rr = r * r;
      int argb = Colors.argb(c.color);
      int rgb = argb & 0xFFFFFF;
      int fill = Math.round(c.fillOpacity / 100.0F * 255.0F) << 24 | rgb;
      List<AABB> boxes = new ArrayList<>();
      BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
      for (int dx = -r; dx <= r; dx++) {
         for (int dy = -r; dy <= r; dy++) {
            for (int dz = -r; dz <= r; dz++) {
               if (dx * dx + dy * dy + dz * dz > rr) {
                  continue;
               }
               pos.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
               BlockState st = mc.level.getBlockState(pos);
               if (st.isAir()) {
                  continue;
               }
               String mined = BreakTicks.minedName(st);
               if (mined == null || !c.includeHardStone && mined.equals("Hard Stone")) {
                  continue;
               }
               boxes.add(new AABB(pos).inflate(0.002));
            }
         }
      }
      for (AABB box : boxes) {
         if (c.style != 1) {
            WorldBoxes.filled(ctx, box, fill, c.throughWalls);
         }
         if (c.style != 0) {
            WorldBoxes.outline(ctx, box, 0xFF000000 | rgb, c.lineWidth, c.throughWalls);
         }
      }
      if (c.centerMarker) {
         WorldBoxes.outline(ctx, new AABB(center).inflate(0.02), 0xFFFFFFFF, c.lineWidth + 1.0F, c.throughWalls);
      }
   }
}
