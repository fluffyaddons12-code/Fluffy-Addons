// Fluffy Addons server: license keys, name keys and shared cosmetics, on Cloudflare Workers + D1.
//
//   /                 consumer page: look up a Minecraft name, see its keys, or get the Discord link
//   /admin            developer dashboard (password = the ADMIN_PASSWORD secret)
//   /v1/...           API used by the mod
//
// Bindings: DB (D1 database). Secret: ADMIN_PASSWORD. Optional var: DISCORD_URL (the dashboard setting wins).
// Tables are created on first request, so a fresh D1 database needs no setup.

import { CONSUMER_HTML, APP_HTML } from "./consumer.js";
import { CHANGELOG } from "./changelog.js";
import { ADMIN_HTML } from "./admin.js";

const DAY = 86400;
const SESSION_S = 7 * DAY;
const KINDS = ["cape", "scale", "galaxy", "flags", "name"];

let schemaReady = false;

async function ensureSchema(db) {
  if (schemaReady) return;
  await db.batch([
    db.prepare(`CREATE TABLE IF NOT EXISTS keys (
      key TEXT PRIMARY KEY, type TEXT NOT NULL, duration INTEGER, created INTEGER NOT NULL,
      activated INTEGER, expires INTEGER, uuid TEXT, mc_name TEXT, note TEXT DEFAULT '')`),
    db.prepare(`CREATE INDEX IF NOT EXISTS keys_uuid ON keys(uuid)`),
    db.prepare(`CREATE TABLE IF NOT EXISTS settings (k TEXT PRIMARY KEY, v TEXT)`),
    db.prepare(`CREATE TABLE IF NOT EXISTS cosmetics (uuid TEXT NOT NULL, kind TEXT NOT NULL, value TEXT NOT NULL,
      updated INTEGER NOT NULL, PRIMARY KEY (uuid, kind))`),
    db.prepare(`CREATE TABLE IF NOT EXISTS players (uuid TEXT PRIMARY KEY, name TEXT NOT NULL, checked INTEGER NOT NULL)`),
    db.prepare(`CREATE TABLE IF NOT EXISTS logins (ip TEXT NOT NULL, ts INTEGER NOT NULL)`),
    db.prepare(`CREATE TABLE IF NOT EXISTS snapshots (kind TEXT PRIMARY KEY, body TEXT NOT NULL, built INTEGER NOT NULL)`),
  ]);
  schemaReady = true;
}

const now = () => Math.floor(Date.now() / 1000);

function json(data, status = 200, extra = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "access-control-allow-origin": "*", ...extra },
  });
}

function html(body) {
  return new Response(body, {
    headers: {
      "content-type": "text/html; charset=utf-8",
      "x-frame-options": "DENY",
      "referrer-policy": "no-referrer",
      "content-security-policy": "default-src 'self'; style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline'; img-src 'self' https: data:; connect-src 'self'; frame-ancestors 'none'",
    },
  });
}

/* ---------------- settings ---------------- */

const DEFAULTS = { licenseRequired: "1", nameKeysRequired: "1", discordUrl: "" };

let settingsMem = null;

async function getSettings(env) {
  if (settingsMem && Date.now() - settingsMem.at < 30000) return settingsMem.value;
  const rows = (await env.DB.prepare("SELECT k, v FROM settings").all()).results;
  const s = { ...DEFAULTS };
  for (const r of rows) s[r.k] = r.v;
  const value = {
    licenseRequired: s.licenseRequired !== "0",
    nameKeysRequired: s.nameKeysRequired !== "0",
    discordUrl: s.discordUrl || env.DISCORD_URL || "",
  };
  settingsMem = { at: Date.now(), value };
  return value;
}

async function putSetting(env, k, v) {
  await env.DB.prepare("INSERT INTO settings (k, v) VALUES (?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v").bind(k, String(v)).run();
  settingsMem = null;
  await dropSnapshot(env, "name");
}

