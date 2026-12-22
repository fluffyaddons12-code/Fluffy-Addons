package com.fluffyaddons.features.gambling;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.itemlist.ItemRepo;
import com.fluffyaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** Vanguard Gambling: after looting a Vanguard corpse, a CS-style case opens and lands on your best drop. */
public final class VanguardGambling extends Feature {
   public static final VanguardGambling INSTANCE = new VanguardGambling();
   private static final String ID = "vanguardgambling";
   private static final Pattern START = Pattern.compile("^ +VANGUARD CORPSE LOOT! ?$");
   private static final Pattern ITEM = Pattern.compile("^ +(.+?)(?: x([\\d,]+))?$");
   private static final Pattern END = Pattern.compile("^▬{20,}$");
   private boolean parsing;
   private final List<String[]> loot = new ArrayList<>();

   private VanguardGambling() {
      super(ID, "Vanguard Gambling", "Opens a CS-style case when you loot a Vanguard corpse, landing on your best drop", Category.GAMBLING, false);
   }

   @Override
   public String icon() {
      return "7";
   }

   /** SkyBlock id for an item name from chat, or null. */
   private static String idFromName(String name) {
      if (!ItemRepo.ready()) return null;
      String n = name.toLowerCase(Locale.ROOT).trim();
      for (ItemRepo.Entry e : ItemRepo.all()) {
         if (e.plainName.equals(n) && e.kind == ItemRepo.Kind.ITEM) return e.id;
      }
      return null;
   }

   @Override
   public void init() {
      ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         String s = PlainText.of(message);
         if (START.matcher(s).matches()) {
            this.parsing = true;
            this.loot.clear();
            ItemRepo.load(false);
         } else if (this.parsing && END.matcher(s).matches()) {
            this.parsing = false;
            if (!this.loot.isEmpty()) this.spin();
         } else if (this.parsing) {
            Matcher m = ITEM.matcher(s);
            if (m.matches() && !s.trim().equals("REWARDS")) {
               this.loot.add(new String[]{m.group(1), m.group(2) == null ? "1" : m.group(2).replace(",", "")});
            }
         }
      });
   }

   private void spin() {
      String winner = null;
      double best = -1;
      boolean predefined = Opts.i(ID, "mode", 0) == 0;
      GamblingData.vanguard();
      for (String[] l : this.loot) {
         String id = idFromName(l[0]);
         if (id == null) continue;
         if (predefined && !GamblingData.VANGUARD_VALUABLES.contains("item:" + id.toLowerCase(Locale.ROOT))) continue;
         double v = ItemValue.unitPrice(id, false) * Double.parseDouble(l[1]);
         if (v > best) {
            best = v;
            winner = id;
         }
      }
      this.loot.clear();
      String w = winner;
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> mc.gui.setScreen(new CaseScreen(w, Opts.n(ID, "time", 3), Opts.b(ID, "hideChat", true))));
   }

   /** CS-style case opening over the whole screen. */
   static final class CaseScreen extends Screen {
      private final CaseSpin spin;
      private final boolean dim;
      private long start = System.currentTimeMillis() + 200;

      CaseScreen(String winner, double seconds, boolean hide) {
         super(Component.literal("Vanguard Case"));
         this.dim = hide;
         List<GamblingData.Weighted> pool = GamblingData.vanguard();
         this.spin = new CaseSpin(ID, () -> GamblingData.stack(GamblingData.random(pool)), winner == null ? null : GamblingData.stack(winner), seconds);
      }

      @Override
      public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
         // Esc during the spin skips to the reveal; Esc again closes.
         long elapsed = System.currentTimeMillis() - this.start;
         if (e.key() == GLFW.GLFW_KEY_ESCAPE && elapsed < this.spin.revealAt()) {
            this.start = System.currentTimeMillis() - this.spin.revealAt();
            this.spin.skip();
            return true;
         }
         return super.keyPressed(e);
      }

      @Override
      public boolean isPauseScreen() {
         return false;
      }

      @Override
      public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
         long elapsed = Math.max(0, System.currentTimeMillis() - this.start);
         this.spin.draw(g, this.font, this.width, this.height, elapsed, this.dim);
         String title = "§lVANGUARD §d§lCASE";
         g.centeredText(this.font, title, this.width / 2, 20, 0xFFFFFFFF);
         super.extractRenderState(g, mx, my, dt);
      }
   }

   /** Opens the case on a test screen with a random Vanguard drop as the winner. */
   private void test(Screen parent) {
      List<GamblingData.Weighted> pool = GamblingData.vanguard();
      if (pool.isEmpty()) return;
      CaseSpin spin = new CaseSpin(ID, () -> GamblingData.stack(GamblingData.random(pool)), GamblingData.stack(GamblingData.random(pool)), Opts.n(ID, "time", 5));
      boolean dim = Opts.b(ID, "hideChat", true);
      Minecraft.getInstance().gui.setScreen(new GamblingPreview(parent, (long) (spin.duration() * 1.2) + 3000, spin.revealAt(), (g, font, w, h, t) -> {
         spin.draw(g, font, w, h, t, dim);
         g.centeredText(font, "§lVANGUARD §d§lCASE", w / 2, 20, 0xFFFFFFFF);
      }));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      ItemRepo.load(false);
      OptsScreen[] self = new OptsScreen[1];
      self[0] = new OptsScreen(parent, this, s -> s
         .button("Test", "▶ Play", () -> this.test(self[0]))
         .dropdown("mode", "Winner", new String[]{"Rare drops only", "Most expensive"}, 0)
         .toggle("hideChat", "Darken screen (hides chat)", true)
         .slider("time", "Spin time", 1, 10, 1, 5, v -> (int) v + "s"));
      return self[0];
   }
}
