package com.fluffyaddons.features.chatcommands;

import com.fluffyaddons.core.JsonConfig;

public final class ChatCommandsConfig {
   private static ChatCommandsConfig instance;

   public boolean chatEmotes = false;
   public boolean party = true;
   public boolean guild = false;
   public boolean privateMsg = true;
   public boolean coop = true;
   /** Ticks to wait before answering. Raise it if Hypixel says "Woah slow down". */
   public int delay = 6;

   public boolean warp = true;
   public boolean coords = true;
   public boolean allInvite = true;
   public boolean boop = true;
   public boolean kick = true;
   public boolean coinFlip = true;
   public boolean eightBall = true;
   public boolean dice = true;
   public boolean partyTransfer = false;
   public boolean reinvite = false;
   public boolean ping = true;
   public boolean tps = true;
   public boolean fps = true;
   public boolean downtime = true;
   public boolean invite = true;
   public boolean autoConfirm = false;
   public boolean racism = false;
   public boolean queueInstance = true;
   public boolean time = false;
   public boolean demote = false;
   public boolean promote = false;
   public boolean kickOffline = false;
   public boolean location = true;
   public boolean holding = true;

   public static ChatCommandsConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("chatcommands", ChatCommandsConfig.class, ChatCommandsConfig::new);
      }
      return instance;
   }

   public void save() {
      this.delay = Math.max(0, Math.min(20, this.delay));
      JsonConfig.save("chatcommands", this);
   }
}
