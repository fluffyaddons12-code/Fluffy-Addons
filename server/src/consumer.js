// Public pages. "/" looks a Minecraft name up: no key shows "Buy a Key" (Discord invite from the dashboard setting),
// a key opens "/home": a square menu with Home, Name Customization (needs a name key), Changelog, My Keys and Discord.
// Client code below lives inside template literals: no backticks or dollar-brace in it, and backslashes are doubled.

const CSS = `
:root{--bg:#120c1e;--card:rgba(31,24,48,.78);--line:rgba(255,255,255,.09);--text:#f3ecff;--muted:#a99cc4;--pink:#ff77e9;--violet:#a78bfa;--ok:#5ee3a1;--warn:#ffcf5c;--bad:#ff6b8a}
*{box-sizing:border-box}
html,body{margin:0;min-height:100%}
body{font:15px/1.5 system-ui,-apple-system,"Segoe UI",sans-serif;color:var(--text);background:var(--bg);overflow-x:hidden}
#bg{position:fixed;inset:0;z-index:-1;overflow:hidden;background:radial-gradient(1200px 700px at 50% 120%,#24123d 0%,var(--bg) 60%)}
#bg i{position:absolute;border-radius:50%;filter:blur(70px);opacity:.55;animation:drift 26s ease-in-out infinite alternate}
#bg i:nth-child(1){width:46vw;height:46vw;left:-10vw;top:-12vw;background:#ff4fd8}
#bg i:nth-child(2){width:40vw;height:40vw;right:-8vw;top:8vh;background:#7c5cff;animation-duration:32s;animation-delay:-8s}
#bg i:nth-child(3){width:36vw;height:36vw;left:22vw;bottom:-16vw;background:#4f8cff;opacity:.35;animation-duration:38s;animation-delay:-15s}
#bg canvas{position:absolute;inset:0;width:100%;height:100%}
@keyframes drift{0%{transform:translate(0,0) scale(1)}50%{transform:translate(6vw,4vh) scale(1.12)}100%{transform:translate(-4vw,8vh) scale(.95)}}
.wrap{min-height:100vh;display:flex;align-items:center;justify-content:center;padding:28px 18px}
main{width:100%;max-width:470px}
h1{margin:0 0 4px;font-size:30px;letter-spacing:-.02em}
.grad{background:linear-gradient(90deg,var(--pink),var(--violet));-webkit-background-clip:text;background-clip:text;color:transparent}
.sub{margin:0 0 22px;color:var(--muted)}
.card{margin-top:18px;padding:18px;border-radius:18px;background:var(--card);border:1px solid var(--line);backdrop-filter:blur(14px);-webkit-backdrop-filter:blur(14px)}
.row{display:flex;gap:8px;align-items:center}
input[type=text]{flex:1;min-width:0;padding:12px 14px;border-radius:12px;border:1px solid var(--line);background:rgba(10,6,20,.55);color:var(--text);font-size:15px;outline:none}
input[type=text]:focus{border-color:var(--pink)}
button,a.btn{padding:12px 18px;border-radius:12px;border:0;background:linear-gradient(90deg,var(--pink),var(--violet));color:#1a0f24;font-weight:700;font-size:15px;cursor:pointer;text-decoration:none;display:inline-block;white-space:nowrap}
button:disabled,a.btn.off{opacity:.55;cursor:default}
.msg{color:var(--muted);margin:10px 0 0}.center{text-align:center}
.err{color:var(--bad)}.good{color:var(--ok)}
.who{display:flex;align-items:center;gap:12px}.who img{width:44px;height:44px;border-radius:9px;image-rendering:pixelated;background:#0003}.who b{font-size:18px}
footer{margin-top:24px;color:var(--muted);font-size:13px;text-align:center}
a{color:var(--violet)}
`;

const BG = `<div id="bg"><i></i><i></i><i></i><canvas id="stars"></canvas></div>`;

