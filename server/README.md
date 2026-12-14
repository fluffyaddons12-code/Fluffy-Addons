# Fluffy Addons server

One Cloudflare Worker with a D1 database. It runs on Cloudflare, so it stays up when your computer is off.

| Page | What it is |
| --- | --- |
| `/` | Public page: type a Minecraft name, see its license key and name key, or get the Discord link |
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

## Mod API

- `POST /v1/license/check` `{key, uuid}` returns `{valid, reason?, expires?, keysOff, nameKeysRequired}`
- `GET /v1/config`
- `GET /v1/names`, `POST /v1/name` `{key, nameKey, uuid, name, rank}` (the username always comes from Mojang)
- `GET /v1/capes` / `POST /v1/cape`, `GET /v1/scales` / `POST /v1/scale`, `GET|POST /v1/galaxy`, `GET|POST /v1/flags`
