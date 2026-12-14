# Fluffy Addons server

One Cloudflare Worker with a D1 database. It runs on Cloudflare, so it stays up when your computer is off.

| Page | What it is |
| --- | --- |
| `/` | Public page: type a Minecraft name. No key: "Buy a Key" (Discord link) and a box to activate a key. A key: opens `/home` |
| `/home` | Square menu: Home, Name Customization (needs a name key, else "Buy a Name Key"), Changelog, My Keys, Discord |
| `/admin` | Developer dashboard (password protected): settings, key generator, searchable key lists, custom names |
| `/v1/...` | API the mod uses |

## Settings on the dashboard

- **License keys required**: off = anyone can use the mod without a key.
- **Custom names need a name key**: off = everyone can set a custom name and prefix.
- **Discord invite link**: shown on the public page to people without a key. Paste the invite here when the server exists (or set the `DISCORD_URL` variable).

Key lengths (1 day, 7 days, 30 days, forever, custom) start counting when the key is first used in game.

## Deploy (Cloudflare dashboard, no tools needed)

1. **Storage & Databases > D1 > Create database**, name it `fluffy-addons`.
2. **Workers & Pages > Create > Start with Hello World**, name it `fluffy-addons`, Deploy.
3. **Edit code**, replace everything with `dist/worker.js` (made by `npx wrangler deploy --dry-run --outdir dist`), Deploy.
4. Worker **Settings > Bindings > Add > D1 database**: variable name `DB`, database `fluffy-addons`.
5. Worker **Settings > Variables and Secrets > Add**: type **Secret**, name `ADMIN_PASSWORD`, value = your dashboard password.
6. Optional: secret `BOT_TOKEN` (a long random string) for the Discord bot.

Tables are created on the first request.

## Deploy (wrangler)

```
npm install
npx wrangler login
npx wrangler d1 create fluffy-addons     # paste the id into wrangler.toml
npx wrangler deploy
npx wrangler secret put ADMIN_PASSWORD
```

## Bot API

The Discord bot sends `Authorization: Bearer <BOT_TOKEN>` and can call the dashboard API:

- `POST /admin/api/generate` `{"type": "license" | "name" | "both", "count": 1, "duration": <seconds or null for forever>, "note": "..."}` returns `{"keys": [{"key", "type"}], "duration"}`
- `GET /admin/api/keys?type=license|name&q=<search>`
- `POST /admin/api/key` `{"key": "...", "action": "unbind" | "delete"}`
- `GET /v1/lookup?name=<minecraft name>` (public)

## Website API

- `GET /v1/lookup?name=` key status, `hasAccess`, `canCustomize`, current custom name
- `POST /v1/web/activate` `{name, key}` binds a key to that account
- `POST /v1/web/name` `{uuid, key, name, rank}` saves a custom name with the player's own name key (up to 600 characters each). The website's source (src/consumer.js) is newer on Akame's PC than in this repo: see the commit message
- `GET /v1/changelog` the Fluffy changelog. After a mod release run `node tools/changelog.mjs` and redeploy.

## Mod API

- `POST /v1/license/check` `{key, uuid}` returns `{valid, reason?, expires?, keysOff, nameKeysRequired}`
- `GET /v1/config`
- `GET /v1/names`, `POST /v1/name` `{key, nameKey, uuid, name, rank, clear}` (the username always comes from Mojang; name and prefix up to 600 characters; an empty name and prefix only removes the custom name when `clear` is true, because mod 1.0.02 sends an empty one on first join; with license keys off, a name change needs the name key itself)
- `GET /v1/capes` / `POST /v1/cape`, `GET /v1/scales` / `POST /v1/scale`, `GET|POST /v1/galaxy`, `GET|POST /v1/flags`
