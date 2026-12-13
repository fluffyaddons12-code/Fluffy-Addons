package com.fluffyaddons.features.chatcommands;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.Screen;

public class ChatCommandsScreen extends FluffyScreen {
   public ChatCommandsScreen(Screen parent) {
      super("Chat Commands", parent);
   }

   private void t(String label, BooleanSupplier get, Consumer<Boolean> set) {
      this.rows.add(new Toggle(label, get, set));
   }

   @Override
   protected void buildRows() {
      ChatCommandsConfig c = ChatCommandsConfig.get();
      t("Enabled", ChatCommands.INSTANCE::isEnabled, ChatCommands.INSTANCE::setEnabled);
      t("Chat emotes", () -> c.chatEmotes, v -> c.chatEmotes = v);
      this.rows.add(new Slider("Reply delay", 0.0, 20.0, 1.0, () -> c.delay, v -> c.delay = (int)Math.round(v), v -> Math.round(v) + " ticks"));
      this.rows.add(new Header("Channels"));
      t("Party commands", () -> c.party, v -> c.party = v);
      t("Guild commands", () -> c.guild, v -> c.guild = v);
      t("Private commands", () -> c.privateMsg, v -> c.privateMsg = v);
      t("Co-op commands", () -> c.coop, v -> c.coop = v);
      this.rows.add(new Header("Everywhere"));
      t("!coords", () -> c.coords, v -> c.coords = v);
      t("!boop", () -> c.boop, v -> c.boop = v);
      t("!cf (coinflip)", () -> c.coinFlip, v -> c.coinFlip = v);
      t("!8ball", () -> c.eightBall, v -> c.eightBall = v);
      t("!dice", () -> c.dice, v -> c.dice = v);
      t("!ping", () -> c.ping, v -> c.ping = v);
      t("!tps", () -> c.tps, v -> c.tps = v);
      t("!fps", () -> c.fps, v -> c.fps = v);
      t("!time", () -> c.time, v -> c.time = v);
      t("!location", () -> c.location, v -> c.location = v);
      t("!holding", () -> c.holding, v -> c.holding = v);
      t("!racism", () -> c.racism, v -> c.racism = v);
      this.rows.add(new Header("Party (when you lead)"));
      t("!warp", () -> c.warp, v -> c.warp = v);
      t("!allinvite", () -> c.allInvite, v -> c.allInvite = v);
      t("!kick", () -> c.kick, v -> c.kick = v);
      t("!kickoffline", () -> c.kickOffline, v -> c.kickOffline = v);
      t("!pt (transfer)", () -> c.partyTransfer, v -> c.partyTransfer = v);
      t("!promote", () -> c.promote, v -> c.promote = v);
      t("!demote", () -> c.demote, v -> c.demote = v);
      t("!reinvite", () -> c.reinvite, v -> c.reinvite = v);
      t("!f1-f7, !m1-m7, !t1-t5 (queue)", () -> c.queueInstance, v -> c.queueInstance = v);
      t("!dt (downtime reminder)", () -> c.downtime, v -> c.downtime = v);
      this.rows.add(new Header("Private"));
      t("!invite", () -> c.invite, v -> c.invite = v);
      t("Auto confirm invite", () -> c.autoConfirm, v -> c.autoConfirm = v);
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      JsonConfig.assign(ChatCommandsConfig.get(), new ChatCommandsConfig());
      return true;
   }

   @Override
   protected void save() {
      ChatCommandsConfig.get().save();
   }
}
