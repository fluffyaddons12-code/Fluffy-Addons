package com.fluffyaddons.core.util;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

/**
 * Registers a module's tick and drawing hooks so that an error in one of them is logged instead of closing the game.
 * Every module uses these instead of the Fabric events. A try block costs nothing while nothing goes wrong.
 */
public final class Guard {
   /** The same hook writes to the log at most this often. */
   private static final long LOG_MS = 60_000L;
   /** Drawing that failed can leave things half set up, so it gets a break before it is tried again. */
   private static final long REST_MS = 5000L;

   private final String name;
   private long loggedAt;
   private int errors;
   private long restUntil;

   private Guard(Object hook) {
      String n = hook.getClass().getName();
      int lambda = n.indexOf("$$");
      this.name = lambda < 0 ? n : n.substring(0, lambda);
   }

   private void failed(String what, Throwable t) {
      long now = System.currentTimeMillis();
      this.restUntil = now + REST_MS;
      this.errors++;
      if (this.loggedAt != 0L && now - this.loggedAt < LOG_MS) return;
      this.loggedAt = now;
      LoggerFactory.getLogger("fluffyaddons").error("{} of {} failed ({} so far)", what, this.name, this.errors, t);
   }

   private boolean resting() {
      return this.restUntil != 0L && System.currentTimeMillis() < this.restUntil;
   }

   public static void startTick(ClientTickEvents.StartTick hook) {
      Guard guard = new Guard(hook);
      ClientTickEvents.START_CLIENT_TICK.register(mc -> {
         try {
            hook.onStartTick(mc);
         } catch (Throwable t) {
            guard.failed("Tick", t);
         }
      });
   }

   public static void endTick(ClientTickEvents.EndTick hook) {
      Guard guard = new Guard(hook);
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            hook.onEndTick(mc);
         } catch (Throwable t) {
            guard.failed("Tick", t);
         }
      });
   }

   public static void collectSubmits(LevelRenderEvents.CollectSubmits hook) {
      Guard guard = new Guard(hook);
      Consumer<LevelRenderContext> draw = hook::collectSubmits;
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> guard.world(ctx, draw));
   }

   public static void endMain(LevelRenderEvents.EndMain hook) {
      Guard guard = new Guard(hook);
      Consumer<LevelRenderContext> draw = hook::endMain;
      LevelRenderEvents.END_MAIN.register(ctx -> guard.world(ctx, draw));
   }

   private void world(LevelRenderContext ctx, Consumer<LevelRenderContext> draw) {
      if (this.resting()) return;
      PoseStack poses = ctx.poseStack();
      PoseStack.Pose before = poses == null ? null : poses.last();
      try {
         draw.accept(ctx);
      } catch (Throwable t) {
         // The game closes when a pose is left behind at the end of the frame.
         while (poses != null && poses.last() != before && !poses.isEmpty()) poses.popPose();
         this.failed("World drawing", t);
      }
   }

   public static void hudAfter(Identifier other, Identifier id, HudElement hook) {
      HudElementRegistry.attachElementAfter(other, id, hud(hook));
   }

   public static void hudBefore(Identifier other, Identifier id, HudElement hook) {
      HudElementRegistry.attachElementBefore(other, id, hud(hook));
   }

   public static void hudLast(Identifier id, HudElement hook) {
      HudElementRegistry.addLast(id, hud(hook));
   }

   /** Draws something in place of another element. The original is drawn instead while ours is broken. */
   public static void hudReplace(Identifier other, UnaryOperator<HudElement> make) {
      // Made out here because Fabric builds the replacement again every frame.
      Guard guard = new Guard(make);
      HudElementRegistry.replaceElement(other, old -> {
         HudElement hook = make.apply(old);
         return (g, delta) -> {
            if (guard.resting()) {
               old.extractRenderState(g, delta);
               return;
            }
            try {
               hook.extractRenderState(g, delta);
            } catch (Throwable t) {
               guard.failed("HUD", t);
            }
         };
      });
   }

   private static HudElement hud(HudElement hook) {
      Guard guard = new Guard(hook);
      return (g, delta) -> {
         if (guard.resting()) return;
         boolean before = com.fluffyaddons.core.ui.Fonts.ownPass(true);
         try {
            hook.extractRenderState(g, delta);
         } catch (Throwable t) {
            guard.failed("HUD", t);
         } finally {
            com.fluffyaddons.core.ui.Fonts.ownPass(before);
         }
      };
   }
}
