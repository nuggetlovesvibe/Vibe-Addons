package com.vibeaddons;

import com.vibeaddons.core.FeatureManager;
import com.vibeaddons.core.VibeCommand;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.features.galaxyhand.GalaxyHandFeature;
import com.vibeaddons.features.renderoptimiser.RenderOptimiser;
import com.vibeaddons.features.itemanimations.ItemAnimations;
import com.vibeaddons.features.playerdisplay.PlayerDisplay;
import com.vibeaddons.features.chatcommands.ChatCommands;
import com.vibeaddons.features.commandkeybinds.CommandKeybinds;
import com.vibeaddons.features.etherwarp.EtherwarpOverlay;
import com.vibeaddons.features.corpseesp.CorpseEsp;
import com.vibeaddons.features.slotbinding.SlotBinding;
import com.vibeaddons.features.itemrarity.ItemRarityFeature;
import com.vibeaddons.features.protectitem.ProtectItem;
import com.vibeaddons.features.darkmode.DarkMode;
import com.vibeaddons.features.tunnelmaps.TunnelMapsFeature;
import com.vibeaddons.core.ui.VibeMenuScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import com.vibeaddons.core.ui.HudMessage;
import com.vibeaddons.core.update.UpdatePopup;
import com.vibeaddons.core.update.Updater;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public final class VibeAddons implements ClientModInitializer {
   public static final String MOD_ID = "vibeaddons";
   public static final String NAME = "Vibe Addons";

   /** Shared Controls category for every feature's key bindings. */
   public static final KeyMapping.Category KEY_CATEGORY = KeyMapping.Category.register(id("main"));

   public static Identifier id(String path) {
      return Identifier.fromNamespaceAndPath(MOD_ID, path);
   }

   public static String version() {
      return FabricLoader.getInstance().getModContainer(MOD_ID).map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
   }

   private static KeyMapping menuKey;
   private static boolean openMenu;
   private static long nextCheck = System.currentTimeMillis() + 300000L;
   private static boolean announced;

   /** Opens the main menu on the next tick (safe to call from commands, which run while chat is open). */
   public static void requestOpenMenu() {
      openMenu = true;
   }

   @Override
   public void onInitializeClient() {
      if ("1".equals(System.getenv("VIBE_MIXIN_AUDIT"))) {
         // CI only: force every mixin target to load so a bad injection shows up before release.
         try {
            org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().audit();
            System.out.println("VIBE_AUDIT_OK");
         } catch (Throwable t) {
            System.out.println("VIBE_AUDIT_FAIL");
            t.printStackTrace(System.out);
         }
         Runtime.getRuntime().halt(0);
      }
      if ("1".equals(System.getenv("VIBE_SHADER_CHECK"))) {
         // CI only: start the game until the first resource load finishes (vanilla shaders, with the Galaxy Hand
         // patch, are compiled then), then quit. Shader errors land in the log.
         int[] ticks = {0};
         SafeEvents.END_CLIENT_TICK.register(client -> {
            // The title screen is shown once the first resource load has finished.
            if (client.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen && ++ticks[0] > 40) {
               System.out.println("VIBE_SHADERS_LOADED");
               Runtime.getRuntime().halt(0);
            }
         });
      }
      // Register every feature here. Each one lives in its own package under features/.
      FeatureManager.register(GalaxyHandFeature.INSTANCE);
      FeatureManager.register(TunnelMapsFeature.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.profileviewer.ProfileViewer.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.skilloverflow.SkillOverflow.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemlist.ItemList.INSTANCE);
      //#if MC >= 26.3
      //$$ FeatureManager.register(com.vibeaddons.features.waypointer.WaypointsFeature.INSTANCE);
      //#endif
      FeatureManager.register(com.vibeaddons.features.croesus.ChestProfit.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.mobhighlight.MobHighlight.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dwarven.PuzzlerFetchur.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dwarven.MetalDetector.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.experiments.ExperimentSolver.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.experiments.AutoExperiment.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.kuudra.KuudraWaypoints.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.diana.DianaGuesser.INSTANCE);
      FeatureManager.register(RenderOptimiser.INSTANCE);
      FeatureManager.register(ItemAnimations.INSTANCE);
      FeatureManager.register(PlayerDisplay.INSTANCE);
      FeatureManager.register(ChatCommands.INSTANCE);
      FeatureManager.register(CommandKeybinds.INSTANCE);
      FeatureManager.register(EtherwarpOverlay.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.gyro.GyroOverlay.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.etherwarp.LeftClickEtherwarp.INSTANCE);
      FeatureManager.register(CorpseEsp.INSTANCE);
      FeatureManager.register(SlotBinding.INSTANCE);
      FeatureManager.register(ItemRarityFeature.INSTANCE);
      FeatureManager.register(ProtectItem.INSTANCE);
      // Lost from this list in the 1.34.0 Fluffy merge (Fluffy had removed Auto Sell); Vibe keeps it.
      FeatureManager.register(com.vibeaddons.features.autosell.AutoSell.INSTANCE);
      FeatureManager.register(DarkMode.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.playeresp.PlayerEspFeature.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.kippyhat.KippyHatFeature.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.catcosmetics.CatEars.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.catcosmetics.CatTail.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.cape.CapeFeature.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.customnames.CustomNames.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.customitems.CustomItems.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.armorhider.ArmorHider.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.playerscale.PlayerScale.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.musicdisplay.MusicDisplay.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.petdisplay.PetDisplay.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.petdisplay.PetRuleNotification.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.blockcoords.BlockCoords.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.zoom.Zoom.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.customfov.CustomFov.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.chatpeek.ChatPeek.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.chatextender.ChatExtender.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.chattweaks.ChatTweaks.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.npcchat.HideNpcChat.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.packdisabler.PackDisabler.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.chatreplacements.ChatReplacements.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.bookcombine.AutoBookCombine.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.autofish.AutoFish.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dojo.Dojo.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.commissionhud.CommissionHud.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.commissionhighlight.CommissionHighlight.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.autocommission.AutoClaimCommission.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.perfhud.PerfHud.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.scoreboard.CustomScoreboard.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.norecipebook.NoRecipeBook.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.custominventory.CustomInventory.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.inventoryhud.InventoryHud.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.storageoverlay.StorageOverlay.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.commandshortcuts.CommandShortcuts.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemvalue.ItemValue.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.togglesprint.ToggleSprint.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.enchantcolors.EnchantColors.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.abilityalert.MiningAbilityAlert.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.lowhealth.LowHealthAlert.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.slayertimer.SlayerTimer.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.particlehider.ParticleHider.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.breaksounds.BreakSounds.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.deployables.DeployableTimer.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.arrows.Arrows.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.twilightpoison.TwilightPoison.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.blazeslayer.BlazeSlayer.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.gummybear.GummyBear.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.pickobulus.PickobulusOutline.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dps.DpsMeter.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.compactdamage.CompactDamage.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.breakticks.BreakTicks.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.profittracker.ProfitTracker.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.slayerprofit.SlayerProfit.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.partyslayer.PartySlayer.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.soundtoggles.SoundToggles.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.scrolltooltips.ScrollableTooltips.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.organdonor.OrganDonorMute.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.endermanferocity.EndermanFerocity.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.slayerbosses.SlayerBosses.Revenant.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.slayerbosses.SlayerBosses.Tarantula.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.slayerbosses.SlayerBosses.Sven.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.slayerbosses.SlayerBosses.Voidgloom.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.slayerbosses.SlayerBosses.Vampire.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.slayerbosses.SlayerBosses.HealthHud.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.keepcursor.KeepCursor.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.StarMobHighlight.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.BloodCampHelper.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.AutoRequeue.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.F7Helpers.Dragons.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.F7Helpers.Relics.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.F7Helpers.Melody.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.F7Helpers.Blessings.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.MoreHelpers.Mimic.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.MoreHelpers.Terracotta.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.MoreHelpers.SpringBoots.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.MoreHelpers.FireFreeze.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.MoreHelpers.FarmingHud.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.MoreHelpers.Jacob.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.MoreHelpers.SeaCreatures.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.PickedHelpers.Teammates.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.BigNames.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.BigHitboxes.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.PickedHelpers.TrophyFish.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.trophyfish.TrophyFishMenu.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemvalue.ContainerValue.SackValue.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemvalue.ContainerValue.StorageValue.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemvalue.TradeHelpers.Value.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemvalue.TradeHelpers.Protection.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemvalue.AuctionPriceInput.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemvalue.AuctionGuard.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemvalue.BazaarOrders.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemvalue.SearchSuggestions.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemvalue.EstimatedValue.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemtools.ItemFinder.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemtools.MissingAccessories.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemtools.MissingMuseum.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemtools.MissingEnchants.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemtools.PickupLog.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemtools.ItemReminders.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemtools.PetsGrid.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.equipment.EquipmentDisplay.INSTANCE);


      FeatureManager.register(com.vibeaddons.features.garden.VisitorHelper.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.garden.PestTracker.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.powder.Powder.Display.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.powder.Powder.Tracker.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.DoorEsp.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.ClickedSecrets.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.DungeonRecap.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.SackRefill.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.ArchitectDraft.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.BossDrops.SpiritBow.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.BossDrops.HideWitherborn.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.LeapMenu.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.MageBeam.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.DungeonMap.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.SecretWaypoints.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.DungeonWaypoints.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.RoomNotifications.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.PuzzleSolvers.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.TerminalSolvers.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.dungeons.HideDungeonTags.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.screenstretch.ScreenStretch.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.autoclosechest.AutoCloseChest.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.nametags.NametagTweaks.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.floor7.F7Devices.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.floor7.AutoI4.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.floor7.MaxorCrystals.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.floor7.F7Titles.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.floor7.TerminalWaypoints.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.quoi.Splits.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.quoi.TickTimers.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.quoi.ScoreCalculator.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.timers.RagAxeTimer.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.timers.MaskTimers.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.partyfinder.PartyFinderHelper.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.partyfinder.PartyFinderOverlay.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.partyfinder.PartyQueueDisplay.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.partyfinder.PartyJoinProfile.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.partyfinder.PartyRequirements.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.partyfinder.PartyBlacklist.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.partyfinder.PositionMessages.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.timers.SkyblockKick.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.bobber.BobberTimer.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.chocolate.ChocolateFactory.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.crystalhollows.CrystalMap.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.crystalhollows.CrystalWaypoints.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.fancytab.FancyTabList.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.fullinv.FullInventory.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.signcalc.SignCalculator.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.wardrobekeys.WardrobeKeys.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.mirrorverse.Mirrorverse.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.rift.Rift.Time.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.rift.Rift.Motes.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.rift.Rift.Effigies.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.rift.Rift.Vampire.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.rift.Rift.Highlight.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.rift.RiftWaypoints.Souls.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.rift.RiftWaypoints.Effigies.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.rift.RiftWaypoints.Parkour.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.clock.Clock.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.customsky.CustomSky.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.customweather.CustomWeather.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.timechanger.TimeChanger.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.crosshair.CustomCrosshair.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.screenfilters.ScreenFilters.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.motionblur.MotionBlur.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.helditemname.HeldItemName.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.instantsneak.InstantSneak.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.chatsearch.ChatSearch.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.picturehud.PictureHud.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.hats.Hats.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.raredrops.RareDrops.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.noconfirm.SkipConfirm.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.carnival.Carnival.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.foraging.ForagingHelpers.Galatea.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.foraging.ForagingHelpers.Hotf.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.fossil.FossilExcavatorSolver.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.fossil.AutoExcavator.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.fossil.ExcavatorProfitTracker.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.fossil.ScrapFromSacks.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.mininghelpers.MiningHelpers.Ghosts.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.mininghelpers.MiningHelpers.Events.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.mininghelpers.MiningHelpers.Calendar.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemquality.ItemQuality.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.bobber.HideBobbers.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.crimson.CrimsonHelper.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.garden.ComposterDisplay.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.minion.MinionHelper.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.invbuttons.InventoryButtons.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.itemrename.ItemRename.INSTANCE);
      FeatureManager.register(com.vibeaddons.features.chatimage.ChatImagePreview.INSTANCE);
      com.vibeaddons.core.util.PartyTracker.register();
      com.vibeaddons.core.util.Ticks.register();
      com.vibeaddons.core.util.Dungeon.register();
      com.vibeaddons.core.util.F7.register();
      com.vibeaddons.core.util.ServerStats.register();

      com.vibeaddons.core.License.register();
      FeatureManager.init();
      com.vibeaddons.features.chatcopier.ChatCopier.register();
      VibeCommand.register();
      UpdatePopup.register();
      HudMessage.register();
      Updater.checkAsync();
      // Right Shift opens the main menu by default.
      menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.vibeaddons.menu", InputConstants.Type.KEYSYM, InputConstants.KEY_RSHIFT, KEY_CATEGORY));
      net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(VibeAddons::fixBadKeys);
      SafeEvents.END_CLIENT_TICK.register(client -> {
         while (menuKey.consumeClick()) {
            openMenu = true;
         }
         if (openMenu && !com.vibeaddons.core.License.allowed()) {
            openMenu = false;
            HudMessage.show("§cVibe Addons is locked §7- type /vibe key <your key>", 5000L);
         }
         if (openMenu && client.gui.screen() == null) {
            openMenu = false;
            client.gui.setScreen(VibeMenuScreen.open(null));
         }
         if (System.currentTimeMillis() >= nextCheck) {
            nextCheck = System.currentTimeMillis() + (5L + (long)(Math.random() * 5.0)) * 60000L;
            Updater.State st = Updater.state();
            if (st == Updater.State.UP_TO_DATE || st == Updater.State.FAILED || st == Updater.State.IDLE || st == Updater.State.AVAILABLE) {
               Updater.checkAsync();
            }
         }
         if (Updater.state() == Updater.State.AVAILABLE && !announced && client.player != null) {
            announced = true;
            // Chat line instead of the on-screen text; the corner bubble (UpdatePopup) still shows in menus.
            com.vibeaddons.core.util.Chat.mod("§fUpdate available: §dV" + Updater.latestVersion() + " §7(you have V" + Updater.currentVersion() + "). §fType §d/vibe update §for open any menu to install it.");
         }
      });
   }

   /**
    * Older builds registered some unbound keys with code -1, which Minecraft saved to options.txt as
    * "key.keyboard.-1". On 26.3 that index crashes key polling, so reset any keyboard binding with an
    * impossible code to unbound and save the fixed options.
    */
   private static void fixBadKeys(net.minecraft.client.Minecraft mc) {
      boolean changed = false;
      for (KeyMapping m : mc.options.keyMappings) {
         InputConstants.Key k = KeyMappingHelper.getBoundKeyOf(m);
         if (k.getType() == InputConstants.Type.KEYSYM && (k.getValue() < 0 || k.getValue() > 511)) {
            org.slf4j.LoggerFactory.getLogger("vibeaddons").warn("Resetting key {} with invalid code {} to unbound", m.getName(), k.getValue());
            m.setKey(InputConstants.UNKNOWN);
            changed = true;
         }
      }
      if (changed) {
         KeyMapping.resetMapping();
         mc.options.save();
      }
   }
}
