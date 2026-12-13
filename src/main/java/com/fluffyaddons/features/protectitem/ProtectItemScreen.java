package com.fluffyaddons.features.protectitem;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import java.util.HashSet;
import net.minecraft.client.gui.screens.Screen;

public class ProtectItemScreen extends FluffyScreen {
   public ProtectItemScreen(Screen parent) {
      super("Protect Item", parent);
   }

   @Override
   protected void buildRows() {
      ProtectItemConfig c = ProtectItemConfig.get();
      this.rows.add(new Toggle("Enabled", ProtectItem.INSTANCE::isEnabled, ProtectItem.INSTANCE::setEnabled));
      this.rows.add(new Header("Keybind"));
      this.rows.add(new Keybind("Protect hovered item", ProtectItem.protectKey));
      this.rows.add(new Header("Display"));
      this.rows.add(new Toggle("Blocked notification", () -> c.notify, v -> c.notify = v));
      this.rows.add(new Toggle("Mark protected items", () -> c.showProtected, v -> c.showProtected = v));
      this.rows.add(new Header("Protect"));
      this.rows.add(new Toggle("Protect by UUID", () -> c.protectUuid, v -> c.protectUuid = v));
      this.rows.add(new Toggle("Protect by SkyBlock ID", () -> c.protectId, v -> c.protectId = v));
      this.rows.add(new Toggle("Protect starred items", () -> c.protectStarred, v -> c.protectStarred = v));
      this.rows.add(new Toggle("Protect recombobulated items", () -> c.protectRecombobulated, v -> c.protectRecombobulated = v));
      this.rows.add(new Header("Protected"));
      this.rows.add(new Link("Clear protected items", () -> (c.uuids.size() + c.ids.size()) + " items", () -> {
         c.uuids.clear();
         c.ids.clear();
         c.save();
         return null;
      }));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      ProtectItemConfig c = ProtectItemConfig.get();
      var uuids = c.uuids;
      var ids = c.ids;
      JsonConfig.assign(c, new ProtectItemConfig());
      c.uuids = uuids == null ? new HashSet<>() : uuids;
      c.ids = ids == null ? new HashSet<>() : ids;
      return true;
   }

   @Override
   protected void save() {
      ProtectItemConfig.get().save();
   }
}
