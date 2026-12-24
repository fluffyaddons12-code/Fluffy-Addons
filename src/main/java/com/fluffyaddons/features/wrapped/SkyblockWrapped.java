package com.fluffyaddons.features.wrapped;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.fluffyaddons.features.profittracker.ProfitTracker;
import com.fluffyaddons.features.tunnelmaps.Area;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/**
 * SkyBlock Wrapped: counts playtime, coins, rare drops, slayers, runs and level ups in the background and shows them as
 * a recap per month. Looks at the sidebar once a second and at chat lines as they come; nothing is drawn in game.
 */
public final class SkyblockWrapped extends Feature {
   public static final SkyblockWrapped INSTANCE = new SkyblockWrapped();
   private static final String ID = "skyblockwrapped";
   private static final long SAVE_EVERY_MS = 300_000L;
   /** How long after a bank or refund line (or the bank menu) a purse change still belongs to it. */
   private static final long COIN_NOTE_MS = 4_000L;

   private static final Pattern PURSE = Pattern.compile("^(?:Purse|Piggy): ([\\d,]+)");
   private static final Pattern PROFILE = Pattern.compile("^(?:You are playing on profile|Your profile was changed to): (\\w+)");
   private static final Pattern INTEREST = Pattern.compile("^You have just received ([\\d,]+) coins as interest");
   private static final Pattern SLAYER = Pattern.compile(
      "^(Revenant Horror|Tarantula Broodfather|Sven Packmaster|Voidgloom Seraph|Inferno Demonlord|Riftstalker Bloodfiend) (I{1,3}|IV|V)$");
   private static final Pattern KUUDRA_TIER = Pattern.compile("Kuudra.*\\(?T(\\d)\\)?");
   private static final Pattern SKILL = Pattern.compile("^SKILL LEVEL UP ([A-Za-z]+)\\b.*");
   private static final Pattern DROP = Pattern.compile("^(?:[A-Z]+ )*DROP! (?:You (?:dropped|dug out) (?:an? )?)?(.+?)!?(?: \\(\\+[^)]*Magic Find\\))?!?$");
   /** Dungeon chest rewards and dyes are told to everyone with the finder's name. */
   private static final Pattern NAMED = Pattern.compile("^(?:RARE REWARD!|(?:SUPER )?WOW!) (?:\\[[^]]+] )?(\\w{1,16}) found (?:an? )?(.+?)(?: in their .+ Chest)?(?: #[\\d,]+)?!.*$");
   private static final Pattern BOOK = Pattern.compile("^Enchanted Book \\((.+)\\)$");
   private static final Pattern AMOUNT = Pattern.compile("^(?:([\\d,]{1,7})x )?(.+?)(?: x([\\d,]{1,7}))?$");
   private static final Pattern LEVELLED = Pattern.compile("^(.+) ([IVX]+)$");
   private static final String TIER_COLORS = "fa956d";

   private String account = "";
   private WrappedData data = new WrappedData();
   private boolean dirty;
   private long lastSave;
   private long lastSecond;
   private int ticks;

   private Object level;
   private boolean dungeonCounted;
   private boolean scoreCounted;
   private boolean kuudraCounted;
   private boolean bossCounted;
   private String boss;
   private int bossTier;

   private double purse = -1.0;
   /** A purse change waits one second before it is counted: the chat line that explains it can come just after it. */
   private double pendingCoins;
   private long purseHold;
   private long bankAt;
   private long refundAt;
   private String profile = "";

   private SkyblockWrapped() {
      super(ID, "SkyBlock Wrapped", "Counts your playtime, coins, rare drops, slayers and runs, and shows a recap of every month (/fluffy wrapped)", Category.HELPERS, false);
   }

