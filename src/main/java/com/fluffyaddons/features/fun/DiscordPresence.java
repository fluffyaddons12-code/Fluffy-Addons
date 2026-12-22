package com.fluffyaddons.features.fun;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.tunnelmaps.Area;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shows what you're doing in SkyBlock on your Discord profile. Talks to the Discord app on this computer only, from its
 * own thread, and sends only when something changed.
 */
public final class DiscordPresence extends Feature {
   public static final DiscordPresence INSTANCE = new DiscordPresence();
   /** The Fluffy-Addons app on Discord. */
   private static final String CLIENT_ID = "1581858431092916385";
   private static final String SITE = "https://fluffy-addons.fluffy-addons-server.workers.dev";
   private static final String[] LINES = {"Nothing", "Location", "Island", "Held item", "Purse", "Slayer quest", "Your own text"};
   /** Discord takes 5 updates in 20 seconds. */
   private static final long UPDATE_MS = 5_000L, RETRY_MS = 30_000L;
   private static final Logger LOG = LoggerFactory.getLogger("fluffyaddons");
   private final long startedAt = System.currentTimeMillis();
   private int tick;
   private volatile JsonObject wanted;
   private volatile String status = "Off";
   private Thread thread;

   private DiscordPresence() {
      super("discordpresence", "Discord Rich Presence", "Shows on your Discord profile that you play SkyBlock, and where or with what. You pick the lines", Category.FUN, false);
   }

   @Override
   public String icon() {
      return "🎮";
   }

   @Override
   public int iconColor() {
      return 0xFF7289DA;
   }

   @Override
   public void init() {
      Cfg.get();
      Guard.endTick(mc -> {
         if (++this.tick % 40 != 0) return;
         if (!this.isEnabled()) {
            this.wanted = null;
            return;
         }
         this.wanted = this.activity(mc);
         if (this.thread == null || !this.thread.isAlive()) {
            this.thread = new Thread(this::run, "Fluffy-Addons Discord presence");
            this.thread.setDaemon(true);
            this.thread.start();
         }
      });
   }

   // ---------- what to show (game thread) ----------

   private JsonObject activity(Minecraft mc) {
      Cfg c = Cfg.get();
      JsonObject a = new JsonObject();
      a.addProperty("name", "Hypixel SkyBlock");
      if (mc.level != null && Skyblock.inSkyblock()) {
         text(a, "details", this.line(mc, c.line1));
         text(a, "state", this.line(mc, c.line2));
      } else {
         text(a, "details", mc.level == null ? "In the menus" : "Not in SkyBlock");
      }
      if (c.time) {
         JsonObject t = new JsonObject();
         t.addProperty("start", this.startedAt);
         a.add("timestamps", t);
      }
      JsonObject pic = new JsonObject();
      pic.addProperty("large_image", SITE + "/art/icon.webp");
      pic.addProperty("large_text", "Fluffy-Addons");
      a.add("assets", pic);
      if (c.button) {
         JsonObject b = new JsonObject();
         b.addProperty("label", "Get Fluffy-Addons");
         b.addProperty("url", SITE);
         JsonArray all = new JsonArray();
         all.add(b);
         a.add("buttons", all);
      }
      return a;
   }

   /** Discord only takes texts of 2 to 128 characters. */
   private static void text(JsonObject o, String key, String value) {
      String v = value.trim();
      if (v.length() < 2) return;
      o.addProperty(key, v.length() > 128 ? v.substring(0, 127) + "…" : v);
   }

   private String line(Minecraft mc, int kind) {
      return switch (kind) {
         case 1 -> Skyblock.area();
         case 2 -> Skyblock.island();
         case 3 -> {
            ItemStack held = mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandItem();
            yield held.isEmpty() ? "Empty hands" : "Holding " + Skyblock.strip(held.getHoverName().getString());
         }
         case 4 -> sidebar("Purse:", "Piggy:");
         case 5 -> slayer();
         case 6 -> Cfg.get().text;
         default -> "";
      };
   }