/* ---------------- helpers ---------------- */

const UUID_RE = /^[0-9a-f]{8}-?[0-9a-f]{4}-?[0-9a-f]{4}-?[0-9a-f]{4}-?[0-9a-f]{12}$/i;

function normUuid(u) {
  if (typeof u !== "string" || !UUID_RE.test(u)) return null;
  const h = u.replace(/-/g, "").toLowerCase();
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`;
}

function normKey(k) {
  return typeof k === "string" ? k.trim().toUpperCase().replace(/[^A-Z0-9-]/g, "") : "";
}

function keyStatus(row, t = now()) {
  if (!row.uuid && !row.activated) return "unused";
  if (row.expires && row.expires <= t) return "expired";
  return "active";
}

const UA = { "user-agent": "FluffyAddons-Server/1.0" };

/**
 * Looks a player up by name or UUID. Mojang's main API refuses requests from Cloudflare, so this tries the newer
 * Mojang address first, then the classic one, then PlayerDB. Returns {uuid, name}, {missing: true} when Mojang says
 * there's no such player, or null when nobody answered.
 */
async function mojangLookup(query) {
  const isUuid = UUID_RE.test(query);
  const q = isUuid ? query.replace(/-/g, "") : query;
  const sources = isUuid
    ? [[`https://api.minecraftservices.com/minecraft/profile/lookup/${q}`, true], [`https://sessionserver.mojang.com/session/minecraft/profile/${q}`, true], [`https://playerdb.co/api/player/minecraft/${q}`, false]]
    : [[`https://api.minecraftservices.com/minecraft/profile/lookup/name/${q}`, true], [`https://api.mojang.com/users/profiles/minecraft/${q}`, true], [`https://playerdb.co/api/player/minecraft/${q}`, false]];
  for (const [url, official] of sources) {
    try {
      const r = await fetch(url, { headers: UA });
      if (r.status === 200) {
        const j = await r.json();
        const p = j && j.data && j.data.player ? { id: j.data.player.id, name: j.data.player.username } : j;
        const uuid = normUuid(p && p.id);
        if (uuid && p.name) return { uuid, name: p.name };
      } else if (official && (r.status === 204 || r.status === 404)) {
        return { missing: true };
      }
    } catch (e) {}
  }
  return null;
}

async function rememberPlayer(env, uuid, name) {
  await env.DB.prepare("INSERT INTO players (uuid, name, checked) VALUES (?, ?, ?) ON CONFLICT(uuid) DO UPDATE SET name = excluded.name, checked = excluded.checked")
    .bind(uuid, name, now()).run();
}

/** Minecraft name for a UUID (cached 10 minutes). */
async function nameForUuid(env, uuid) {
  const row = await env.DB.prepare("SELECT name, checked FROM players WHERE uuid = ?").bind(uuid).first();
  if (row && now() - row.checked < 600) return row.name;
  const p = await mojangLookup(uuid);
  if (p && p.uuid) {
    await rememberPlayer(env, p.uuid, p.name);
    return p.name;
  }
  return row ? row.name : null;
}

/** UUID + correct capitalisation for a Minecraft name, or null if there's no such player. */
async function uuidForName(env, name) {
  if (typeof name !== "string" || !/^[A-Za-z0-9_]{1,16}$/.test(name)) return null;
  const p = await mojangLookup(name);
  if (p && p.uuid) {
    await rememberPlayer(env, p.uuid, p.name);
    return p;
  }
  if (p && p.missing) return null;
  // Nobody answered: fall back to what we've seen before.
  const row = await env.DB.prepare("SELECT uuid, name FROM players WHERE name = ? COLLATE NOCASE").bind(name).first();
  return row ? { uuid: row.uuid, name: row.name } : null;
}

