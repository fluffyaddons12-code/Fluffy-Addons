package com.fluffyaddons.features.pickuplog;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.Ticks;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.fluffyaddons.features.profittracker.ProfitTracker;
import com.fluffyaddons.features.tunnelmaps.Area;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;

/**
 * Item Pickup Log: a short-lived list of what you just gained or lost (inventory, sacks and purse) and what it is worth.
 * Changes of the same item add up while its line is showing, so a gain that is moved straight on cancels out.
 */
public final class PickupLog extends Feature {
   public static final PickupLog INSTANCE = new PickupLog();
   private static final Pattern SACK_LINE = Pattern.compile("^\\s*([+-])([\\d,]+) (.+?) \\(.+\\)\\s*$");
   private static final Pattern PURSE = Pattern.compile("^(?:Purse|Piggy): ([\\d,]+)");
   private static final String COINS = "Coins";
   /** The SkyBlock menu / quiver / dungeon map slot: never an item you picked up. */
   private static final int MENU_SLOT = 8;

   private static final class Line {
      /** Name as shown, with its colour codes. */
      String shown;
      /** Price-list key, or null. */
      String key;
      long count;
      long until;
   }

   /** Plain name to line, oldest change first. */
   private final Map<String, Line> lines = new LinkedHashMap<>();

   private record Have(String plain, String shown, String key, int count) {
   }

   private Map<String, Have> lastInv;
   private final ItemStack[] slots = new ItemStack[36];
   private final int[] counts = new int[36];
   /** Name and price key of each slot's stack, so only a slot that got a new stack is read again. */
   private final Have[] read = new Have[36];
   private boolean screenWasOpen;
   private long purse = -1L;
   private Object level;

   private PickupLog() {
      super("pickuplog", "Item Pickup Log", "Shows what you just gained or lost, and its value", Category.INVENTORY, false);
   }

   @Override
   public String icon() {
      return "±";
   }

   @Override
   public int iconColor() {
      return 0xFF55FF55;
   }

   public static final class Cfg {
      private static Cfg instance;
      public HudPos pos = new HudPos(0.02F, 0.45F);

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("pickuplog", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("pickuplog", this);
      }
   }

   private static boolean opt(String key, boolean def) {
      return Opts.b("pickuplog", key, def);
   }

