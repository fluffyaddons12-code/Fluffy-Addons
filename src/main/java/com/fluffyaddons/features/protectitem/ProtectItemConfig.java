package com.fluffyaddons.features.protectitem;

import com.fluffyaddons.core.JsonConfig;
import java.util.HashSet;
import java.util.Set;

public final class ProtectItemConfig {
   private static ProtectItemConfig instance;

   public Set<String> uuids = new HashSet<>();
   public Set<String> ids = new HashSet<>();
   public boolean notify = true;
   public boolean showProtected = true;
   public boolean protectUuid = true;
   public boolean protectId = true;
   public boolean protectStarred = true;
   public boolean protectRecombobulated = true;

   public static ProtectItemConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("protectitem", ProtectItemConfig.class, ProtectItemConfig::new);
         if (instance.uuids == null) instance.uuids = new HashSet<>();
         if (instance.ids == null) instance.ids = new HashSet<>();
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("protectitem", this);
   }
}
