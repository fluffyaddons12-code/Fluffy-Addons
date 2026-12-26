package com.fluffyaddons;

import com.fluffyaddons.core.FeatureManager;
import com.fluffyaddons.core.FluffyCommand;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.features.galaxyhand.GalaxyHandFeature;
import com.fluffyaddons.features.renderoptimiser.RenderOptimiser;
import com.fluffyaddons.features.itemanimations.ItemAnimations;
import com.fluffyaddons.features.playerdisplay.PlayerDisplay;
import com.fluffyaddons.features.chatcommands.ChatCommands;
import com.fluffyaddons.features.commandkeybinds.CommandKeybinds;
import com.fluffyaddons.features.etherwarp.EtherwarpOverlay;
import com.fluffyaddons.features.corpseesp.CorpseEsp;
import com.fluffyaddons.features.slotbinding.SlotBinding;
import com.fluffyaddons.features.itemrarity.ItemRarityFeature;
import com.fluffyaddons.features.protectitem.ProtectItem;
import com.fluffyaddons.features.darkmode.DarkMode;
import com.fluffyaddons.features.tunnelmaps.TunnelMapsFeature;
import com.fluffyaddons.core.ui.FluffyMenuScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import com.fluffyaddons.core.ui.HudMessage;
import com.fluffyaddons.core.update.UpdatePopup;
import com.fluffyaddons.core.update.Updater;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public final class FluffyAddons implements ClientModInitializer {
   public static final String MOD_ID = "fluffyaddons";
   public static final String NAME = "Fluffy-Addons";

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
      // Listed in Resource Packs, off until the player turns it on.
      net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(MOD_ID).ifPresent(mod ->
            net.fabricmc.fabric.api.resource.v1.ResourceLoader.registerBuiltinPack(id("fluffy_pack"), mod,
                  net.minecraft.network.chat.Component.literal("Fluffy Pack"),
                  net.fabricmc.fabric.api.resource.v1.pack.PackActivationType.NORMAL));
      com.fluffyaddons.core.ui.DarkMenus.register();
      if ("1".equals(System.getenv("FLUFFY_MIXIN_AUDIT"))) {
         // CI only: force every mixin target to load so a bad injection shows up before release.
         try {
            org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().audit();
            System.out.println("FLUFFY_AUDIT_OK");
         } catch (Throwable t) {
            System.out.println("FLUFFY_AUDIT_FAIL");
            t.printStackTrace(System.out);
         }
         Runtime.getRuntime().halt(0);
      }
      if ("1".equals(System.getenv("FLUFFY_SHADER_CHECK"))) {
         // CI only: start the game until the first resource load finishes (vanilla shaders, with the Galaxy Hand
         // patch, are compiled then), then quit. Shader errors land in the log.
         int[] ticks = {0};
         Guard.endTick(client -> {
            // The title screen is shown once the first resource load has finished.
            if (client.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen && ++ticks[0] > 40) {
               System.out.println("FLUFFY_SHADERS_LOADED");
               Runtime.getRuntime().halt(0);
            }
         });
      }
      // Akame, 2026-12-26: turned off (source kept, nothing runs): com.fluffyaddons.features.dungeoncrash.DungeonMapCrash.register();
      // Register every feature here. Each one lives in its own package under features/.
      FeatureManager.register(GalaxyHandFeature.INSTANCE);
      FeatureManager.register(TunnelMapsFeature.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.profileviewer.ProfileViewer.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.skilloverflow.SkillOverflow.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.calendartime.CalendarTime.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.itemquality.ItemQuality.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.itemlist.ItemList.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.itemfinder.ItemFinder.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.missingaccessories.MissingAccessories.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.missingmuseum.MissingMuseum.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.waypoints.Waypoints.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.croesus.ChestProfit.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.mobhighlight.MobHighlight.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dwarven.PuzzlerFetchur.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dwarven.MetalDetector.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.experiments.ExperimentSolver.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.harp.HarpHelper.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.kuudra.KuudraWaypoints.INSTANCE);
      FeatureManager.register(RenderOptimiser.INSTANCE);
      FeatureManager.register(ItemAnimations.INSTANCE);
      FeatureManager.register(PlayerDisplay.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.hidearmorbar.HideArmorBar.INSTANCE);
      FeatureManager.register(ChatCommands.INSTANCE);
      FeatureManager.register(CommandKeybinds.INSTANCE);
      FeatureManager.register(EtherwarpOverlay.INSTANCE);
      FeatureManager.register(CorpseEsp.INSTANCE);
      FeatureManager.register(SlotBinding.INSTANCE);
      FeatureManager.register(ItemRarityFeature.INSTANCE);
      FeatureManager.register(ProtectItem.INSTANCE);
      FeatureManager.register(DarkMode.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.playeresp.PlayerEspFeature.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.hats.HatsFeature.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.catcosmetics.CatEars.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.catcosmetics.CatTail.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.cape.CapeFeature.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.customnames.CustomNames.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.armorhider.ArmorHider.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.playerscale.PlayerScale.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.musicdisplay.MusicDisplay.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.petdisplay.PetDisplay.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.petsmenu.PetsMenu.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.zoom.Zoom.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.motionblur.MotionBlur.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.shaders.Shaders.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.chatpeek.ChatPeek.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.chatextender.ChatExtender.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.chatsearch.ChatSearch.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.chatchannels.ChatChannels.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.chattweaks.ChatTweaks.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.packdisabler.PackDisabler.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.chatreplacements.ChatReplacements.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.bookcombine.AutoBookCombine.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.autofish.AutoFish.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.commissionhud.CommissionHud.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.commissionhighlight.CommissionHighlight.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.autocommission.AutoClaimCommission.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.perfhud.PerfHud.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.scoreboard.CustomScoreboard.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.norecipebook.NoRecipeBook.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.tweaks.NoLoadingScreen.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.tweaks.NoConfirmScreen.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.tweaks.InstantSneak.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.tweaks.NoBreakParticles.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.tweaks.LegacyTextures.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.custominventory.CustomInventory.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.inventoryhud.InventoryHud.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.storageoverlay.StorageOverlay.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.commandshortcuts.CommandShortcuts.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.itemvalue.ItemValue.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.togglesprint.ToggleSprint.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.enchantcolors.EnchantColors.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.missingenchants.MissingEnchants.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.abilityalert.MiningAbilityAlert.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.lowhealth.LowHealthAlert.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.slayertimer.SlayerTimer.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.particlehider.ParticleHider.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.breaksounds.BreakSounds.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.deployables.DeployableTimer.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.arrows.Arrows.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.arrowhit.ArrowHitSound.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.twilightpoison.TwilightPoison.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.blazeslayer.BlazeSlayer.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.gummybear.GummyBear.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.pickobulus.PickobulusOutline.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dps.DpsMeter.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.compactdamage.CompactDamage.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.breakticks.BreakTicks.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.profittracker.ProfitTracker.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.pickuplog.PickupLog.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.slayerprofit.SlayerProfit.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.slayerextras.SlayerRngMeter.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.slayerextras.SlayerWarnings.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.partyslayer.PartySlayer.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.soundtoggles.SoundToggles.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.scrolltooltips.ScrollableTooltips.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.organdonor.OrganDonorMute.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.endermanferocity.EndermanFerocity.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.slayerbosses.SlayerBosses.Revenant.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.slayerbosses.SlayerBosses.Tarantula.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.slayerbosses.SlayerBosses.Sven.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.slayerbosses.SlayerBosses.Voidgloom.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.slayerbosses.SlayerBosses.Vampire.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.slayerbosses.SlayerBosses.HealthHud.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.vengeance.Vengeance.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.carry.CarryCounter.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.golem.GolemHelper.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.keepcursor.KeepCursor.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.StarMobHighlight.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.BloodCampHelper.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.F7Helpers.Dragons.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.F7Helpers.Relics.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.F7Helpers.Melody.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.F7Helpers.Blessings.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.MoreHelpers.Mimic.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.MoreHelpers.Terracotta.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.MoreHelpers.SpringBoots.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.MoreHelpers.FireFreeze.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.MoreHelpers.FarmingHud.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.MoreHelpers.Jacob.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.PickedHelpers.Teammates.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.PickedHelpers.TrophyFish.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishingdrops.RareFishingDrops.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.PickedHelpers.SackValue.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.bazaar.SellOrders.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.bazaar.BazaarSearch.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.bazaar.AuctionSearch.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.equipment.EquipmentDisplay.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.storagevalue.StorageValue.INSTANCE);


      FeatureManager.register(com.fluffyaddons.features.garden.VisitorHelper.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.PestTracker.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.powder.Powder.Display.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.powder.HotmCosts.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.powder.Powder.Tracker.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.DoorEsp.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.LeapMenu.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.MageBeam.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.DungeonMap.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.DungeonRecap.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.SecretWaypoints.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.SecretChime.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.SecretBox.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.SpiritBowHighlight.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.PuzzleSolvers.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.LividSolver.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.RoomAlerts.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.ArchitectDraft.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.TerminalSolvers.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeons.HideDungeonTags.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.screenstretch.ScreenStretch.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.timechanger.TimeChanger.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.customweather.CustomWeather.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.customsky.CustomSky.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.connected.ConnectedTextures.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.autoclosechest.AutoCloseChest.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.nametags.NametagTweaks.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.floor7.F7Devices.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.floor7.MaxorCrystals.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.floor7.F7Titles.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.floor7.TerminalWaypoints.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeonrun.Splits.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeonrun.TickTimers.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.dungeonrun.ScoreCalculator.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.timers.RagAxeTimer.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.timers.MaskTimers.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.partyfinder.PartyFinderHelper.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.partyreqs.PartyRequirements.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.partyfinder.PartyJoinProfile.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.partyfinder.PartyQueueDisplay.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.gfs.AutoGfs.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.timers.SkyblockKick.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.bobber.BobberTimer.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.HotspotFinder.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.WormholeLocator.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.chocolate.ChocolateFactory.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.crystalhollows.CrystalMap.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.crystalhollows.CrystalWaypoints.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fancytab.FancyTabList.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fullinv.FullInventory.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.signcalc.SignCalculator.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.wardrobekeys.WardrobeKeys.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.loadoutkeys.LoadoutKeys.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.mirrorverse.Mirrorverse.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.rift.Rift.Time.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.rift.Rift.Motes.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.rift.Rift.Effigies.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.rift.Rift.Vampire.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.rift.Rift.Highlight.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.rift.RiftWaypoints.Souls.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.rift.RiftWaypoints.Effigies.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.rift.RiftWaypoints.Parkour.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.rift.CraftRoom.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.crimson.RescueMission.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fairysouls.FairySouls.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.clock.Clock.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.pictures.GifHud.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.pictures.MenuBackgrounds.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.pictures.InventoryBackgrounds.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.helditemname.HeldItemName.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.carnival.Carnival.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.ForagingHelpers.Galatea.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.ForagingHelpers.Hotf.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.TreeProgress.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.ForagingTracker.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.AxeCooldown.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.MoongladeBeacon.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.ForestTemple.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.ForestHighlight.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.HideonleafFinder.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.HuntingHighlight.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.LassoAlert.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.HuntaxeLock.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.ShardTracker.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.FusionHelper.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.SafariChecklist.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.foraging.LotumHelper.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.mininghelpers.MiningHelpers.Fossil.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.mininghelpers.MiningHelpers.Ghosts.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.mininghelpers.MiningHelpers.Events.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.wormfarming.WormFarming.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.bobber.HideBobbers.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingRecords.SharkCounter.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingRecords.Bests.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.bobber.NearbyCounter.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingSlotInfo.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.SeaCreatureAlerts.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.SeaCreatureCap.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.SeaCreatureView.Health.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.SeaCreatureView.Glow.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingTrackers.Creatures.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingTrackers.Rare.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingTrackers.Speed.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingTrackers.Treasures.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingTrackers.Cores.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingTrackers.DiceRolls.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingProfit.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingBait.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingAlerts.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingGear.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingWeather.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingChat.Tidy.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingChat.PartyCommands.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingItems.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingView.Declutter.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fishing.FishingView.Lava.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.crimson.CrimsonHelper.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.ComposterDisplay.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.CropMilestones.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.FarmingFortune.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.CropMoney.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.FarmingWeight.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.RareCrops.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.OptimalAngles.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.FarmingSpeed.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.MouseLock.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.CropStart.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.PlotBorders.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.PestPlots.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.SprayDisplay.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.PestTraps.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.PestProfit.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.GreenhouseTimer.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.DnaSolver.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.PhantomleafSolver.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.WateringHelper.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.GlowingMushrooms.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.GardenCosts.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.garden.ContestHelper.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.minion.MinionHelper.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.invbuttons.InventoryButtons.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.itemrename.ItemRename.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.chatimage.ChatImagePreview.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.autorequeue.AutoRequeue.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.partyblacklist.PartyBlacklist.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.automessages.AutoMessages.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.auctioninput.AuctionPriceInput.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.diana.BurrowGuesser.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.diana.BurrowWarp.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.diana.RareMobAlert.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.diana.RareMobHelper.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.diana.DianaProfit.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.diana.DianaMobs.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.diana.DianaSince.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.diana.DianaCommands.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.diana.CrownTracker.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.diana.SphinxSolver.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.gambling.DungeonGambling.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.gambling.VanguardGambling.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.gambling.RngDropTotem.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.mogslayers.Mogslayers.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.mogslayers.AuraModule.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.crosshair.Crosshair.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fun.PlayerAnimals.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fun.FallingCats.INSTANCE);
      if (!FabricLoader.getInstance().isModLoaded("fluffyscare")) {
         FeatureManager.register(com.fluffyaddons.features.fun.JumpScare.INSTANCE);
      }
      FeatureManager.register(com.fluffyaddons.features.fun.CropFever.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fun.ChocolateParty.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fun.HubMapPicture.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fun.LimboTimer.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.fun.TicTacToeCrash.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.wrapped.SkyblockWrapped.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.npcfinder.NpcFinder.INSTANCE);
      FeatureManager.register(com.fluffyaddons.features.witherborn.HideWitherborn.INSTANCE);
      com.fluffyaddons.features.lore.LoreModifications.registerAll();
      com.fluffyaddons.features.trading.TradingHelpers.registerAll();
      com.fluffyaddons.features.warnings.Warnings.registerAll();
      FeatureManager.register(com.fluffyaddons.features.reminders.Reminders.INSTANCE);
      com.fluffyaddons.core.util.PartyTracker.register();
      com.fluffyaddons.core.util.Ticks.register();
      com.fluffyaddons.core.util.F7.register();
      com.fluffyaddons.core.util.Secrets.init();
      com.fluffyaddons.core.util.ServerStats.register();

      com.fluffyaddons.core.License.register();
      FeatureManager.init();
      if ("1".equals(System.getenv("FLUFFY_MODULE_AUDIT"))) {
         // CI/dev only: every module has started; list each with its category, settings screen and HUD elements, then quit.
         int bad = 0;
         java.util.Set<com.fluffyaddons.core.Feature> withHud = new java.util.HashSet<>();
         for (com.fluffyaddons.core.hud.Movable m : com.fluffyaddons.core.hud.HudLayout.registered()) {
            com.fluffyaddons.core.Feature o = com.fluffyaddons.core.hud.HudLayout.owner(m);
            if (o != null) withHud.add(o);
         }
         for (com.fluffyaddons.core.Feature f : FeatureManager.all()) {
            String set;
            try { set = f.createSettingsScreen(null) == null ? "none" : "yes"; } catch (Throwable t) { set = "ERR " + t; bad++; }
            System.out.println("AUDIT " + f.category + " | " + f.name + " | settings=" + set + " | hud=" + withHud.contains(f));
         }
         System.out.println("AUDIT_DONE features=" + FeatureManager.all().size() + " huds=" + com.fluffyaddons.core.hud.HudLayout.registered().size() + " errors=" + bad);
         Runtime.getRuntime().halt(0);
      }
      com.fluffyaddons.features.chatcopier.ChatCopier.register();
      FluffyCommand.register();
      UpdatePopup.register();
      HudMessage.register();
      com.fluffyaddons.core.hud.HudSpacing.register();
      Updater.checkAsync();
      // Right Shift opens the main menu by default.
      menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.fluffyaddons.menu", InputConstants.Type.KEYSYM, InputConstants.KEY_RSHIFT, KEY_CATEGORY));
      net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(FluffyAddons::fixBadKeys);
      Guard.endTick(client -> {
         while (menuKey.consumeClick()) {
            openMenu = true;
         }
         if (openMenu && !com.fluffyaddons.core.License.allowed()) {
            openMenu = false;
            HudMessage.show("§cFluffy-Addons is locked §7- type /fluffy key <your key>", 5000L);
         }
         if (openMenu && client.gui.screen() == null) {
            openMenu = false;
            client.gui.setScreen(FluffyMenuScreen.open(null));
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
            com.fluffyaddons.core.util.Chat.mod("§fUpdate available: §dV" + Updater.latestVersion() + " §7(you have V" + Updater.currentVersion() + "). §fType §d/fluffy update §for open any menu to install it.");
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
            org.slf4j.LoggerFactory.getLogger("fluffyaddons").warn("Resetting key {} with invalid code {} to unbound", m.getName(), k.getValue());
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