/** Active key of a type bound to a UUID, or null. */
async function activeKeyFor(env, uuid, type) {
  return env.DB.prepare("SELECT * FROM keys WHERE uuid = ? AND type = ? AND (expires IS NULL OR expires > ?) ORDER BY created LIMIT 1")
    .bind(uuid, type, now()).first();
}

/** Binds an unused key (or re-checks a bound one) for this UUID. Returns {ok, reason, row}. */
async function claimKey(env, key, uuid, type) {
  const row = await env.DB.prepare("SELECT * FROM keys WHERE key = ?").bind(key).first();
  if (!row || row.type !== type) return { ok: false, reason: type === "license" ? "invalid_key" : "invalid_name_key" };
  const t = now();
  if (row.uuid && row.uuid !== uuid) return { ok: false, reason: "key_used_by_another_account" };
  if (row.expires && row.expires <= t) return { ok: false, reason: "key_expired" };
  if (!row.uuid) {
    const activated = row.activated || t;
    const expires = row.expires || (row.duration ? activated + row.duration : null);
    const mcName = await nameForUuid(env, uuid);
    await env.DB.prepare("UPDATE keys SET uuid = ?, mc_name = ?, activated = ?, expires = ? WHERE key = ? AND uuid IS NULL")
      .bind(uuid, mcName, activated, expires, key).run();
    Object.assign(row, { uuid, mc_name: mcName, activated, expires });
    if (type === "name") await dropSnapshot(env, "name");
  }
  return { ok: true, row };
}

/** Whether a mod request may change this UUID's cosmetics. */
async function mayEdit(env, settings, body) {
  const uuid = normUuid(body && body.uuid);
  if (!uuid) return { ok: false, reason: "bad_uuid" };
  if (!settings.licenseRequired) return { ok: true, uuid };
  const key = normKey(body.key);
  if (!key) return { ok: false, reason: "no_license_key" };
  const c = await claimKey(env, key, uuid, "license");
  return c.ok ? { ok: true, uuid } : c;
}

async function readBody(req) {
  try {
    const text = await req.text();
    if (text.length > 16384) return null;
    return JSON.parse(text);
  } catch (e) {
    return null;
  }
}

const clampNum = (v, lo, hi, d) => (typeof v === "number" && isFinite(v) ? Math.min(hi, Math.max(lo, v)) : d);

/** Name/prefix text: & codes allowed, no control characters, capped. */
function cleanText(s, max) {
  if (typeof s !== "string") return "";
  return s.replace(/[\u0000-\u001f\u007f]/g, "").slice(0, max).trim();
}

async function setCosmetic(env, uuid, kind, value) {
  if (value === null) {
    await env.DB.prepare("DELETE FROM cosmetics WHERE uuid = ? AND kind = ?").bind(uuid, kind).run();
  } else {
    await env.DB.prepare("INSERT INTO cosmetics (uuid, kind, value, updated) VALUES (?, ?, ?, ?) ON CONFLICT(uuid, kind) DO UPDATE SET value = excluded.value, updated = excluded.updated")
      .bind(uuid, kind, JSON.stringify(value), now()).run();
  }
  await dropSnapshot(env, kind);
}

async function allCosmetics(env, kind) {
  const rows = (await env.DB.prepare("SELECT uuid, value FROM cosmetics WHERE kind = ?").bind(kind).all()).results;
  const out = {};
  for (const r of rows) {
    try {
      out[r.uuid] = JSON.parse(r.value);
    } catch (e) {}
  }
  return out;
}

/* ---------------- mod API ---------------- */