   @Override
   public void init() {
      TextHud.register("Item Pickup Log", "pickup_log", () -> Cfg.get().pos, new HudPos(0.02F, 0.45F), this::isEnabled,
         () -> Cfg.get().save(), () -> opt("background", false), () -> 60, this::text);
      Guard.endTick(this::tick);
      ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled() && opt("sacks", true)) {
            this.onChat(message);
         }
      });
   }

   private void tick(Minecraft mc) {
      LocalPlayer p = mc.player;
      if (!this.isEnabled() || p == null || mc.level == null || !Skyblock.inSkyblock()) {
         this.forget();
         this.lines.clear();
         return;
      }
      if (mc.level != this.level || p.tickCount < 60) {
         // Just warped: the inventory and purse arrive a moment after you do, and none of it is new.
         this.level = mc.level;
         this.forget();
         return;
      }
      long now = Ticks.now();
      if (!this.lines.isEmpty()) {
         this.lines.values().removeIf(l -> l.until <= now);
      }
      this.inventory(mc, p);
      if (now % 5 == 0) {
         this.purse();
      }
   }

   private void forget() {
      this.lastInv = null;
      this.purse = -1L;
      java.util.Arrays.fill(this.slots, null);
   }

   /** Compares only while no screen is open, so moving things in chests, storage or trades isn't listed. */
   private void inventory(Minecraft mc, LocalPlayer p) {
      if (mc.gui.screen() != null) {
         this.screenWasOpen = true;
         return;
      }
      boolean changed = this.screenWasOpen || this.lastInv == null;
      for (int i = 0; i < 36; i++) {
         ItemStack s = p.getInventory().getItem(i);
         if (s != this.slots[i] || s.getCount() != this.counts[i]) {
            if (s != this.slots[i]) {
               this.read[i] = null;
            }
            this.slots[i] = s;
            this.counts[i] = s.getCount();
            changed = true;
         }
      }
      if (!changed) {
         return;
      }
      Map<String, Have> have = new HashMap<>();
      for (int i = 0; i < 36; i++) {
         ItemStack s = this.slots[i];
         if (i == MENU_SLOT || s.isEmpty()) {
            continue;
         }
         Have one = this.read[i];
         if (one == null) {
            Component name = s.getHoverName();
            one = this.read[i] = new Have(PlainText.of(name).trim(), com.fluffyaddons.core.util.ItemData.formatted(name), ItemValue.priceKey(s), 0);
         }
         Have h = have.get(one.plain);
         have.put(one.plain, h == null ? new Have(one.plain, one.shown, one.key, s.getCount())
            : new Have(h.plain, h.shown, h.key, h.count + s.getCount()));
      }
      if (this.lastInv != null && !this.screenWasOpen && opt("inventory", true)) {
         for (Map.Entry<String, Have> e : have.entrySet()) {
            Have before = this.lastInv.get(e.getKey());
            this.add(e.getKey(), e.getValue().shown, e.getValue().key, e.getValue().count - (before == null ? 0 : before.count));
         }
         for (Map.Entry<String, Have> e : this.lastInv.entrySet()) {
            if (!have.containsKey(e.getKey())) {
               this.add(e.getKey(), e.getValue().shown, e.getValue().key, -e.getValue().count);
            }
         }
      }
      this.screenWasOpen = false;
      this.lastInv = have;
   }

   private void purse() {
      if (!opt("coins", true)) {
         this.purse = -1L;
         return;
      }
      for (String raw : Area.sidebarLines()) {
         Matcher m = PURSE.matcher(Skyblock.strip(raw).trim());
         if (m.find()) {
            long v = number(m.group(1));
            if (this.purse >= 0L && v >= 0L) {
               this.add(COINS, "§6" + COINS, null, v - this.purse);
            }
            this.purse = v;
            return;
         }
      }
   }

   private static long number(String s) {
      try {
         return Long.parseLong(s.replace(",", ""));
      } catch (NumberFormatException e) {
         return -1L;
      }
   }

   private void onChat(Component message) {
      if (!PlainText.of(message).startsWith("[Sacks]")) {
         return;
      }
      List<Component> hovers = new ArrayList<>();
      hovers(message, hovers);
      Map<String, String> ids = ProfitTracker.names();
      for (Component hover : hovers) {
         for (String text : Skyblock.strip(hover.getString()).split("\n")) {
            Matcher m = SACK_LINE.matcher(text);
            if (!m.find()) {
               continue;
            }
            String name = m.group(3).trim();
            String id = ids == null ? null : ids.get(name.toLowerCase(Locale.ROOT));
            long n = number(m.group(2));
            this.add(name, "§f" + name, id != null ? id : name.toUpperCase(Locale.ROOT).replace(' ', '_'), m.group(1).equals("+") ? n : -n);
         }
      }
   }

   private static void hovers(Component c, List<Component> out) {
      if (c.getStyle().getHoverEvent() instanceof HoverEvent.ShowText t && !out.contains(t.value())) {
         out.add(t.value());
      }
      for (Component s : c.getSiblings()) {
         hovers(s, out);
      }
   }

   private void add(String name, String shown, String key, long change) {
      if (change == 0L) {
         return;
      }
      // Taken out and put back so the newest change sits at the end.
      Line l = this.lines.remove(name);
      if (l == null) {
         l = new Line();
         l.shown = shown;
         l.key = key;
      }
      l.count += change;
      if (l.count != 0L) {
         l.until = Ticks.now() + Opts.i("pickuplog", "seconds", 5) * 20L;
         this.lines.put(name, l);
      }
   }

   /** What one is worth: the better of instant sell / lowest BIN and the NPC price. */
   private static double price(String key) {
      return key == null ? 0.0 : Math.max(ProfitTracker.npc(key), ItemValue.unitPrice(key, false));
   }

   private List<String> text(boolean preview) {
      List<String> out = new ArrayList<>();
      boolean value = opt("value", true);
      boolean losses = opt("losses", true);
      if (preview && this.lines.isEmpty()) {
         out.add("§a+64 §fEnchanted Mithril" + (value ? " §6102.4k" : ""));
         out.add("§a+1,250 §6Coins");
         if (losses) out.add("§c-1 §aEnchanted Carrot" + (value ? " §61.6k" : ""));
      } else {
         int max = Opts.i("pickuplog", "max", 8);
         List<Map.Entry<String, Line>> all = new ArrayList<>(this.lines.entrySet());
         for (int i = all.size() - 1; i >= 0 && out.size() < max; i--) {
            Line l = all.get(i).getValue();
            if (l.count < 0L && !losses) {
               continue;
            }
            String s = (l.count > 0L ? "§a+" : "§c-") + String.format(Locale.ROOT, "%,d", Math.abs(l.count)) + " " + l.shown;
            double v = value ? price(l.key) * Math.abs(l.count) : 0.0;
            out.add(v >= 1.0 ? s + " §6" + ItemValue.shortNum(v) : s);
         }
      }
      // A boxed HUD draws its first line as a heading, so it needs a real one.
      if (opt("background", false) && !out.isEmpty()) {
         out.add(0, "§dPickup Log");
      }
      return out;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("inventory", "Items in your inventory", true)
         .toggle("sacks", "Sacks", true)
         .toggle("coins", "Purse coins", true)
         .toggle("losses", "Show losses", true)
         .toggle("value", "Show value", true)
         .slider("seconds", "Stays for", 2, 30, 1, 5, v -> Math.round(v) + "s")
         .slider("max", "Most lines", 1, 20, 1, 8, v -> String.valueOf(Math.round(v)))
         .toggle("background", "Background", false));
   }
}
