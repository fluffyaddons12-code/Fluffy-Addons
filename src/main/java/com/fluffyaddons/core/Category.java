package com.fluffyaddons.core;

/** Menu categories, in sidebar order: All first, then alphabetical. Each has an accent colour used for its sidebar icon and card markers. */
public enum Category {
   ALL("All", 0xFFE6E6EE, "☰"),
   ALERTS("Alerts", 0xFFFF7A6B, "🔔"),
   CHAT("Chat", 0xFF77DD77, "✉"),
   COMBAT("Combat", 0xFFFFAA00, "⚔"),
   COSMETICS("Cosmetics", 0xFFFFAAD4, "❀"),
   DUNGEONS("Dungeons", 0xFFFF5555, "☠"),
   EVENTS("Events", 0xFFFF9D3C, "★"),
   FARMING("Farming", 0xFFFFFF55, "✿"),
   FISHING("Fishing", 0xFF55AAFF, "⚓"),
   FORAGING("Foraging", 0xFF55FF55, "♣"),
   FUN("Fun", 0xFF7CFF5A, "☺"),
   GAMBLING("Gambling", 0xFFFFC94D, "♦"),
   HELPERS("Helpers", 0xFF6FA8FF, "✚"),
   INVENTORY("Inventory", 0xFFC79A6B, "⧈"),
   LORE("Lore", 0xFF7FD4FF, "✎"),
   MINING("Mining", 0xFF55FFFF, "⛏"),
   MISC("Misc", 0xFFAAAAAA, "⚙"),
   RIFT("Rift", 0xFFD66BD6, "☯"),
   SLAYERS("Slayers", 0xFFAA55FF, "☣"),
   TRADING("Trading", 0xFF4FD98A, "⇄"),
   VISUAL("Visual", 0xFFFF77FF, "✦");

   public final String displayName;
   public final int color;
   public final String icon;

   Category(String displayName, int color, String icon) {
      this.displayName = displayName;
      this.color = color;
      this.icon = icon;
   }
}
