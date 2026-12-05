package com.example.network

import java.security.SecureRandom

object VercelApiGenerator {

  private val secureRandom = SecureRandom()
  private const val PASS_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789@#%*"

  fun generateHexSecret(byteLength: Int = 32): String {
    val bytes = ByteArray(byteLength.coerceIn(16, 64))
    secureRandom.nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
  }

  fun generateStrongPasscode(length: Int = 24): String {
    val n = length.coerceIn(12, 48)
    val sb = StringBuilder(n)
    repeat(n) {
      sb.append(PASS_ALPHABET[secureRandom.nextInt(PASS_ALPHABET.length)])
    }
    return sb.toString()
  }

  fun generateVercelJson(): String {
    return """
      |{
      |  "version": 2,
      |  "functions": {
      |    "api/v5.js": {
      |      "maxDuration": 10,
      |      "memory": 256
      |    }
      |  },
      |  "headers": [
      |    {
      |      "source": "/api/(.*)",
      |      "headers": [
      |        { "key": "Cache-Control", "value": "no-store, no-cache, must-revalidate" },
      |        { "key": "X-Content-Type-Options", "value": "nosniff" },
      |        { "key": "X-Frame-Options", "value": "DENY" }
      |      ]
      |    }
      |  ]
      |}
    """.trimMargin() + "\n"
  }

  fun generateEnvChecklist(
    hmacSecret: String,
    requestPass: String,
    adminSecret: String,
    masterKey: String,
    firestoreProjectId: String,
    firestoreDatabaseId: String,
  ): String {
    return """
      |# Vercel -> Project Settings -> Environment Variables (Production + Preview)
      |ARIYAN_HMAC_SECRET=${hmacSecret.ifBlank { "<paste-64-hex-hmac-secret>" }}
      |ARIYAN_REQUEST_PASS=${requestPass.ifBlank { "<paste-app-request-password>" }}
      |ARIYAN_ADMIN_SECRET=${adminSecret.ifBlank { "<paste-admin-secret>" }}
      |ARIYAN_VAULT_MASTER_KEY=${masterKey.ifBlank { "<paste-64-hex-master-key-NEVER-IN-APP>" }}
      |FIRESTORE_PROJECT_ID=$firestoreProjectId
      |FIRESTORE_DB_ID=$firestoreDatabaseId
      |# Optional (Recommended for server-side Firestore verification & write-back):
      |# FIREBASE_SERVICE_ACCOUNT_JSON=<paste-single-line-service-account-json>
      |# Optional APK signing SHA-256 allowlist (comma-separated lowercase 64-hex):
      |# ARIYAN_ALLOWED_CERT_SHA256=
    """.trimMargin() + "\n"
  }

  private fun xorHexEncode(plain: String, maskBytes: ByteArray): String {
    val src = plain.trim().toByteArray(Charsets.UTF_8)
    if (src.isEmpty() || maskBytes.isEmpty()) return ""
    val out = ByteArray(src.size)
    for (i in src.indices) {
      out[i] = (src[i].toInt() xor maskBytes[i % maskBytes.size].toInt()).toByte()
    }
    return out.joinToString("") { "%02x".format(it) }
  }

