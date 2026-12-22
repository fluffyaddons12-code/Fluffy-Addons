package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/** /fluffy fishing: price lists, the weather schedule and the tracker commands. Shop and craft costs come from Feesh by Sleepy-Panda (Apache-2.0). */
public final class FishingCommands {
   private static final double PET_XP = 25_353_230;
   /** Pets that need normal XP to level 100: legendary, then mythic. */
   private static final String[] PETS = {"BLUE_WHALE;4", "FLYING_FISH;4", "BABY_YETI;4", "PENGUIN;4", "SPINOSAURUS;4", "MEGALODON;4", "AMMONITE;4", "SQUID;4", "DOLPHIN;4",
      "REINDEER;4", "HERMIT_CRAB;4", "SEAL;4", "FLYING_FISH;5", "BABY_YETI;5", "DOLPHIN;5", "HERMIT_CRAB;5"};

   private static final String GEAR = """
      MAGMA_LORD_HELMET=MAGMA_LORD_FRAGMENT*5
      MAGMA_LORD_CHESTPLATE=MAGMA_LORD_FRAGMENT*8
      MAGMA_LORD_LEGGINGS=MAGMA_LORD_FRAGMENT*7
      MAGMA_LORD_BOOTS=MAGMA_LORD_FRAGMENT*4
      MAGMA_LORD_GAUNTLET=MAGMA_LORD_FRAGMENT*5
      THUNDER_HELMET=THUNDER_SHARDS*5
      THUNDER_CHESTPLATE=THUNDER_SHARDS*8
      THUNDER_LEGGINGS=THUNDER_SHARDS*7
      THUNDER_BOOTS=THUNDER_SHARDS*4
      THUNDERBOLT_NECKLACE=THUNDER_SHARDS*5
      NUTCRACKER_HELMET=WALNUT*15
      NUTCRACKER_CHESTPLATE=WALNUT*24
      NUTCRACKER_LEGGINGS=WALNUT*21
      NUTCRACKER_BOOTS=WALNUT*12
      EMPEROR_TALISMAN=DIVER_FRAGMENT*4
      EMPEROR_RING=DIVER_FRAGMENT*16
      EMPEROR_ARTIFACT=DIVER_FRAGMENT*64
      """;
   private static final String FEAR_MONGERER = """
      CANDY_TALISMAN=GREEN_CANDY*16
      CANDY_RING=GREEN_CANDY*80
      BAT_FIREWORK=GREEN_CANDY*100
      ENCHANTMENT_SUGAR_RUSH_1=GREEN_CANDY*64+COINS*250000
      BAT_RING=GREEN_CANDY*64+BAT_TALISMAN*1
      INTIMIDATION_RING=GREEN_CANDY*100+COINS*10000
      BAT_ARTIFACT=GREEN_CANDY*64+PURPLE_CANDY*64+BAT_TALISMAN*1
      CANDY_ARTIFACT=GREEN_CANDY*80+PURPLE_CANDY*32
      CANDY_RELIC=GREEN_CANDY*80+PURPLE_CANDY*1056
      HORSEMAN_CANDLE=PURPLE_CANDY*32
      SPOOKY_HELMET=PURPLE_CANDY*64
      SPOOKY_CHESTPLATE=PURPLE_CANDY*64
      SPOOKY_LEGGINGS=PURPLE_CANDY*64
      SPOOKY_BOOTS=PURPLE_CANDY*64
      BLACK_CAT;4=PURPLE_CANDY*2000
      INTIMIDATION_ARTIFACT=GREEN_CANDY*100+PURPLE_CANDY*100+COINS*10000
      ENCHANTMENT_LIFE_STEAL_4=PURPLE_CANDY*32+COINS*1500000
      """;
   private static final String JUNKER_JOEL = """
      ENCHANTMENT_LUCK_OF_THE_SEA_6=RUSTY_COIN*16
      HERMIT_CRAB;0=RUSTY_COIN*32
      JUNK_TALISMAN=RUSTY_COIN*32
      JUNK_RING=BUSTED_BELT_BUCKLE*4+RUSTY_COIN*32
      JUNK_ARTIFACT=OLD_LEATHER_BOOT*1+BUSTED_BELT_BUCKLE*4+RUSTY_COIN*32
      STINGY_SINKER=RUSTY_COIN*64
      SPEEDY_LINE=BUSTED_BELT_BUCKLE*8
      GOLD_BOTTLE_CAP=RUSTY_COIN*512+BUSTED_BELT_BUCKLE*64+OLD_LEATHER_BOOT*8
      """;
   private static final String TERRY = """
      FROZEN_BAUBLE=ICE_HUNK*64+BLUE_ICE_HUNK*32
      TERRY_SNOWGLOBE=ICE_HUNK*32+BLUE_ICE_HUNK*8
      RUSTY_ANCHOR=BLUE_ICE_HUNK*64
      SALT_CUBE=ICE_HUNK*64
      """;

