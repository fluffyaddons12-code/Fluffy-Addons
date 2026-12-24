package com.fluffyaddons.core;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.update.Updater;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/** /fluffy opens the menu, /fluffy list lists features, /fluffy toggle &lt;id&gt; flips one, /fluffy disableall turns every module off, /fluffy update checks for / installs updates. Stand-in until the main menu exists. */
public final class FluffyCommand {
   private FluffyCommand() {
   }

   public static void register() {
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(finder("finditem")));
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(accessories("missingacc")));
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(accessories("missingmp")));
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(museum("missingmuseum")));
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
         ClientCommands.literal("fluffy")
            .executes(ctx -> {
               if (!License.allowed()) {
                  return keyHelp(ctx.getSource());
               }
               FluffyAddons.requestOpenMenu();
               return 1;
            })
            .then(ClientCommands.literal("key")
               .executes(ctx -> keyHelp(ctx.getSource()))
               .then(ClientCommands.argument("key", StringArgumentType.greedyString())
                  .executes(ctx -> {
                     License.setKey(StringArgumentType.getString(ctx, "key"));
                     ctx.getSource().sendFeedback(Component.literal("§7Checking key..."));
                     return 1;
                  })))
            .then(ClientCommands.literal("namekey")
               .executes(ctx -> {
                  ctx.getSource().sendFeedback(Component.literal("§dName key: §f/fluffy namekey <key> §7(lets you set a custom name and prefix in the Custom Names settings)"));
                  return 1;
               })
               .then(ClientCommands.argument("key", StringArgumentType.greedyString())
                  .executes(ctx -> {
                     var c = com.fluffyaddons.features.customnames.CustomNamesConfig.get();
                     c.nameKey = StringArgumentType.getString(ctx, "key").trim().toUpperCase();
                     c.save();
                     com.fluffyaddons.features.customnames.CustomNames.INSTANCE.upload(true);
                     ctx.getSource().sendFeedback(Component.literal("§7Name key saved for this account. Set your name and prefix in §f/fluffy §7> Custom Names or on the website."));
                     return 1;
                  })))
            .then(ClientCommands.literal("cropstart")
               .executes(ctx -> {
                  com.fluffyaddons.features.garden.CropStart.set(false);
                  return 1;
               })
               .then(ClientCommands.literal("clear")
                  .executes(ctx -> {
                     com.fluffyaddons.features.garden.CropStart.set(true);
                     return 1;
                  })))
            .then(ClientCommands.literal("cape")
               .executes(ctx -> {
                  ctx.getSource().sendFeedback(Component.literal("§dCape: §f/fluffy cape <link> §7(image or GIF from Discord, Giphy, Tenor, Imgur...) or §f/fluffy cape off"));
                  return 1;
               })
               .then(ClientCommands.argument("link", StringArgumentType.greedyString())
                  .executes(ctx -> {
                     if (!License.allowed()) {
                        return keyHelp(ctx.getSource());
                     }
                     com.fluffyaddons.features.cape.CapeFeature.INSTANCE.setCape(StringArgumentType.getString(ctx, "link"));
                     return 1;
                  })))
            .then(ClientCommands.literal("list").executes(ctx -> list(ctx.getSource())))
            .then(com.fluffyaddons.features.automessages.AutoMessages.node())
            .then(ClientCommands.literal("ferodebug").executes(ctx -> {
               com.fluffyaddons.features.endermanferocity.EndermanFerocity.toggleDebug();
               return 1;
            }))
            .then(ClientCommands.literal("dungeondebug").executes(ctx -> {
               com.fluffyaddons.core.util.Dungeon.dump();
               return 1;
            }))
            .then(ClientCommands.literal("recap").executes(ctx -> {
               com.fluffyaddons.features.dungeons.DungeonRecap.INSTANCE.command();
               return 1;
            }))
            .then(ClientCommands.literal("roomtimes").executes(ctx -> {
               com.fluffyaddons.features.dungeons.DungeonRecap.INSTANCE.openTimes();
               return 1;
            }))
            .then(ClientCommands.literal("slayerdebug").executes(ctx -> {
               com.fluffyaddons.features.partyslayer.PartySlayer.dump();
               return 1;
            }))
            .then(com.fluffyaddons.features.fishing.FishingCommands.build())
            .then(ClientCommands.literal("fishingbests").executes(ctx -> {
               com.fluffyaddons.features.fishing.FishingRecords.Bests.print();
               return 1;
            }))
            .then(finder("find"))
            .then(accessories("accessories"))
            .then(museum("museum"))
            .then(ClientCommands.literal("resetburrows").executes(ctx -> {
               com.fluffyaddons.features.diana.BurrowGuesser.INSTANCE.resetCommand();
               return 1;
            }))
            .then(ClientCommands.literal("wrapped")
               .executes(ctx -> wrapped(ctx.getSource(), null))
               .then(ClientCommands.argument("month", StringArgumentType.word())
                  .executes(ctx -> wrapped(ctx.getSource(), StringArgumentType.getString(ctx, "month")))))
            .then(ClientCommands.literal("update").executes(ctx -> update(ctx.getSource())))
            .then(ClientCommands.literal("disableall").executes(ctx -> disableAll(ctx.getSource())))
            .then(ClientCommands.literal("toggle")
               .then(ClientCommands.argument("feature", StringArgumentType.word())
                  .suggests((ctx, b) -> {
                     FeatureManager.all().forEach(f -> b.suggest(f.id));
                     return b.buildFuture();
                  })
                  .executes(ctx -> toggle(ctx.getSource(), StringArgumentType.getString(ctx, "feature")))))));
   }

   private static int wrapped(FabricClientCommandSource src, String month) {
      if (!License.allowed()) {
         return keyHelp(src);
      }
      com.fluffyaddons.features.wrapped.SkyblockWrapped.command(month);
      return 1;
   }

   private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> accessories(String name) {
      return ClientCommands.literal(name).executes(ctx -> {
         com.fluffyaddons.features.missingaccessories.MissingAccessories.request();
         return 1;
      });
   }

   private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> museum(String name) {
      return ClientCommands.literal(name).executes(ctx -> {
         com.fluffyaddons.features.missingmuseum.MissingMuseum.request();
         return 1;
      });
   }

   /** Item Finder's search, with or without text to start with. */
   private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> finder(String name) {
      return ClientCommands.literal(name)
         .executes(ctx -> {
            com.fluffyaddons.features.itemfinder.ItemFinder.request("");
            return 1;
         })
         .then(ClientCommands.argument("item", StringArgumentType.greedyString())
            .executes(ctx -> {
               com.fluffyaddons.features.itemfinder.ItemFinder.request(StringArgumentType.getString(ctx, "item"));
               return 1;
            }));
   }

   private static int keyHelp(FabricClientCommandSource src) {
      String st = switch (License.state()) {
         case VALID -> "§aActive";
         case CHECKING -> "§7Checking...";
         case NO_KEY -> "§cNo key entered";
         case OFFLINE -> License.allowed() ? "§eLicense server offline, still unlocked" : "§cCan't reach the license server";
         case INVALID -> "§cRejected: " + License.reason();
      };
      if (License.keysOff()) {
         st = "§aKeys are turned off, no key needed";
      }
      src.sendFeedback(Component.literal("§dFluffy-Addons license: " + st));
      if (!License.allowed()) {
         src.sendFeedback(Component.literal("§7Type §f/fluffy key <your key> §7to unlock the mod."));
      }
      return 1;
   }

   private static int list(FabricClientCommandSource src) {
      src.sendFeedback(t("§d" + FluffyAddons.NAME + " §7V" + FluffyAddons.version()));
      for (Category c : Category.values()) {
         var features = FeatureManager.in(c);
         if (features.isEmpty() || c == Category.ALL) {
            continue;
         }
         src.sendFeedback(t("§5" + c.displayName));
         for (Feature f : features) {
            src.sendFeedback(t((f.isEnabled() ? " §a● " : " §c○ ") + "§f" + f.name + " §8(" + f.id + ") §7" + f.description));
         }
      }
      return 1;
   }

   /** Chat text in Title Case. */
   private static Component t(String s) {
      return Component.literal(Draw.title(s));
   }

   private static int update(FabricClientCommandSource src) {
      switch (Updater.state()) {
         case AVAILABLE -> {
            Updater.downloadAndInstallAsync();
            src.sendFeedback(t("§dDownloading V" + Updater.latestVersion() + "..."));
         }
         case READY -> Updater.restartNow();
         case CHECKING, DOWNLOADING -> src.sendFeedback(t("§7Busy, try again in a moment"));
         default -> {
            Updater.checkAsync();
            src.sendFeedback(t("§7Checking for updates... run /fluffy update again to install"));
         }
      }
      return 1;
   }

   /** Turns every module off (saved to config). Core services (updater, license, cosmetic sync, menu settings) aren't modules, so they keep running. */
   private static int disableAll(FabricClientCommandSource src) {
      if (!License.allowed()) {
         return keyHelp(src);
      }
      int n = 0;
      for (Feature f : FeatureManager.all()) {
         if (f.isEnabled()) {
            f.setEnabled(false);
            n++;
         }
      }
      src.sendFeedback(t("§dDisabled " + n + " module" + (n == 1 ? "" : "s")));
      return 1;
   }

   private static int toggle(FabricClientCommandSource src, String id) {
      var feature = FeatureManager.byId(id);
      if (feature.isEmpty()) {
         src.sendError(t("Unknown feature: " + id));
         return 0;
      }
      Feature f = feature.get();
      f.setEnabled(!f.isEnabled());
      src.sendFeedback(t("§d" + f.name + (f.isEnabled() ? " §aenabled" : " §cdisabled")));
      return 1;
   }
}