// Slow twinkling star field drawn behind everything.
const STARS = `
(function(){var c=document.getElementById("stars"),x=c.getContext("2d"),s=[],w,h,d=window.devicePixelRatio||1;
function size(){w=c.width=innerWidth*d;h=c.height=innerHeight*d;s=[];for(var i=0;i<Math.min(220,(innerWidth*innerHeight)/7000);i++)s.push({x:Math.random()*w,y:Math.random()*h,r:(Math.random()*1.3+.3)*d,p:Math.random()*6.3,v:Math.random()*.02+.004,dy:(Math.random()*.08+.02)*d})}
function f(){x.clearRect(0,0,w,h);for(var i=0;i<s.length;i++){var t=s[i];t.p+=t.v;t.y-=t.dy;if(t.y<0)t.y=h;x.globalAlpha=.25+.55*(.5+.5*Math.sin(t.p));x.fillStyle="#fff";x.beginPath();x.arc(t.x,t.y,t.r,0,6.3);x.fill()}requestAnimationFrame(f)}
addEventListener("resize",size);size();f()})();
`;

function page(title, body, script, extraCss = "") {
  return `<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${title}</title>
<style>${CSS}${extraCss}</style>
</head>
<body>
${BG}
${body}
<script>${STARS}</script>
<script>${script}</script>
</body>
</html>`;
}

const COMMON_JS = `
var esc=function(s){return String(s==null?"":s).replace(/[&<>"']/g,function(c){return{"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]})};
function post(path,body){return fetch(path,{method:"POST",headers:{"content-type":"application/json"},body:JSON.stringify(body)}).then(function(r){return r.json().catch(function(){return{error:"HTTP "+r.status}})})}
var REASONS={invalid_key:"That key doesn't exist.",invalid_name_key:"That key doesn't exist.",key_used_by_another_account:"That key belongs to another account.",key_expired:"That key has expired.",needs_name_key:"Use your name key for this.",no_account:"No Minecraft account has that name.",mojang_unreachable:"Couldn't reach Mojang. Try again in a minute."};
function reason(e){return REASONS[e]||("Something went wrong ("+esc(e)+").")}
`;

/* ---------------- lookup ---------------- */

export const CONSUMER_HTML = page("Fluffy Addons", `
<div class="wrap"><main>
  <h1><span class="grad">Fluffy Addons</span></h1>
  <p class="sub">Type your Minecraft name to get started.</p>
  <form id="f" class="row">
    <input type="text" id="name" placeholder="Minecraft name" maxlength="16" autocomplete="off" spellcheck="false" required>
    <button id="go">Continue</button>
  </form>
  <div id="out"></div>
</main></div>`, COMMON_JS + `
var out=document.getElementById("out"),go=document.getElementById("go"),input=document.getElementById("name");
function buy(d,label){return d?'<p class="center" style="margin:14px 0 2px"><a class="btn" href="'+esc(d)+'" target="_blank" rel="noopener">'+label+'</a></p>'
  :'<p class="center" style="margin:14px 0 2px"><a class="btn off">'+label+'</a></p><p class="msg center" style="margin-top:6px">Our Discord server is coming soon.</p>'}
function check(name){
  go.disabled=true;go.textContent="Checking…";
  return fetch("/v1/lookup?name="+encodeURIComponent(name)).then(function(r){return r.json()}).then(function(d){
    if(!d.found){out.innerHTML='<div class="card"><p class="msg" style="margin:0">No Minecraft account is called <b>'+esc(name)+'</b>. Check the spelling.</p></div>';return}
    if(d.hasAccess){location.href="/home?name="+encodeURIComponent(d.name);return}
    var expired=d.license&&d.license.status==="expired";
    out.innerHTML='<div class="card"><div class="who"><img alt="" src="https://mc-heads.net/avatar/'+esc(d.uuid)+'/44"><b>'+esc(d.name)+'</b></div>'
      +'<p class="msg">'+(expired?"Your key has expired.":"This account doesn't have a key yet.")+'</p>'+buy(d.discord,"Buy a Key")
      +'<p class="msg" style="margin-top:18px">Already bought one? Enter your key:</p><form id="act" class="row" style="margin-top:6px"><input type="text" id="key" placeholder="FLUF-XXXX-XXXX-XXXX" autocomplete="off" spellcheck="false" required><button>Activate</button></form><p class="msg" id="actmsg"></p></div>';
    document.getElementById("act").addEventListener("submit",function(e){e.preventDefault();var m=document.getElementById("actmsg");m.className="msg";m.textContent="Activating…";
      post("/v1/web/activate",{name:d.name,key:document.getElementById("key").value}).then(function(r){
        if(r.ok){m.className="msg good";m.textContent="Activated!";check(d.name)}else{m.className="msg err";m.innerHTML=reason(r.error)}})});
  }).catch(function(){out.innerHTML='<div class="card"><p class="msg err" style="margin:0">Couldn\\'t check right now. Try again in a moment.</p></div>'})
  .then(function(){go.disabled=false;go.textContent="Continue"})}
document.getElementById("f").addEventListener("submit",function(e){e.preventDefault();var n=input.value.trim();
  if(!/^[A-Za-z0-9_]{1,16}$/.test(n)){out.innerHTML='<div class="card"><p class="msg err" style="margin:0">That isn\\'t a valid Minecraft name.</p></div>';return}check(n)});
var q=new URLSearchParams(location.search).get("name");if(q){input.value=q}
`);