  fun generateApiHandlerJs(
    firestoreProjectId: String,
    firestoreDatabaseId: String,
    hmacSecret: String = "",
    requestPass: String = "",
    adminSecret: String = "",
    masterKey: String = "",
    allowedCertSha256: String = "",
  ): String {
    val safeProjectId = firestoreProjectId.trim().replace("\"", "")
    val safeDbId = firestoreDatabaseId.trim().replace("\"", "")
    val maskBytes = ByteArray(16).also { secureRandom.nextBytes(it) }
    val maskHex = maskBytes.joinToString("") { "%02x".format(it) }
    val encHmac = xorHexEncode(hmacSecret, maskBytes)
    val encReqPass = xorHexEncode(requestPass, maskBytes)
    val encAdmin = xorHexEncode(adminSecret, maskBytes)
    val encMaster = xorHexEncode(masterKey, maskBytes)
    val encCerts = xorHexEncode(allowedCertSha256.lowercase(), maskBytes)

    return """
      |// ARIYAN GLORY PRO V5 — Self-Contained Vercel Serverless Gateway & Web Admin Panel (api/v5.js)
      |// Zero external npm dependencies (Node 18+ / 20+ native crypto & fetch).
      |// Place this file at `api/v5.js` in your Vercel project root alongside `vercel.json`.
      |// All 4 gateway secrets + Firebase IDs are pre-embedded below (no manual Vercel Env Vars required).
      |// If you set Vercel Environment Variables, they automatically override the embedded defaults.
      |
      |const crypto = require('node:crypto');
      |
      |const MIN_VERSION_CODE = 5;
      |const MAX_CLOCK_SKEW_MS = 90_000;
      |const DEFAULT_PROJECT_ID = "$safeProjectId";
      |const DEFAULT_DB_ID = "$safeDbId";
      |const EMBEDDED_MASK_HEX = "$maskHex";
      |const EMBEDDED_SECRETS = {
      |  hmac: "$encHmac",
      |  req: "$encReqPass",
      |  admin: "$encAdmin",
      |  master: "$encMaster",
      |  certs: "$encCerts",
      |};
      |
      |function decodeEmbeddedField(hexVal) {
      |  if (!hexVal) return '';
      |  try {
      |    const buf = Buffer.from(String(hexVal), 'hex');
      |    const mask = Buffer.from(EMBEDDED_MASK_HEX, 'hex');
      |    if (buf.length === 0 || mask.length === 0) return '';
      |    const out = Buffer.alloc(buf.length);
      |    for (let i = 0; i < buf.length; i++) {
      |      out[i] = buf[i] ^ mask[i % mask.length];
      |    }
      |    return out.toString('utf8').trim();
      |  } catch {
      |    return '';
      |  }
      |}
      |
      |function resolveRuntimeConfig() {
      |  const envHmac = (process.env.ARIYAN_HMAC_SECRET || '').trim();
      |  const envReq = (process.env.ARIYAN_REQUEST_PASS || '').trim();
      |  const envAdmin = (process.env.ARIYAN_ADMIN_SECRET || '').trim();
      |  const envMaster = (process.env.ARIYAN_VAULT_MASTER_KEY || '').trim();
      |  const envCerts = (process.env.ARIYAN_ALLOWED_CERT_SHA256 || '').trim();
      |
      |  const hmacSecret = envHmac || decodeEmbeddedField(EMBEDDED_SECRETS.hmac);
      |  const requestPass = envReq || decodeEmbeddedField(EMBEDDED_SECRETS.req);
      |  const adminSecret = envAdmin || decodeEmbeddedField(EMBEDDED_SECRETS.admin);
      |  const masterKey = envMaster || decodeEmbeddedField(EMBEDDED_SECRETS.master);
      |  const allowedCertsRaw = envCerts || decodeEmbeddedField(EMBEDDED_SECRETS.certs);
      |
      |  const usingEnv = Boolean(envHmac && envReq && envAdmin && envMaster);
      |  const usingEmbedded = Boolean(!usingEnv && hmacSecret && requestPass && adminSecret && masterKey);
      |  return {
      |    hmacSecret,
      |    requestPass,
      |    adminSecret,
      |    masterKey,
      |    allowedCertsRaw,
      |    configSource: usingEnv ? 'vercel_env' : (usingEmbedded ? 'embedded_auto' : 'incomplete'),
      |  };
      |}
      |
      |// Short-lived in-memory replay cache & telemetry per warm lambda instance
      |const usedNonces = new Map();
      |const deviceRegistry = new Map();
      |const crackRegistry = [];
      |const blockedRegistry = new Map();
      |let cachedSaToken = { token: '', expiresAt: 0 };
      |
      |function pruneNonces(now) {
      |  if (usedNonces.size < 256) return;
      |  for (const [k, exp] of usedNonces.entries()) {
      |    if (exp <= now) usedNonces.delete(k);
      |  }
      |}
      |
      |function sha256Hex(str) {
      |  return crypto.createHash('sha256').update(String(str), 'utf8').digest('hex');
      |}
      |
      |function sha256Buf(str) {
      |  return crypto.createHash('sha256').update(String(str), 'utf8').digest();
      |}
      |
      |function hmacSha256Hex(secret, msg) {
      |  return crypto.createHmac('sha256', String(secret)).update(String(msg), 'utf8').digest('hex');
      |}
      |
      |function safeEqual(a, b) {
      |  const ab = Buffer.from(String(a || ''), 'utf8');
      |  const bb = Buffer.from(String(b || ''), 'utf8');
      |  if (ab.length === 0 || ab.length !== bb.length) return false;
      |  return crypto.timingSafeEqual(ab, bb);
      |}
      |
      |function aesGcmEncrypt(keyBuf, plaintext, aad) {
      |  const iv = crypto.randomBytes(12);
      |  const cipher = crypto.createCipheriv('aes-256-gcm', keyBuf, iv);
      |  if (aad) cipher.setAAD(Buffer.from(aad, 'utf8'));
      |  const ct = Buffer.concat([cipher.update(String(plaintext), 'utf8'), cipher.final()]);
      |  const tag = cipher.getAuthTag();
      |  return {
      |    iv: iv.toString('base64'),
      |    ct: ct.toString('base64'),
      |    tag: tag.toString('base64'),
      |  };
      |}
      |
      |function aesGcmDecrypt(keyBuf, ivB64, ctB64, tagB64, aad) {
      |  const iv = Buffer.from(String(ivB64 || ''), 'base64');
      |  const ct = Buffer.from(String(ctB64 || ''), 'base64');
      |  const tag = Buffer.from(String(tagB64 || ''), 'base64');
      |  if (iv.length !== 12 || tag.length !== 16 || ct.length === 0) {
      |    throw new Error('Malformed GCM envelope');
      |  }
      |  const decipher = crypto.createDecipheriv('aes-256-gcm', keyBuf, iv);
      |  if (aad) decipher.setAAD(Buffer.from(aad, 'utf8'));
      |  decipher.setAuthTag(tag);
      |  return Buffer.concat([decipher.update(ct), decipher.final()]).toString('utf8');
      |}
      |
      |function masterAesKey(masterSecret) {
      |  return sha256Buf('ARIYAN_V5_MASTER_KEY|' + String(masterSecret).trim());
      |}
      |
      |function sealWithMaster(masterSecret, obj) {
      |  const pack = aesGcmEncrypt(masterAesKey(masterSecret), JSON.stringify(obj), 'ARIYAN_V5_VAULT');
      |  return Buffer.from(JSON.stringify(pack), 'utf8').toString('base64');
      |}
      |
      |function unsealWithMaster(masterSecret, blobB64) {
      |  const raw = JSON.parse(Buffer.from(String(blobB64 || ''), 'base64').toString('utf8'));
      |  const plain = aesGcmDecrypt(masterAesKey(masterSecret), raw.iv, raw.ct, raw.tag, 'ARIYAN_V5_VAULT');
      |  return JSON.parse(plain);
      |}
      |
      |async function getGoogleAccessToken() {
      |  const rawSa = (process.env.FIREBASE_SERVICE_ACCOUNT_JSON || '').trim();
      |  if (!rawSa) return '';
      |  const nowSec = Math.floor(Date.now() / 1000);
      |  if (cachedSaToken.token && cachedSaToken.expiresAt - 60 > nowSec) {
      |    return cachedSaToken.token;
      |  }
      |  const sa = JSON.parse(rawSa);
      |  const header = Buffer.from(JSON.stringify({ alg: 'RS256', typ: 'JWT' })).toString('base64url');
      |  const payload = Buffer.from(JSON.stringify({
      |    iss: sa.client_email,
      |    scope: 'https://www.googleapis.com/auth/datastore',
      |    aud: 'https://oauth2.googleapis.com/token',
      |    iat: nowSec,
      |    exp: nowSec + 3600,
      |  })).toString('base64url');
      |  const signInput = header + '.' + payload;
      |  const signer = crypto.createSign('RSA-SHA256');
      |  signer.update(signInput);
      |  const sig = signer.sign(sa.private_key, 'base64url');
      |  const jwt = signInput + '.' + sig;
      |
      |  const resp = await fetch('https://oauth2.googleapis.com/token', {
      |    method: 'POST',
      |    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      |    body: 'grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer&assertion=' + encodeURIComponent(jwt),
      |  });
      |  if (!resp.ok) throw new Error('SA token failed: ' + resp.status);
      |  const data = await resp.json();
      |  cachedSaToken = { token: data.access_token || '', expiresAt: nowSec + (data.expires_in || 3500) };
      |  return cachedSaToken.token;
      |}
      |
      |function fsDocUrl(pathSegments) {
      |  const projectId = (process.env.FIRESTORE_PROJECT_ID || DEFAULT_PROJECT_ID).trim();
      |  const dbId = (process.env.FIRESTORE_DB_ID || DEFAULT_DB_ID || '(default)').trim();
      |  if (!projectId) return '';
      |  const cleanPath = pathSegments.map(s => encodeURIComponent(String(s))).join('/');
      |  return 'https://firestore.googleapis.com/v1/projects/' + encodeURIComponent(projectId) +
      |    '/databases/' + encodeURIComponent(dbId) +
      |    '/documents/' + cleanPath;
      |}
      |
      |function fsVal(field) {
      |  if (!field) return null;
      |  if ('stringValue' in field) return field.stringValue;
      |  if ('booleanValue' in field) return Boolean(field.booleanValue);
      |  if ('integerValue' in field) return Number(field.integerValue);
      |  if ('doubleValue' in field) return Number(field.doubleValue);
      |  if ('timestampValue' in field) return Date.parse(field.timestampValue);
      |  return null;
      |}
      |
      |function toFsValue(val) {
      |  if (val === null || val === undefined) return { nullValue: null };
      |  if (typeof val === 'boolean') return { booleanValue: val };
      |  if (typeof val === 'number') {
      |    return Number.isInteger(val) ? { integerValue: String(val) } : { doubleValue: val };
      |  }
      |  if (val instanceof Date) return { timestampValue: val.toISOString() };
      |  return { stringValue: String(val) };
      |}
      |
      |async function patchFirestoreDoc(pathSegments, fieldMap, mergeFields) {
      |  const token = await getGoogleAccessToken().catch(() => '');
      |  if (!token) throw new Error('FIREBASE_SERVICE_ACCOUNT_JSON not configured in Vercel Env Vars');
      |  const baseUrl = fsDocUrl(pathSegments);
      |  if (!baseUrl) throw new Error('Firestore project/db missing');
      |  const query = Array.isArray(mergeFields) && mergeFields.length > 0
      |    ? '?' + mergeFields.map(f => 'updateMask.fieldPaths=' + encodeURIComponent(f)).join('&')
      |    : '';
      |  const fields = {};
      |  for (const [k, v] of Object.entries(fieldMap)) {
      |    fields[k] = toFsValue(v);
      |  }
      |  const resp = await fetch(baseUrl + query, {
      |    method: 'PATCH',
      |    headers: {
      |      'Content-Type': 'application/json',
      |      Authorization: 'Bearer ' + token,
      |    },
      |    body: JSON.stringify({ fields }),
      |  });
      |  if (!resp.ok) {
      |    const txt = await resp.text().catch(() => '');
      |    throw new Error('Firestore write HTTP ' + resp.status + (txt ? ': ' + txt.slice(0, 140) : ''));
      |  }
      |  return true;
      |}
      |
      |async function fetchFirestoreDoc(...pathSegments) {
      |  const url = fsDocUrl(pathSegments);
      |  if (!url) return null;
      |  const token = await getGoogleAccessToken().catch(() => '');
      |  const headers = token ? { Authorization: 'Bearer ' + token } : {};
      |  const resp = await fetch(url, { method: 'GET', headers });
      |  if (resp.status === 404) return null;
      |  if (!resp.ok) throw new Error('Firestore HTTP ' + resp.status);
      |  const json = await resp.json();
      |  const out = {};
      |  const fields = json.fields || {};
      |  for (const [k, v] of Object.entries(fields)) {
      |    out[k] = fsVal(v);
      |  }
      |  return out;
      |}
      |
      |async function listFirestoreDocs(collectionName, pageSize = 100) {
      |  const url = fsDocUrl([collectionName]);
      |  if (!url) return [];
      |  const token = await getGoogleAccessToken().catch(() => '');
      |  if (!token) return [];
      |  const resp = await fetch(url + '?pageSize=' + Math.min(Math.max(Number(pageSize) || 100, 1), 300), {
      |    method: 'GET',
      |    headers: { Authorization: 'Bearer ' + token },
      |  });
      |  if (!resp.ok) return [];
      |  const json = await resp.json().catch(() => ({}));
      |  const docs = Array.isArray(json.documents) ? json.documents : [];
      |  return docs.map(d => {
      |    const out = { _docId: String(d.name || '').split('/').pop() || '' };
      |    const fields = d.fields || {};
      |    for (const [k, v] of Object.entries(fields)) {
      |      out[k] = fsVal(v);
      |    }
      |    return out;
      |  });
      |}
      |
      |async function saveVercelVaultToFirestore(sealedBlob, vaultVersion) {
      |  const token = await getGoogleAccessToken().catch(() => '');
      |  if (!token) return false;
      |  const url = fsDocUrl(['v5_vercel_vault', 'secrets']);
      |  if (!url) return false;
      |  const body = {
      |    fields: {
      |      sealedVaultBlob: { stringValue: sealedBlob },
      |      vaultVersion: { integerValue: String(vaultVersion) },
      |      updatedAt: { timestampValue: new Date().toISOString() },
      |    },
      |  };
      |  const resp = await fetch(url, {
      |    method: 'PATCH',
      |    headers: {
      |      'Content-Type': 'application/json',
      |      Authorization: 'Bearer ' + token,
      |    },
      |    body: JSON.stringify(body),
      |  });
      |  return resp.ok;
      |}
      |
      |async function parseJsonBody(req) {
      |  if (req.body && typeof req.body === 'object') return req.body;
      |  const chunks = [];
      |  for await (const chunk of req) chunks.push(chunk);
      |  const raw = Buffer.concat(chunks).toString('utf8').trim();
      |  return raw ? JSON.parse(raw) : {};
      |}
      |
      |function renderBuiltInAdminHtml(cfg) {
      |  const projectId = (process.env.FIRESTORE_PROJECT_ID || DEFAULT_PROJECT_ID).trim() || '(unset)';
      |  const dbId = (process.env.FIRESTORE_DB_ID || DEFAULT_DB_ID || '(default)').trim();
      |  const ready = Boolean(cfg.hmacSecret && cfg.requestPass && cfg.adminSecret && cfg.masterKey);
      |  const saConfigured = Boolean((process.env.FIREBASE_SERVICE_ACCOUNT_JSON || '').trim());
      |  const esc = s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
      |  return '<!doctype html><html lang="en"><head><meta charset="utf-8"/>' +
      |    '<meta name="viewport" content="width=device-width,initial-scale=1"/>' +
      |    '<title>ARIYAN V5 Shield · Built-in Web Admin Panel</title>' +
      |    '<style>' +
      |    ':root{--bg:#060913;--card:#0e1629;--border:rgba(250,204,21,.28);--gold:#facc15;--cyan:#38bdf8;--green:#34d399;--red:#fb7185;--muted:#94a3b8;}' +
      |    '*{box-sizing:border-box}body{margin:0;background:radial-gradient(circle at top right,rgba(56,189,248,.12),transparent 42%),radial-gradient(circle at top left,rgba(250,204,21,.10),transparent 38%),var(--bg);color:#eef2ff;font-family:system-ui,-apple-system,sans-serif;padding:16px;}' +
      |    '.wrap{max-width:740px;margin:0 auto;display:grid;gap:14px;}' +
      |    '.card{background:var(--card);border:1px solid var(--border);border-radius:16px;padding:16px;box-shadow:0 12px 30px rgba(0,0,0,.35);}' +
      |    '.hdr{display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap;}' +
      |    '.row{display:flex;justify-content:space-between;align-items:center;gap:10px;padding:7px 0;border-bottom:1px solid rgba(148,163,184,.12);font-size:13px;}' +
      |    '.row:last-child{border-bottom:none}' +
      |    '.badge{padding:4px 10px;border-radius:999px;font-weight:800;font-size:10.5px;letter-spacing:.4px;}' +
      |    '.ok{background:rgba(16,185,129,.16);color:var(--green);border:1px solid rgba(16,185,129,.55);}' +
      |    '.warn{background:rgba(250,204,21,.15);color:var(--gold);border:1px solid rgba(250,204,21,.5);}' +
      |    '.err{background:rgba(244,63,94,.16);color:var(--red);border:1px solid rgba(244,63,94,.55);}' +
      |    'h1{margin:0;font-size:17px;color:var(--gold);} h2{margin:0 0 8px;font-size:14px;color:var(--cyan);}' +
      |    '.muted{color:var(--muted);font-size:12px;line-height:1.45;margin:6px 0 0;}' +
      |    '.grid2{display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:10px;margin-top:8px;}' +
      |    'input,select{width:100%;border-radius:10px;padding:10px 12px;font-size:13px;margin-top:6px;background:#020617;color:#f8fafc;border:1px solid #334155;}' +
      |    'button{width:100%;border-radius:10px;padding:11px 14px;font-size:13px;margin-top:10px;background:var(--gold);color:#111827;border:none;font-weight:800;cursor:pointer;}' +
      |    'button.sec{background:#1e293b;color:var(--cyan);border:1px solid rgba(56,189,248,.4);}' +
      |    'button.danger{background:rgba(244,63,94,.2);color:var(--red);border:1px solid rgba(244,63,94,.5);}' +
      |    'button:disabled{opacity:.55;cursor:not-allowed}' +
      |    '.tabs{display:flex;gap:8px;flex-wrap:wrap;} .tab{width:auto;margin-top:0;padding:8px 12px;font-size:12px;background:#020617;color:var(--muted);border:1px solid #334155;}' +
      |    '.tab.active{background:var(--gold);color:#111827;border-color:var(--gold);}' +
      |    'pre{background:#020617;border:1px solid #1e293b;border-radius:10px;padding:10px;font-size:11.5px;overflow:auto;color:var(--cyan);white-space:pre-wrap;margin:10px 0 0;}' +
      |    '.hide{display:none}' +
      |    '</style></head><body><div class="wrap">' +
      |    '<div class="card"><div class="hdr"><div><h1>ARIYAN V5 SHIELD · BUILT-IN WEB ADMIN</h1>' +
      |    '<p class="muted">Pre-armed Serverless Gateway inside api/v5.js · Auto-synced with libariyan_shield.so Hidden Passport</p></div>' +
      |    '<span class="badge ' + (ready ? 'ok' : 'err') + '">' + (ready ? 'ARMED & READY' : 'SETUP NEEDED') + '</span></div></div>' +
      |    '<div class="card">' +
      |    '<div class="row"><span>Config Mode</span><strong>' + esc(cfg.configSource) + '</strong></div>' +
      |    '<div class="row"><span>Firebase Project</span><strong>' + esc(projectId) + '</strong></div>' +
      |    '<div class="row"><span>Firestore Database</span><strong>' + esc(dbId) + '</strong></div>' +
      |    '<div class="row"><span>Web Write-Back (Service Account)</span><span class="badge ' + (saConfigured ? 'ok' : 'warn') + '">' + (saConfigured ? 'FULL WRITE ENABLED' : 'READ DIAGNOSTICS ONLY') + '</span></div>' +
      |    '<div class="row"><span>Min Supported App</span><strong>V' + MIN_VERSION_CODE + '</strong></div>' +
      |    '</div>' +
      |    '<div id="loginCard" class="card"><h2>Admin Passport Login</h2>' +
      |    '<p class="muted">Copy "Web Admin Passport" from Android App Admin Panel -> Security and paste it here.</p>' +
      |    '<input id="sec" type="password" placeholder="Built-in Admin Passport (ARIYAN_ADMIN_SECRET)"/>' +
      |    '<button id="loginBtn">Unlock Built-in Web Console</button><pre id="loginErr" class="hide"></pre></div>' +
      |    '<div id="panelArea" class="hide">' +
      |    '<div class="card"><div class="hdr"><div class="tabs">' +
      |    '<button class="tab active" data-t="tStatus">Users & Cracks</button>' +
      |    '<button class="tab" data-t="tKeys">VIP Key Manager</button>' +
      |    '<button class="tab" data-t="tDevices">Device Shield</button>' +
      |    '<button class="tab" data-t="tConfig">App & Vault</button>' +
      |    '</div><button id="logoutBtn" class="tab" style="border-color:rgba(244,63,94,.45);color:#fb7185">Lock</button></div></div>' +
      |    '<div id="tStatus" class="card tabPane"><h2>Active Users, Persistent Device IDs & Crack Blocker</h2>' +
      |    '<div class="grid2"><input id="dev" placeholder="Inspect Device ID (64-hex)"/><input id="vip" placeholder="Inspect VIP Key ID"/></div>' +
      |    '<button id="btnRefresh">Refresh Live Status</button><pre id="outStatus">Loading...</pre></div>' +
      |    '<div id="tKeys" class="card tabPane hide"><h2>Create / Manage VIP Key (Server Write)</h2>' +
      |    '<p class="muted">' + (saConfigured ? 'Service Account active: changes sync straight to Firestore v5_vip_keys.' : 'Read-only mode: add FIREBASE_SERVICE_ACCOUNT_JSON in Vercel Env Vars to write directly from browser (Android App writes work without it).') + '</p>' +
      |    '<div class="grid2"><input id="kId" placeholder="Custom Key (optional e.g. ARIYAN-VIP-77)"/><input id="kDays" type="number" min="1" max="30" value="7" placeholder="Duration Days (1-30)"/></div>' +
      |    '<div class="grid2"><input id="kMax" type="number" value="1" placeholder="Max Devices (1-1000)"/><input id="kNote" placeholder="Note (optional)"/></div>' +
      |    '<button id="btnCreateKey">Create VIP Key</button><pre id="outKeys" class="hide"></pre></div>' +
      |    '<div id="tDevices" class="card tabPane hide"><h2>Block / Unblock Device Shield</h2>' +
      |    '<input id="blkId" placeholder="Target Device Shield ID (64-hex)"/><input id="blkReason" placeholder="Block reason (optional)"/>' +
      |    '<div class="grid2"><button id="btnBlockDev" class="danger">Block Device</button><button id="btnUnblockDev" class="sec">Unblock Device</button></div>' +
      |    '<pre id="outDevices" class="hide"></pre></div>' +
      |    '<div id="tConfig" class="card tabPane hide"><h2>Remote Config & Vault Passwords</h2>' +
      |    '<div class="grid2"><select id="cMaint"><option value="false">Maintenance: OFF</option><option value="true">Maintenance: ON</option></select>' +
      |    '<select id="cVipOnly"><option value="false">VIP-Only Launch: OFF</option><option value="true">VIP-Only Launch: ON</option></select></div>' +
      |    '<input id="cAnn" placeholder="Global Announcement Banner"/>' +
      |    '<input id="cUpd" placeholder="Force Update URL (https://...)"/>' +
      |    '<button id="btnSaveCfg" class="sec">Save Remote Config</button>' +
      |    '<hr style="border-color:rgba(148,163,184,.16);margin:14px 0"/>' +
      |    '<div class="grid2"><input id="vFree" type="password" placeholder="New File 1 (Free) Password"/><input id="vVip" type="password" placeholder="New File 2 (VIP) Password"/></div>' +
      |    '<button id="btnSaveVault">Seal & Sync Vault Passwords</button><pre id="outCfg" class="hide"></pre></div>' +
      |    '</div></div>' +
      |    '<script>(function(){' +
      |    'const SK="ariyan_v5_admin_sec";' +
      |    'const $=id=>document.getElementById(id);' +
      |    'function show(el,val){el.classList.remove("hide");el.textContent=typeof val==="string"?val:JSON.stringify(val,null,2);}' +
      |    'async function callOp(op,payload){' +
      |    'const sec=(sessionStorage.getItem(SK)||$("sec").value||"").trim();' +
      |    'const r=await fetch("?op="+encodeURIComponent(op),{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify(Object.assign({op,adminSecret:sec},payload||{}))});' +
      |    'const j=await r.json();if(!r.ok||!j.ok)throw new Error(j.error||("HTTP "+r.status));return j;}' +
      |    'async function refreshStatus(){show($("outStatus"),"Checking...");try{const j=await callOp("panel-status",{deviceId:$("dev").value.trim(),vipKeyId:$("vip").value.trim()});' +
      |    'if(j.globalConfig){$("cMaint").value=String(Boolean(j.globalConfig.maintenanceMode));$("cVipOnly").value=String(Boolean(j.globalConfig.vipOnlyLaunch));' +
      |    'if(j.globalConfig.announcement)$("cAnn").value=j.globalConfig.announcement;if(j.globalConfig.forceUpdateUrl)$("cUpd").value=j.globalConfig.forceUpdateUrl;}' +
      |    'show($("outStatus"),j);$("loginCard").classList.add("hide");$("panelArea").classList.remove("hide");}catch(e){show($("loginErr"),"Login Failed: "+e.message);$("panelArea").classList.add("hide");$("loginCard").classList.remove("hide");}}' +
      |    '$("loginBtn").onclick=async function(){const v=$("sec").value.trim();if(!v)return show($("loginErr"),"Passport required");sessionStorage.setItem(SK,v);await refreshStatus();};' +
      |    '$("logoutBtn").onclick=function(){sessionStorage.removeItem(SK);location.reload();};' +
      |    '$("btnRefresh").onclick=refreshStatus;' +
      |    'document.querySelectorAll(".tab[data-t]").forEach(btn=>{btn.onclick=function(){' +
      |    'document.querySelectorAll(".tab[data-t]").forEach(b=>b.classList.remove("active"));btn.classList.add("active");' +
      |    'document.querySelectorAll(".tabPane").forEach(p=>p.classList.add("hide"));$(btn.getAttribute("data-t")).classList.remove("hide");};});' +
      |    'async function runAct(action,data,outId){show($(outId),"Working...");try{const r=await callOp("panel-action",{action,data});show($(outId),r);}catch(e){show($(outId),"Error: "+e.message);}}' +
      |    '$("btnCreateKey").onclick=()=>runAct("create-vip-key",{keyId:$("kId").value.trim(),durationDays:Number($("kDays").value||7),maxUsers:Number($("kMax").value||1),note:$("kNote").value.trim()},"outKeys");' +
      |    '$("btnBlockDev").onclick=()=>runAct("block-device",{deviceId:$("blkId").value.trim(),blocked:true,reason:$("blkReason").value.trim()},"outDevices");' +
      |    '$("btnUnblockDev").onclick=()=>runAct("block-device",{deviceId:$("blkId").value.trim(),blocked:false,reason:""},"outDevices");' +
      |    '$("btnSaveCfg").onclick=()=>runAct("update-config",{maintenanceMode:$("cMaint").value==="true",vipOnlyLaunch:$("cVipOnly").value==="true",announcement:$("cAnn").value.trim(),forceUpdateUrl:$("cUpd").value.trim()},"outCfg");' +
      |    '$("btnSaveVault").onclick=()=>runAct("seal-passwords",{freePass:$("vFree").value.trim(),vipPass:$("vVip").value.trim()},"outCfg");' +
      |    'if(sessionStorage.getItem(SK)){refreshStatus();}' +
      |    '})();</script></body></html>';
      |}
      |
      |module.exports = async function handler(req, res) {
      |  res.setHeader('Cache-Control', 'no-store, no-cache, must-revalidate');
      |  const cfg = resolveRuntimeConfig();
      |  const { hmacSecret, requestPass, adminSecret, masterKey, allowedCertsRaw, configSource } = cfg;
      |
      |  if (req.method === 'GET') {
      |    const wantsJson = (req.query && req.query.format === 'json') ||
      |      !String((req.headers && req.headers.accept) || '').includes('text/html');
      |    if (!wantsJson) {
      |      res.setHeader('Content-Type', 'text/html; charset=utf-8');
      |      return res.status(200).send(renderBuiltInAdminHtml(cfg));
      |    }
      |    res.setHeader('Content-Type', 'application/json; charset=utf-8');
      |    return res.status(200).json({
      |      ok: true,
      |      service: 'ARIYAN_V5_SHIELD',
      |      minVersionCode: MIN_VERSION_CODE,
      |      secretsConfigured: Boolean(hmacSecret && requestPass && adminSecret && masterKey),
      |      masterKeyReady: Boolean(masterKey),
      |      serviceAccountWriteReady: Boolean((process.env.FIREBASE_SERVICE_ACCOUNT_JSON || '').trim()),
      |      configSource,
      |      projectId: (process.env.FIRESTORE_PROJECT_ID || DEFAULT_PROJECT_ID).trim(),
      |      dbId: (process.env.FIRESTORE_DB_ID || DEFAULT_DB_ID || '(default)').trim(),
      |      ts: Date.now(),
      |    });
      |  }
      |
      |  res.setHeader('Content-Type', 'application/json; charset=utf-8');
      |  if (req.method !== 'POST') {
      |    return res.status(405).json({ ok: false, error: 'Method not allowed' });
      |  }
      |
      |  if (!hmacSecret || !requestPass || !adminSecret || !masterKey) {
      |    return res.status(503).json({
      |      ok: false,
      |      masterKeyReady: Boolean(masterKey),
      |      configSource,
      |      error: 'Server environment secrets incomplete.',
      |    });
      |  }
      |
      |  let body;
      |  try {
      |    body = await parseJsonBody(req);
      |  } catch {
      |    return res.status(400).json({ ok: false, error: 'Invalid JSON body' });
      |  }
      |
      |  const op = String((req.query && req.query.op) || body.op || '').trim();
      |
      |  if (op === 'panel-status') {
      |    const suppliedAdmin = String(body.adminSecret || '').trim();
      |    if (!safeEqual(sha256Hex('ARIYAN_V5_ADMIN|' + suppliedAdmin), sha256Hex('ARIYAN_V5_ADMIN|' + adminSecret))) {
      |      return res.status(403).json({ ok: false, error: 'Admin passport mismatch' });
      |    }
      |    const globalDoc = await fetchFirestoreDoc('v5_app_config', 'global').catch(() => null);
      |    const vaultDoc = await fetchFirestoreDoc('v5_vercel_vault', 'secrets').catch(() => null);
      |    let vaultUnsealable = false;
      |    let vaultVersion = Number((vaultDoc && vaultDoc.vaultVersion) || 0);
      |    if (vaultDoc && vaultDoc.sealedVaultBlob) {
      |      try {
      |        const dec = unsealWithMaster(masterKey, String(vaultDoc.sealedVaultBlob));
      |        vaultUnsealable = Boolean(dec && (dec.freePass || dec.vipPass));
      |      } catch {
      |        vaultUnsealable = false;
      |      }
      |    }
      |    const lookupDeviceId = String(body.deviceId || '').trim();
      |    const blockedDoc = lookupDeviceId
      |      ? await fetchFirestoreDoc('v5_blocked_devices', lookupDeviceId).catch(() => null)
      |      : null;
      |    const lookupVipKey = String(body.vipKeyId || '').trim();
      |    const vipDoc = lookupVipKey
      |      ? await fetchFirestoreDoc('v5_vip_keys', lookupVipKey).catch(() => null)
      |      : null;
      |    const fsUsers = await listFirestoreDocs('v5_app_users', 200).catch(() => []);
      |    const fsBlocked = await listFirestoreDocs('v5_blocked_devices', 200).catch(() => []);
      |    const fsCracks = await listFirestoreDocs('v5_tamper_alerts', 100).catch(() => []);
      |    const mergedUsers = new Map();
      |    for (const u of fsUsers) {
      |      const id = String(u.deviceId || u._docId || '').trim();
      |      if (id) mergedUsers.set(id, { deviceId: id, deviceName: u.deviceName || 'Android Device', appVersion: u.appVersion || '5.0', vipActive: Boolean(u.vipActive), lastSeen: u.lastSeenAt || 0 });
      |    }
      |    for (const [id, u] of deviceRegistry.entries()) {
      |      mergedUsers.set(id, u);
      |    }
      |    const mergedBlocked = new Map();
      |    for (const b of fsBlocked) {
      |      const id = String(b.deviceId || b._docId || '').trim();
      |      if (id && b.blocked === true) mergedBlocked.set(id, { deviceId: id, deviceName: b.deviceName || 'Android Device', reason: b.reason || '', source: b.source || 'ADMIN' });
      |    }
      |    for (const [id, b] of blockedRegistry.entries()) {
      |      if (b.blocked) mergedBlocked.set(id, b); else mergedBlocked.delete(id);
      |    }
      |    const blockedList = Array.from(mergedBlocked.values());
      |    const crackList = fsCracks.length > 0 ? fsCracks.slice(0, 50) : crackRegistry.slice(0, 50);
      |    return res.status(200).json({
      |      ok: true,
      |      configSource,
      |      serviceAccountWriteReady: Boolean((process.env.FIREBASE_SERVICE_ACCOUNT_JSON || '').trim()),
      |      minVersionCode: MIN_VERSION_CODE,
      |      telemetry: {
      |        activeUsersCount: mergedUsers.size,
      |        blockedDevicesCount: blockedList.length,
      |        crackAttemptsCount: crackList.length,
      |        users: Array.from(mergedUsers.values()).slice(0, 50),
      |        blockedDevices: blockedList.slice(0, 50),
      |        crackAlerts: crackList,
      |      },
      |      globalConfig: globalDoc ? {
      |        vercelApiUrl: globalDoc.vercelApiUrl || '',
      |        tlsPinned: Boolean(globalDoc.vercelCertPins),
      |        freeVaultVersion: Number(globalDoc.freeVaultVersion || 0),
      |        vipVaultVersion: Number(globalDoc.vipVaultVersion || 0),
      |        maintenanceMode: Boolean(globalDoc.maintenanceMode),
      |        vipOnlyLaunch: Boolean(globalDoc.vipOnlyLaunch),
      |        announcement: globalDoc.announcement || '',
      |        forceUpdateUrl: globalDoc.forceUpdateUrl || '',
      |      } : null,
      |      vercelVault: {
      |        sealedPresent: Boolean(vaultDoc && vaultDoc.sealedVaultBlob),
      |        vaultVersion,
      |        masterKeyUnsealOk: vaultUnsealable,
      |      },
      |      deviceCheck: lookupDeviceId ? {
      |        deviceId: lookupDeviceId,
      |        blocked: Boolean((blockedDoc && blockedDoc.blocked === true) || (blockedRegistry.get(lookupDeviceId) && blockedRegistry.get(lookupDeviceId).blocked)),
      |        reason: blockedDoc ? (blockedDoc.reason || '') : ((blockedRegistry.get(lookupDeviceId) && blockedRegistry.get(lookupDeviceId).reason) || ''),
      |      } : null,
      |      vipKeyCheck: lookupVipKey ? {
      |        vipKeyId: lookupVipKey,
      |        exists: Boolean(vipDoc),
      |        active: Boolean(vipDoc && vipDoc.active === true && vipDoc.deleted !== true),
      |        usedCount: Number((vipDoc && vipDoc.usedCount) || 0),
      |        maxUsers: Number((vipDoc && vipDoc.maxUsers) || 1),
      |      } : null,
      |      ts: Date.now(),
      |    });
      |  }
      |
      |  if (op === 'panel-action') {
      |    const suppliedAdmin = String(body.adminSecret || '').trim();
      |    if (!safeEqual(sha256Hex('ARIYAN_V5_ADMIN|' + suppliedAdmin), sha256Hex('ARIYAN_V5_ADMIN|' + adminSecret))) {
      |      return res.status(403).json({ ok: false, error: 'Admin passport mismatch' });
      |    }
      |    const action = String(body.action || '').trim();
      |    const data = (body.data && typeof body.data === 'object') ? body.data : {};
      |    try {
      |      if (action === 'create-vip-key') {
      |        const days = Math.min(Math.max(Number(data.durationDays || 7), 1), 30);
      |        const maxUsers = Math.min(Math.max(Number(data.maxUsers || 1), 1), 1000);
      |        const rawKey = String(data.keyId || '').trim().replace(/[^a-zA-Z0-9_-]/g, '');
      |        const keyId = rawKey || ('ARIYAN-' + crypto.randomBytes(4).toString('hex').toUpperCase());
      |        const nowDate = new Date();
      |        await patchFirestoreDoc(['v5_vip_keys', keyId], {
      |          active: true,
      |          deleted: false,
      |          durationDays: days,
      |          durationHours: days * 24,
      |          maxUsers,
      |          usedCount: 0,
      |          used: false,
      |          note: String(data.note || '').slice(0, 120),
      |          createdAt: nowDate,
      |          updatedAt: nowDate,
      |        });
      |        return res.status(200).json({ ok: true, action, keyId, days, maxUsers });
      |      }
      |      if (action === 'block-device') {
      |        const devId = String(data.deviceId || '').trim().toLowerCase();
      |        if (!/^[a-f0-9]{64}$/.test(devId)) {
      |          return res.status(400).json({ ok: false, error: 'Valid 64-hex Device ID required' });
      |        }
      |        const blocked = Boolean(data.blocked);
      |        const nowDate = new Date();
      |        const reason = blocked ? String(data.reason || 'Blocked from Web Admin Console').slice(0, 180) : '';
      |        blockedRegistry.set(devId, { deviceId: devId, deviceName: 'Web-Admin-Managed', blocked, reason, source: 'ADMIN', updatedAt: Date.now() });
      |        await patchFirestoreDoc(['v5_blocked_devices', devId], {
      |          deviceId: devId,
      |          deviceName: 'Web-Admin-Managed',
      |          blocked,
      |          source: 'ADMIN',
      |          reason,
      |          blockedAt: nowDate,
      |          updatedAt: nowDate,
      |        }, ['deviceId', 'deviceName', 'blocked', 'source', 'reason', 'blockedAt', 'updatedAt']).catch(() => false);
      |        return res.status(200).json({ ok: true, action, deviceId: devId, blocked });
      |      }
      |      if (action === 'update-config') {
      |        await patchFirestoreDoc(['v5_app_config', 'global'], {
      |          maintenanceMode: Boolean(data.maintenanceMode),
      |          vipOnlyLaunch: Boolean(data.vipOnlyLaunch),
      |          announcement: String(data.announcement || '').slice(0, 280),
      |          forceUpdateUrl: String(data.forceUpdateUrl || '').slice(0, 480),
      |          updatedAt: new Date(),
      |        }, ['maintenanceMode', 'vipOnlyLaunch', 'announcement', 'forceUpdateUrl', 'updatedAt']);
      |        return res.status(200).json({ ok: true, action, saved: true });
      |      }
      |      if (action === 'seal-passwords') {
      |        const freePass = String(data.freePass || '').trim();
      |        const vipPass = String(data.vipPass || '').trim();
      |        if (!freePass || !vipPass) {
      |          return res.status(400).json({ ok: false, error: 'Both Free and VIP passwords required' });
      |        }
      |        const ver = Date.now();
      |        const sealed = sealWithMaster(masterKey, { freePass, vipPass, vaultVersion: ver });
      |        const okSave = await saveVercelVaultToFirestore(sealed, ver);
      |        if (!okSave) throw new Error('FIREBASE_SERVICE_ACCOUNT_JSON required to save vault');
      |        return res.status(200).json({ ok: true, action, vaultVersion: ver });
      |      }
      |      return res.status(400).json({ ok: false, error: 'Unknown panel action' });
      |    } catch (err) {
      |      return res.status(400).json({ ok: false, error: err.message || 'Action failed' });
      |    }
      |  }
      |
      |  const versionCode = Number(req.headers['x-ariyan-version'] || body.versionCode || 0);
      |  const ts = Number(req.headers['x-ariyan-ts'] || body.ts || 0);
      |  const nonce = String(req.headers['x-ariyan-nonce'] || body.nonce || '').trim();
      |  const sig = String(req.headers['x-ariyan-sig'] || '').trim();
      |
      |  if (!Number.isFinite(versionCode) || versionCode < MIN_VERSION_CODE) {
      |    return res.status(426).json({ ok: false, code: 'UPGRADE_V5', error: 'V5 or newer required' });
      |  }
      |  const now = Date.now();
      |  if (!Number.isFinite(ts) || Math.abs(now - ts) > MAX_CLOCK_SKEW_MS || nonce.length < 16) {
      |    return res.status(401).json({ ok: false, code: 'EXPIRED_NONCE', error: 'Expired or invalid timestamp/nonce' });
      |  }
      |  pruneNonces(now);
      |  if (usedNonces.has(nonce)) {
      |    return res.status(409).json({ ok: false, code: 'REPLAY', error: 'Replay detected' });
      |  }
      |  usedNonces.set(nonce, now + MAX_CLOCK_SKEW_MS);
      |
      |  if (op === 'verify') {
      |    const adminDigest = String(body.adminDigest || '');
      |    const reqPassDigest = String(body.requestPassDigest || '');
      |    const expectedCanon = 'V5_VERIFY|' + ts + '|' + nonce + '|' + adminDigest + '|' + reqPassDigest;
      |    if (!safeEqual(sig, hmacSha256Hex(hmacSecret, expectedCanon))) {
      |      return res.status(401).json({ ok: false, error: 'HMAC verification failed' });
      |    }
      |    const expectedAdminDigest = sha256Hex('ARIYAN_V5_ADMIN|' + adminSecret);
      |    if (!safeEqual(adminDigest, expectedAdminDigest)) {
      |      return res.status(403).json({ ok: false, error: 'Admin secret mismatch' });
      |    }
      |    const reqPassMatched = safeEqual(reqPassDigest, sha256Hex('ARIYAN_V5_REQ|' + requestPass));
      |    const serverTs = Date.now();
      |    const masterReady = masterKey.length >= 16;
      |    const respSig = hmacSha256Hex(
      |      hmacSecret,
      |      'V5_VERIFY_RESP|' + serverTs + '|' + nonce + '|' + masterReady + '|' + reqPassMatched,
      |    );
      |    return res.status(200).json({
      |      ok: true,
      |      nonce,
      |      serverTs,
      |      masterKeyReady: masterReady,
      |      requestPassMatched: reqPassMatched,
      |      configSource,
      |      sig: respSig,
      |    });
      |  }
      |
      |  if (op === 'seal-vault') {
      |    const vaultVersion = Number(body.vaultVersion || Date.now());
      |    const adminDigest = String(body.adminDigest || '');
      |    const expectedCanon = 'V5_SEAL|' + ts + '|' + nonce + '|' + adminDigest + '|' + vaultVersion;
      |    if (!safeEqual(sig, hmacSha256Hex(hmacSecret, expectedCanon))) {
      |      return res.status(401).json({ ok: false, error: 'HMAC verification failed' });
      |    }
      |    if (!safeEqual(adminDigest, sha256Hex('ARIYAN_V5_ADMIN|' + adminSecret))) {
      |      return res.status(403).json({ ok: false, error: 'Admin secret mismatch' });
      |    }
      |    let payload;
      |    try {
      |      const tKey = sha256Buf('ARIYAN_V5_SEAL_REQ|' + hmacSecret + '|' + adminSecret + '|' + nonce + '|' + ts);
      |      payload = JSON.parse(aesGcmDecrypt(tKey, body.iv, body.ct, body.tag, nonce + '|' + ts + '|SEAL'));
      |    } catch {
      |      return res.status(400).json({ ok: false, error: 'Unable to decrypt admin payload' });
      |    }
      |    const sealedVaultBlob = sealWithMaster(masterKey, {
      |      freePass: String(payload.freePass || ''),
      |      vipPass: String(payload.vipPass || ''),
      |      vaultVersion,
      |    });
      |    const savedToFirestore = await saveVercelVaultToFirestore(sealedVaultBlob, vaultVersion).catch(() => false);
      |    const respSig = hmacSha256Hex(
      |      hmacSecret,
      |      'V5_SEAL_RESP|' + nonce + '|' + vaultVersion + '|' + sha256Hex(sealedVaultBlob),
      |    );
      |    return res.status(200).json({
      |      ok: true,
      |      nonce,
      |      vaultVersion,
      |      sealedVaultBlob,
      |      savedToFirestore,
      |      sig: respSig,
      |    });
      |  }
      |
      |  if (op === 'unlock') {
      |    const deviceId = String(body.deviceId || '').trim();
      |    const mode = String(body.mode || 'FREE').trim().toUpperCase();
      |    const vipKeyId = String(body.vipKeyId || '').trim();
      |    const clientReqPass = String(body.requestPass || '').trim();
      |    const apkCertSha256 = String(body.apkCertSha256 || '').trim().toLowerCase();
      |
      |    if (!deviceId || (mode !== 'FREE' && mode !== 'VIP')) {
      |      return res.status(400).json({ ok: false, code: 'BAD_ARGS', error: 'Invalid unlock parameters' });
      |    }
      |    const expectedCanon = 'V5_UNLOCK|' + ts + '|' + nonce + '|' + deviceId + '|' + mode + '|' + vipKeyId + '|' + apkCertSha256 + '|' + clientReqPass;
      |    if (!safeEqual(sig, hmacSha256Hex(hmacSecret, expectedCanon))) {
      |      return res.status(401).json({ ok: false, code: 'BAD_SIG', error: 'Invalid HMAC signature' });
      |    }
      |    if (!safeEqual(clientReqPass, requestPass)) {
      |      return res.status(403).json({ ok: false, code: 'BAD_REQ_PASS', error: 'Invalid Request Gate password' });
      |    }
      |    const allowedCerts = allowedCertsRaw.split(',').map(s => s.trim().toLowerCase()).filter(Boolean);
      |    if (allowedCerts.length > 0 && (!apkCertSha256 || !allowedCerts.includes(apkCertSha256))) {
      |      return res.status(403).json({ ok: false, code: 'CERT_REJECTED', error: 'Re-signed APK rejected by server' });
      |    }
      |
      |    // 1. Authoritative server-side ban check
      |    try {
      |      const blockedDoc = await fetchFirestoreDoc('v5_blocked_devices', deviceId);
      |      if (blockedDoc && blockedDoc.blocked === true) {
      |        return res.status(403).json({
      |          ok: false,
      |          blocked: true,
      |          code: 'DEVICE_BLOCKED',
      |          error: blockedDoc.reason || 'Device permanently blocked by Admin.',
      |        });
      |      }
      |    } catch {
      |      // If Firestore REST read fails without SA, proceed only if VIP check below isn't bypassed
      |    }
      |
      |    // 2. Authoritative VIP license validation when VIP mode requested
      |    if (mode === 'VIP') {
      |      if (!vipKeyId) {
      |        return res.status(403).json({ ok: false, code: 'VIP_REQUIRED', error: 'VIP Key ID required' });
      |      }
      |      const vipDoc = await fetchFirestoreDoc('v5_vip_keys', vipKeyId).catch(() => null);
      |      if (!vipDoc || vipDoc.deleted === true || vipDoc.active !== true) {
      |        return res.status(403).json({ ok: false, code: 'VIP_REVOKED', error: 'VIP license inactive or deleted' });
      |      }
      |      const redemptionDoc = await fetchFirestoreDoc('v5_vip_keys', vipKeyId, 'redemptions', deviceId).catch(() => null);
      |      const legacySingleMatch = Number(vipDoc.maxUsers || 1) <= 1 && String(vipDoc.usedByDeviceId || '') === deviceId;
      |      if (!redemptionDoc && !legacySingleMatch) {
      |        return res.status(403).json({ ok: false, code: 'VIP_NOT_BOUND', error: 'VIP key not redeemed for this device' });
      |      }
      |      const rawDays = Number(vipDoc.durationDays || 0);
      |      const rawHours = Number(vipDoc.durationHours || 0);
      |      if (rawHours > 720 || rawDays > 30) {
      |        return res.status(403).json({
      |          ok: false,
      |          blocked: true,
      |          code: 'VIP_LIMIT_EXCEEDED',
      |          error: 'VIP license exceeds 30-day (720h) limit; device blocked.',
      |        });
      |      }
      |      const durationHours = rawHours > 0
      |        ? Math.min(Math.max(rawHours, 1), 720)
      |        : Math.min(Math.max(rawDays || 1, 1), 30) * 24;
      |      const redeemedMs = Number((redemptionDoc && redemptionDoc.redeemedAt) || vipDoc.redeemedAt || 0);
      |      if (redeemedMs > 0 && redeemedMs + durationHours * 3600_000 <= Date.now()) {
      |        return res.status(403).json({ ok: false, code: 'VIP_EXPIRED', error: 'VIP license expired' });
      |      }
      |    }
      |
      |    // 3. Read sealed secrets from Firestore v5_vercel_vault/secrets (or signed client vault fallback)
      |    let sealedBlob = String(body.sealedVaultBlob || '').trim();
      |    const vaultDoc = await fetchFirestoreDoc('v5_vercel_vault', 'secrets').catch(() => null);
      |    if (vaultDoc && vaultDoc.sealedVaultBlob) {
      |      sealedBlob = String(vaultDoc.sealedVaultBlob);
      |    }
      |    if (!sealedBlob) {
      |      return res.status(503).json({ ok: false, code: 'VAULT_EMPTY', error: 'Vault secrets not sealed on server yet' });
      |    }
      |
      |    let unsealed;
      |    try {
      |      unsealed = unsealWithMaster(masterKey, sealedBlob);
      |    } catch {
      |      return res.status(500).json({ ok: false, code: 'MASTER_UNSEAL_FAIL', error: 'Master key mismatch on vault' });
      |    }
      |    const selectedPass = mode === 'VIP' ? String(unsealed.vipPass || '') : String(unsealed.freePass || '');
      |    if (!selectedPass) {
      |      return res.status(404).json({ ok: false, code: 'SECRET_MISSING', error: 'Requested archive secret is empty' });
      |    }
      |
      |    // 4. Encrypt secret with ephemeral per-request AES-256-GCM key & sign response
      |    const ephKey = sha256Buf('ARIYAN_V5_RESP|' + hmacSecret + '|' + nonce + '|' + ts + '|' + deviceId);
      |    const env = aesGcmEncrypt(ephKey, selectedPass, nonce + '|' + ts + '|' + deviceId + '|' + mode);
      |    const serverTs = Date.now();
      |    const respSig = hmacSha256Hex(
      |      hmacSecret,
      |      'V5_UNLOCK_RESP|' + serverTs + '|' + nonce + '|' + deviceId + '|' + mode + '|' + env.iv + '|' + env.ct + '|' + env.tag,
      |    );
      |    return res.status(200).json({
      |      ok: true,
      |      nonce,
      |      serverTs,
      |      mode,
      |      iv: env.iv,
      |      ct: env.ct,
      |      tag: env.tag,
      |      sig: respSig,
      |    });
      |  }
      |
      |  if (op === 'report-crack') {
      |    const deviceId = String(body.deviceId || '').trim().toLowerCase();
      |    const deviceName = String(body.deviceName || 'Android Device').trim().slice(0, 64);
      |    const reason = String(body.reason || 'Tamper / crack attempt detected').trim().slice(0, 200);
      |    const appVersion = String(body.appVersion || '5.0').trim().slice(0, 24);
      |    const clientReqPass = String(body.requestPass || '').trim();
      |    if (!deviceId) {
      |      return res.status(400).json({ ok: false, code: 'BAD_ARGS', error: 'Device ID required' });
      |    }
      |    const expectedCanon = 'V5_CRACK_REPORT|' + ts + '|' + nonce + '|' + deviceId + '|' + clientReqPass;
      |    if (!safeEqual(sig, hmacSha256Hex(hmacSecret, expectedCanon))) {
      |      return res.status(401).json({ ok: false, code: 'BAD_SIG', error: 'Invalid HMAC signature' });
      |    }
      |    if (!safeEqual(clientReqPass, requestPass)) {
      |      return res.status(403).json({ ok: false, code: 'BAD_REQ_PASS', error: 'Invalid Request Gate password' });
      |    }
      |    const alertId = crypto.randomBytes(16).toString('hex');
      |    const nowDate = new Date();
      |    blockedRegistry.set(deviceId, { deviceId, deviceName, blocked: true, reason, source: 'TAMPER_SHIELD', updatedAt: Date.now() });
      |    crackRegistry.unshift({ alertId, deviceId, deviceName, reason, appVersion, source: 'TAMPER_SHIELD', ts: Date.now() });
      |    if (crackRegistry.length > 100) crackRegistry.length = 100;
      |    await patchFirestoreDoc(['v5_blocked_devices', deviceId], {
      |      deviceId,
      |      deviceName,
      |      blocked: true,
      |      source: 'TAMPER_SHIELD',
      |      reason,
      |      appVersion,
      |      blockedAt: nowDate,
      |      updatedAt: nowDate,
      |    }, ['deviceId', 'deviceName', 'blocked', 'source', 'reason', 'appVersion', 'blockedAt', 'updatedAt']).catch(() => false);
      |    await patchFirestoreDoc(['v5_tamper_alerts', alertId], {
      |      alertId,
      |      deviceId,
      |      deviceName,
      |      reason,
      |      source: 'TAMPER_SHIELD',
      |      appVersion,
      |      read: false,
      |      createdAt: nowDate,
      |      updatedAt: nowDate,
      |    }).catch(() => false);
      |    return res.status(200).json({ ok: true, blocked: true, alertId });
      |  }
      |
      |  if (op === 'verify-run') {
      |    const deviceId = String(body.deviceId || '').trim().toLowerCase();
      |    const deviceName = String(body.deviceName || 'Android Device').trim().slice(0, 64);
      |    const appVersion = String(body.appVersion || '5.0').trim().slice(0, 24);
      |    const mode = String(body.mode || 'FREE').trim().toUpperCase();
      |    const vipKeyId = String(body.vipKeyId || '').trim();
      |    const clientReqPass = String(body.requestPass || '').trim();
      |    const apkCertSha256 = String(body.apkCertSha256 || '').trim().toLowerCase();
      |    if (!deviceId || (mode !== 'FREE' && mode !== 'VIP')) {
      |      return res.status(400).json({ ok: false, code: 'BAD_ARGS', error: 'Invalid verification parameters' });
      |    }
      |    const expectedCanon = 'V5_RUN_GATE|' + ts + '|' + nonce + '|' + deviceId + '|' + mode + '|' + vipKeyId + '|' + apkCertSha256 + '|' + clientReqPass;
      |    if (!safeEqual(sig, hmacSha256Hex(hmacSecret, expectedCanon))) {
      |      return res.status(401).json({ ok: false, code: 'BAD_SIG', error: 'Invalid HMAC signature' });
      |    }
      |    if (!safeEqual(clientReqPass, requestPass)) {
      |      return res.status(403).json({ ok: false, code: 'BAD_REQ_PASS', error: 'Invalid Request Gate password' });
      |    }
      |    const allowedCerts = allowedCertsRaw.split(',').map(s => s.trim().toLowerCase()).filter(Boolean);
      |    if (allowedCerts.length > 0 && (!apkCertSha256 || !allowedCerts.includes(apkCertSha256))) {
      |      return res.status(403).json({ ok: false, blocked: true, code: 'CERT_REJECTED', error: 'Modified APK certificate rejected' });
      |    }
      |    const memBan = blockedRegistry.get(deviceId);
      |    if (memBan && memBan.blocked === true) {
      |      return res.status(403).json({ ok: false, blocked: true, code: 'DEVICE_BLOCKED', error: memBan.reason || 'Device blocked by server.' });
      |    }
      |    try {
      |      const blockedDoc = await fetchFirestoreDoc('v5_blocked_devices', deviceId);
      |      if (blockedDoc && blockedDoc.blocked === true) {
      |        blockedRegistry.set(deviceId, { deviceId, deviceName, blocked: true, reason: blockedDoc.reason || '', source: blockedDoc.source || 'ADMIN', updatedAt: Date.now() });
      |        return res.status(403).json({
      |          ok: false,
      |          blocked: true,
      |          code: 'DEVICE_BLOCKED',
      |          error: blockedDoc.reason || 'Device permanently blocked by Admin.',
      |        });
      |      }
      |    } catch {}
      |    if (mode === 'VIP') {
      |      if (!vipKeyId) {
      |        return res.status(403).json({ ok: false, code: 'VIP_REQUIRED', error: 'VIP Key ID required' });
      |      }
      |      const vipDoc = await fetchFirestoreDoc('v5_vip_keys', vipKeyId).catch(() => null);
      |      if (!vipDoc || vipDoc.deleted === true || vipDoc.active !== true) {
      |        return res.status(403).json({ ok: false, code: 'VIP_REVOKED', error: 'VIP license inactive or deleted' });
      |      }
      |      const redemptionDoc = await fetchFirestoreDoc('v5_vip_keys', vipKeyId, 'redemptions', deviceId).catch(() => null);
      |      const legacySingleMatch = Number(vipDoc.maxUsers || 1) <= 1 && String(vipDoc.usedByDeviceId || '') === deviceId;
      |      if (!redemptionDoc && !legacySingleMatch) {
      |        return res.status(403).json({ ok: false, code: 'VIP_NOT_BOUND', error: 'VIP key not redeemed for this device' });
      |      }
      |    }
      |    const prevUser = deviceRegistry.get(deviceId);
      |    deviceRegistry.set(deviceId, {
      |      deviceId,
      |      deviceName,
      |      appVersion,
      |      vipActive: mode === 'VIP',
      |      firstSeen: prevUser ? prevUser.firstSeen : Date.now(),
      |      lastSeen: Date.now(),
      |    });
      |    const nowDate = new Date();
      |    await patchFirestoreDoc(['v5_app_users', deviceId], {
      |      deviceId,
      |      deviceName,
      |      appVersion,
      |      vipActive: mode === 'VIP',
      |      lastSeenAt: nowDate,
      |    }, ['deviceId', 'deviceName', 'appVersion', 'vipActive', 'lastSeenAt']).catch(() => false);
      |    const serverTs = Date.now();
      |    const allowed = true;
      |    const blocked = false;
      |    const respSig = hmacSha256Hex(
      |      hmacSecret,
      |      'V5_RUN_GATE_RESP|' + serverTs + '|' + nonce + '|' + deviceId + '|' + allowed + '|' + blocked,
      |    );
      |    return res.status(200).json({
      |      ok: true,
      |      nonce,
      |      serverTs,
      |      allowed,
      |      blocked,
      |      activeUsersCount: deviceRegistry.size,
      |      blockedCount: blockedRegistry.size,
      |      crackAttemptsCount: crackRegistry.length,
      |      sig: respSig,
      |    });
      |  }
      |
      |  return res.status(400).json({ ok: false, error: 'Unknown operation' });
      |};
    """.trimMargin() + "\n"
  }
}