   private FishingCommands() {
   }

   private record Offer(double profit, Component line) {
   }

   public static LiteralArgumentBuilder<FabricClientCommandSource> build() {
      return ClientCommands.literal("fishing")
         .executes(ctx -> help())
         .then(ClientCommands.literal("weather").executes(ctx -> run(FishingWeather::schedule)))
         .then(ClientCommands.literal("pause").executes(ctx -> run(() -> {
            Fishing.pause();
            Chat.mod("§7Fishing timers paused until your next cast.");
         })))
         .then(ClientCommands.literal("reset").executes(ctx -> run(() -> {
            FishingTrackers.resetSessions();
            Chat.mod("§7Every fishing session starts again. Totals are kept.");
         })))
         .then(ClientCommands.literal("bests").executes(ctx -> run(FishingRecords.Bests::print)))
         .then(ClientCommands.literal("pets").executes(ctx -> priced(FishingCommands::pets)))
         .then(ClientCommands.literal("gear").executes(ctx -> priced(() -> offers("Fishing gear crafts", GEAR, true))))
         .then(ClientCommands.literal("fearmongerer").executes(ctx -> priced(() -> offers("Fear Mongerer", FEAR_MONGERER, false))))
         .then(ClientCommands.literal("junkerjoel").executes(ctx -> priced(() -> offers("Junker Joel", JUNKER_JOEL, false))))
         .then(ClientCommands.literal("terry").executes(ctx -> priced(() -> offers("Terry", TERRY, false))))
         .then(ClientCommands.literal("since")
            .then(ClientCommands.argument("name", StringArgumentType.string())
               .suggests((ctx, b) -> {
                  String typed = b.getRemainingLowerCase().replace("\"", "");
                  for (String n : FishingTrackers.Rare.names()) if (n.toLowerCase(Locale.ROOT).startsWith(typed)) b.suggest("\"" + n + "\"");
                  return b.buildFuture();
               })
               .then(ClientCommands.argument("catches", IntegerArgumentType.integer(0))
                  .executes(ctx -> since(StringArgumentType.getString(ctx, "name"), IntegerArgumentType.getInteger(ctx, "catches"), -1))
                  .then(ClientCommands.argument("times", IntegerArgumentType.integer(0))
                     .executes(ctx -> since(StringArgumentType.getString(ctx, "name"), IntegerArgumentType.getInteger(ctx, "catches"), IntegerArgumentType.getInteger(ctx, "times")))))))
         .then(ClientCommands.literal("profit")
            .then(ClientCommands.argument("item", StringArgumentType.string())
               .then(ClientCommands.argument("amount", IntegerArgumentType.integer(0))
                  .executes(ctx -> profit(StringArgumentType.getString(ctx, "item"), IntegerArgumentType.getInteger(ctx, "amount"), false))
                  .then(ClientCommands.argument("total", BoolArgumentType.bool())
                     .executes(ctx -> profit(StringArgumentType.getString(ctx, "item"), IntegerArgumentType.getInteger(ctx, "amount"), BoolArgumentType.getBool(ctx, "total")))))));
   }

   private static int run(Runnable r) {
      r.run();
      return 1;
   }

   private static int help() {
      Chat.mod("§b/fluffy fishing");
      for (String s : new String[]{"weather §7when the next Rain and other events are", "pets §7which fishing pet is best to level", "gear §7craft profit of fishing armor and accessories",
         "fearmongerer§7, §fjunkerjoel§7, §fterry §7shop profits", "bests §7your fishing records", "pause §7stops the timers until your next cast", "reset §7starts every session again",
         "since \"Thunder\" 120 §7sets a Rare Catch Tracker counter", "profit \"Magma Fish\" 64 §7corrects an amount in Fishing Profit"}) {
         Chat.mod("§f" + s);
      }
      return 1;
   }

   private static int since(String name, int catches, int times) {
      Chat.mod(FishingTrackers.Rare.set(name, catches, times) ? "§f" + name + " §7is now at §f" + Fishing.num(catches) + " §7catches." : "§cThe tracker has no " + name + ".");
      return 1;
   }

   private static int profit(String name, int amount, boolean total) {
      Chat.mod(FishingProfit.set(total, name, amount) ? "§f" + name + " §7is now §f" + Fishing.num(amount) + " §7in the " + (total ? "total." : "session.") : "§cFishing Profit does not know " + name + ".");
      return 1;
   }