/* ---------------- the menu: Home, Name Customization, Changelog, My Keys, Discord ---------------- */

const APP_CSS = `
.app{min-height:100vh;display:flex;align-items:center;justify-content:center;padding:20px}
.panel{width:min(900px,100%);height:min(620px,calc(100vh - 40px));display:flex;border-radius:22px;background:var(--card);border:1px solid var(--line);backdrop-filter:blur(16px);-webkit-backdrop-filter:blur(16px);overflow:hidden;box-shadow:0 30px 80px rgba(0,0,0,.45)}
.side{width:220px;flex:none;padding:18px 12px;border-right:1px solid var(--line);display:flex;flex-direction:column;gap:3px;background:rgba(10,6,20,.25)}
.me{display:flex;gap:10px;align-items:center;padding:4px 8px 16px}.me img{width:38px;height:38px;border-radius:8px;image-rendering:pixelated;background:#0003}
.me b{display:block;font-size:15px}.me small{color:var(--muted);font-size:12px}
.item{display:flex;gap:10px;align-items:center;padding:10px 12px;border-radius:11px;color:var(--muted);text-decoration:none;font-weight:600;font-size:14px}
.item:hover{background:rgba(255,255,255,.05);color:var(--text)}.item.on{background:rgba(255,119,233,.15);color:var(--text)}
.item span{width:20px;text-align:center}.grow{flex:1}
.content{flex:1;overflow:auto;padding:26px 28px}
.sec{display:none}.sec.on{display:block}
.sec h2{margin:0 0 4px;font-size:22px}.sec>.msg:first-of-type{margin-top:0}
.homebox{height:100%;flex-direction:column;align-items:center;justify-content:center;text-align:center}.sec.homebox.on{display:flex}
.homebox .grad{font-size:clamp(30px,5vw,54px);font-weight:800;letter-spacing:-.03em;filter:drop-shadow(0 6px 30px rgba(255,119,233,.35))}
.box{margin-top:16px;padding:16px;border-radius:14px;background:rgba(10,6,20,.35);border:1px solid var(--line)}
.box h3{margin:0 0 12px;font-size:12px;text-transform:uppercase;letter-spacing:.07em;color:var(--muted)}
.prev{background:rgba(0,0,0,.45);border-radius:10px;padding:12px 14px;font:600 17px/1.6 "Segoe UI",system-ui,sans-serif;text-shadow:2px 2px 0 #3f3f3f;word-break:break-word}
.prev .lbl{font:500 11px system-ui;color:var(--muted);text-shadow:none;text-transform:uppercase;letter-spacing:.06em}
.f{display:grid;grid-template-columns:96px 1fr;gap:10px 12px;align-items:center}
.f>label{color:var(--muted);font-size:13px}
.pick{display:flex;gap:8px;align-items:center;flex-wrap:wrap}
input[type=color]{width:42px;height:32px;padding:0;border:1px solid var(--line);border-radius:8px;background:none;cursor:pointer}
.tg{display:inline-flex;align-items:center;gap:6px;padding:6px 11px;border-radius:99px;border:1px solid var(--line);color:var(--muted);cursor:pointer;user-select:none;font-size:13px}
.tg input{display:none}.tg:has(input:checked){background:rgba(255,119,233,.18);border-color:var(--pink);color:var(--text)}
.tip{font-size:12.5px;color:var(--muted);margin:12px 0 0}
details{border:1px solid var(--line);border-radius:12px;padding:10px 14px;margin-top:10px;background:rgba(10,6,20,.3)}
summary{cursor:pointer;font-weight:700}details ul{margin:8px 0 2px;padding-left:20px;color:#ddd3f5}details li{margin:4px 0}
.kv{display:flex;justify-content:space-between;align-items:center;gap:12px;padding:12px 0;border-top:1px solid var(--line)}.kv:first-of-type{border-top:0}
.kv small{display:block;color:var(--muted);font-family:ui-monospace,monospace}
.pill{padding:3px 10px;border-radius:99px;font-size:12.5px;font-weight:700;white-space:nowrap}
.p-active{background:#5ee3a122;color:var(--ok)}.p-expired{background:#ff6b8a22;color:var(--bad)}.p-unused{background:#ffcf5c22;color:var(--warn)}.p-none{background:#ffffff14;color:var(--muted)}
@media (max-width:700px){.app{padding:10px}.panel{flex-direction:column;height:calc(100vh - 20px)}.side{width:auto;flex-direction:row;overflow-x:auto;border-right:0;border-bottom:1px solid var(--line);padding:10px}.me,.grow{display:none}.item{white-space:nowrap}.f{grid-template-columns:1fr}.content{padding:18px}}
`;

