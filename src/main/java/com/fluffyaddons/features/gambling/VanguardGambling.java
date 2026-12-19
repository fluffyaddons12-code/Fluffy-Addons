package com.fluffyaddons.features.gambling;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ChatBus;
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

/** Vanguard Gambling: after looting a Vanguard corpse, a three-reel slot machine spins and lands on your best drop. */
public final class VanguardGambling extends Feature {
   public static final VanguardGambling INSTANCE = new VanguardGambling();
   private static final String ID = "vanguardgambling";
   private static final Pattern START = Pattern.compile("^ +VANGUARD CORPSE LOOT! ?$");
   private static final Pattern ITEM = Pattern.compile("^ +(.+?)(?: x([\\d,]+))?$");
   private static final Pattern END = Pattern.compile("^▬{20,}$");
   private boolean parsing;
   private final List<String[]> loot = new ArrayList<>();

   private VanguardGambling() {
      super(ID, "Vanguard Gambling", "Spins a slot machine when you loot a Vanguard corpse, landing on your best drop", Category.GAMBLING, false);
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
         String s = Skyblock.strip(message.getString());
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
      mc.execute(() -> mc.gui.setScreen(new SlotScreen(w, Opts.n(ID, "time", 3), Opts.b(ID, "hideChat", true))));
   }

   /** Three reels of items; with a winner all three stop on it, else on three that don't all match. */
   static final class SlotScreen extends Screen {
      private static final int SLOT = 18;
      private final List<List<String>> reels = new ArrayList<>();
      private final int[] last = {-1, -1, -1};
      private long start = System.currentTimeMillis() + 200;
      private final double seconds;
      private final boolean dim;

      SlotScreen(String winner, double seconds, boolean hide) {
         super(Component.literal("Vanguard Slots"));
         this.seconds = seconds;
         this.dim = hide;
         List<GamblingData.Weighted> pool = GamblingData.vanguard();
         String[] fin = new String[3];
         if (winner != null) {
            fin[0] = fin[1] = fin[2] = winner;
         } else {
            fin[0] = GamblingData.random(pool);
            fin[1] = GamblingData.random(pool);
            do {
               fin[2] = GamblingData.random(pool);
            } while (fin[0].equals(fin[1]) && fin[1].equals(fin[2]) && pool.size() > 1);
         }
         for (int i = 0; i < 3; i++) {
            int len = 250 + i * 20;
            List<String> r = new ArrayList<>(len);
            for (int j = 0; j < len; j++) r.add(GamblingData.random(pool));
            r.set(len - 2, fin[i]);
            this.reels.add(r);
         }
      }

      @Override
      public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
         // Esc during the spin skips to the result; Esc again closes.
         long done = (long) (this.seconds * 1000 + 2 * 1000);
         if (e.key() == GLFW.GLFW_KEY_ESCAPE && System.currentTimeMillis() - this.start < done) {
            this.start = System.currentTimeMillis() - done - 1;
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
         int cx = this.width / 2, cy = this.height / 2;
         float scale = 1.5F;
         if (this.dim) g.fill(0, 0, this.width, this.height, 0xE0000000);
         int bw = (int) (110 * scale), bh = (int) (150 * scale);
         g.fillGradient(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2, 0xF0202838, 0xF0101420);
         g.fill(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy - bh / 2 + 2, 0xFF55FFFF);
         g.fill(cx - bw / 2, cy + bh / 2 - 2, cx + bw / 2, cy + bh / 2, 0xFF55FFFF);
         long elapsed = System.currentTimeMillis() - this.start;
         for (int i = 0; i < 3; i++) this.reel(g, i, scale, elapsed);
         // Pay line
         g.fill(cx - (int) (40 * scale), cy - 1, cx + (int) (40 * scale), cy, 0x80FF5555);
         float hue = (System.currentTimeMillis() % 2000) / 2000F;
         int col = 0xFF000000 | Mth.hsvToRgb(hue, 0.5F, 1F);
         g.pose().pushMatrix();
         g.pose().translate(cx, cy - bh / 2F + 10);
         g.pose().scale(scale, scale);
         String title = "§lVANGUARD §d§lSLOTS";
         g.text(this.font, title, -this.font.width(title) / 2, 0, col, true);
         g.pose().popMatrix();
         if (elapsed > this.seconds * 1000 + 2 * 1000 + 600) {
            g.centeredText(this.font, "§7Press Esc to close", cx, cy + bh / 2 - 14, 0xFFFFFFFF);
         }
         super.extractRenderState(g, mx, my, dt);
      }

      private void reel(GuiGraphicsExtractor g, int i, float scale, long elapsed) {
         double dur = this.seconds * 1000 + i * 1000;
         float p = (float) Mth.clamp(elapsed / dur, 0, 1);
         float eased = 1 - (1 - p) * (1 - p);
         int x = this.width / 2 + (int) ((i - 1) * 24 * scale), y = this.height / 2;
         int boxW = 40, boxH = 100;
         List<String> r = this.reels.get(i);
         float scroll = (r.size() - 2) * SLOT * eased;
         int base = (int) (scroll / SLOT);
         if (elapsed < dur && base > this.last[i]) {
            if (this.last[i] != -1 && base % 2 == 0) {
               Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ThreadLocalRandom.current().nextBoolean() ? SoundEvents.VAULT_INSERT_ITEM : SoundEvents.VAULT_INSERT_ITEM_FAIL, 2F, 0.5F));
            }
            this.last[i] = base;
         }
         int off = (int) (scroll % SLOT);
         g.enableScissor(x - boxW / 2, y - boxH / 2, x + boxW / 2, y + boxH / 2);
         g.fill(x - (int) (9 * scale), y - boxH / 2, x + (int) (9 * scale), y + boxH / 2, 0xFF2A2F3A);
         for (int o = -2; o <= 3; o++) {
            int idx = Mth.clamp(base + o, 0, r.size() - 1);
            int iy = y + off - (int) (o * SLOT * scale);
            g.item(GamblingData.stack(r.get(idx)), x - 8, iy - 8);
         }
         g.disableScissor();
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .dropdown("mode", "Winner", new String[]{"Rare drops only", "Most expensive"}, 0)
         .toggle("hideChat", "Darken screen (hides chat)", true)
         .slider("time", "Spin time", 1, 10, 1, 3, v -> (int) v + "s"));
   }
}