   /** The first call of a game loads the prices, which takes a moment. */
   private static int priced(Runnable r) {
      if (ItemValue.unitPrice("MAGMA_FISH", true) > 0 && ItemValue.unitPrice("BLUE_WHALE;4", true) > 0) return run(r);
      Chat.mod("§7Loading prices...");
      CompletableFuture.delayedExecutor(4, TimeUnit.SECONDS).execute(() -> Minecraft.getInstance().execute(r));
      return 1;
   }

   private static double price(String id) {
      return id.equals("COINS") ? 1 : ItemValue.unitPrice(id, true);
   }

   private static void pets() {
      List<Offer> out = new ArrayList<>();
      for (String id : PETS) {
         double fresh = price(id), done = price(id + "+100");
         if (fresh <= 0 || done <= 0) continue;
         // A Reindeer gains twice the XP.
         double per = (done - fresh) / (id.startsWith("REINDEER") ? PET_XP / 2 : PET_XP);
         MutableComponent c = Component.literal("§7- " + name(id) + "§7: " + signed(done - fresh) + " §8(" + String.format(Locale.ROOT, "%.2f", per) + " coins per XP)");
         out.add(new Offer(per, hover(c, name(id) + "\n§7Level 1: §6" + FishingProfit.coins(fresh) + "\n§7Level 100: §6" + FishingProfit.coins(done), null)));
      }
      print("Fishing pets, level 1 to 100", out);
   }

   private static void offers(String title, String table, boolean recipes) {
      List<Offer> out = new ArrayList<>();
      for (String row : table.split("\n")) {
         int eq = row.indexOf('=');
         if (eq < 0) continue;
         String id = row.substring(0, eq);
         double sells = price(id);
         if (sells <= 0) continue;
         double cost = 0;
         boolean known = true;
         StringBuilder tip = new StringBuilder(name(id) + "§7: §6" + FishingProfit.coins(sells) + "\n");
         for (String part : row.substring(eq + 1).trim().split("\\+")) {
            int star = part.indexOf('*');
            String mat = part.substring(0, star);
            int n = Integer.parseInt(part.substring(star + 1));
            double p = price(mat);
            known &= p > 0;
            cost += p * n;
            tip.append("\n§7- ").append(mat.equals("COINS") ? "§6Coins" : name(mat) + " §7x" + Fishing.num(n)).append("§7: §6").append(p > 0 ? FishingProfit.coins(p * n) : "§8no price");
         }
         MutableComponent c = Component.literal("§7- " + name(id) + "§7: §6" + FishingProfit.coins(sells) + " §7(" + (known ? signed(sells - cost) + " §7profit" : "§8cost unknown") + "§7)");
         String click = recipes ? "/recipe " + name(id).substring(2) : null;
         out.add(new Offer(known ? sells - cost : -1e18, hover(c, tip + (recipes ? "\n\n§eClick for the recipe" : ""), click)));
      }
      print(title, out);
   }

   private static void print(String title, List<Offer> list) {
      if (list.isEmpty()) {
         Chat.mod("§cPrices could not be loaded. Try again in a moment.");
         return;
      }
      list.sort((a, b) -> Double.compare(b.profit, a.profit));
      Chat.mod("§b§l" + title);
      for (Offer o : list) Chat.local(o.line);
   }

   private static Component hover(MutableComponent c, String tip, String command) {
      return c.withStyle(s -> {
         s = s.withHoverEvent(new HoverEvent.ShowText(Component.literal(tip)));
         return command == null ? s : s.withClickEvent(new ClickEvent.RunCommand(command));
      });
   }

   private static String signed(double v) {
      return (v < 0 ? "§c" : "§a+") + FishingProfit.coins(v);
   }

   /** THUNDER_SHARDS to "Thunder Fragment" where the shown name differs, else the id in words. */
   private static String name(String id) {
      switch (id) {
         case "THUNDER_SHARDS":
            return "§fThunder Fragment";
         case "MAGMA_LORD_GAUNTLET":
            return "§fMagma Lord Necklace";
         case "DIVER_FRAGMENT":
            return "§fEmperor's Skull";
         case "EMPEROR_TALISMAN", "EMPEROR_RING", "EMPEROR_ARTIFACT":
            return "§fEmperor's " + id.charAt(8) + id.substring(9).toLowerCase(Locale.ROOT);
         default:
      }
      int pet = id.indexOf(';');
      boolean book = id.startsWith("ENCHANTMENT_");
      String base = pet > 0 ? id.substring(0, pet) : book ? id.substring(12) : id;
      StringBuilder b = new StringBuilder(pet > 0 ? "§" + "fa956d".charAt(id.charAt(pet + 1) - '0') : "§f");
      for (String w : base.split("_")) b.append(w.charAt(0)).append(w.substring(1).toLowerCase(Locale.ROOT)).append(' ');
      return b.toString().trim() + (book ? " Book" : "");
   }
}
