package com.fluffyaddons.core;

/** Menu categories, in sidebar order. Each has an accent colour used for its sidebar icon and card markers. */
public enum Category {
   ALL("All", 0xFFE6E6EE, "☰"),
   FISHING("Fishing", 0xFF55AAFF, "⚓"),
   DUNGEONS("Dungeons", 0xFFFF5555, "☠"),
   MINING("Mining", 0xFF55FFFF, "⛏"),
   FORAGING("Foraging", 0xFF55FF55, "♣"),
   FARMING("Farming", 0xFFFFFF55, "✿"),
   COMBAT("Combat", 0xFFFFAA00, "⚔"),
   SLAYERS("Slayers", 0xFFAA55FF, "☣"),
   RIFT("Rift", 0xFFD66BD6, "☯"),
   EVENTS("Events", 0xFFFF9D3C, "★"),
   INVENTORY("Inventory", 0xFFC79A6B, "⧈"),
   TRADING("Trading", 0xFF4FD98A, "⇄"),
   HELPERS("Helpers", 0xFF6FA8FF, "✚"),
   ALERTS("Alerts", 0xFFFF7A6B, "🔔"),
   GAMBLING("Gambling", 0xFFFFC94D, "♦"),
   FUN("Fun", 0xFF7CFF5A, "☺"),
   LORE("Lore", 0xFF7FD4FF, "✎"),
   CHAT("Chat", 0xFF77DD77, "✉"),
   VISUAL("Visual", 0xFFFF77FF, "✦"),
   COSMETICS("Cosmetics", 0xFFFFAAD4, "❀"),
   MISC("Misc", 0xFFAAAAAA, "⚙");

   public final String displayName;
   public final int color;
   public final String icon;

   Category(String displayName, int color, String icon) {
      this.displayName = displayName;
      this.color = color;
      this.icon = icon;
   }
}
