package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Http;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * Crown of Avarice Tracker: the coins on the crown you wear, how fast they grow, the coins you dug from burrows and the
 * bonuses the crown gives right now, without opening it.
 */
public final class CrownTracker extends Feature {
   public static final CrownTracker INSTANCE = new CrownTracker();
   private static final String ID = "crownofavarice";
   private static final long MAX = 1_000_000_000L;
   private static final Pattern GAIN = Pattern.compile("You gain ([\\d.]+x) Coins");
   private static final Pattern BONUS = Pattern.compile("^([+-][\\d.,]+[x%]?) ([A-Za-z ]+?)\\W*$");
   private static final String PRICE = "https://sky.coflnet.com/api/item/price/CROWN_OF_AVARICE/bin?CollectedCoins=";

   private static ItemStack last;
   private static ItemStack icon;
   private static boolean worn;
   private static long coins = -1L;
   private static final List<String[]> bonuses = new ArrayList<>();
   /** Lowest BIN of a full and of an empty crown. */
   private static volatile double fullPrice;
   private static volatile double emptyPrice;
   private static long pricesAt;

   private CrownTracker() {
      super(ID, "Crown of Avarice Tracker", "Shows your crown's coins, coins per hour, coins dug from burrows and its active bonuses", Category.EVENTS, false);
   }

   @Override
   public String icon() {
      return "♛";
   }

   @Override
   public int iconColor() {
      return 0xFFFFB02E;
   }

   /** You are wearing a crown. */
   static boolean worn() {
      return worn;
   }

   /** A crown that isn't full takes the coins you get, so they never reach your purse. */
   static boolean consuming() {
      return worn && coins >= 0L && coins < MAX;
   }

   /** What the coins fed to crowns are worth: a full crown sells for more than an empty one. */
   static double profit(DianaStats.Stats s) {
      loadPrices();
      return fullPrice > emptyPrice && emptyPrice > 0.0 ? (fullPrice - emptyPrice) * s.crownCoins / MAX : 0.0;
   }

   @Override
   public void init() {
      Diana.init(this);
      DianaStats.init();
      ClientTickEvents.END_CLIENT_TICK.register(CrownTracker::onTick);
      PanelHud.register(this, "Crown of Avarice", "crown", -4, 4, 16, CrownTracker::showing, this::panel)
         .onBadge(() -> DianaStats.nextView(ID))
         .onReset(() -> {
            DianaStats.Stats s = DianaStats.shown(ID);
            s.crownCoins = 0L;
            s.crownDug = 0L;
            s.crownMs = 0L;
            s.crownsMaxed = 0;
            DianaStats.save();
         });
   }

   private static boolean showing() {
      return Diana.doing && (worn || (coins >= 0L && Opts.b(ID, "always", false)));
   }

   /** The helmet slot gets a new stack whenever the server changes it, so an unchanged stack needs no reading. */
   private static void onTick(Minecraft mc) {
      if (!Diana.doing || mc.player == null) {
         // What it gains until you are back at Diana doesn't count.
         if (last != null) DianaStats.data().crownLast = -1L;
         last = null;
         worn = false;
         return;
      }
      ItemStack head = mc.player.getItemBySlot(EquipmentSlot.HEAD);
      if (head == last) return;
      last = head;
      String id = ItemData.id(head);
      worn = id.equals("CROWN_OF_AVARICE") || id.equals("CROWN_OF_AVARICE_CELEBRATION");
      if (worn) read(head);
   }

   private static void read(ItemStack crown) {
      long now = -1L;
      List<String> lore = ItemData.lore(crown);
      StringBuilder all = new StringBuilder();
      List<String[]> found = new ArrayList<>();
      boolean after = false;
      for (String line : lore) {
         String l = Skyblock.strip(line).trim();
         all.append(l).append(' ');
         int at = l.indexOf("Coins Consumed:");
         if (at >= 0) {
            now = number(l.substring(at + 15));
            after = true;
         } else if (after) {
            // The lines right under the count are what the crown gives at this many coins.
            Matcher m = BONUS.matcher(l);
            if (l.isEmpty()) after = false;
            else if (m.matches()) found.add(new String[]{m.group(2).trim(), m.group(1)});
         }
      }
      if (now < 0L) now = ItemData.tag(crown).getLongOr("collected_coins", 0L);
      Matcher g = GAIN.matcher(all.toString().replaceAll("[^\\x20-\\x7E]", ""));
      if (g.find()) found.add(0, new String[]{"Coin gain", g.group(1)});
      String reforge = ItemData.tag(crown).getStringOr("modifier", "");
      if (!reforge.isEmpty()) found.add(new String[]{"Reforge", Character.toUpperCase(reforge.charAt(0)) + reforge.substring(1).replace('_', ' ')});
      bonuses.clear();
      bonuses.addAll(found);
      if (icon == null || !ItemData.uuid(icon).equals(ItemData.uuid(crown))) icon = crown.copy();
      count(ItemData.uuid(crown), now);
      coins = now;
   }

