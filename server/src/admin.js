// Developer dashboard. Everything it shows comes from /admin/api/*, which needs the admin login.
export const ADMIN_HTML = `<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex">
<title>Fluffy Addons · Dashboard</title>
<style>
  :root { --bg:#120d1c; --card:#1d1630; --card2:#251c3b; --line:#342a4c; --text:#f3ecff; --muted:#a99cc4; --pink:#ff77e9; --violet:#a78bfa; --ok:#5ee3a1; --warn:#ffcf5c; --bad:#ff6b8a; }
  * { box-sizing:border-box; }
  body { margin:0; font:14px/1.45 system-ui, -apple-system, "Segoe UI", sans-serif; color:var(--text); background:var(--bg); }
  .wrap { max-width:1180px; margin:0 auto; padding:20px; }
  header { display:flex; align-items:center; justify-content:space-between; margin-bottom:18px; }
  h1 { margin:0; font-size:22px; } h1 span { background:linear-gradient(90deg,var(--pink),var(--violet)); -webkit-background-clip:text; background-clip:text; color:transparent; }
  h2 { margin:0 0 12px; font-size:15px; text-transform:uppercase; letter-spacing:.06em; color:var(--muted); }
  .grid { display:grid; grid-template-columns: 1fr 1.4fr; gap:16px; }
  @media (max-width:860px) { .grid { grid-template-columns:1fr; } }
  .card { background:var(--card); border:1px solid var(--line); border-radius:14px; padding:16px; margin-bottom:16px; }
  label { display:block; color:var(--muted); font-size:12px; margin:10px 0 4px; }
  input, select { padding:9px 11px; border-radius:9px; border:1px solid var(--line); background:var(--card2); color:var(--text); font-size:14px; outline:none; }
  input:focus, select:focus { border-color:var(--pink); }
  .btn { padding:9px 14px; border-radius:9px; border:1px solid var(--line); background:var(--card2); color:var(--text); cursor:pointer; font-size:13px; font-weight:600; }
  .btn:hover { border-color:var(--violet); }
  .btn.main { border:0; background:linear-gradient(90deg,var(--pink),var(--violet)); color:#1a0f24; }
  .btn.small { padding:5px 9px; font-size:12px; }
  .btn.danger { color:var(--bad); } .btn.danger.armed { background:var(--bad); color:#1a0f24; border-color:var(--bad); }
  .switch { display:flex; align-items:center; justify-content:space-between; gap:12px; padding:10px 0; border-top:1px solid var(--line); }
  .switch:first-of-type { border-top:0; }
  .switch small { display:block; color:var(--muted); }
  .tog { position:relative; width:44px; height:24px; flex:none; }
  .tog input { opacity:0; width:0; height:0; }
  .tog span { position:absolute; inset:0; background:#3b3156; border-radius:99px; cursor:pointer; transition:.15s; }
  .tog span::before { content:""; position:absolute; width:18px; height:18px; left:3px; top:3px; border-radius:50%; background:#fff; transition:.15s; }
  .tog input:checked + span { background:var(--pink); } .tog input:checked + span::before { transform:translateX(20px); }
  .inline { display:flex; gap:8px; align-items:center; flex-wrap:wrap; }
  .seg { display:inline-flex; border:1px solid var(--line); border-radius:9px; overflow:hidden; flex-wrap:wrap; }
  .seg button { border:0; background:var(--card2); color:var(--muted); padding:8px 12px; cursor:pointer; font-size:13px; font-weight:600; }
  .seg button.on { background:var(--pink); color:#1a0f24; }
  .made { margin-top:12px; max-height:220px; overflow:auto; }
  .made div { display:flex; justify-content:space-between; align-items:center; gap:8px; padding:6px 8px; border-radius:8px; background:var(--card2); margin-bottom:6px; font-family:ui-monospace, monospace; }
  .tabs { display:flex; gap:6px; margin-bottom:12px; flex-wrap:wrap; }
  .tabs button { padding:8px 14px; border-radius:9px; border:1px solid var(--line); background:transparent; color:var(--muted); cursor:pointer; font-weight:600; }
  .tabs button.on { background:var(--card2); color:var(--text); border-color:var(--violet); }
  .tabs .count { color:var(--muted); font-weight:400; margin-left:4px; }
  table { width:100%; border-collapse:collapse; }
  th { text-align:left; color:var(--muted); font-weight:600; font-size:12px; padding:8px; border-bottom:1px solid var(--line); }
  td { padding:8px; border-bottom:1px solid var(--line); vertical-align:middle; }
  td.mono, .mono { font-family:ui-monospace, monospace; font-size:12.5px; }
  td .uuid { color:var(--muted); font-size:11px; }
  .pill { padding:2px 9px; border-radius:99px; font-size:12px; font-weight:600; white-space:nowrap; }
  .active { background:#5ee3a122; color:var(--ok); } .expired { background:#ff6b8a22; color:var(--bad); } .unused { background:#ffcf5c22; color:var(--warn); }
  .acts { display:flex; gap:6px; justify-content:flex-end; }
  .muted { color:var(--muted); }
  .scroll { overflow-x:auto; }
  #login { max-width:340px; margin:14vh auto; }
  #login input { width:100%; }
  .err { color:var(--bad); min-height:20px; margin-top:8px; }
  #toast { position:fixed; bottom:18px; left:50%; transform:translateX(-50%); background:var(--card2); border:1px solid var(--violet); padding:9px 16px; border-radius:10px; opacity:0; transition:.2s; pointer-events:none; }
  #toast.show { opacity:1; }
  .hidden { display:none !important; }
  .mcn { color:var(--muted); font-size:12px; }
</style>
</head>
<body>
<div id="login" class="card hidden">
  <h1 style="margin-bottom:6px"><span>Fluffy Addons</span></h1>
  <p class="muted" style="margin-top:0">Developer dashboard</p>
  <form id="loginForm">
    <label for="pw">Password</label>
    <input id="pw" type="password" autocomplete="current-password" required>
    <div class="err" id="loginErr"></div>
    <button class="btn main" style="width:100%">Log in</button>
  </form>
</div>

<div id="app" class="wrap hidden">
  <header>
    <h1><span>Fluffy Addons</span> <span class="muted" style="-webkit-text-fill-color:var(--muted);font-weight:400">dashboard</span></h1>
    <button class="btn" id="logout">Log out</button>
  </header>

  <div class="grid">
    <div>
      <div class="card">
        <h2>Settings</h2>
        <div class="switch"><div>License keys required<small>Off: anyone can use the mod without a key.</small></div>
          <label class="tog"><input type="checkbox" id="sLicense"><span></span></label></div>
        <div class="switch"><div>Custom names need a name key<small>Off: everyone can set a custom name and prefix.</small></div>
          <label class="tog"><input type="checkbox" id="sNames"><span></span></label></div>
        <label for="sDiscord">Discord invite link (shown on the public page)</label>
        <div class="inline"><input id="sDiscord" placeholder="https://discord.gg/..." style="flex:1;min-width:0"><button class="btn" id="saveDiscord">Save</button></div>
      </div>
    </div>

    <div class="card">
      <h2>Generate keys</h2>
      <div class="inline">
        <div class="seg" id="genType"><button data-v="license" class="on">License</button><button data-v="name">Name</button><button data-v="both">Both</button></div>
        <label style="margin:0 0 0 6px">Count</label><input id="genCount" type="number" min="1" max="100" value="1" style="width:74px">
      </div>
      <label>How long the key lasts (counted from when it's first used)</label>
      <div class="inline">
        <div class="seg" id="genDur"><button data-v="86400">1 day</button><button data-v="604800">7 days</button><button data-v="2592000">30 days</button><button data-v="0" class="on">Forever</button><button data-v="custom">Custom</button></div>
        <span id="customDur" class="inline hidden"><input id="durNum" type="number" min="1" value="14" style="width:74px"><select id="durUnit"><option value="3600">hours</option><option value="86400" selected>days</option><option value="604800">weeks</option></select></span>
      </div>
      <label for="genNote">Note (optional, e.g. who it's for)</label>
      <input id="genNote" maxlength="100" style="width:100%">
      <div class="inline" style="margin-top:12px"><button class="btn main" id="gen">Generate</button><button class="btn hidden" id="copyAll">Copy all</button></div>
      <div class="made" id="made"></div>
    </div>
  </div>

  <div class="card">
    <div class="inline" style="justify-content:space-between;margin-bottom:4px">
      <div class="tabs" id="tabs">
        <button data-t="license" class="on">License keys<span class="count" id="cLicense"></span></button>
        <button data-t="name">Name keys<span class="count" id="cName"></span></button>
        <button data-t="names">Custom names in use</button>
      </div>
      <input id="search" placeholder="Search key, Minecraft name, UUID or note" style="width:320px;max-width:100%">
    </div>
    <div class="scroll"><table id="table"></table></div>
    <p class="muted hidden" id="empty">Nothing here yet.</p>
  </div>
</div>
<div id="toast"></div>

<script>
const $ = (id) => document.getElementById(id);
const esc = (s) => String(s == null ? "" : s).replace(/[&<>"']/g, (c) => ({ "&":"&amp;", "<":"&lt;", ">":"&gt;", '"':"&quot;", "'":"&#39;" }[c]));
const when = (t) => t ? new Date(t * 1000).toLocaleString(undefined, { dateStyle: "medium", timeStyle: "short" }) : "";
function dur(s) {
  if (!s) return "Forever";
  if (s % 604800 === 0) return (s / 604800) + (s === 604800 ? " week" : " weeks");
  if (s % 86400 === 0) return (s / 86400) + (s === 86400 ? " day" : " days");
  if (s % 3600 === 0) return (s / 3600) + (s === 3600 ? " hour" : " hours");
  return Math.round(s / 60) + " min";
}
let toastT;
function toast(msg) { const t = $("toast"); t.textContent = msg; t.classList.add("show"); clearTimeout(toastT); toastT = setTimeout(() => t.classList.remove("show"), 1600); }
async function copy(text) {
  try { await navigator.clipboard.writeText(text); }
  catch (e) { const a = document.createElement("textarea"); a.value = text; document.body.appendChild(a); a.select(); document.execCommand("copy"); a.remove(); }
  toast("Copied");
}
async function call(path, body) {
  const opt = body === undefined ? {} : { method: "POST", headers: { "content-type": "application/json", "x-fluffy": "1" }, body: JSON.stringify(body) };
  const r = await fetch("/admin/api/" + path, opt);
  const d = await r.json().catch(() => ({}));
  if (r.status === 401 && path !== "login") { show(false); throw new Error("login"); }
  if (!r.ok) throw new Error(d.error || ("HTTP " + r.status));
  return d;
}
function show(loggedIn) { $("login").classList.toggle("hidden", loggedIn); $("app").classList.toggle("hidden", !loggedIn); if (!loggedIn) $("pw").focus(); }

$("loginForm").addEventListener("submit", async (e) => {
  e.preventDefault(); $("loginErr").textContent = "";
  try { await call("login", { password: $("pw").value }); $("pw").value = ""; await start(); }
  catch (err) { $("loginErr").textContent = err.message; }
});
$("logout").onclick = async () => { await call("logout", {}).catch(() => {}); show(false); };

// ---- settings ----
function fillSettings(s) { $("sLicense").checked = s.licenseRequired; $("sNames").checked = s.nameKeysRequired; $("sDiscord").value = s.discordUrl || ""; }
$("sLicense").onchange = async (e) => { try { fillSettings((await call("settings", { licenseRequired: e.target.checked })).settings); toast(e.target.checked ? "License keys required" : "License keys turned off"); } catch (err) { toast(err.message); } };
$("sNames").onchange = async (e) => { try { fillSettings((await call("settings", { nameKeysRequired: e.target.checked })).settings); toast(e.target.checked ? "Custom names need name keys" : "Custom names are free for everyone"); } catch (err) { toast(err.message); } };
$("saveDiscord").onclick = async () => { try { fillSettings((await call("settings", { discordUrl: $("sDiscord").value })).settings); toast("Discord link saved"); } catch (err) { toast(err.message); } };

// ---- generator ----
function seg(id) { const el = $(id); el.addEventListener("click", (e) => { const b = e.target.closest("button"); if (!b) return; el.querySelectorAll("button").forEach((x) => x.classList.toggle("on", x === b)); el.dispatchEvent(new Event("change")); }); return () => el.querySelector(".on").dataset.v; }
const genType = seg("genType"), genDur = seg("genDur");
$("genDur").addEventListener("change", () => $("customDur").classList.toggle("hidden", genDur() !== "custom"));
let lastMade = [];
$("gen").onclick = async () => {
  let d = genDur();
  d = d === "custom" ? Math.round(Number($("durNum").value) * Number($("durUnit").value)) : Number(d);
  if (!(d >= 0)) { toast("Enter a length"); return; }
  try {
    const r = await call("generate", { type: genType(), count: Number($("genCount").value) || 1, duration: d || null, note: $("genNote").value });
    lastMade = r.keys;
    $("made").innerHTML = r.keys.map((k) => '<div><span>' + esc(k.key) + ' <span class="muted">' + (k.type === "name" ? "name" : "license") + " · " + dur(r.duration) + '</span></span><button class="btn small" data-copy="' + esc(k.key) + '">Copy</button></div>').join("");
    $("copyAll").classList.remove("hidden");
    toast("Made " + r.keys.length + (r.keys.length === 1 ? " key" : " keys"));
    refresh(); counts();
  } catch (err) { toast(err.message); }
};
$("copyAll").onclick = () => copy(lastMade.map((k) => k.key).join("\\n"));

// ---- tables ----
let tab = "license", searchT;
$("tabs").addEventListener("click", (e) => { const b = e.target.closest("button"); if (!b) return; tab = b.dataset.t; $("tabs").querySelectorAll("button").forEach((x) => x.classList.toggle("on", x === b)); refresh(); });
$("search").addEventListener("input", () => { clearTimeout(searchT); searchT = setTimeout(refresh, 200); });
document.addEventListener("click", async (e) => {
  const b = e.target.closest("button"); if (!b) return;
  if (b.dataset.copy) { copy(b.dataset.copy); return; }
  if (b.dataset.act) {
    if (b.dataset.act === "delete" || b.dataset.act === "unname") {
      if (!b.classList.contains("armed")) { b.classList.add("armed"); b.textContent = "Sure?"; setTimeout(() => { b.classList.remove("armed"); b.textContent = b.dataset.label; }, 2500); return; }
    }
    try {
      if (b.dataset.act === "unname") await call("name/remove", { uuid: b.dataset.uuid });
      else await call("key", { key: b.dataset.key, action: b.dataset.act });
      toast(b.dataset.act === "delete" ? "Key deleted" : b.dataset.act === "unbind" ? "Key unbound" : "Name removed");
      refresh(); counts();
    } catch (err) { toast(err.message); }
  }
});
async function refresh() {
  const q = $("search").value.trim();
  const tbl = $("table");
  if (tab === "names") {
    const d = await call("names");
    const ql = q.toLowerCase();
    const rows = d.names.filter((n) => !ql || [n.username, n.uuid, n.name, n.rank].some((v) => String(v || "").toLowerCase().includes(ql)));
    tbl.innerHTML = '<tr><th>Minecraft name</th><th>Custom name</th><th>Prefix</th><th>Changed</th><th></th></tr>' + rows.map((n) =>
      '<tr><td>' + esc(n.username) + '<div class="uuid mono">' + esc(n.uuid) + '</div></td><td class="mono">' + esc(n.name) + '</td><td class="mono">' + esc(n.rank) + '</td><td class="muted">' + when(n.updated) + '</td>'
      + '<td><div class="acts"><button class="btn small" data-copy="' + esc(n.uuid) + '">Copy UUID</button><button class="btn small danger" data-act="unname" data-label="Remove" data-uuid="' + esc(n.uuid) + '">Remove</button></div></td></tr>').join("");
    $("empty").classList.toggle("hidden", rows.length > 0);
    return;
  }
  const d = await call("keys?type=" + tab + "&q=" + encodeURIComponent(q));
  tbl.innerHTML = '<tr><th>Key</th><th>Status</th><th>Minecraft account</th><th>Length</th><th>Expires</th><th>Created</th><th>Note</th><th></th></tr>' + d.keys.map((k) => {
    const st = { active: "Active", expired: "Expired", unused: "Unused" }[k.status];
    const acct = k.uuid ? esc(k.mc_name || "?") + '<div class="uuid mono">' + esc(k.uuid) + '</div>' : '<span class="muted">Not bound</span>';
    const exp = k.expires ? when(k.expires) : (k.duration ? '<span class="muted">' + dur(k.duration) + ' after first use</span>' : '<span class="muted">Never</span>');
    return '<tr><td class="mono">' + esc(k.key) + '</td><td><span class="pill ' + k.status + '">' + st + '</span></td><td>' + acct + '</td><td>' + dur(k.duration) + '</td><td>' + exp + '</td><td class="muted">' + when(k.created) + '</td><td class="muted">' + esc(k.note) + '</td>'
      + '<td><div class="acts"><button class="btn small" data-copy="' + esc(k.key) + '">Copy</button>'
      + (k.uuid ? '<button class="btn small" data-act="unbind" data-key="' + esc(k.key) + '">Unbind</button>' : '')
      + '<button class="btn small danger" data-act="delete" data-label="Delete" data-key="' + esc(k.key) + '">Delete</button></div></td></tr>';
  }).join("");
  $("empty").classList.toggle("hidden", d.keys.length > 0);
}
async function counts() {
  const s = await call("state");
  const c = {}; s.counts.forEach((x) => c[x.type] = x.n);
  $("cLicense").textContent = c.license || 0; $("cName").textContent = c.name || 0;
  return s;
}
async function start() {
  const s = await counts();
  fillSettings(s.settings); show(true); refresh();
}
start().catch(() => show(false));
</script>
</body>
</html>`;
