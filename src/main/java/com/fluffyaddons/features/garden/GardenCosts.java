package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.fluffyaddons.features.profittracker.ProfitTracker;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

/** Garden Costs: coin prices behind the items that composter upgrades, plots and crop upgrades ask for. */
public final class GardenCosts extends Feature {
   public static final GardenCosts INSTANCE = new GardenCosts();
   private static final String ID = "gardencosts";
   private static final Pattern ITEM = Pattern.compile("^(?:([\\d,]+)x )?(.+?)(?: x([\\d,]+))?$");

   private GardenCosts() {
      super(ID, "Garden Costs", "Shows what composter upgrades, crop upgrades and new plots cost in coins, item by item", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "⛃";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD166;
   }

   private static boolean menu(String title) {
      return title.contains("Composter Upgrades") && Opts.b(ID, "composter", true)
         || title.contains("Configure Plots") && Opts.b(ID, "plots", true)
         || title.contains("Crop Upgrades") && Opts.b(ID, "crops", true);
   }

   @Override
   public void init() {
      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         if (!this.isEnabled() || !(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> s) || !menu(s.getTitle().getString())) return;
         add(lines);
      });
   }

   /** Every line between "Cost" and the next empty line is one item. */
   static void add(List<Component> lines) {
      Map<String, String> ids = ProfitTracker.names();
      if (ids == null) return;
      boolean cost = false;
      double sum = 0.0;
      int items = 0;
      int last = -1;
      for (int i = 0; i < lines.size(); i++) {
         String l = Skyblock.strip(lines.get(i).getString()).trim();
         if (!cost) {
            cost = l.equals("Cost") || l.equals("Cost:") || l.equals("Upgrade Cost:");
            continue;
         }
         if (l.isEmpty()) break;
         Matcher m = ITEM.matcher(l);
         if (!m.find()) continue;
         String n = m.group(1) != null ? m.group(1) : m.group(3);
         String id = ids.get(m.group(2).trim().toLowerCase(Locale.ROOT));
         if (id == null) continue;
         double price = (n == null ? 1.0 : Garden.number(n)) * ItemValue.unitPrice(id, Opts.i(ID, "price", 0) == 0);
         if (price <= 0.0) continue;
         lines.set(i, lines.get(i).copy().append(Component.literal(" §7(§6" + ItemValue.shortNum(price) + "§7)")));
         sum += price;
         items++;
         last = i;
      }
      if (items > 1) lines.add(last + 1, Component.literal("§7Total: §6" + ItemValue.shortNum(sum) + " coins"));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("composter", "Composter upgrades", true)
         .toggle("plots", "Plots", true)
         .toggle("crops", "Crop upgrades", true)
         .dropdown("price", "Bazaar price", new String[]{"Instant buy", "Buy order"}, 0));
   }
}
