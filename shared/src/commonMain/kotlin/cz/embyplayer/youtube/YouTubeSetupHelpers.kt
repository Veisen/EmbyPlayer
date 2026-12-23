package cz.embyplayer.youtube

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

interface YouTubeLanSetupHandle {
    val url: String
    fun stop()
}

expect fun canPickOAuthJsonFile(): Boolean

expect fun pickOAuthJsonFile(onResult: (clientId: String, clientSecret: String) -> Unit, onError: (String) -> Unit)

expect fun startYouTubeOAuthLanServer(
    onCredentialsReceived: (clientId: String, clientSecret: String) -> Unit
): YouTubeLanSetupHandle?

private val oauthSetupJson = Json { ignoreUnknownKeys = true }

/**
 * Parses a Google Cloud Console OAuth 2.0 client JSON file (`client_secret_*.json`).
 * Supports `{"installed": {...}}`, `{"web": {...}}`, and flat `{"client_id": ..., "client_secret": ...}`.
 */
fun parseGoogleOAuthClientJson(rawJson: String): Pair<String, String>? {
    val root = runCatching { oauthSetupJson.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
    val container = root["installed"]?.jsonObject
        ?: root["web"]?.jsonObject
        ?: root
    val clientId = container["client_id"]?.jsonPrimitive?.content?.trim().orEmpty()
    val clientSecret = container["client_secret"]?.jsonPrimitive?.content?.trim().orEmpty()
    if (clientId.isBlank()) return null
    return clientId to clientSecret
}

internal fun buildYouTubeOAuthSetupHtml(token: String): String = """
<!doctype html>
<html lang="cs">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1"/>
<title>EmbyPlayer – YouTube Google OAuth</title>
<style>
  body { margin:0; font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif; background:#091928; color:#eaf3fb; display:flex; justify-content:center; padding:24px 16px; }
  .card { width:100%; max-width:440px; background:#10283f; border:1px solid #264d73; border-radius:14px; padding:20px; box-sizing:border-box; }
  h1 { margin:0 0 8px; font-size:20px; }
  p { margin:0 0 14px; color:#b8d0e6; font-size:14px; line-height:1.45; }
  .steps { background:#0c2033; border-radius:10px; padding:12px 14px; margin-bottom:16px; font-size:13px; color:#b8d0e6; line-height:1.5; }
  .steps a { color:#4fb6ff; }
  label { display:block; font-size:13px; font-weight:600; margin:12px 0 5px; }
  input[type=text], input[type=password] { width:100%; box-sizing:border-box; padding:11px 12px; border-radius:8px; border:1px solid #2c5780; background:#071522; color:#fff; font-size:14px; }
  .file-box { margin-bottom:10px; padding:12px; border:1px dashed #3d82bd; border-radius:10px; text-align:center; background:#0c2033; }
  input[type=file] { width:100%; color:#b8d0e6; font-size:13px; }
  button { width:100%; margin-top:16px; padding:13px; border:none; border-radius:10px; background:#1989d8; color:#fff; font-weight:700; font-size:15px; cursor:pointer; }
  button:disabled { opacity:0.6; }
  .msg { margin-top:12px; font-size:13px; text-align:center; min-height:18px; }
  .ok { color:#5ee29d; }
  .err { color:#ff7f7f; }
</style>
</head>
<body>
<div class="card">
  <h1>Propojit YouTube v EmbyPlayer</h1>
  <p>Údaje se odešlou pouze po domácí síti přímo do tvojí aplikace.</p>
  <div class="steps">
    1. Otevři <a href="https://console.cloud.google.com/apis/credentials" target="_blank">Google Cloud Console</a> a zapni <b>YouTube Data API v3</b>.<br/>
    2. Vytvoř OAuth 2.0 klienta typu <b>TVs and Limited Input devices</b>.<br/>
    3. Nahraj stažený soubor <code>client_secret.json</code> nebo zadej údaje níže.
  </div>
  <div class="file-box">
    <label style="margin:0 0 8px;">Rychlé nahrání JSON souboru</label>
    <input id="jsonFile" type="file" accept=".json,application/json"/>
  </div>
  <label for="cid">OAuth Client ID</label>
  <input id="cid" type="text" placeholder="123456-xxx.apps.googleusercontent.com" autocomplete="off"/>
  <label for="csec">OAuth Client Secret</label>
  <input id="csec" type="password" placeholder="GOCSPX-..." autocomplete="off"/>
  <button id="sendBtn" type="button">Odeslat do aplikace</button>
  <div id="msg" class="msg"></div>
</div>
<script>
const cid = document.getElementById('cid');
const csec = document.getElementById('csec');
const msg = document.getElementById('msg');
const btn = document.getElementById('sendBtn');

document.getElementById('jsonFile').addEventListener('change', async (e) => {
  const f = e.target.files && e.target.files[0];
  if (!f) return;
  try {
    const data = JSON.parse(await f.text());
    const obj = data.installed || data.web || data;
    if (!obj.client_id) throw new Error('Chybí client_id');
    cid.value = obj.client_id || '';
    csec.value = obj.client_secret || '';
    msg.className = 'msg ok';
    msg.textContent = 'JSON načten! Stačí klepnout na „Odeslat do aplikace“.';
  } catch (err) {
    msg.className = 'msg err';
    msg.textContent = 'Soubor není platný Google OAuth JSON.';
  }
});

btn.addEventListener('click', async () => {
  const id = cid.value.trim();
  const secret = csec.value.trim();
  if (!id) {
    msg.className = 'msg err';
    msg.textContent = 'Zadej prosím OAuth Client ID.';
    return;
  }
  btn.disabled = true;
  msg.className = 'msg';
  msg.textContent = 'Odesílám…';
  try {
    const r = await fetch('/$token/submit', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ client_id: id, client_secret: secret })
    });
    if (!r.ok) throw new Error(await r.text());
    msg.className = 'msg ok';
    msg.textContent = 'Hotovo! Pokračuj na obrazovce TV / počítače.';
  } catch (err) {
    btn.disabled = false;
    msg.className = 'msg err';
    msg.textContent = 'Chyba odeslání: ' + (err.message || err);
  }
});
</script>
</body>
</html>
""".trimIndent()