export const APP_HTML = page("Fluffy Addons", `
<div class="app"><div class="panel">
  <nav class="side">
    <div class="me"><img id="head" alt=""><div><b id="ign">…</b><small id="tier"></small></div></div>
    <a class="item" href="#home" data-s="home"><span>🏠</span>Home</a>
    <a class="item" href="#name" data-s="name"><span>✏️</span>Name Customization</a>
    <a class="item" href="#changelog" data-s="changelog"><span>📜</span>Changelog</a>
    <a class="item" href="#keys" data-s="keys"><span>🔑</span>My Keys</a>
    <a class="item" href="#discord" data-s="discord"><span>💬</span>Discord</a>
    <div class="grow"></div>
    <a class="item" href="/"><span>↩</span>Switch account</a>
  </nav>
  <section class="content">
    <div class="sec homebox" id="s-home"><div class="grad">Fluffy Addons</div><p class="msg" id="welcome"></p></div>

    <div class="sec" id="s-name">
      <h2>Name Customization</h2>
      <div id="nameLocked">
        <p class="msg" id="lockText">Custom names need a name key.</p>
        <div id="lockBuy"></div>
        <div id="lockAct"><p class="msg" style="margin-top:18px">Already bought one? Enter your name key:</p>
        <form id="act" class="row" style="margin-top:6px"><input type="text" id="actKey" placeholder="NAME-XXXX-XXXX-XXXX" autocomplete="off" spellcheck="false" required><button>Activate</button></form><p class="msg" id="actmsg"></p></div>
      </div>
      <div id="nameEdit" style="display:none">
        <p class="msg">Everyone with Fluffy Addons sees your name and prefix in game.</p>
        <div class="box"><h3>Preview</h3><div class="prev"><div class="lbl">Chat</div><div id="pChat"></div><div class="lbl" style="margin-top:8px">Tab list</div><div id="pTab"></div></div></div>
        <div class="box"><h3>Your name</h3><div class="f">
          <label for="nText">Name</label><input type="text" id="nText" maxlength="32" placeholder="Your Minecraft name">
          <label>Colour</label><div class="pick"><input type="color" id="nC1" value="#ff77e9"><label class="tg"><input type="checkbox" id="nGrad">Gradient</label><input type="color" id="nC2" value="#a78bfa"></div>
          <label>Style</label><div class="pick"><label class="tg"><input type="checkbox" id="nB">Bold</label><label class="tg"><input type="checkbox" id="nI">Italic</label><label class="tg"><input type="checkbox" id="nU">Underline</label><label class="tg"><input type="checkbox" id="nS">Strikethrough</label><label class="tg"><input type="checkbox" id="nK">Obfuscated</label></div>
        </div></div>
        <div class="box"><h3>Your prefix (replaces your Hypixel rank)</h3><div class="f">
          <label for="rText">Prefix</label><input type="text" id="rText" maxlength="24" placeholder="e.g. OWNER (empty keeps your rank)">
          <label>Colour</label><div class="pick"><input type="color" id="rC1" value="#ff77e9"><label class="tg"><input type="checkbox" id="rGrad">Gradient</label><input type="color" id="rC2" value="#a78bfa"></div>
          <label>Style</label><div class="pick"><label class="tg"><input type="checkbox" id="rBr" checked>[Brackets]</label><label class="tg"><input type="checkbox" id="rB" checked>Bold</label><label class="tg"><input type="checkbox" id="rI">Italic</label><label class="tg"><input type="checkbox" id="rU">Underline</label></div>
        </div><p class="tip">Tip: &amp; codes work in both boxes (&amp;c red, &amp;l bold, &amp;#FF77E9 any colour). Typing codes skips the colour settings.</p></div>
        <div class="box"><h3>Save</h3>
          <form id="save" class="row"><input type="text" id="key" placeholder="Your name key (NAME-XXXX-XXXX-XXXX)" autocomplete="off" spellcheck="false" required><button id="sv">Save</button></form>
          <p class="msg" id="st">Players see the change within 2 minutes of saving.</p>
          <p class="msg"><a href="#name" id="rm">Remove my custom name and prefix</a></p>
        </div>
      </div>
    </div>

    <div class="sec" id="s-changelog"><h2>Changelog</h2><div id="cl"><p class="msg">Loading…</p></div></div>
    <div class="sec" id="s-keys"><h2>My Keys</h2><div class="box" id="keys"></div><p class="tip">To use a key in game, type <b>/fluffy key &lt;key&gt;</b> or <b>/fluffy namekey &lt;key&gt;</b>.</p></div>
    <div class="sec" id="s-discord"><h2>Discord</h2><p class="msg">Buy keys, get help and see updates on our Discord.</p><div id="dc"></div></div>
  </section>
</div></div>`, COMMON_JS + `
var $=function(i){return document.getElementById(i)};
var D=null,ign="",uuid="";
function show(s){if(!$("s-"+s))s="home";document.querySelectorAll(".sec").forEach(function(e){e.classList.toggle("on",e.id==="s-"+s)});
  document.querySelectorAll(".item[data-s]").forEach(function(e){e.classList.toggle("on",e.dataset.s===s)});if(s==="changelog")loadChangelog()}
addEventListener("hashchange",function(){show(location.hash.slice(1))});
function buy(d,label){return d?'<p style="margin:14px 0 2px"><a class="btn" href="'+esc(d)+'" target="_blank" rel="noopener">'+label+'</a></p>'
  :'<p style="margin:14px 0 2px"><a class="btn off">'+label+'</a></p><p class="msg" style="margin-top:6px">Our Discord server is coming soon.</p>'}
var clDone=false;
function loadChangelog(){if(clDone)return;clDone=true;fetch("/v1/changelog").then(function(r){return r.json()}).then(function(j){
  $("cl").innerHTML=j.versions.map(function(v,i){return"<details"+(i===0?" open":"")+"><summary>"+esc(v.version)+"</summary><ul>"+v.changes.map(function(c){return"<li>"+esc(c)+"</li>"}).join("")+"</ul></details>"}).join("")})
  .catch(function(){clDone=false;$("cl").innerHTML='<p class="msg err">Couldn\\'t load the changelog.</p>'})}
function when(t){return new Date(t*1000).toLocaleString(undefined,{dateStyle:"medium",timeStyle:"short"})}
function keyRow(label,k,needed){if(!needed&&!k)return'<div class="kv"><div>'+label+'<small>Not needed right now</small></div><span class="pill p-active">Free</span></div>';
  if(!k)return'<div class="kv"><div>'+label+'</div><span class="pill p-none">None</span></div>';
  var t={active:"Active",expired:"Expired",unused:"Not used yet"}[k.status],sub=k.status==="active"?(k.expires?"Until "+when(k.expires):"Never expires"):k.status==="expired"?"Ended "+when(k.expires):"";
  return'<div class="kv"><div>'+label+'<small>'+esc(k.masked)+(sub?" · "+esc(sub):"")+'</small></div><span class="pill p-'+k.status+'">'+t+'</span></div>'}
function setup(d){D=d;ign=d.name;uuid=d.uuid;$("ign").textContent=d.name;$("head").src="https://mc-heads.net/avatar/"+d.uuid+"/38";
  var nk=d.nameKey&&d.nameKey.status==="active";$("tier").textContent=nk?"License + name key":(d.license&&d.license.status==="active")?"License key":"Free access";
  $("welcome").textContent="Welcome, "+d.name;
  $("keys").innerHTML=keyRow("License key",d.license,d.licenseRequired)+keyRow("Name key",d.nameKey,d.nameKeysRequired);
  $("dc").innerHTML=buy(d.discord,"Join the Discord");
  if(d.canCustomize){$("nameLocked").style.display="none";$("nameEdit").style.display="";if(!d.nameKeysRequired)$("key").placeholder="Your name key or license key";
    if(d.custom){fill(d.custom.name,"n",false);fill(d.custom.rank,"r",true)}preview()}
  else if(!d.nameKeysRequired){$("lockText").innerHTML="Name keys are turned off right now, so you can set your name for free in game: <b>/fluffy</b> → <b>Custom Names</b>.";$("lockBuy").innerHTML="";$("lockAct").style.display="none"}
  else{$("lockText").textContent=(d.nameKey&&d.nameKey.status==="expired")?"Your name key has expired. Buy a new one on our Discord.":"Custom names need a name key. Buy one on our Discord.";$("lockBuy").innerHTML=buy(d.discord,"Buy a Name Key")}}
function load(){return fetch("/v1/lookup?name="+encodeURIComponent(qname)).then(function(r){return r.json()}).then(function(d){
  if(!d.found||!d.hasAccess){location.href="/?name="+encodeURIComponent(qname);return}setup(d)})}
$("act").addEventListener("submit",function(e){e.preventDefault();var m=$("actmsg");m.className="msg";m.textContent="Activating…";
  post("/v1/web/activate",{name:ign,key:$("actKey").value}).then(function(r){if(r.ok){m.className="msg good";m.textContent="Activated!";load()}else{m.className="msg err";m.innerHTML=reason(r.error)}})});
var LEG={"0":"000000","1":"0000AA","2":"00AA00","3":"00AAAA","4":"AA0000","5":"AA00AA","6":"FFAA00","7":"AAAAAA","8":"555555","9":"5555FF",a:"55FF55",b:"55FFFF",c:"FF5555",d:"FF55FF",e:"FFFF55",f:"FFFFFF"};
var HEX=/^[0-9a-f]{6}$/i;
function hasCodes(t){return /&[0-9a-fklmnor#\\[]/i.test(t)}
/* Same format the mod writes: colour (or gradient), then style codes, then the text. */
function codes(t,c1,grad,c2,st){if(!t)return"";if(hasCodes(t))return t;var s=grad?"&["+c1+":"+c2+"]":"&"+c1;
  if(st.b)s+="&l";if(st.i)s+="&o";if(st.u)s+="&n";if(st.s)s+="&m";if(st.k)s+="&k";return s+t}
function nameCodes(){return codes($("nText").value.trim(),$("nC1").value.toUpperCase(),$("nGrad").checked,$("nC2").value.toUpperCase(),{b:$("nB").checked,i:$("nI").checked,u:$("nU").checked,s:$("nS").checked,k:$("nK").checked})}
function rankCodes(){var t=$("rText").value.trim();if(!t)return"";if(hasCodes(t))return t;if($("rBr").checked&&t.charAt(0)!=="[")t="["+t+"]";
  return codes(t,$("rC1").value.toUpperCase(),$("rGrad").checked,$("rC2").value.toUpperCase(),{b:$("rB").checked,i:$("rI").checked,u:$("rU").checked})}
/* Reads a saved value back into the form when it's in the mod's format; anything else stays as typed codes. */
function fill(v,p,isRank){if(!v)return;var m=v.match(/^&(?:(#[0-9a-f]{6})|\\[(#[0-9a-f]{6}):(#[0-9a-f]{6})\\])((?:&[lonmk])*)(.*)$/i);
  if(!m||hasCodes(m[5])){$(p+"Text").value=v;return}
  var t=m[5];$(p+"Grad").checked=!m[1];$(p+"C1").value=(m[1]||m[2]).toLowerCase();if(m[3])$(p+"C2").value=m[3].toLowerCase();
  var st=m[4].toLowerCase();$(p+"B").checked=st.indexOf("l")>=0;$(p+"I").checked=st.indexOf("o")>=0;$(p+"U").checked=st.indexOf("n")>=0;
  if(!isRank){$("nS").checked=st.indexOf("m")>=0;$("nK").checked=st.indexOf("k")>=0}
  else if(t.charAt(0)==="["&&t.charAt(t.length-1)==="]"){$("rBr").checked=true;t=t.slice(1,-1)}else{$("rBr").checked=false}
  $(p+"Text").value=t}
function stops(s){var a=s.split(":");if(a.length<2||a.length>3)return null;for(var i=0;i<a.length;i++){a[i]=a[i].trim().replace("#","");if(!HEX.test(a[i]))return null}return a}
function lerp(a,t){var p=t*(a.length-1),i=Math.min(Math.floor(p),a.length-2),f=p-i,x=parseInt(a[i],16),y=parseInt(a[i+1],16),o="";
  for(var sh=16;sh>=0;sh-=8){var c=Math.round(((x>>sh)&255)+(((y>>sh)&255)-((x>>sh)&255))*f);o+=(c<16?"0":"")+c.toString(16)}return o}
/* Port of the mod's NameFormat: & colours, &#hex, &[#a:#b] gradients, &l &o &n &m &k, &r. */
function glyphs(s){var out=[],col=null,gr=null,gs=0,b=0,it=0,u=0,st=0,ob=0;
  function fin(){if(!gr)return;var n=out.length-gs;for(var k=0;k<n;k++)out[gs+k].c=lerp(gr,n<=1?0:k/(n-1));gr=null}
  for(var p=0;p<s.length;){var ch=s.charAt(p);
    if((ch==="&"||ch==="§")&&p+1<s.length){var k=s.charAt(p+1).toLowerCase();
      if(k==="#"&&HEX.test(s.substr(p+2,6))){fin();col=s.substr(p+2,6);b=it=u=st=ob=0;p+=8;continue}
      if(k==="["){var e=s.indexOf("]",p),g=e<0?null:stops(s.slice(p+2,e));if(g){fin();gr=g;gs=out.length;col=g[0];b=it=u=st=ob=0;p=e+1;continue}}
      if(LEG[k]){fin();col=LEG[k];b=it=u=st=ob=0;p+=2;continue}
      if(k==="r"){fin();col=null;b=it=u=st=ob=0;p+=2;continue}
      if("lonmk".indexOf(k)>=0){if(k==="l")b=1;if(k==="o")it=1;if(k==="n")u=1;if(k==="m")st=1;if(k==="k")ob=1;p+=2;continue}}
    var cp=s.codePointAt(p),t=String.fromCodePoint(cp);out.push({t:t,c:col,b:b,i:it,u:u,s:st,k:ob});p+=t.length}
  fin();return out}
function render(s,def){return glyphs(s).map(function(g){var css="color:#"+(g.c||def)+";";if(g.b)css+="font-weight:800;";if(g.i)css+="font-style:italic;";
  if(g.u||g.s)css+="text-decoration:"+(g.u?"underline ":"")+(g.s?"line-through":"")+";";return'<span class="'+(g.k?"ob":"")+'" style="'+css+'">'+esc(g.t)+"</span>"}).join("")}
function preview(){var r=rankCodes()||"&b[MVP&c+&b]",n=nameCodes()||"&b"+ign;
  $("pChat").innerHTML=render(r,"FFFFFF")+" "+render(n,"55FFFF")+render("&f: hi!","FFFFFF");$("pTab").innerHTML=render(r,"FFFFFF")+" "+render(n,"55FFFF")}
setInterval(function(){var a="ABCDEFGHJKLMNOPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz0123456789",el=document.querySelectorAll(".ob");for(var i=0;i<el.length;i++)el[i].textContent=a.charAt(Math.floor(Math.random()*a.length))},90);
document.querySelectorAll("#nameEdit input").forEach(function(i){i.addEventListener("input",preview);i.addEventListener("change",preview)});
function send(name,rank,done){var st=$("st");st.className="msg";st.textContent="Saving…";$("sv").disabled=true;
  post("/v1/web/name",{uuid:uuid,key:$("key").value,name:name,rank:rank}).then(function(r){$("sv").disabled=false;
    if(r.ok){st.className="msg good";st.textContent=done}else{st.className="msg err";st.innerHTML=reason(r.error)}})}
$("save").addEventListener("submit",function(e){e.preventDefault();send(nameCodes(),rankCodes(),"Saved! Everyone with Fluffy Addons sees it within 2 minutes.")});
$("rm").addEventListener("click",function(e){e.preventDefault();if(!$("key").value.trim()){$("st").className="msg err";$("st").textContent="Type your key first.";return}
  send("","","Removed. You'll show with your normal name and rank.")});
var qname=new URLSearchParams(location.search).get("name")||"";
show(location.pathname==="/name"||location.pathname==="/customize"?"name":(location.hash.slice(1)||"home"));
load();
`, APP_CSS);