async function api(req, env, path) {
  const method = req.method;
  if (method === "OPTIONS") {
    return new Response(null, { headers: { "access-control-allow-origin": "*", "access-control-allow-methods": "GET, POST", "access-control-allow-headers": "content-type" } });
  }
  const settings = await getSettings(env);

  if (path === "/v1/changelog" && method === "GET") {
    return json({ versions: CHANGELOG });
  }

  if (path === "/v1/config" && method === "GET") {
    return json({ licenseRequired: settings.licenseRequired, nameKeysRequired: settings.nameKeysRequired, discord: settings.discordUrl });
  }

  if (path === "/v1/license/check" && method === "POST") {
    const b = await readBody(req);
    const uuid = normUuid(b && b.uuid);
    if (!uuid) return json({ valid: false, reason: "bad_uuid" });
    const extra = { keysOff: !settings.licenseRequired, nameKeysRequired: settings.nameKeysRequired };
    if (!settings.licenseRequired) return json({ valid: true, ...extra });
    const key = normKey(b.key);
    if (!key) return json({ valid: false, reason: "no_key", ...extra });
    const c = await claimKey(env, key, uuid, "license");
    return json(c.ok ? { valid: true, expires: c.row.expires || null, ...extra } : { valid: false, reason: c.reason, ...extra });
  }

  if (path === "/v1/lookup" && method === "GET") {
    const name = new URL(req.url).searchParams.get("name") || "";
    const p = await uuidForName(env, name.trim());
    const base = { licenseRequired: settings.licenseRequired, nameKeysRequired: settings.nameKeysRequired, discord: settings.discordUrl };
    if (!p) return json({ found: false, ...base });
    const t = now();
    const rows = (await env.DB.prepare("SELECT key, type, duration, activated, expires, uuid FROM keys WHERE uuid = ? ORDER BY created").bind(p.uuid).all()).results;
    const view = (type) => {
      const list = rows.filter((r) => r.type === type);
      const best = list.find((r) => keyStatus(r, t) === "active") || list[list.length - 1];
      if (!best) return null;
      return { status: keyStatus(best, t), expires: best.expires || null, masked: best.key.slice(0, 5) + "••••-••••-" + best.key.slice(-4) };
    };
    const license = view("license"), nameKey = view("name");
    const active = (k) => !!k && k.status === "active";
    const c = await env.DB.prepare("SELECT value FROM cosmetics WHERE uuid = ? AND kind = 'name'").bind(p.uuid).first();
    let custom = null;
    try { custom = c ? JSON.parse(c.value) : null; } catch (e) {}
    return json({
      found: true, name: p.name, uuid: p.uuid, license, nameKey, ...base,
      hasAccess: !settings.licenseRequired || active(license) || active(nameKey),
      canCustomize: active(nameKey) || (!settings.nameKeysRequired && active(license)),
      custom: custom ? { name: custom.name || "", rank: custom.rank || "" } : null,
    });
  }

  // ----- website: activate a key for an account, and edit your name with your key -----
  if (path === "/v1/web/activate" && method === "POST") {
    const b = (await readBody(req)) || {};
    const p = await uuidForName(env, String(b.name || "").trim());
    if (!p) return json({ error: "no_account" }, 404);
    const key = normKey(b.key);
    const row = key ? await env.DB.prepare("SELECT type FROM keys WHERE key = ?").bind(key).first() : null;
    if (!row) return json({ error: "invalid_key" }, 403);
    const c = await claimKey(env, key, p.uuid, row.type);
    return c.ok ? json({ ok: true, type: row.type }) : json({ error: c.reason }, 403);
  }
  if (path === "/v1/web/name" && method === "POST") {
    const b = (await readBody(req)) || {};
    const uuid = normUuid(b.uuid);
    if (!uuid) return json({ error: "bad_uuid" }, 400);
    const key = normKey(b.key);
    const row = key ? await env.DB.prepare("SELECT type FROM keys WHERE key = ?").bind(key).first() : null;
    if (!row) return json({ error: "invalid_key" }, 403);
    if (row.type === "license" && settings.nameKeysRequired) return json({ error: "needs_name_key" }, 403);
    const c = await claimKey(env, key, uuid, row.type);
    if (!c.ok) return json({ error: c.reason }, 403);
    // Per-letter colours (Rainbow, Alternating) make long strings.
    const name = cleanText(b.name, 600);
    const rank = cleanText(b.rank, 600);
    if (!name && !rank) {
      await setCosmetic(env, uuid, "name", null);
      return json({ ok: true, cleared: true });
    }
    const username = await nameForUuid(env, uuid);
    if (!username) return json({ error: "mojang_unreachable" }, 503);
    await setCosmetic(env, uuid, "name", { username, name, rank });
    return json({ ok: true });
  }

  // ----- shared cosmetics: everyone reads, owners write -----
  if (method === "GET") {
    const DAYS = 30 * DAY;
    if (path === "/v1/capes") return cached(env, "cape", DAYS, async () => ({ capes: await allCosmetics(env, "cape") }));
    if (path === "/v1/scales") return cached(env, "scale", DAYS, async () => ({ scales: await allCosmetics(env, "scale") }));
    if (path === "/v1/flags") return cached(env, "flags", DAYS, async () => ({ flags: await allCosmetics(env, "flags") }));
    if (path === "/v1/galaxy") {
      return cached(env, "galaxy", DAYS, async () => {
        const all = await allCosmetics(env, "galaxy");
        const galaxy = {}, settingsOut = {};
        for (const [u, v] of Object.entries(all)) {
          galaxy[u] = v.mode;
          if (Array.isArray(v.settings)) settingsOut[u] = v.settings;
        }
        return { galaxy, settings: settingsOut };
      });
    }
    if (path === "/v1/names") {
      // Rebuilt at least every 5 minutes so names drop off soon after their name key expires.
      return cached(env, "name", 300, async () => {
        const all = await allCosmetics(env, "name");
        let allowed = null;
        if (settings.nameKeysRequired) {
          const rows = (await env.DB.prepare("SELECT DISTINCT uuid FROM keys WHERE type = 'name' AND uuid IS NOT NULL AND (expires IS NULL OR expires > ?)").bind(now()).all()).results;
          allowed = new Set(rows.map((r) => r.uuid));
        }
        const players = {};
        for (const [u, v] of Object.entries(all)) {
          if (allowed && !allowed.has(u)) continue;
          players[u] = { username: v.username, name: v.name || "", rank: v.rank || "" };
        }
        return { players, nameKeysRequired: settings.nameKeysRequired };
      });
    }
  }

  if (method === "POST") {
    const b = await readBody(req);
    if (!b) return json({ error: "bad_request" }, 400);
    const auth = await mayEdit(env, settings, b);
    if (!auth.ok) return json({ error: auth.reason }, 403);
    const uuid = auth.uuid;

    if (path === "/v1/cape") {
      const url = typeof b.url === "string" ? b.url.trim() : "";
      if (url && (!/^https:\/\/\S+$/i.test(url) || url.length > 600)) return json({ error: "bad_link" }, 400);
      await setCosmetic(env, uuid, "cape", url || null);
      return json({ ok: true });
    }
    if (path === "/v1/scale") {
      const v = [clampNum(b.x, 0.1, 5, 1), clampNum(b.y, 0.1, 5, 1), clampNum(b.z, 0.1, 5, 1), clampNum(b.spin, -3600, 3600, 0)];
      const normal = v[0] === 1 && v[1] === 1 && v[2] === 1 && v[3] === 0;
      await setCosmetic(env, uuid, "scale", normal ? null : v);
      return json({ ok: true });
    }
    if (path === "/v1/flags") {
      const f = Number.isInteger(b.flags) ? b.flags & 0x7fffffff : 0;
      await setCosmetic(env, uuid, "flags", f === 0 ? null : f);
      return json({ ok: true });
    }
    if (path === "/v1/galaxy") {
      const mode = Number.isInteger(b.mode) ? b.mode & 3 : 0;
      const s = Array.isArray(b.settings) ? b.settings.slice(0, 32).map((x) => (typeof x === "number" && isFinite(x) ? x : 0)) : [];
      await setCosmetic(env, uuid, "galaxy", mode === 0 ? null : { mode, settings: s });
      return json({ ok: true });
    }
    if (path === "/v1/name") {
      const name = cleanText(b.name, 600);
      const rank = cleanText(b.rank, 600);
      // Mod 1.0.02 sends an empty name on first join, which would wipe a name made on the website: only clear when asked.
      if (!name && !rank && b.clear !== true) return json({ ok: true, ignored: true });
      if (settings.nameKeysRequired) {
        // A name key already on this account only counts when a license key proved who is asking.
        let ok = settings.licenseRequired && !!(await activeKeyFor(env, uuid, "name"));
        if (!ok) {
          const nk = normKey(b.nameKey);
          if (!nk) return json({ error: "needs_name_key" }, 403);
          const c = await claimKey(env, nk, uuid, "name");
          if (!c.ok) return json({ error: c.reason }, 403);
        }
      }
      if (!name && !rank) {
        await setCosmetic(env, uuid, "name", null);
        return json({ ok: true, cleared: true });
      }
      // The shown username always comes from Mojang, so nobody can take over someone else's name.
      const username = await nameForUuid(env, uuid);
      if (!username) return json({ error: "mojang_unreachable" }, 503);
      await setCosmetic(env, uuid, "name", { username, name, rank });
      return json({ ok: true });
    }
  }
  return json({ error: "not_found" }, 404);
}

