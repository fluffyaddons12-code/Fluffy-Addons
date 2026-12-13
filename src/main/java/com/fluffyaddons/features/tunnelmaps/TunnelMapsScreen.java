package com.fluffyaddons.features.tunnelmaps;

import com.fluffyaddons.core.ui.FluffyScreen;
import net.minecraft.client.gui.screens.Screen;

public class TunnelMapsScreen extends FluffyScreen {
   private TunnelMapsConfig c = TunnelMapsConfig.get();

   public TunnelMapsScreen(Screen parent) {
      super("Tunnel Maps", parent);
   }

   @Override
   protected void buildRows() {
      TunnelMapsConfig c = this.c;
      this.rows.add(new Toggle("Enabled", TunnelMapsFeature.INSTANCE::isEnabled, TunnelMapsFeature.INSTANCE::setEnabled));
      this.rows.add(new Header("Navigation"));
      this.rows.add(new Toggle("Show landmarks", () -> c.showLandmarks, v -> c.showLandmarks = v));
      this.rows.add(new Toggle("Auto commission", () -> c.autoCommission, v -> c.autoCommission = v));
      this.rows.add(new Toggle("Travel scroll unlocked", () -> c.travelScroll, v -> c.travelScroll = v));
      this.rows.add(new Toggle("Left click pigeon", () -> c.leftClickPigeon, v -> c.leftClickPigeon = v));
      this.rows.add(new Header("Path"));
      this.rows.add(new Toggle("Dynamic path color", () -> c.dynamicPathColor, v -> c.dynamicPathColor = v));
      this.rows.add(new ColorPicker("Path color", false, () -> com.fluffyaddons.core.ui.Palette.custom(c.pathColor), i -> c.pathColor = com.fluffyaddons.core.ui.Palette.argb(i)));
      this.rows.add(new Slider("Path width", 1.0, 15.0, 1.0, () -> c.pathWidth, v -> c.pathWidth = (float)v, v -> String.valueOf(Math.round(v))));
      this.rows.add(new Slider("Text size", 0.5, 2.5, 0.1, () -> c.textSize, v -> c.textSize = (float)v, v -> String.format("%.1f", v)));
      this.rows.add(new Header("Destination list"));
      this.rows.add(new Toggle("Distance at first", () -> c.distanceFirst, v -> c.distanceFirst = v));
      this.rows.add(new Toggle("Compact gemstone", () -> c.compactGemstone, v -> c.compactGemstone = v));
      this.rows.add(new Toggle("Exclude fairy", () -> c.excludeFairy, v -> c.excludeFairy = v));
      this.rows.add(new Link("Move / resize list", () -> Math.round(c.listScale * 100) + "%", () -> new com.fluffyaddons.core.hud.HudEditorScreen(this)));
      this.rows.add(new Toggle("Hint outside tunnels", () -> c.areaHint, v -> c.areaHint = v));
   }


   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      TunnelMapsConfig d = new TunnelMapsConfig();
      TunnelMapsConfig c = this.c;
      c.showLandmarks = d.showLandmarks;
      c.autoCommission = d.autoCommission;
      c.travelScroll = d.travelScroll;
      c.leftClickPigeon = d.leftClickPigeon;
      c.dynamicPathColor = d.dynamicPathColor;
      c.pathColor = d.pathColor;
      c.textSize = d.textSize;
      c.pathWidth = d.pathWidth;
      c.distanceFirst = d.distanceFirst;
      c.compactGemstone = d.compactGemstone;
      c.excludeFairy = d.excludeFairy;
      c.listX = d.listX;
      c.listY = d.listY;
      c.listScale = d.listScale;
      c.areaHint = d.areaHint;
      return true;
   }

   @Override
   protected void save() {
      this.c.save();
   }
}
