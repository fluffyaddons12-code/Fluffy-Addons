package com.fluffyaddons.features.trading;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.FeatureManager;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.HudMessage;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.Ticks;
import com.fluffyaddons.features.itemlist.ItemListCalc;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.fluffyaddons.features.profileviewer.SkyNetworth;
import com.fluffyaddons.mixin.fancytab.TabOverlayAccessor;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Market helpers: trade window value, NPC sell protection, auction price guard and Booster Cookie warning. */
public final class TradingHelpers {
   private TradingHelpers() {
   }

   public static void registerAll() {
      FeatureManager.register(TradeValue.INSTANCE);
      FeatureManager.register(SellProtection.INSTANCE);
      FeatureManager.register(AuctionGuard.INSTANCE);
      FeatureManager.register(CookieWarning.INSTANCE);
   }

   static String short_(double v) {
      return ItemListCalc.format(Math.round(v));
   }

   /** 12.35M: both sides have to fit above the trade window. */
   static String compact(double v) {
      if (v >= 1e9) return String.format(java.util.Locale.ROOT, "%.2fB", v / 1e9);
      if (v >= 1e6) return String.format(java.util.Locale.ROOT, "%.2fM", v / 1e6);
      if (v >= 1e4) return String.format(java.util.Locale.ROOT, "%.1fk", v / 1e3);
      return short_(v);
   }

   static boolean ctrl() {
      return InputConstants.isKeyDown(InputConstants.KEY_LCONTROL) || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
   }

   private static final Pattern COINS = Pattern.compile("^([\\d.,]+[kKmMbB]?) coins$");

   /** Value of a stack: coins piles by their name, items by price list. */
   static double value(ItemStack st) {
      if (st.isEmpty()) return 0;
      Matcher m = COINS.matcher(Skyblock.strip(st.getHoverName().getString()).trim());
      if (m.matches()) {
         Double d = ItemListCalc.eval("=" + m.group(1).replace(",", ""));
         return d == null ? 0 : d;
      }
      if (SkyNetworth.ready()) return SkyNetworth.item(st);
      String key = ItemValue.priceKey(st);
      return key == null ? 0 : ItemValue.unitPrice(key, false) * st.getCount();
   }

   /** Trade Value: in a trade window, shows the total value of what you give and what you get. */
   static final class TradeValue extends Feature {
      static final TradeValue INSTANCE = new TradeValue();
      private long tick = -1;
      private double mine, theirs;

