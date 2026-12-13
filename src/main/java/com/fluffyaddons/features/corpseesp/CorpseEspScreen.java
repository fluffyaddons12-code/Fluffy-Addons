package com.fluffyaddons.features.corpseesp;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import net.minecraft.client.gui.screens.Screen;

public class CorpseEspScreen extends FluffyScreen {
   public CorpseEspScreen(Screen parent) {
      super("Corpse ESP", parent);
   }


   private void kind(String name, CorpseEspConfig.Kind k) {
      this.rows.add(new Toggle("Show " + name, () -> k.show, v -> k.show = v));
      this.rows.add(new ColorPicker(name + " color", () -> k.color, v -> k.color = v));
   }

   @Override
   protected void buildRows() {
      CorpseEspConfig c = CorpseEspConfig.get();
      this.rows.add(new Toggle("Enabled", CorpseEsp.INSTANCE::isEnabled, CorpseEsp.INSTANCE::setEnabled));
      this.rows.add(new Header("Label"));
      this.rows.add(new Toggle("Show name", () -> c.showLabel, v -> c.showLabel = v));
      this.rows.add(new Toggle("Show distance", () -> c.showDistance, v -> c.showDistance = v));
      this.rows.add(new Toggle("Solid label background", () -> c.solidLabelBackground, v -> c.solidLabelBackground = v));
      this.rows.add(new Toggle("Only in Glacite Mineshafts", () -> c.onlyInMineshafts, v -> c.onlyInMineshafts = v));
      this.rows.add(new Header("Corpses"));
      this.kind("Lapis", c.lapis);
      this.kind("Tungsten", c.tungsten);
      this.kind("Umber", c.umber);
      this.kind("Vanguard", c.vanguard);
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      JsonConfig.assign(CorpseEspConfig.get(), new CorpseEspConfig());
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      CorpseEspConfig.get().save();
   }
}
