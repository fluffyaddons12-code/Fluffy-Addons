package com.fluffyaddons.features.fun;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.CrashReport;
import net.minecraft.client.Minecraft;

/** Closes your own game with a crash when you lose the Tic Tac Toe puzzle. Idea and message format from SkyHanni. */
public final class TicTacToeCrash extends Feature {
   public static final TicTacToeCrash INSTANCE = new TicTacToeCrash();
   private static final Pattern FAIL = Pattern.compile("^PUZZLE FAIL! (\\S+) lost Tic Tac Toe! Yikes!$");

   private TicTacToeCrash() {
      super("tictactoecrash", "Crash on Tic Tac Toe Fail", "Really crashes your own game when you lose the Tic Tac Toe puzzle in a dungeon. You were warned", Category.FUN, false);
   }

   @Override
   public String icon() {
      return "✖";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
   }

   @Override
   public void init() {
      ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         Matcher m = FAIL.matcher(PlainText.trimmed(message));
         Minecraft mc = Minecraft.getInstance();
         if (m.matches() && mc.player != null && m.group(1).equals(mc.player.getGameProfile().name()) && Skyblock.inSkyblock()) {
            mc.delayCrash(new CrashReport("You lost Tic Tac Toe (Fluffy-Addons: Crash on Tic Tac Toe Fail)",
               new Throwable("Not a bug. Turn off Crash on Tic Tac Toe Fail in /fluffy, or win next time")));
         }
      });
   }
}