/*
 * The public lists are polled by every player every minute or so. Reading every row each time would burn through
 * D1's free read limit, so each list is kept as one prebuilt JSON row (rebuilt after a change) plus 15 s in memory.
 */
const snapMem = new Map();

async function dropSnapshot(env, kind) {
  snapMem.delete(kind);
  await env.DB.prepare("DELETE FROM snapshots WHERE kind = ?").bind(kind).run();
}

async function cached(env, kind, maxAge, make) {
  const t = Date.now();
  const mem = snapMem.get(kind);
  if (mem && t - mem.at < 15000) return snapResponse(mem.body);
  const row = await env.DB.prepare("SELECT body, built FROM snapshots WHERE kind = ?").bind(kind).first();
  let body;
  if (row && now() - row.built < maxAge) {
    body = row.body;
  } else {
    body = JSON.stringify(await make());
    await env.DB.prepare("INSERT INTO snapshots (kind, body, built) VALUES (?, ?, ?) ON CONFLICT(kind) DO UPDATE SET body = excluded.body, built = excluded.built")
      .bind(kind, body, now()).run();
  }
  snapMem.set(kind, { at: t, body });
  return snapResponse(body);
}

function snapResponse(body) {
  return new Response(body, { headers: { "content-type": "application/json; charset=utf-8", "access-control-allow-origin": "*", "cache-control": "public, max-age=15" } });
}

