package com.fluffyaddons.features.diana;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudEditorScreen;
import com.fluffyaddons.core.hud.HudLayout;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.HudStyle;
import com.fluffyaddons.core.hud.PosElement;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.HudMessage;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.Chat;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * Diana Warp: names the /warp area nearest to your burrow (as text on screen and as a label standing at that warp), and
 * a key that runs that warp. A second key does the same for the last rare mob somebody shared.
 */
public final class BurrowWarp extends Feature {
   public static final BurrowWarp INSTANCE = new BurrowWarp();
   private static final String ID = "dianawarp";

   enum Warp {
      HUB("hub", "Hub", 0.5, 77, -0.5, 0, true),
      CASTLE("castle", "Castle", -250, 130, 45, 10, true),
      WIZARD("wizard", "Wizard Tower", 44.5, 119, 93.5, 0, true),
      DA("da", "Dark Auction", 91.5, 75, 173.5, 2, true),
      STONKS("stonks", "Stonks", -36.5, 70, -81.5, 5, true),
      TAYLOR("taylor", "Taylor", 29.5, 73, -41.5, 2, true),
      MUSEUM("museum", "Museum", 29.5, 72, 1.5, 2, true),
      CRYPT("crypt", "Crypts", -160.5, 62, -106.5, 15, true),
      ELIZABETH("elizabeth", "Elizabeth", -2.5, 79, 16.5, 15, false);

      final String command;
      final String label;
      final Vec3 pos;
      /** What getting out of this warp costs, in blocks. */
      final int extra;
      final boolean on;

      Warp(String command, String label, double x, double y, double z, int extra, boolean on) {
         this.command = command;
         this.label = label;
         this.pos = new Vec3(x, y, z);
         this.extra = extra;
         this.on = on;
      }

      boolean usable() {
         return this == HUB || (Opts.b(ID, this.command, this.on) && !data().locked.contains(this.command));
      }
   }

   /** Warps you haven't unlocked, found out by trying them, and where the text sits (dianawarp.json). */
   public static final class Data {
      public Set<String> locked = new HashSet<>();
      public HudPos pos = below();

      /** Centred a little under the crosshair. */
      private static HudPos below() {
         HudPos p = new HudPos(0.45F, 0.6F);
         p.ax = 1;
         p.ay = 1;
         p.ew = 72.0F;
         p.eh = 18.0F;
         p.ox = -36.0F;
         p.oy = 34.0F;
         return p;
      }
   }

   private static Data data;
   private KeyMapping burrowKey;
   private KeyMapping mobKey;
   /** The key was pressed while the spade was still being read. */
   private long waitUntil;
   private Warp lastWarp;
   private long lastWarpAt;
   private Warp shown;
   private double saves;
   private BlockPos shownFor;
   private int tick;

   private BurrowWarp() {
      super(ID, "Diana Warp", "Shows the name of the warp nearest to your burrow and warps you there with a key", Category.EVENTS, false);
   }

   private static Data data() {
      if (data == null) {
         data = JsonConfig.load(ID, Data.class, Data::new);
         if (data.locked == null) data.locked = new HashSet<>();
         if (data.pos == null) data.pos = new Data().pos;
      }
      return data;
   }

   private static void save() {
      JsonConfig.save(ID, data());
   }

   @Override
   public String icon() {
      return "➤";
   }

   @Override
   public int iconColor() {
      return 0xFF7FD4FF;
   }

   /** The usable warp closest to a place, counting what each warp costs to leave. */
   static Warp nearest(Vec3 at) {
      Warp best = Warp.HUB;
      double bestD = Double.MAX_VALUE;
      for (Warp w : Warp.values()) {
         if (!w.usable()) continue;
         double d = w.pos.distanceTo(at) + w.extra;
         if (d < bestD) {
            bestD = d;
            best = w;
         }
      }
      return best;
   }

   private static double saves(Warp w, Vec3 me, Vec3 at) {
      return me.distanceTo(at) - w.pos.distanceTo(at) - w.extra;
   }

   /** "[G]" for the bound key, or empty when it has none. */
   private String keyText() {
      return this.burrowKey == null || this.burrowKey.isUnbound() ? "" : this.burrowKey.getTranslatedKeyMessage().getString();
   }

