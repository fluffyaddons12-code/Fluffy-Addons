package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.features.diana.PanelHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Farming Speed: the walking speed for each crop, a click list on the Rancher's Boots sign and a warning at a wrong speed. */
public final class FarmingSpeed extends Feature {
   public static final FarmingSpeed INSTANCE = new FarmingSpeed();
   private static final String ID = "farmingspeed";
   private static final int ACCENT = 0xFF9CE37D;
   private static long wrongSince;
   private static long toldAt;

   private FarmingSpeed() {
      super(ID, "Farming Speed", "Garden: the best speed for each crop, a list to click on the Rancher's Boots sign, and a warning when your speed is wrong for the crop you hold", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "✈";
   }

   @Override
   public int iconColor() {
      return ACCENT;
   }

   private static int want(Crop c) {
      return Opts.i(ID, "speed" + c.name(), c.speed);
   }

   private static int speed(Minecraft mc) {
      double v = mc.player.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
      return (int)Math.round(v * 1000.0);
   }

   private static boolean ranchers(Minecraft mc) {
      return ItemData.id(mc.player.getItemBySlot(EquipmentSlot.FEET)).equals("RANCHERS_BOOTS");
   }

   @Override
   public void init() {
      Garden.use(this);
      CropSign.register(this, "Speed", l -> l[1].startsWith("^^^") && l[2].trim().startsWith("Set your") && l[3].trim().endsWith("speed cap!"),
         c -> String.valueOf(want(c)), (l, c) -> l[0] = String.valueOf(want(c)));
      Garden.everySecond(() -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || !Garden.farming() || mc.player == null || !mc.player.onGround()) {
            wrongSince = 0L;
            return;
         }
         long now = System.currentTimeMillis();
         if (speed(mc) == want(Garden.crop)) {
            wrongSince = 0L;
         } else if (wrongSince == 0L) {
            wrongSince = now;
         } else if (now - wrongSince >= 3000L && now - toldAt > 20_000L && Opts.b(ID, "warn", true) && (ranchers(mc) || !Opts.b(ID, "boots", true))) {
            toldAt = now;
            Garden.alert(ID, "§cWrong speed", "§f" + speed(mc) + " §7instead of §a" + want(Garden.crop), 0.7F);
         }
      });
      PanelHud.register(this, "Farming Speed", ID, 160, 110, ACCENT, () -> Garden.here && Garden.crop != null, preview -> {
         Minecraft mc = Minecraft.getInstance();
         Crop c = preview ? Crop.WHEAT : Garden.crop;
         if (c == null || mc.player == null) return null;
         int now = preview ? c.speed : speed(mc);
         return new PanelHud.Panel("").row("Speed", String.valueOf(now), now == want(c) ? null : "/ " + want(c), now == want(c) ? PanelHud.GOOD : PanelHud.WARN);
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.toggle("warn", "Title when farming at a wrong speed", true)
            .toggle("boots", "Only with Rancher's Boots on", true);
         PanelHud.options(s, ID, 0);
         s.header("Speeds");
         for (Crop c : Crop.ALL) s.slider("speed" + c.name(), c.label, 10, 500, 1, c.speed, v -> String.valueOf(Math.round(v)));
      });
   }
}
