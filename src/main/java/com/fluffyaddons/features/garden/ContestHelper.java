package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Http;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.PanelHud;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

/** Contest Helper: a warning before Jacob's Farming Contests with their crops, and the fortune each medal takes. */
public final class ContestHelper extends Feature {
   public static final ContestHelper INSTANCE = new ContestHelper();
   private static final String ID = "contesthelper";
   private static final int ACCENT = 0xFFFFD166;
   private static final long HOUR = 3_600_000L;
   private static final long LENGTH = 20L * 60_000L;
   /** Contests start a quarter past every hour. */
   private static final long OFFSET = 15L * 60_000L;
   private static final Pattern CROP = Pattern.compile("^(.+?) Contest$");
   private static final Pattern MEDAL = Pattern.compile("^(DIAMOND|PLATINUM|GOLD|SILVER|BRONZE)\\b.*?: ([\\d,]+)");
   private static volatile Map<Long, String> crops = Map.of();
   private static volatile boolean busy;
   private static volatile long nextLoad;
   private static long toldFor;
   private static int tick;
   private static boolean skyblock;

   private ContestHelper() {
      super(ID, "Contest Helper", "Warns you before a Jacob's Farming Contest starts and with which crops, and shows the farming fortune each medal needs in the Your Contests menu", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "♕";
   }

   @Override
   public int iconColor() {
      return ACCENT;
   }

   /** When the contest that runs at this moment started, or the next one if none is running. */
   private static long next(long now) {
      long start = Math.floorDiv(now - OFFSET, HOUR) * HOUR + OFFSET;
      return now < start + LENGTH ? start : start + HOUR;
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (++tick % 20 != 0) return;
         skyblock = mc.player != null && this.isEnabled() && Skyblock.inSkyblock();
         if (!skyblock) return;
         long now = System.currentTimeMillis();
         long at = next(now);
         if (!busy && now >= nextLoad && !crops.containsKey(at)) load();
         long left = at - now;
         int minutes = Opts.i(ID, "before", 3);
         if (left <= 0L || left > minutes * 60_000L || toldFor == at || !Opts.b(ID, "warn", true)) return;
         String c = crops.get(at);
         if (Opts.b(ID, "mine", false) && c != null && !wanted(c)) return;
         toldFor = at;
         if (Opts.b(ID, "garden", false) && !Skyblock.area().contains("Garden")) return;
         Garden.alert("§eContest in " + Garden.time((left + 999L) / 1000.0), c == null ? "" : "§f" + c, 1.0F);
      });
      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         if (!this.isEnabled() || !Opts.b(ID, "medals", true) || !(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> s)
            || !s.getTitle().getString().contains("Your Contests")) return;
         medals(lines);
      });
      PanelHud.register(this, "Next Contest", ID, 310, 60, ACCENT, () -> skyblock && (!Opts.b(ID, "hudGarden", true) || Skyblock.area().contains("Garden")), preview -> {
         long now = System.currentTimeMillis();
         long at = next(now);
         boolean on = at <= now;
         PanelHud.Panel p = new PanelHud.Panel("Jacob's Contest");
         p.row(on ? "Ends in" : "Starts in", Garden.time((on ? at + LENGTH - now : at - now) / 1000.0), null, on ? PanelHud.GOOD : PanelHud.VALUE);
         String c = preview ? "Wheat, Carrot, Cactus" : crops.get(at);
         if (c != null) for (String crop : c.split(", ")) p.note(crop, picked(crop) ? PanelHud.GOOD : PanelHud.VALUE);
         return p;
      });
   }

   private static boolean picked(String crop) {
      Crop c = Crop.byName(crop);
      return c != null && Opts.b(ID, "pick" + c.name(), false);
   }

   private static boolean wanted(String list) {
      for (String c : list.split(", ")) if (picked(c)) return true;
      return false;
   }

   /** The farming fortune that harvests this many crops in one contest. */
   static double fortune(Crop c, double amount, double blocks) {
      return amount / (blocks * 60.0 * 20.0) / c.base * 100.0 - 100.0;
   }

   static void medals(List<Component> lines) {
      Crop crop = null;
      double speed = 19.9;
      for (int i = 0; i < lines.size(); i++) {
         String l = Skyblock.strip(lines.get(i).getString()).trim();
         if (crop == null) {
            Matcher m = CROP.matcher(l);
            if (!m.find()) continue;
            crop = Crop.byName(m.group(1));
            if (crop != null && crop == Garden.crop && Garden.blocksPerSecond() >= 15.0) speed = Garden.blocksPerSecond();
            continue;
         }
         Matcher m = MEDAL.matcher(l);
         if (!m.find()) continue;
         double ff = Math.max(0.0, fortune(crop, Garden.number(m.group(2)), speed));
         Double mine = Garden.data().fortunes.get(crop);
         lines.set(i, lines.get(i).copy().append(Component.literal((mine != null && mine >= ff ? " §a(" : " §7(") + Garden.count(ff) + " FF)")));
      }
   }

   private static void load() {
      busy = true;
      CompletableFuture.supplyAsync(() -> {
         Map<Long, String> out = new TreeMap<>();
         try {
            HttpResponse<String> r = Http.CLIENT.send(HttpRequest.newBuilder(URI.create("https://api.eliteskyblock.com/contests/at/now"))
               .timeout(Duration.ofSeconds(20)).header("User-Agent", "Minecraft Mod").GET().build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() != 200) return out;
            JsonObject all = JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonObject("contests");
            for (Map.Entry<String, JsonElement> e : all.entrySet()) {
               StringBuilder b = new StringBuilder();
               for (JsonElement c : e.getValue().getAsJsonArray()) b.append(b.isEmpty() ? "" : ", ").append(c.getAsString());
               out.put(Long.parseLong(e.getKey()) * 1000L, b.toString());
            }
         } catch (Exception ignored) {
         }
         return out;
      }).thenAccept(m -> {
         if (!m.isEmpty()) crops = m;
         // A new SkyBlock year has no list until enough players sent theirs.
         nextLoad = System.currentTimeMillis() + 10L * 60_000L;
         busy = false;
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.header("Warning")
            .toggle("warn", "Warn before a contest", true)
            .slider("before", "Minutes before", 1, 15, 1, 3, v -> Math.round(v) + " min")
            .toggle("garden", "Only in the Garden", false)
            .toggle("mine", "Only with a crop you picked below", false)
            .header("Medals")
            .toggle("medals", "Fortune needed per medal in Your Contests", true)
            .header("HUD")
            .toggle("hudGarden", "Only in the Garden", true);
         PanelHud.options(s, ID, ACCENT);
         s.header("Your crops");
         for (Crop c : Crop.ALL) s.toggle("pick" + c.name(), c.label, false);
      });
   }
}
