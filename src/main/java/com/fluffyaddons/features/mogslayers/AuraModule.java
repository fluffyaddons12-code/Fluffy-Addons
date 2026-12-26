package com.fluffyaddons.features.mogslayers;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.FeatureConfig;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudEditorScreen;
import com.fluffyaddons.core.hud.HudLayout;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.HudStyle;
import com.fluffyaddons.core.hud.PosElement;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.util.Guard;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * The aura system as its own module: titles and aura from kills, shown above names. It used to be part of Mogblock, whose
 * kill watching it still uses; {@link Aura} keeps and shares the number, in the same file as before. With Mogblock on,
 * the mog meter shows the aura, so the small readout here is only drawn without it.
 */
public final class AuraModule extends Feature {
   public static final AuraModule INSTANCE = new AuraModule();
   static final String ID = "aura";
   private static final int W = 130, H = 30;
   private static final long SHOW_MS = 10_000L, FLASH_MS = 2000L;

   private String flash = "";
   private int flashColor;
   private long flashAt;

   private AuraModule() {
      super(ID, "Aura", "Combat XP earns aura and titles, shown above your name to other Fluffy-Addons users. Works with or without Mogblock", Category.FUN, false);
   }

   @Override
   public String icon() {
      return "★";
   }

   @Override
   public int iconColor() {
      return 0xFFFFC94D;
   }

   @Override
   public void init() {
      this.migrate();
      Aura.init();
      AuraParticles.init();
      HudPos def = new HudPos();
      def.copy(new Cfg().pos);
      HudLayout.register(new PosElement("Aura", () -> Cfg.get().pos, def, () -> W, () -> H, g -> this.readout(g, true), () -> Cfg.get().save(), this::isEnabled));
      Guard.hudAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("aura"), (g, delta) -> {
         // Up for a few seconds after aura changes.
         if (System.currentTimeMillis() - this.flashAt > SHOW_MS || !this.isEnabled() || Mogslayers.INSTANCE.isEnabled() || !Opts.b(ID, "hud", true)) return;
         if (Minecraft.getInstance().gui.screen() instanceof HudEditorScreen) return;
         HudPos p = Cfg.get().pos;
         g.pose().pushMatrix();
         g.pose().translate(p.x(g.guiWidth()), p.y(g.guiHeight()));
         g.pose().scale(p.scale, p.scale);
         this.readout(g, false);
         g.pose().popMatrix();
      });
   }

   /** First start since aura left Mogblock: on for whoever was using it there, with the same settings. */
   private void migrate() {
      FeatureConfig features = FeatureConfig.get();
      if (features.knows(ID)) return;
      String old = Mogslayers.INSTANCE.id;
      for (String key : new String[]{"shareAura", "othersAura"}) {
         if (!Opts.b(old, key, true)) Opts.setB(ID, key, false);
      }
      if (Opts.i(old, "count", 0) != 0) Opts.set(ID, "count", 1);
      features.setEnabled(ID, features.isEnabled(old) && Opts.b(old, "aura", true));
   }

   /** Aura changed: shows the readout, with what happened next to the title. */
   void flash(String text, int color) {
      this.flash = text;
      this.flashColor = color;
      this.flashAt = System.currentTimeMillis();
   }

   private void readout(GuiGraphicsExtractor g, boolean preview) {
      Font f = Minecraft.getInstance().font;
      long aura = preview ? 12_340L : Aura.own();
      int color = 0xFF000000 | Aura.color(aura);
      if (Opts.b(ID, "box", true) || HudStyle.themed()) HudStyle.box(g, W, H, Opts.b(ID, "box", true) ? 60 : 0, true);
      HudStyle.text(g, f, Aura.title(aura), 5, 5, color);
      if (!preview && System.currentTimeMillis() - this.flashAt < FLASH_MS) {
         HudStyle.text(g, f, this.flash, W - 5 - Fonts.width(f, this.flash), 5, 0xFF000000 | this.flashColor);
      }
      g.fill(5, 16, W - 5, 18, 0xB0000000);
      g.fill(5, 16, 5 + Math.round((W - 10) * Aura.toNext(aura)), 18, color);
      g.pose().pushMatrix();
      g.pose().translate(5, 21);
      g.pose().scale(0.75F, 0.75F);
      HudStyle.text(g, f, Aura.progress(aura), 0, 0, 0xFFA9A1BA);
      g.pose().popMatrix();
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      OptsScreen[] self = new OptsScreen[1];
      self[0] = new OptsScreen(parent, this, s -> s
         .button("Ranks", () -> Aura.on() ? Aura.title(Aura.own()) : "View", () -> Minecraft.getInstance().gui.setScreen(new RanksScreen(self[0])))
         .dropdown("count", "Combat XP that counts", new String[]{"During a slayer quest", "Any kill"}, 0)
         .toggle("shareAura", "Show my aura to other players", true)
         .toggle("othersAura", "Show other players' aura", true)
         .header("Particles")
         .toggle("ownParticles", "My aura particles", true)
         .toggle("othersParticles", "Other players' aura particles", true)
         .button("Test every rank's aura", "Show", AuraParticles::startTest)
         .header("On screen")
         .toggle("hud", "Aura readout (when Mogblock is off)", true)
         .toggle("box", "Background", true));
      return self[0];
   }

   public static final class Cfg {
      private static Cfg instance;
      public HudPos pos = new HudPos(0.39F, 0.62F);

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load(ID, Cfg.class, Cfg::new);
            if (instance.pos == null) instance.pos = new Cfg().pos;
         }
         return instance;
      }

      void save() {
         JsonConfig.save(ID, this);
      }
   }
}