/* ---------------- admin ---------------- */

const enc = new TextEncoder();

async function hmac(secret, msg) {
  const k = await crypto.subtle.importKey("raw", enc.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const sig = await crypto.subtle.sign("HMAC", k, enc.encode(msg));
  return [...new Uint8Array(sig)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function sameString(a, b) {
  if (a.length !== b.length) return false;
  let d = 0;
  for (let i = 0; i < a.length; i++) d |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return d === 0;
}

function sessionSecret(env) {
  return "fluffy-session:" + env.ADMIN_PASSWORD + ":" + (env.SESSION_SECRET || "");
}

async function isAdmin(req, env) {
  if (!env.ADMIN_PASSWORD) return false;
  const m = (req.headers.get("cookie") || "").match(/(?:^|;\s*)fluffy_admin=([0-9]+)\.([0-9a-f]{64})/);
  if (!m || Number(m[1]) < now()) return false;
  return sameString(await hmac(sessionSecret(env), m[1]), m[2]);
}

async function isBot(req, env) {
  if (!env.BOT_TOKEN || env.BOT_TOKEN.length < 24) return false;
  const m = (req.headers.get("authorization") || "").match(/^Bearer (.+)$/);
  return !!m && sameString(await hmac("bot", m[1]), await hmac("bot", env.BOT_TOKEN));
}

function randomKey(prefix) {
  const abc = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  const bytes = crypto.getRandomValues(new Uint8Array(12));
  let s = "";
  for (let i = 0; i < 12; i++) {
    if (i && i % 4 === 0) s += "-";
    s += abc[bytes[i] % abc.length];
  }
  return `${prefix}-${s}`;
}

async function adminApi(req, env, path) {
  const ip = req.headers.get("cf-connecting-ip") || "?";
  if (path === "/admin/api/login" && req.method === "POST") {
    if (!env.ADMIN_PASSWORD) return json({ error: "ADMIN_PASSWORD secret is not set on the Worker" }, 500);
    const t = now();
    await env.DB.prepare("DELETE FROM logins WHERE ts < ?").bind(t - 900).run();
    const fails = (await env.DB.prepare("SELECT COUNT(*) AS n FROM logins WHERE ip = ?").bind(ip).first()).n;
    if (fails >= 8) return json({ error: "Too many tries. Wait 15 minutes." }, 429);
    const b = await readBody(req);
    const pw = b && typeof b.password === "string" ? b.password : "";
    const ok = sameString(await hmac("pw", pw), await hmac("pw", env.ADMIN_PASSWORD));
    if (!ok) {
      await env.DB.prepare("INSERT INTO logins (ip, ts) VALUES (?, ?)").bind(ip, t).run();
      return json({ error: "Wrong password" }, 401);
    }
    const exp = String(t + SESSION_S);
    const cookie = `fluffy_admin=${exp}.${await hmac(sessionSecret(env), exp)}; Path=/; HttpOnly; Secure; SameSite=Strict; Max-Age=${SESSION_S}`;
    return json({ ok: true }, 200, { "set-cookie": cookie });
  }
  if (path === "/admin/api/logout" && req.method === "POST") {
    return json({ ok: true }, 200, { "set-cookie": "fluffy_admin=; Path=/; HttpOnly; Secure; SameSite=Strict; Max-Age=0" });
  }
  // Everything else needs a session (plus a custom header so other sites can't post on the admin's behalf),
  // or the BOT_TOKEN secret as "Authorization: Bearer <token>" (for the Discord bot).
  const bot = await isBot(req, env);
  if (!bot && !(await isAdmin(req, env))) return json({ error: "login" }, 401);
  if (!bot && req.method !== "GET" && req.headers.get("x-fluffy") !== "1") return json({ error: "bad_request" }, 400);

  const t = now();
  if (path === "/admin/api/state" && req.method === "GET") {
    const s = await getSettings(env);
    const counts = (await env.DB.prepare("SELECT type, COUNT(*) AS n FROM keys GROUP BY type").all()).results;
    return json({ settings: s, counts });
  }
  if (path === "/admin/api/settings" && req.method === "POST") {
    const b = (await readBody(req)) || {};
    if (typeof b.licenseRequired === "boolean") await putSetting(env, "licenseRequired", b.licenseRequired ? "1" : "0");
    if (typeof b.nameKeysRequired === "boolean") await putSetting(env, "nameKeysRequired", b.nameKeysRequired ? "1" : "0");
    if (typeof b.discordUrl === "string") {
      const u = b.discordUrl.trim();
      if (u && !/^https:\/\/\S+$/i.test(u)) return json({ error: "The Discord link must start with https://" }, 400);
      await putSetting(env, "discordUrl", u);
    }
    return json({ settings: await getSettings(env) });
  }
  if (path === "/admin/api/keys" && req.method === "GET") {
    const q = new URL(req.url).searchParams;
    const type = q.get("type") === "name" ? "name" : "license";
    const search = (q.get("q") || "").trim();
    let rows;
    if (search) {
      const like = `%${search.replace(/[%_]/g, "")}%`;
      rows = (await env.DB.prepare("SELECT * FROM keys WHERE type = ? AND (key LIKE ? OR uuid LIKE ? OR mc_name LIKE ? OR note LIKE ?) ORDER BY created DESC LIMIT 500")
        .bind(type, like, like, like, like).all()).results;
    } else {
      rows = (await env.DB.prepare("SELECT * FROM keys WHERE type = ? ORDER BY created DESC LIMIT 500").bind(type).all()).results;
    }
    return json({ keys: rows.map((r) => ({ ...r, status: keyStatus(r, t) })) });
  }
  if (path === "/admin/api/generate" && req.method === "POST") {
    const b = (await readBody(req)) || {};
    // type: "license", "name" or "both" (one of each per count).
    const types = b.type === "both" ? ["license", "name"] : [b.type === "name" ? "name" : "license"];
    const count = Math.max(1, Math.min(100, parseInt(b.count, 10) || 1));
    const duration = b.duration == null || b.duration === 0 ? null : Math.max(60, Math.min(3650 * DAY, parseInt(b.duration, 10) || 0)) || null;
    const note = cleanText(b.note || "", 100);
    const made = [];
    const stmts = [];
    for (let i = 0; i < count; i++) {
      for (const type of types) {
        const k = randomKey(type === "name" ? "NAME" : "FLUF");
        made.push({ key: k, type });
        stmts.push(env.DB.prepare("INSERT INTO keys (key, type, duration, created, note) VALUES (?, ?, ?, ?, ?)").bind(k, type, duration, t, note));
      }
    }
    await env.DB.batch(stmts);
    return json({ keys: made, duration });
  }
  if (path === "/admin/api/key" && req.method === "POST") {
    const b = (await readBody(req)) || {};
    const key = normKey(b.key);
    if (!key) return json({ error: "no key" }, 400);
    if (b.action === "delete") {
      await env.DB.prepare("DELETE FROM keys WHERE key = ?").bind(key).run();
    } else if (b.action === "unbind") {
      await env.DB.prepare("UPDATE keys SET uuid = NULL, mc_name = NULL WHERE key = ?").bind(key).run();
    } else {
      return json({ error: "bad action" }, 400);
    }
    await dropSnapshot(env, "name");
    return json({ ok: true });
  }
  if (path === "/admin/api/names" && req.method === "GET") {
    const rows = (await env.DB.prepare("SELECT uuid, value, updated FROM cosmetics WHERE kind = 'name' ORDER BY updated DESC LIMIT 1000").all()).results;
    return json({ names: rows.map((r) => ({ uuid: r.uuid, updated: r.updated, ...JSON.parse(r.value) })) });
  }
  if (path === "/admin/api/name/remove" && req.method === "POST") {
    const b = (await readBody(req)) || {};
    const uuid = normUuid(b.uuid);
    if (!uuid) return json({ error: "bad uuid" }, 400);
    await setCosmetic(env, uuid, "name", null);
    return json({ ok: true });
  }
  return json({ error: "not_found" }, 404);
}

export default {
  async fetch(req, env) {
    if (!env.DB) return new Response("The Worker has no D1 binding named DB yet. Add it under Settings > Bindings.", { status: 500 });
    await ensureSchema(env.DB);
    const path = new URL(req.url).pathname.replace(/\/+$/, "") || "/";
    try {
      if (path.startsWith("/v1/")) return await api(req, env, path);
      if (path.startsWith("/admin/api/")) return await adminApi(req, env, path);
      if (path === "/admin") return html(ADMIN_HTML);
      if (path === "/" || path === "/index.html") return html(CONSUMER_HTML);
      if (path === "/home" || path === "/name" || path === "/customize") return html(APP_HTML);
      return new Response("Not found", { status: 404 });
    } catch (e) {
      return json({ error: "server_error" }, 500);
    }
  },
};