      /** Pricing 32 items is too much for every frame, so once per tick. */
      private void count(AbstractContainerScreen<?> s) {
         double mine = 0, theirs = 0;
         for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 9; col++) {
               if (col == 4) continue;
               double v = value(s.getMenu().getSlot(row * 9 + col).getItem());
               if (col < 4) mine += v;
               else theirs += v;
            }
         }
         this.mine = mine;
         this.theirs = theirs;
      }

      private TradeValue() {
         super("tradevalue", "Trade Value", "Shows the total value of both sides of a player trade", Category.MISC, false);
      }

      @Override
      public String icon() {
         return "⇄";
      }

      @Override
      public void init() {
         ContainerHooks.OVERLAYS.add((s, g, mx, my) -> {
            if (!this.isEnabled() || !Skyblock.strip(s.getTitle().getString()).startsWith("You    ")) return;
            if (s.getMenu().slots.size() < 36) return;
            if (this.tick != Ticks.now()) {
               this.tick = Ticks.now();
               this.count(s);
            }
            double mine = this.mine, theirs = this.theirs;
            var font = Minecraft.getInstance().font;
            int x = ContainerHooks.left(s), y = ContainerHooks.top(s) - 12;
            String a = "§7Give §6" + compact(mine);
            String b = "§7Get §6" + compact(theirs);
            g.text(font, a, x, y, 0xFFFFFFFF, true);
            g.text(font, b, x + 176 - font.width(b), y, 0xFFFFFFFF, true);
            double diff = theirs - mine;
            if (mine > 0 || theirs > 0) {
               String d = (diff >= 0 ? "§a+" : "§c-") + compact(Math.abs(diff));
               g.text(font, d, x + 88 - font.width(d) / 2, y - 11, 0xFFFFFFFF, true);
            }
         });
      }
   }

   /** Sell Protection: blocks selling a valuable item to an NPC shop unless Ctrl is held. */
   static final class SellProtection extends Feature {
      static final SellProtection INSTANCE = new SellProtection();
      private long warnedAt;

      private SellProtection() {
         super("sellprotect", "Sell Protection", "Stops you selling valuable items to NPC shops by accident (hold Ctrl to sell anyway)", Category.MISC, false);
      }

      @Override
      public String icon() {
         return "⛨";
      }

      private static boolean shop(AbstractContainerScreen<?> s) {
         int n = s.getMenu().slots.size();
         for (int i = 0; i < n; i++) {
            Slot sl = s.getMenu().getSlot(i);
            if (sl.container == Minecraft.getInstance().player.getInventory()) break;
            String name = Skyblock.strip(sl.getItem().getHoverName().getString());
            if (name.equals("Sell Item") || name.startsWith("Buyback")) return true;
            // after a sale the sell slot shows the sold item, with "Click to buyback!" in its lore
            for (String line : com.fluffyaddons.core.util.ItemData.lore(sl.getItem())) if (line.contains("Click to buyback")) return true;
         }
         return false;
      }

      @Override
      public void init() {
         ContainerHooks.SLOT_INPUTS.add((s, slot, button, input) -> {
            if (!this.isEnabled() || slot < 0 || slot >= s.getMenu().slots.size()) return false;
            Slot sl = s.getMenu().getSlot(slot);
            Minecraft mc = Minecraft.getInstance();
            if (sl.container != mc.player.getInventory() || !shop(s)) return false;
            if (ctrl()) return false;
            double v = value(sl.getItem());
            if (v < Opts.n("sellprotect", "min", 1_000_000)) return false;
            if (System.currentTimeMillis() - this.warnedAt > 1500) {
               this.warnedAt = System.currentTimeMillis();
               Chat.mod("§cBlocked selling §r" + sl.getItem().getHoverName().getString() + "§c (worth §6" + short_(v) + "§c). Hold Ctrl to sell anyway.");
            }
            return true;
         });
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> s.slider("min", "Protect items worth at least", 100_000, 50_000_000, 100_000, 1_000_000, v -> short_(v)));
      }
   }

   /** Cookie Warning: warns when your Booster Cookie runs out or is about to. */
   static final class CookieWarning extends Feature {
      static final CookieWarning INSTANCE = new CookieWarning();
      private static final Pattern TIME = Pattern.compile("(?:(\\d+)y)? ?(?:(\\d+)d)? ?(?:(\\d+)h)? ?(?:(\\d+)m)? ?(?:(\\d+)s)?");
      private long lastWarn;

      private CookieWarning() {
         super("cookiewarn", "Cookie Warning", "Warns when your Booster Cookie has run out or is about to", Category.MISC, false);
      }

      @Override
      public String icon() {
         return "●";
      }

      /** Hours left, 0 when not active, -1 when unknown. */
      static double hoursLeft() {
         Minecraft mc = Minecraft.getInstance();
         Component footer = ((TabOverlayAccessor) mc.gui.hud.getTabList()).fluffy$footer();
         if (footer == null) return -1;
         String[] lines = Skyblock.strip(footer.getString()).split("\n");
         for (int i = 0; i < lines.length - 1; i++) {
            if (!lines[i].trim().equals("Cookie Buff")) continue;
            String next = lines[i + 1].trim();
            if (next.startsWith("Not active")) return 0;
            Matcher m = TIME.matcher(next);
            if (!m.find() || m.group().isBlank()) return -1;
            double h = 0;
            if (m.group(1) != null) h += Integer.parseInt(m.group(1)) * 8760;
            if (m.group(2) != null) h += Integer.parseInt(m.group(2)) * 24;
            if (m.group(3) != null) h += Integer.parseInt(m.group(3));
            if (m.group(4) != null) h += Integer.parseInt(m.group(4)) / 60.0;
            if (m.group(5) != null) h += Integer.parseInt(m.group(5)) / 3600.0;
            return h;
         }
         return -1;
      }

      @Override
      public void init() {
         Guard.endTick(mc -> {
            if (!this.isEnabled() || mc.player == null || mc.player.tickCount % 100 != 0 || !Skyblock.inSkyblock()) return;
            if (System.currentTimeMillis() - this.lastWarn < Opts.n("cookiewarn", "repeat", 30) * 60_000L) return;
            double h = hoursLeft();
            if (h < 0) return;
            if (h == 0) {
               this.lastWarn = System.currentTimeMillis();
               HudMessage.show("§6Booster Cookie §cnot active!", 3000L);
               Chat.mod("§cYour Booster Cookie is not active.");
            } else if (h < Opts.n("cookiewarn", "hours", 12)) {
               this.lastWarn = System.currentTimeMillis();
               HudMessage.show("§6Booster Cookie §ealmost over", 3000L);
               Chat.mod("§eYour Booster Cookie runs out in about §6" + (h < 1 ? Math.round(h * 60) + "m" : Math.round(h) + "h") + "§e.");
            }
         });
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> s
            .slider("hours", "Warn when less than", 1, 72, 1, 12, v -> (int) v + "h left")
            .slider("repeat", "Repeat every", 5, 120, 5, 30, v -> (int) v + " min"));
      }
   }
}
