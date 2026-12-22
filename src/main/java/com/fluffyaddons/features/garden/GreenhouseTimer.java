package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.PanelHud;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Greenhouse Timer: when your Greenhouse grows next, and colours on the Crop Diagnostics menu. */
public final class GreenhouseTimer extends Feature {
   public static final GreenhouseTimer INSTANCE = new GreenhouseTimer();
   private static final String ID = "greenhouse";
   private static final int ACCENT = 0xFF7BD88F;
   private static final Pattern NEXT = Pattern.compile("^Next Stage: (.+)");
   private static int harvest;
   private static int water;

   private GreenhouseTimer() {
      super(ID, "Greenhouse Timer", "Garden: counts down to your Greenhouse's next growth stage, and colours what to harvest or water in Crop Diagnostics (open that menu once)", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "❀";
   }

   @Override
   public int iconColor() {
      return ACCENT;
   }

   private static boolean menu(AbstractContainerScreen<?> s) {
      return s.getTitle().getString().contains("Crop Diagnostics");
   }

   private static void read(AbstractContainerScreen<?> s) {
      harvest = 0;
      water = 0;
      if (s.getMenu().slots.size() < 27 + 36) return;
      for (String l : ItemData.lore(s.getMenu().getSlot(20).getItem())) {
         Matcher m = NEXT.matcher(Skyblock.strip(l).trim());
         if (!m.find()) continue;
         long ms = Garden.millis(m.group(1));
         long at = System.currentTimeMillis() + ms;
         if (ms > 0L && Math.abs(at - Garden.data().growthAt) > 2000L) {
            Garden.data().growthAt = at;
            Garden.changed();
         }
         break;
      }
      ItemStack beacon = s.getMenu().getSlot(24).getItem();
      if (beacon.is(Items.BEACON)) {
         harvest = 0x80FF5555;
         for (String l : ItemData.lore(beacon)) {
            String p = Skyblock.strip(l).trim();
            if (p.equals("Status: Harvestable")) {
               harvest = 0x8055FF55;
            } else if (p.startsWith("Drops: ") || p.startsWith("Rewards: ")) {
               harvest = 0x80FFDD55;
            }
         }
      }
      ItemStack bucket = s.getMenu().getSlot(21).getItem();
      if (bucket.is(Items.WATER_BUCKET)) {
         water = 0x80FF5555;
         for (String l : ItemData.lore(bucket)) {
            String p = Skyblock.strip(l).trim();
            if (p.startsWith("This crop has enough water") || p.startsWith("This crop doesn't need water")) water = 0x8055FF55;
         }
      }
   }

   @Override
   public void init() {
      Garden.use(this);
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (Garden.here && Garden.tick % 5 == 0 && mc.gui.screen() instanceof AbstractContainerScreen<?> s && this.isEnabled() && menu(s)) read(s);
      });
      ContainerHooks.SLOT_PRE.add((s, g, slot) -> {
         if (slot.index != 24 && slot.index != 21 || !Garden.here || !this.isEnabled() || !Opts.b(ID, "colors", true) || !menu(s)) return;
         int c = slot.index == 24 ? harvest : water;
         if (c != 0) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, c);
      });
      ContainerHooks.CLOSE.add(() -> {
         harvest = 0;
         water = 0;
      });
      Garden.everySecond(() -> {
         long at = Garden.data().growthAt;
         long now = System.currentTimeMillis();
         if (at <= 0L || now < at || !this.isEnabled()) return;
         Garden.data().growthAt = 0L;
         Garden.changed();
         if (now - at < 10_000L && Opts.b(ID, "title", true)) Garden.alert("§aGreenhouse grew", "", 1.2F);
      });
      PanelHud.register(this, "Greenhouse", ID, 160, 175, ACCENT, () -> Garden.here && Garden.data().growthAt > 0L, preview ->
         new PanelHud.Panel("Greenhouse").row("Next stage", preview ? "1h 40m" : Garden.time((Garden.data().growthAt - System.currentTimeMillis()) / 1000.0)));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.toggle("title", "Title when it grows", true)
            .toggle("colors", "Colour Crop Diagnostics", true)
            .header("HUD");
         PanelHud.options(s, ID, ACCENT);
      });
   }
}
