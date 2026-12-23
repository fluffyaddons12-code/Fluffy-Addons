package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Sphinx Solver: marks the right answer to the Sphinx's question in chat. It stays clickable.
 * "Press the answer for me" (off by default) runs that click itself half a second later, once per question.
 */
public final class SphinxSolver extends Feature {
   public static final SphinxSolver INSTANCE = new SphinxSolver();
   private static final Pattern ANSWER = Pattern.compile("^\\s{1,6}([ABC])\\) (.+?)\\s*$");
   private static final Map<String, String> QUESTIONS = Map.ofEntries(
      Map.entry("Which of these is NOT a pet?", "Slime"),
      Map.entry("What type of mob is exclusive to the Fishing Festival?", "Shark"),
      Map.entry("Where is Trevor the Trapper found?", "Mushroom Desert"),
      Map.entry("Who helps you apply Rod Parts?", "Roddy"),
      Map.entry("Which type of Gemstone has the lowest Breaking Power?", "Ruby"),
      Map.entry("Which item rarity comes after Mythic?", "Divine"),
      Map.entry("How do you obtain the Dark Purple Dye?", "Dark Auction"),
      Map.entry("Who runs the Chocolate Factory?", "Hoppity"),
      Map.entry("How many floors are there in The Catacombs?", "7"),
      Map.entry("What is the first type of slayer Maddox offers?", "Zombie"),
      Map.entry("What item do you use to kill Pests?", "Vacuum"),
      Map.entry("Who owns the Gold Essence Shop?", "Marigold"),
      Map.entry("Which of these is NOT a type of Gemstone?", "Prismite"),
      Map.entry("What does Junker Joel collect?", "Junk"),
      Map.entry("Where is the Titanoboa found?", "Backwater Bayou"));
   private static final long PRESS_DELAY_MS = 500L;
   private static final Set<String> ANSWERS = new HashSet<>(QUESTIONS.values());
   private String expected;
   private long askedAt;
   /** The question in chat has had its automatic press, or was answered by hand. */
   private boolean answered;
   /** The right answer's command, waiting for its delay, or null. */
   private String pending;
   private long pressAt;

   private SphinxSolver() {
      super("dianasphinx", "Sphinx Solver", "Marks the right answer to the Sphinx's question in chat", Category.EVENTS, false);
   }

   @Override
   public String icon() {
      return "?";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public void init() {
      Diana.init(this);
      Diana.LISTENERS.add(new Diana.Listener() {
         @Override
         public void chat(String plain, Component message) {
            if (!plain.endsWith("?")) return;
            for (Map.Entry<String, String> q : QUESTIONS.entrySet()) {
               if (!plain.equalsIgnoreCase(q.getKey())) continue;
               SphinxSolver.this.expected = q.getValue();
               SphinxSolver.this.askedAt = Diana.now();
               SphinxSolver.this.answered = false;
               SphinxSolver.this.pending = null;
            }
         }

         @Override
         public void world() {
            SphinxSolver.this.expected = null;
            SphinxSolver.this.pending = null;
         }
      });
      ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
         if (overlay || !Diana.hub || !this.isEnabled()) return message;
         String s = PlainText.of(message);
         if (s.length() > 60 || s.indexOf(") ") < 0) return message;
         Matcher m = ANSWER.matcher(s);
         if (!m.matches()) return message;
         boolean fresh = this.expected != null && Diana.now() - this.askedAt < 30_000L;
         String answer = m.group(2).trim();
         boolean right = fresh ? answer.equalsIgnoreCase(this.expected) : ANSWERS.contains(answer);
         if (!fresh && !right) return message;
         MutableComponent out = Component.literal(right ? "   §a§l" + m.group(1) + ") " + answer + " §a✔" : "   §8" + m.group(1) + ") " + answer);
         ClickEvent click = message.visit((Style style, String text) -> Optional.ofNullable(style.getClickEvent()), Style.EMPTY).orElse(null);
         // Only for a question that was read and an answer that is exactly the known one, never for the looser marking above.
         if (fresh && right && !this.answered && click instanceof ClickEvent.RunCommand run && Opts.b(this.id, "autoPress", false)) {
            this.answered = true;
            this.pending = bare(run.command());
            this.pressAt = Diana.now() + PRESS_DELAY_MS;
         }
         return click == null ? out : out.withStyle(st -> st.withClickEvent(click));
      });
      // Answered by hand first: don't send it twice.
      ClientSendMessageEvents.COMMAND.register(command -> {
         if (this.pending != null && command.equals(this.pending)) this.pending = null;
      });
      Guard.endTick(mc -> {
         if (this.pending == null || Diana.now() < this.pressAt) return;
         String command = this.pending;
         this.pending = null;
         if (mc.getConnection() != null && Diana.hub && this.isEnabled() && Opts.b(this.id, "autoPress", false)) mc.getConnection().sendCommand(command);
      });
   }

   private static String bare(String command) {
      return command.startsWith("/") ? command.substring(1) : command;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.toggle("autoPress", "Press the answer for me (bannable)", false);
      });
   }
}