   private static long number(String s) {
      String d = s.replaceAll("[^0-9]", "");
      return d.isEmpty() || d.length() > 15 ? 0L : Long.parseLong(d);
   }

   /** Adds what the same crown gained since it was last read. Another crown only sets a new starting point. */
   private static void count(String uuid, long now) {
      DianaStats.Data d = DianaStats.data();
      if (uuid.equals(d.crownUuid) && d.crownLast >= 0L && now > d.crownLast) {
         long gained = Math.min(now, MAX) - Math.min(d.crownLast, MAX);
         boolean full = d.crownLast < MAX && now >= MAX;
         if (gained > 0L) {
            DianaStats.touch();
            for (DianaStats.Stats s : DianaStats.all()) {
               s.crownCoins += gained;
               if (full) s.crownsMaxed++;
            }
         }
         if (full && INSTANCE.isEnabled()) {
            Diana.title("§6§lCrown Maxed!", "§f1B coins", 60);
            Diana.ding(1.2F);
            Chat.mod("§6Your Crown of Avarice just reached 1B coins! §7Put on the next one and it is tracked too.");
         }
      }
      d.crownUuid = uuid;
      d.crownLast = now;
   }

   private static void loadPrices() {
      long now = System.currentTimeMillis();
      if (now - pricesAt < 30 * 60_000L) return;
      pricesAt = now;
      CompletableFuture.runAsync(() -> {
         double full = price(PRICE + MAX);
         double empty = price(PRICE + 0);
         if (full > 0.0 && empty > 0.0) {
            fullPrice = full;
            emptyPrice = empty;
         } else {
            pricesAt = System.currentTimeMillis() - 27 * 60_000L; // retry in a few minutes
         }
      });
   }

   private static double price(String url) {
      try {
         HttpResponse<String> r = Http.CLIENT.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
            .header("User-Agent", "FluffyAddons").GET().build(), HttpResponse.BodyHandlers.ofString());
         return r.statusCode() == 200 ? JsonParser.parseString(r.body()).getAsJsonObject().get("lowest").getAsDouble() : 0.0;
      } catch (Exception e) {
         return 0.0;
      }
   }

   private PanelHud.Panel panel(boolean preview) {
      DianaStats.Stats s = DianaStats.shown(ID);
      long have = coins;
      List<String[]> mods = bonuses;
      if (preview && have < 0L) {
         s = new DianaStats.Stats();
         s.crownCoins = 77_600L;
         s.crownDug = 21_300L;
         s.crownMs = 24_000L;
         have = 384_700_000L;
         mods = List.of(new String[]{"Coin gain", "5x"}, new String[]{"Damage", "+1.12x"}, new String[]{"Magic Find", "+9"});
      }
      PanelHud.Panel p = new PanelHud.Panel("Crown of Avarice");
      p.badge = DianaStats.VIEWS[DianaStats.view(ID)];
      p.icon = icon;
      p.bar = Math.min(1.0, (double)Math.max(0L, have) / MAX);
      // Never rounds up to 100% before it is really full.
      p.barText = have >= MAX ? "100%" : String.format(Locale.ROOT, "%.1f%%", Math.floor(p.bar * 1000.0) / 10.0);
      double hours = s.crownMs / 3_600_000.0;
      double perHour = hours > 0.0 ? s.crownCoins / hours : 0.0;
      boolean rate = s.crownMs >= 20_000L;
      p.row("Coins", Diana.num(have), "/ 1B");
      p.row("Earned", Diana.num(s.crownCoins), rate ? Diana.num(perHour) + "/h" : null);
      if (Opts.b(ID, "dug", true)) p.row("Dug from burrows", Diana.num(s.crownDug));
      if (Opts.b(ID, "profit", true)) {
         double profit = profit(s);
         // Until both crown prices are in there is nothing to work it out from.
         if (profit <= 0.0 && s.crownCoins > 0L) p.row("Profit", "?", null, PanelHud.DIM);
         else p.row("Profit", Diana.num(profit), rate ? Diana.num(profit / hours) + "/h" : null, PanelHud.GOOD);
      }
      p.row("Maxed in", have >= MAX ? "Maxed!" : rate && perHour > 0.0 ? Diana.time((long)((MAX - have) / perHour * 3_600_000.0)) : "-");
      if (Opts.b(ID, "maxed", true)) p.row("Crowns maxed", Integer.toString(s.crownsMaxed));
      if (Opts.b(ID, "bonuses", true)) for (String[] m : mods) p.row(m[0], m[1], null, PanelHud.WARN);
      if (!worn && !preview) p.note("Not wearing a crown", PanelHud.DIM);
      return p;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.toggle("bonuses", "Active bonuses and reforge", true)
            .toggle("dug", "Coins dug from burrows", true)
            .toggle("profit", "Profit", true)
            .toggle("maxed", "Crowns maxed", true)
            .toggle("always", "Keep showing after taking it off", false)
            .header("HUD");
         PanelHud.options(s, "crown", 16);
         PanelHud.clickRow(s, "Switch view or reset");
      });
   }
}