   @Override
   public String icon() {
      return "★";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .button("Your recap", "Open", () -> open(Minecraft.getInstance().gui.screen()))
         .toggle("announce", "Tell me in chat when a month is done", true));
   }

   @Override
   public void init() {
      ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled() && Skyblock.inSkyblock()) this.onChat(message);
      });
      Guard.endTick(mc -> {
         if (++this.ticks < 20) return;
         this.ticks = 0;
         this.second(mc);
      });
      ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(this::pause));
      ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> this.pause());
   }

   static void open(Screen parent) {
      INSTANCE.useAccount();
      Minecraft.getInstance().gui.setScreen(new WrappedScreen(parent, INSTANCE.data));
   }

   private void useAccount() {
      String id = Minecraft.getInstance().getUser().getProfileId().toString();
      if (id.equals(this.account)) return;
      this.save();
      this.account = id;
      this.data = WrappedData.load(id);
   }

   private void save() {
      if (!this.dirty || this.account.isEmpty()) return;
      this.dirty = false;
      this.lastSave = System.currentTimeMillis();
      this.data.save(this.account);
   }

   /** Off SkyBlock for now: count what waits, save, and don't compare the next purse with this one. */
   private void pause() {
      if (this.pendingCoins != 0.0) this.countCoins();
      this.purse = -1.0;
      this.lastSecond = 0L;
      this.level = null;
      this.save();
   }

   private WrappedData.Month month(LocalDateTime now) {
      this.dirty = true;
      return this.data.months.computeIfAbsent(YearMonth.from(now).toString(), k -> {
         WrappedData.Month m = new WrappedData.Month();
         // Coming from an earlier month, the whole month was counted.
         m.since = this.data.months.containsKey(YearMonth.from(now).minusMonths(1).toString()) ? 1 : now.getDayOfMonth();
         return m;
      });
   }

   private WrappedData.Month month() {
      return this.month(LocalDateTime.now());
   }

   private void second(Minecraft mc) {
      if (!this.isEnabled() || mc.player == null || mc.level == null || !Skyblock.inSkyblock()) {
         if (this.lastSecond != 0L) this.pause();
         return;
      }
      this.useAccount();
      long now = System.currentTimeMillis();
      if (mc.level != this.level) {
         this.level = mc.level;
         this.dungeonCounted = false;
         this.scoreCounted = false;
         this.kuudraCounted = false;
         this.purseHold = Math.max(this.purseHold, now + 5_000L);
      }
      if (this.lastSecond == 0L) {
         ItemValue.unitPrice("MAGMA_CORE", false); // loads the price lists, so the first drop has one
         this.lastSave = now;
      } else {
         // A frozen game or a sleeping computer is not playtime.
         long dt = Math.max(0L, Math.min(5_000L, now - this.lastSecond));
         LocalDateTime time = LocalDateTime.now();
         WrappedData.Month m = this.month(time);
         m.days[time.getDayOfMonth() - 1] += dt;
         m.hours[time.getHour()] += dt;
         String island = Skyblock.island();
         if (!island.isEmpty()) m.islands.merge(island, dt, Long::sum);
      }
      this.lastSecond = now;
      this.readSidebar(mc, now);
      this.announce();
      if (now - this.lastSave >= SAVE_EVERY_MS) this.save();
   }

   private void readSidebar(Minecraft mc, long now) {
      if (mc.gui.screen() instanceof AbstractContainerScreen<?> s && s.getTitle().getString().contains("Bank")) this.bankAt = now;
      double seen = -1.0;
      for (String raw : Area.sidebarLines()) {
         String l = Skyblock.strip(raw).trim();
         Matcher m = PURSE.matcher(l);
         if (m.find()) {
            seen = Double.parseDouble(m.group(1).replace(",", ""));
            continue;
         }
         m = SLAYER.matcher(l);
         if (m.matches()) {
            this.boss = m.group(1);
            this.bossTier = roman(m.group(2));
         }
      }
      if (this.pendingCoins != 0.0) this.countCoins();
      if (seen < 0.0 || now < this.purseHold) return;
      if (this.purse >= 0.0) this.pendingCoins = seen - this.purse;
      this.purse = seen;
   }

   private void countCoins() {
      double d = this.pendingCoins;
      this.pendingCoins = 0.0;
      long now = System.currentTimeMillis();
      if (now - this.bankAt < COIN_NOTE_MS) return;
      WrappedData.Month m = this.month();
      if (d < 0.0) m.spent -= d;
      else if (now - this.refundAt < COIN_NOTE_MS) m.spent = Math.max(0.0, m.spent - d);
      else this.earn(m, d);
   }

   private void earn(WrappedData.Month m, double coins) {
      m.earned += coins;
      m.earnedDays[LocalDateTime.now().getDayOfMonth() - 1] += coins;
      m.biggestGain = Math.max(m.biggestGain, coins);
   }

   private void onChat(Component message) {
      String s = PlainText.trimmed(message);
      if (s.isEmpty()) return;
      this.useAccount();
      if (s.equals("SLAYER QUEST STARTED!")) {
         this.bossCounted = false;
      } else if (s.equals("SLAYER QUEST COMPLETE!") || s.equals("NICE! SLAYER BOSS SLAIN!")) {
         if (!this.bossCounted && this.boss != null) {
            this.month().slayers.computeIfAbsent(this.boss, k -> new int[5])[this.bossTier - 1]++;
            this.bossCounted = true;
         }
      } else if (s.contains("DROP! ")) {
         Matcher m = DROP.matcher(s);
         if (m.matches()) this.drop(m.group(1), message);
      } else if (s.startsWith("RARE REWARD!") || s.startsWith("WOW!") || s.startsWith("SUPER WOW!")) {
         Matcher m = NAMED.matcher(s);
         if (m.matches() && m.group(1).equalsIgnoreCase(Minecraft.getInstance().getUser().getName())) this.drop(m.group(2), message);
      } else if (s.startsWith("Team Score: ")) {
         if (!this.scoreCounted && Dungeon.inDungeon()) {
            this.scoreCounted = true;
            if (s.contains("(S+)")) this.month().sPlus++;
         }
      } else if (s.startsWith("> EXTRA STATS <")) {
         if (!this.dungeonCounted && Dungeon.inDungeon()) {
            this.dungeonCounted = true;
            int f = Dungeon.floor();
            this.month().floors.merge(f < 0 ? "?" : f == 0 ? "E" : (Dungeon.master() ? "M" : "F") + f, 1, Integer::sum);
         }
      } else if (s.startsWith("KUUDRA DOWN!")) {
         if (!this.kuudraCounted) {
            this.kuudraCounted = true;
            this.month().kuudra.merge(kuudraTier(), 1, Integer::sum);
         }
      } else if (s.startsWith("☠ You ")) {
         this.month().deaths++;
      } else if (s.startsWith("SKILL LEVEL UP ")) {
         Matcher m = SKILL.matcher(s);
         if (m.matches()) this.month().skillUps.merge(m.group(1), 1, Integer::sum);
      } else if (s.startsWith("You are playing on profile") || s.startsWith("Your profile was changed to")) {
         Matcher m = PROFILE.matcher(s);
         if (m.find()) {
            if (!m.group(1).equals(this.profile) && (!this.profile.isEmpty() || s.startsWith("Your profile"))) {
               // Another profile has another purse: that difference was neither earned nor spent.
               this.pendingCoins = 0.0;
               this.purse = -1.0;
               this.purseHold = System.currentTimeMillis() + 8_000L;
            }
            this.profile = m.group(1);
         }
      } else if (s.indexOf(": ") < 0) {
         String l = s.toLowerCase(Locale.ROOT);
         if (l.contains("commission complete")) {
            this.month().commissions++;
         } else if (l.contains("coins")) {
            Matcher m = INTEREST.matcher(s);
            if (m.find()) this.earn(this.month(), Double.parseDouble(m.group(1).replace(",", "")));
            else if (l.contains("withdr") || l.contains("deposited")) this.bankAt = System.currentTimeMillis();
            else if (l.contains("refund")) this.refundAt = System.currentTimeMillis();
         }
      } else if (s.startsWith("[Bazaar]") && s.toLowerCase(Locale.ROOT).contains("refund")) {
         this.refundAt = System.currentTimeMillis();
      }
   }

   private static String kuudraTier() {
      for (String raw : Area.sidebarLines()) {
         Matcher m = KUUDRA_TIER.matcher(Skyblock.strip(raw));
         if (m.find()) return "T" + m.group(1);
      }
      return "?";
   }

   // ---------------------------------------------------------------- drops

   private void drop(String text, Component message) {
      Matcher book = BOOK.matcher(text);
      boolean isBook = book.matches();
      Matcher a = AMOUNT.matcher(isBook ? book.group(1) : text);
      if (!a.matches()) return;
      int n = number(a.group(1)) * number(a.group(3));
      String name = a.group(2).trim();
      if (name.startsWith("[Lvl 1] ")) name = name.substring(8);
      char color = colorBefore(ItemData.formatted(message), name);
      WrappedData.Drop d = this.month().drops.computeIfAbsent(name, k -> new WrappedData.Drop());
      d.count += n;
      d.unpriced += n;
      d.color = color;
      if (d.key == null) d.key = key(name, color, PlainText.trimmed(message).startsWith("PET DROP!"));
      price(d);
   }

   /** Adds the price of drops that have none yet; the price lists may still have been loading when they fell. */
   static void price(WrappedData.Drop d) {
      if (d.unpriced <= 0 || d.key == null) return;
      double each = ItemValue.unitPrice(d.key, false);
      if (each <= 0.0 && d.key.startsWith("ENCHANTMENT_")) each = ItemValue.unitPrice("ENCHANTMENT_ULTIMATE_" + d.key.substring(12), false);
      if (each <= 0.0) return;
      d.value += each * d.unpriced;
      d.unpriced = 0;
   }

   private static String key(String name, char color, boolean pet) {
      String id = name.toUpperCase(Locale.ROOT).replace("'", "").replace(' ', '_').replace('-', '_');
      if (pet) {
         int tier = TIER_COLORS.indexOf(color);
         return tier < 0 ? null : id + ";" + tier;
      }
      Map<String, String> ids = ProfitTracker.names();
      String known = ids == null ? null : ids.get(name.toLowerCase(Locale.ROOT));
      if (known != null) return known;
      if (name.endsWith(" Dye")) return "DYE_" + id.substring(0, id.length() - 4);
      Matcher m = LEVELLED.matcher(name);
      if (m.matches() && roman(m.group(2)) > 0) {
         return "ENCHANTMENT_" + m.group(1).toUpperCase(Locale.ROOT).replace("'", "").replace(' ', '_').replace('-', '_') + "_" + roman(m.group(2));
      }
      return id;
   }

   private static int number(String s) {
      return s == null ? 1 : Math.max(1, Integer.parseInt(s.replace(",", "")));
   }

   private static char colorBefore(String coloured, String name) {
      for (int i = coloured.lastIndexOf(name) - 2; i >= 0; i--) {
         if (coloured.charAt(i) != '§') continue;
         char c = Character.toLowerCase(coloured.charAt(i + 1));
         if (c >= '0' && c <= '9' || c >= 'a' && c <= 'f') return c;
      }
      return 'f';
   }

   private static int roman(String s) {
      return List.of("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X").indexOf(s) + 1;
   }

   // ---------------------------------------------------------------- end of the month

   /** Once per finished month, on the first SkyBlock join after it. */
   private void announce() {
      String current = YearMonth.now().toString();
      String done = this.data.months.lowerKey(current);
      if (done == null || done.compareTo(this.data.announced) <= 0) return;
      this.data.announced = done;
      this.dirty = true;
      if (!Opts.b(ID, "announce", true) || this.data.months.get(done).played() <= 0L) return;
      Chat.mod(Component.literal("§fYour §d" + WrappedScreen.monthName(done) + " Wrapped §fis ready! ").append(
         Component.literal("§8[§dOpen§8]").withStyle(st -> st.withClickEvent(new ClickEvent.RunCommand("/fluffy wrapped " + done))
            .withHoverEvent(new HoverEvent.ShowText(Component.literal("§7See your month"))))));
   }

   /** /fluffy wrapped [month]: opens once the chat has closed. */
   public static void command(String month) {
      com.fluffyaddons.core.util.Ticks.later(1, () -> {
         INSTANCE.useAccount();
         WrappedScreen s = new WrappedScreen(null, INSTANCE.data);
         if (month != null) s.show(month);
         Minecraft.getInstance().gui.setScreen(s);
      });
   }
}