   private static String sidebar(String... starts) {
      for (String raw : Area.sidebarLines()) {
         String l = Skyblock.strip(raw).trim();
         for (String s : starts) {
            if (l.startsWith(s)) {
               // "Purse: 1,234 (+5)": the last gain would change it all the time.
               int gain = l.indexOf(" (");
               return gain > 0 ? l.substring(0, gain) : l;
            }
         }
      }
      return "";
   }

   private static String slayer() {
      boolean next = false;
      for (String raw : Area.sidebarLines()) {
         String l = Skyblock.strip(raw).trim();
         if (next) return "Slayer: " + l;
         next = l.equalsIgnoreCase("Slayer Quest");
      }
      return "No slayer quest";
   }

   // ---------- sending (own thread) ----------

   private void run() {
      DiscordIpc ipc = null;
      JsonObject shown = null;
      // 0 = everything, 1 = without our own title, 2 = without picture and button too.
      int less = 0;
      try {
         while (true) {
            JsonObject want = this.wanted;
            if (want == null) break;
            try {
               if (ipc == null) {
                  if (this.status.equals("Off")) this.status("Connecting...", null);
                  ipc = DiscordIpc.open(CLIENT_ID);
                  shown = null;
               }
               if (!Objects.equals(want, shown)) {
                  JsonObject send = want.deepCopy();
                  if (less > 0) send.remove("name");
                  if (less > 1) {
                     send.remove("assets");
                     send.remove("buttons");
                  }
                  String complaint = ipc.activity(send);
                  if (complaint != null && less < 2) {
                     // Discord doesn't take one of the extras: go on without it.
                     LOG.warn("Discord presence: Discord didn't take the activity ({}), trying a simpler one", complaint);
                     less++;
                     continue;
                  }
                  this.status(complaint == null ? "Connected" : "Discord refused: " + complaint, null);
                  shown = want;
               }
               Thread.sleep(UPDATE_MS);
            } catch (IOException e) {
               if (ipc != null) ipc.close();
               ipc = null;
               this.status(e instanceof DiscordIpc.Problem ? e.getMessage() : "Lost the connection", e);
               for (long t = 0; t < RETRY_MS && this.wanted != null; t += 1000L) Thread.sleep(1000L);
            }
         }
         if (ipc != null) ipc.activity(null);
      } catch (Exception e) {
         LOG.warn("Discord presence stopped", e);
      } finally {
         if (ipc != null) ipc.close();
         this.status = "Off";
      }
   }

   /** Shown in the settings, and written to the game log when it changes. */
   private void status(String text, Throwable why) {
      if (text.equals(this.status)) return;
      this.status = text;
      LOG.info("Discord presence: {}{}", text, why == null || why.getCause() == null ? "" : " (" + why.getCause() + ")");
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      Cfg c = Cfg.get();
      return new OptsScreen(parent, this, s -> s
         .button("Status", () -> this.status, () -> {
         })
         .dropdown("First line", () -> LINES, () -> c.line1, v -> c.line1 = v)
         .dropdown("Second line", () -> LINES, () -> c.line2, v -> c.line2 = v)
         .text("Your own text", "Farming melons", 100, () -> c.text, v -> c.text = v)
         .toggle("Time played", () -> c.time, v -> c.time = v)
         .toggle("Get Fluffy-Addons button", () -> c.button, v -> c.button = v)
         .onSave(c::save)
         .onReset(() -> {
            Cfg d = new Cfg();
            c.line1 = d.line1;
            c.line2 = d.line2;
            c.text = d.text;
            c.time = d.time;
            c.button = d.button;
         }));
   }

   public static final class Cfg {
      private static Cfg instance;
      public int line1 = 1;
      public int line2 = 3;
      public String text = "";
      public boolean time = true;
      public boolean button = false;

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load("discordpresence", Cfg.class, Cfg::new);
            if (instance.text == null) instance.text = "";
         }
         return instance;
      }

      void save() {
         JsonConfig.save("discordpresence", this);
      }
   }
}
