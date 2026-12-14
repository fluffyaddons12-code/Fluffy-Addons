// Copies the Fluffy part of the mod's changelog into the server (src/changelog.js) so the website's Changelog tab shows it.
// Run from the server folder before deploying a new mod version: node tools/changelog.mjs
import fs from "fs";
const src = new URL("../../src/main/resources/assets/fluffyaddons/changelog.txt", import.meta.url);
const out = new URL("../src/changelog.js", import.meta.url);
const versions = [];
let cur = null;
for (const line of fs.readFileSync(src, "utf8").split(/\r?\n/)) {
  if (line.startsWith("## ")) {
    const v = line.slice(3).trim();
    if (/vibe/i.test(v)) break; // older entries are Vibe Addons history
    cur = { version: v, changes: [] };
    versions.push(cur);
  } else if (cur && line.startsWith("- ")) {
    cur.changes.push(line.slice(2).trim());
  }
}
fs.writeFileSync(out, "// Made by tools/changelog.mjs from the mod's changelog.txt. Newest first.\nexport const CHANGELOG = " + JSON.stringify(versions, null, 1) + ";\n");
console.log("changelog.js: " + versions.map((v) => v.version).join(", "));