   @Override
   public void init() {
      Diana.init(this);
      this.burrowKey = KeyMappingHelper.registerKeyMapping(
         new KeyMapping("key.fluffyaddons.diana.warp", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY));
      this.mobKey = KeyMappingHelper.registerKeyMapping(
         new KeyMapping("key.fluffyaddons.diana.warpmob", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY));
      Diana.LISTENERS.add(new Diana.Listener() {
         @Override
         public void chat(String plain, net.minecraft.network.chat.Component message) {
            BurrowWarp.this.onChat(plain);
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
      HudLayout.register(new PosElement("Diana Warp", () -> data().pos, new Data().pos, () -> width("Castle", "G"), HudStyle::lineBoxH,
         g -> draw(g, "Castle", "G", false), BurrowWarp::save, () -> this.isEnabled() && Opts.b(ID, "text", true)));
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("diana_warp"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (this.shown == null || !this.isEnabled() || !Opts.b(ID, "text", true) || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) return;
         HudPos p = data().pos;
         int w = mc.getWindow().getGuiScaledWidth();
         String key = this.keyText();
         // In the middle of the screen it stays centred, however long the warp's name is.
         float x = p.ax == 1 ? w / 2.0F + p.ox + (p.ew - width(this.shown.label, key) * p.scale) / 2.0F : p.x(w);
         g.pose().pushMatrix();
         g.pose().translate(x, p.y(mc.getWindow().getGuiScaledHeight()));
         g.pose().scale(p.scale, p.scale);
         draw(g, this.shown.label, key, this.saves < minSaved());
         g.pose().popMatrix();
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         Warp w = this.shown;
         if (w == null || !this.isEnabled() || !Opts.b(ID, "world", true)) return;
         Vec3 cam = ctx.levelState().cameraRenderState.pos;
         if (cam.distanceToSqr(w.pos) < 25.0) return;
         BurrowGuesser.label(ctx, cam, w.pos.add(0.0, 3.0, 0.0), "§b§l" + w.label, "§f/warp " + w.command);
      });
   }

   private static double minSaved() {
      return Opts.n(ID, "min", 10);
   }

   private void onTick(Minecraft mc) {
      if (!Diana.hub || mc.player == null || !this.isEnabled()) {
         this.shown = null;
         return;
      }
      while (this.burrowKey.consumeClick()) this.warpToBurrow(true);
      while (this.mobKey.consumeClick()) this.warpToMob();
      if (this.waitUntil != 0L) {
         if (!BurrowGuesser.guessing() || Diana.now() > this.waitUntil) {
            this.waitUntil = 0L;
            this.warpToBurrow(false);
         }
      }
      if (++this.tick % 4 != 0) return;
      BlockPos t = Diana.doing ? BurrowGuesser.target() : null;
      if (t == null) {
         this.shown = null;
         this.shownFor = null;
         return;
      }
      Vec3 at = Vec3.atCenterOf(t);
      if (!t.equals(this.shownFor) || this.tick % 40 == 0) {
         this.shownFor = t;
         this.shown = nearest(at);
      }
      this.saves = saves(this.shown, mc.player.position(), at);
   }

   private void warpToBurrow(boolean canWait) {
      if (canWait && BurrowGuesser.guessing()) {
         // You used the spade a moment ago: warp as soon as it has an answer.
         this.waitUntil = Diana.now() + 700L;
         return;
      }
      BlockPos t = BurrowGuesser.target();
      if (t == null) {
         HudMessage.show(BurrowGuesser.INSTANCE.isEnabled() ? "§cNo burrow to warp to yet" : "§cTurn on Diana Burrow Guesser first");
         return;
      }
      this.warp(Vec3.atCenterOf(t), "burrow");
   }

   private void warpToMob() {
      Vec3 at = RareMobAlert.target();
      if (at == null) HudMessage.show("§cNo rare mob to warp to");
      else this.warp(at, "mob");
   }

   private void warp(Vec3 at, String what) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return;
      Warp w = nearest(at);
      if (saves(w, mc.player.position(), at) < minSaved()) {
         HudMessage.show("§eYou're already closer to the " + what + " than the " + w.label + " warp");
         return;
      }
      if (Diana.now() - this.lastWarpAt < 1000L) return;
      this.lastWarp = w;
      this.lastWarpAt = Diana.now();
      Chat.command("warp " + w.command);
   }

   private void onChat(String plain) {
      if (!this.isEnabled() || this.lastWarp == null || Diana.now() - this.lastWarpAt > 5000L) return;
      if (!plain.startsWith("You haven't unlocked this fast travel destination")) return;
      Warp w = this.lastWarp;
      this.lastWarp = null;
      if (w == Warp.HUB) return;
      data().locked.add(w.command);
      save();
      this.shownFor = null;
      Chat.mod("§eYou haven't unlocked the " + w.label + " warp, so it's skipped from now on. §7Reset this in the Diana Warp settings.");
   }

   private static int width(String name, String key) {
      Font f = Minecraft.getInstance().font;
      return HudStyle.padX() * 2 + Fonts.width(f, "Warp ") + Fonts.width(f, name) + (key.isEmpty() ? 0 : 8 + Fonts.width(f, key) + 6);
   }

   private static void draw(GuiGraphicsExtractor g, String name, String key, boolean near) {
      Font f = Minecraft.getInstance().font;
      int h = HudStyle.lineBoxH();
      int w = width(name, key);
      HudStyle.box(g, w, h, 60, true);
      int x = HudStyle.padX();
      int y = HudStyle.textY(h);
      text(g, f, "Warp ", x, y, PanelHud.LABEL);
      x += Fonts.width(f, "Warp ");
      // Dim while you are already closer than the warp would put you.
      text(g, f, name, x, y, near ? PanelHud.DIM : Palette.argb(Opts.color(ID, "color", 19)));
      x += Fonts.width(f, name) + 8;
      if (key.isEmpty()) return;
      Draw.roundFill(g, x, y - 2, Fonts.width(f, key) + 6, 12, 3, 0x30FFFFFF);
      text(g, f, key, x + 3, y, near ? PanelHud.DIM : PanelHud.VALUE);
   }

   private static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color) {
      if (HudStyle.themed()) HudStyle.text(g, f, s, x, y, color);
      else Fonts.text(g, f, s, x, y, color, true);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         String key = this.keyText();
         s.button("Warp key", key.isEmpty() ? "Not set (Options > Controls)" : key, () -> {
            })
            .toggle("text", "Show the nearest warp on screen", true)
            .toggle("world", "Show its name at the warp itself", true)
            .color("color", "Warp name colour", 19)
            .slider("min", "Only warp if it saves", 0, 100, 5, 10, v -> Math.round(v) + " blocks")
            .header("Warps to use");
         for (Warp w : Warp.values()) {
            if (w != Warp.HUB) s.toggle(w.command, w.label + (data().locked.contains(w.command) ? " (locked)" : ""), w.on);
         }
         s.button("Try locked warps again", data().locked.isEmpty() ? "None locked" : "Reset", () -> {
            data().locked.clear();
            save();
            HudMessage.show("§aAll warps are tried again");
         });
      });
   }
}
