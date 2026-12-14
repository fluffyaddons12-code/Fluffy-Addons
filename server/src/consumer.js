// Public page: type a Minecraft name, see whether it has a Fluffy Addons key.
// The Discord link comes from the dashboard's "Discord invite link" setting.
export const CONSUMER_HTML = `<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Fluffy Addons · Key lookup</title>
<style>
  :root { --bg:#140f1f; --card:#1f1830; --line:#352a4d; --text:#f3ecff; --muted:#a99cc4; --pink:#ff77e9; --violet:#a78bfa; --ok:#5ee3a1; --warn:#ffcf5c; --bad:#ff6b8a; }
  * { box-sizing:border-box; }
  body { margin:0; min-height:100vh; font:16px/1.5 system-ui, -apple-system, "Segoe UI", sans-serif; color:var(--text);
    background: radial-gradient(1200px 600px at 20% -10%, #3a1f52 0%, transparent 60%), radial-gradient(900px 500px at 110% 110%, #2a1d4f 0%, transparent 60%), var(--bg);
    display:flex; align-items:center; justify-content:center; padding:24px; }
  main { width:100%; max-width:460px; }
  h1 { margin:0 0 4px; font-size:28px; letter-spacing:-0.02em; }
  h1 span { background:linear-gradient(90deg,var(--pink),var(--violet)); -webkit-background-clip:text; background-clip:text; color:transparent; }
  p.sub { margin:0 0 24px; color:var(--muted); }
  form { display:flex; gap:8px; }
  input { flex:1; min-width:0; padding:12px 14px; border-radius:12px; border:1px solid var(--line); background:var(--card); color:var(--text); font-size:16px; outline:none; }
  input:focus { border-color:var(--pink); }
  button, a.btn { padding:12px 18px; border-radius:12px; border:0; background:linear-gradient(90deg,var(--pink),var(--violet)); color:#1a0f24; font-weight:700; font-size:15px; cursor:pointer; text-decoration:none; display:inline-block; }
  button:disabled { opacity:.6; cursor:default; }
  .card { margin-top:20px; padding:18px; border-radius:16px; background:var(--card); border:1px solid var(--line); }
  .who { display:flex; align-items:center; gap:12px; margin-bottom:14px; }
  .who img { width:40px; height:40px; border-radius:8px; image-rendering:pixelated; background:#0002; }
  .who b { font-size:18px; }
  .row { display:flex; justify-content:space-between; align-items:center; padding:10px 0; border-top:1px solid var(--line); gap:12px; }
  .row small { color:var(--muted); display:block; font-family:ui-monospace, monospace; }
  .pill { padding:3px 10px; border-radius:999px; font-size:13px; font-weight:600; white-space:nowrap; }
  .active { background:#5ee3a122; color:var(--ok); } .expired { background:#ff6b8a22; color:var(--bad); }
  .unused { background:#ffcf5c22; color:var(--warn); } .none { background:#ffffff14; color:var(--muted); }
  .msg { color:var(--muted); margin:14px 0 0; }
  .center { text-align:center; }
  footer { margin-top:28px; color:var(--muted); font-size:13px; text-align:center; }
</style>
</head>
<body>
<main>
  <h1><span>Fluffy Addons</span></h1>
  <p class="sub">Check whether your Minecraft account has a license key or name key.</p>
  <form id="f">
    <input id="name" placeholder="Minecraft name" maxlength="16" autocomplete="off" spellcheck="false" required>
    <button id="go">Check</button>
  </form>
  <div id="out"></div>
  <footer>Already have a key? In game, type <b>/fluffy key &lt;your key&gt;</b>.</footer>
</main>
<script>
const out = document.getElementById("out");
const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ "&":"&amp;", "<":"&lt;", ">":"&gt;", '"':"&quot;", "'":"&#39;" }[c]));
const when = (t) => new Date(t * 1000).toLocaleString(undefined, { dateStyle: "medium", timeStyle: "short" });
function line(label, k, needed) {
  if (!needed) return '<div class="row"><div>' + label + '<small>Not needed right now</small></div><span class="pill active">Free for everyone</span></div>';
  if (!k) return '<div class="row"><div>' + label + '</div><span class="pill none">No key</span></div>';
  const txt = { active: "Active", expired: "Expired", unused: "Not used yet" }[k.status];
  const sub = k.status === "active" ? (k.expires ? "Until " + when(k.expires) : "Never expires") : k.status === "expired" ? "Ended " + when(k.expires) : "";
  return '<div class="row"><div>' + label + '<small>' + esc(k.masked) + (sub ? " · " + esc(sub) : "") + '</small></div><span class="pill ' + k.status + '">' + txt + '</span></div>';
}
function discord(d, text) {
  if (d) return '<p class="msg">' + text + '</p><p class="center"><a class="btn" href="' + esc(d) + '" target="_blank" rel="noopener">Join the Discord</a></p>';
  return '<p class="msg">' + text + ' The Discord server is coming soon, check back here for the link.</p>';
}
document.getElementById("f").addEventListener("submit", async (e) => {
  e.preventDefault();
  const name = document.getElementById("name").value.trim();
  if (!/^[A-Za-z0-9_]{1,16}$/.test(name)) { out.innerHTML = '<div class="card"><p class="msg">That isn\\'t a valid Minecraft name.</p></div>'; return; }
  const go = document.getElementById("go");
  go.disabled = true; go.textContent = "Checking…";
  try {
    const r = await fetch("/v1/lookup?name=" + encodeURIComponent(name));
    const d = await r.json();
    if (!d.found) {
      out.innerHTML = '<div class="card"><p class="msg" style="margin-top:0">No Minecraft account is called <b>' + esc(name) + '</b>.</p></div>';
    } else {
      const ok = (k) => k && k.status !== "expired";
      const hasAny = !((d.licenseRequired && !ok(d.license)) || (d.nameKeysRequired && !ok(d.nameKey) && !ok(d.license)));
      out.innerHTML = '<div class="card"><div class="who"><img alt="" src="https://mc-heads.net/avatar/' + esc(d.uuid) + '/40"><div><b>' + esc(d.name) + '</b></div></div>'
        + line("License key", d.license, d.licenseRequired) + line("Name key", d.nameKey, d.nameKeysRequired)
        + (hasAny ? "" : discord(d.discord, "This account has no key yet. Get one on our Discord.")) + '</div>';
    }
  } catch (err) {
    out.innerHTML = '<div class="card"><p class="msg">Couldn\\'t check right now. Try again in a moment.</p></div>';
  }
  go.disabled = false; go.textContent = "Check";
});
</script>
</body>
</html>`;
