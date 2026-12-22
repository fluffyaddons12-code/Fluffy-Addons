package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.features.diana.DianaSounds;
import com.fluffyaddons.features.diana.PanelHud;
import net.minecraft.client.gui.screens.Screen;

/** Sea Creature Cap: how many sea creatures are alive around you and for how long, for barn fishing. */
public final class SeaCreatureCap extends Feature {
   public static final SeaCreatureCap INSTANCE = new SeaCreatureCap();
   private static final String ID = "seacreaturecap";
   private static final String FULL = "There is not enough space for another Sea Creature! Kill some to make space for new ones!";
   /** Sea creatures despawn a little after this. */
   private static final int OLD = 300;
   private static final String[][] PLACES = {
      {"hub", "Hub", "50"}, {"crimson", "Crimson Isle", "20"}, {"hollows", "Crystal Hollows", "20"}, {"marsh", "Moonglade Marsh", "30"}, {"other", "Other islands", "50"}
   };

   private int count;
   private long since;
   private boolean countTold;
   private boolean timeTold;

   private SeaCreatureCap() {
      super(ID, "Sea Creature Cap", "Counts the sea creatures around you and how long they have been alive, with alerts before they despawn or you hit the cap", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "⏲";
   }

   @Override
   public void init() {
      Fishing.use(this, true);
      Fishing.WORLD_CHANGES.add(this::clear);
      Fishing.CHAT.add(s -> {
         if (s.equals(FULL) && this.isEnabled() && Opts.b(ID, "full", true)) Fishing.alert(ID, "§cKill sea creatures", "§fYou reached your cap", DianaSounds.BELL, 1.0);
      });
      Fishing.SECONDS.add(() -> {
         if (this.isEnabled()) this.second();
      });
      PanelHud.register(this, "Sea Creature Cap", ID, 4, 132, 0xFF5BE584, () -> this.count > 0 && Fishing.rodInHotbar() && !Fishing.trophyArmor(), preview -> {
         int n = preview ? 25 : this.count;
         long secs = preview ? 150 : (Fishing.now() - this.since) / 1000;
         return new PanelHud.Panel("Sea Creatures").row("Alive", String.valueOf(n), null, n >= limit() ? 0xFFFF7B7B : PanelHud.VALUE)
            .row("Time", Fishing.time(secs), null, secs >= OLD ? 0xFFFF7B7B : PanelHud.VALUE);
      }).onReset(this::clear);
   }

   private void clear() {
      this.count = 0;
      this.countTold = this.timeTold = false;
   }

   private static int limit() {
      String[] p = PLACES[Fishing.on("Crimson Isle") ? 1 : Fishing.on("Crystal Hollows") ? 2 : Fishing.moonglade() ? 3 : Fishing.on("Hub") ? 0 : 4];
      return Opts.i(ID, p[0], Integer.parseInt(p[2]));
   }

   private void second() {
      int n = 0;
      for (Fishing.Tag t : Fishing.tags()) {
         // The Rider of the Deep comes with its horse, which counts too.
         if (!t.name().equals("Vanquisher") && !t.hpText().isEmpty()) n += t.name().equals("Rider of the Deep") ? 2 : 1;
      }
      if (n == 0) {
         this.clear();
         return;
      }
      if (this.count == 0) this.since = Fishing.now();
      this.count = n;
      if (!Fishing.rodInHotbar()) return;
      boolean many = n >= limit();
      if (many && !this.countTold && Opts.b(ID, "many", false)) Fishing.alert(ID, "§cKill sea creatures", "§f" + n + " are alive", DianaSounds.BELL, 1.0);
      this.countTold = many;
      if (!this.timeTold && Fishing.now() - this.since >= OLD * 1000L) {
         this.timeTold = true;
         if (Opts.b(ID, "old", true)) Fishing.alert(ID, "§cKill sea creatures", "§fThey are 5 minutes old", DianaSounds.BELL, 1.0);
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         PanelHud.options(s, ID, 0xFF5BE584);
         s.header("Alerts")
            .toggle("full", "No space for another sea creature", true)
            .toggle("old", "Alive for 5 minutes", true)
            .toggle("many", "Too many alive", false);
         for (String[] p : PLACES) s.slider(p[0], "Too many: " + p[1], 5, 60, 1, Integer.parseInt(p[2]), v -> String.valueOf(Math.round(v)));
         DianaSounds.options(s, ID, "sound", "Sound", DianaSounds.BELL, 1.0);
      });
   }
}
