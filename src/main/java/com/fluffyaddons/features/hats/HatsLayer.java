package com.fluffyaddons.features.hats;

import com.fluffyaddons.core.CosmeticFlags;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

public final class HatsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("fluffyaddons", "textures/entity/hat_white.png");
   private static final Identifier KIPPY = Identifier.fromNamespaceAndPath("fluffyaddons", "textures/entity/kippy_hat.png");
   private static boolean failed;

   public HatsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
      super(parent);
   }

   public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, float a, float b) {
      if (failed || s.isInvisible) {
         return;
      }
      try {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player == null) {
            return;
         }
         int hat;
         if (s.id == mc.player.getId()) {
            hat = HatsFeature.INSTANCE.isEnabled() ? HatsFeature.own() : 0;
         } else {
            if (!com.fluffyaddons.core.opts.Opts.b("hats", "showOthers", true)) {
               return;
            }
            int f = CosmeticFlags.of(s.id);
            hat = (f >> 1) & 31;
            if (hat == 0 && (f & CosmeticFlags.KIPPY_HAT) != 0) {
               hat = HatModels.NAMES.length; // older Fluffy versions: Kippy Hat bit
            }
         }
         if (hat <= 0 || hat > HatModels.NAMES.length) {
            return;
         }
         float t = s.ageInTicks / 20.0F + (s.id % 97) * 0.37F;
         int idx = hat - 1;
         pose.pushPose();
         this.getParentModel().head.translateAndRotate(pose);
         if (idx == HatModels.NAMES.length - 1) {
            out.submitCustomGeometry(pose, RenderTypes.entityCutout(KIPPY), (p, vc) -> com.fluffyaddons.features.kippyhat.KippyHatLayer.drawHat(p, vc, light));
            pose.popPose();
            return;
         }
         out.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE), (p, vc) -> HatModels.draw(idx, t, new HatModels.B(p, vc, light)));
         pose.popPose();
      } catch (Throwable e) {
         failed = true;
         LoggerFactory.getLogger("fluffyaddons").error("Hats disabled after error", e);
      }
   }
}
