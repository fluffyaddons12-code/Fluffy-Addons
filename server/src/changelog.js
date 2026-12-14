// Made by tools/changelog.mjs from the mod's changelog.txt. Newest first.
export const CHANGELOG = [
 {
  "version": "1.0.03",
  "changes": [
   "Custom Names: your name, prefix and name key are saved separately for each Minecraft account, so swapping accounts never asks for the key again or copies one account's name onto another (license keys already worked this way)",
   "Custom Names: a name or prefix made on the website shows up in the in-game settings, and joining the game no longer wipes it",
   "Custom Names: the settings show which account you're editing, and the name and prefix boxes take long colour-code strings from the website",
   "12 new fonts for the menu and HUDs: Cardo, Old Standard TT, Pinyon Script, Sue Ellen Francisco, Courgette, League Spartan, Tangerine, Cinzel, Marcellus, Italianno, Playfair Display and Courier Prime (all free Google Fonts)",
   "Menu Settings: separate Menu font and HUD font, and the Minecraft font is now the default",
   "Long dropdowns open upwards when they would run off the bottom of the screen"
  ]
 },
 {
  "version": "1.0.02",
  "changes": [
   "Fluffy Addons now has its own server for license keys, name keys, custom names and shared cosmetics (capes, scale, galaxy hand, Kippy hat, body shape), replacing Vibe's",
   "Custom Names: set your own custom name and a prefix that replaces your Hypixel rank, with colour, gradient, bold, italic, underline, strikethrough and obfuscated options, plus a live preview",
   "Custom Names: prefixes show in place of ranks in chat, tab and above heads, and can be added in front of players with no rank",
   "Custom Names: toggles for showing other players' names, their prefixes and your own",
   "New /fluffy namekey <key> for name keys",
   "When keys are turned off on the server, the mod unlocks without a key"
  ]
 },
 {
  "version": "1.0.01",
  "changes": [
   "Brings in Vibe Addons 1.33.13 and 1.33.14",
   "New module: Skyblock Kick (Misc). Countdown until you can rejoin SkyBlock after being kicked to a lobby, plus a Warp Cooldown timer, with bubble alerts",
   "Party Finder Helper is now a port of NoammAddons': missing class letters and level requirement on each party, members coloured by class level and a Missing list in tooltips, your class read from the Catacombs Gate. Still highlights parties that need your class, and dims ones you can't join",
   "Menu Settings: one opacity for every HUD and bubble at once (or keep setting them one by one)",
   "HUDs you place now stay pinned to the nearest screen edge or the centre, so window size, fullscreen and GUI scale changes no longer move them (re-place a HUD once in Edit GUI to pin it)",
   "Simon Says and Arrow Align: wrong click blocking is on by default, with a toggle for whether crouching lets wrong clicks through",
   "Melody: picks up a new target column straight away and ignores stale panes from finished rows",
   "Dungeon map: rooms whose chunk arrived before its blocks are scanned again, so they get their colour and secrets instead of staying gray",
   "Search bar in the menu responds to clicks anywhere on it",
   "Bubble text is centred",
   "Changelog: each version is a dropdown",
   "New Auto Claim Commission (Mining): claims finished commissions in the Royal Pigeon menu, and can use the pigeon automatically when a commission completes. Automates clicks, may be bannable."
  ]
 },
 {
  "version": "1.0.00",
  "changes": [
   "First Fluffy Addons release, based on Vibe Addons 1.33.12: /fluffy menu, Minecraft 26.3 only",
   "All web requests share one connection pool"
  ]
 }
];
