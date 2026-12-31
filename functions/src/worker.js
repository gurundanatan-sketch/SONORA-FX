// SONORA FX API - Cloudflare Workers + D1 (R2 opsional lewat binding AUDIO).
// Rahasia: ADMIN_KEY. Variabel opsional: FIREBASE_API_KEY, FIREBASE_PROJECT_ID.
const MAX_FILE = 5 * 1024 * 1024;
const CHUNK = 900 * 1024;

const json = (data, status = 200) => new Response(JSON.stringify(data), {
  status, headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
});
const fail = (status, message) => json({ error: message }, status);
const now = () => new Date().toISOString();
const text = (v, max) => String(v ?? "").trim().slice(0, max);
const all = async (q) => (await q.all()).results;

async function hmac(key, message) {
  const k = await crypto.subtle.importKey("raw", new TextEncoder().encode(key), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const sig = await crypto.subtle.sign("HMAC", k, new TextEncoder().encode(message));
  return [...new Uint8Array(sig)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function same(a, b) {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

async function signedUrl(env, origin, id, seconds) {
  const exp = Math.floor(Date.now() / 1000) + seconds;
  return `${origin}/v1/file/${id}?exp=${exp}&sig=${await hmac(env.ADMIN_KEY, `${id}.${exp}`)}`;
}

/** Batas permintaan per kunci dalam satu jendela waktu. */
async function limited(env, key, max, seconds) {
  const t = Math.floor(Date.now() / 1000);
  await env.DB.prepare("DELETE FROM rate WHERE at < ?").bind(t - 86400).run();
  const row = await env.DB.prepare("SELECT COUNT(*) AS c FROM rate WHERE k = ? AND at > ?").bind(key, t - seconds).first();
  if (row.c >= max) return true;
  await env.DB.prepare("INSERT INTO rate (k, at) VALUES (?, ?)").bind(key, t).run();
  return false;
}

export function detectFormat(bytes) {
  const s = (a, b) => String.fromCharCode(...bytes.slice(a, b));
  if (s(0, 4) === "RIFF" && s(8, 12) === "WAVE") return ["WAV", "audio/wav"];
  if (s(0, 4) === "OggS") return ["OGG", "audio/ogg"];
  if (s(0, 3) === "ID3" || (bytes[0] === 0xff && (bytes[1] & 0xe0) === 0xe0)) return ["MP3", "audio/mpeg"];
  return null;
}

async function saveFile(env, id, bytes) {
  if (env.AUDIO) return env.AUDIO.put(id, bytes);
  const statements = [];
  for (let i = 0, n = 0; i < bytes.length; i += CHUNK, n++) {
    statements.push(env.DB.prepare("INSERT INTO chunks (id, n, data) VALUES (?, ?, ?)").bind(id, n, bytes.slice(i, i + CHUNK).buffer));
  }
  for (const s of statements) await s.run();
}

async function loadFile(env, id) {
  if (env.AUDIO) {
    const o = await env.AUDIO.get(id);
    return o ? new Uint8Array(await o.arrayBuffer()) : null;
  }
  const rows = await all(env.DB.prepare("SELECT data FROM chunks WHERE id = ? ORDER BY n").bind(id));
  if (!rows.length) return null;
  const parts = rows.map((r) => new Uint8Array(r.data));
  const out = new Uint8Array(parts.reduce((a, p) => a + p.length, 0));
  let at = 0;
  for (const p of parts) { out.set(p, at); at += p.length; }
  return out;
}

async function deleteFile(env, id) {
  if (env.AUDIO) return env.AUDIO.delete(id);
  await env.DB.prepare("DELETE FROM chunks WHERE id = ?").bind(id).run();
}

async function serve(env, request, sub) {
  const bytes = await loadFile(env, sub.id);
  if (!bytes) return fail(404, "File tidak ditemukan");
  const headers = { "content-type": sub.mime, "accept-ranges": "bytes" };
  const m = /^bytes=(\d+)-(\d*)$/.exec(request.headers.get("range") || "");
  if (m) {
    const start = Number(m[1]);
    const end = Math.min(m[2] ? Number(m[2]) : bytes.length - 1, bytes.length - 1);
    if (start > end) return new Response(null, { status: 416, headers: { "content-range": `bytes */${bytes.length}` } });
    headers["content-range"] = `bytes ${start}-${end}/${bytes.length}`;
    return new Response(bytes.slice(start, end + 1), { status: 206, headers });
  }
  return new Response(bytes, { headers });
}

async function firebaseUser(env, request) {
  const token = (request.headers.get("authorization") || "").replace(/^Bearer /, "");
  if (!token) return null;
  const r = await fetch(`https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=${env.FIREBASE_API_KEY}`, {
    method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ idToken: token }),
  });
  if (!r.ok) return null;
  return (await r.json()).users?.[0]?.localId || null;
}

const publicSound = (s, origin) => ({
  soundId: s.id, title: s.title, description: s.description, categoryId: s.categoryId,
  tags: JSON.parse(s.tags || "[]"), duration: s.duration, format: s.format, fileSize: s.fileSize,
  url: `${origin}/v1/preview/${s.id}`, creator: "Kontributor", licenseId: s.licenseId, createdAt: s.createdAt, popularity: 500,
});

async function catalog(env, origin) {
  const db = env.DB;
  const sounds = await all(db.prepare("SELECT * FROM submissions WHERE status = 'approved' AND hidden = 0 ORDER BY createdAt DESC LIMIT 2000"));
  const hidden = await all(db.prepare("SELECT soundId FROM hidden"));
  const news = await all(db.prepare("SELECT * FROM announcements ORDER BY id DESC LIMIT 20"));
  const categories = await all(db.prepare("SELECT * FROM categories ORDER BY sortOrder"));
  const banner = await db.prepare("SELECT value FROM meta WHERE key = 'banner'").first();
  return json({
    categories, sounds: sounds.map((s) => publicSound(s, origin)), hidden: hidden.map((h) => h.soundId),
    announcements: news.map((a) => ({ id: String(a.id), title: a.title, body: a.body, date: a.createdAt })),
    banner: banner?.value || "",
  });
}

async function submit(env, request, device, isAdmin, ip) {
  if (await env.DB.prepare("SELECT 1 FROM suspended WHERE device = ?").bind(device).first()) return fail(403, "Perangkat ini diblokir dari mengunggah");
  let uid = "";
  if (!isAdmin) {
    if (env.FIREBASE_API_KEY) {
      uid = await firebaseUser(env, request);
      if (!uid) return fail(401, "Masuk akun dulu untuk mengunggah");
    }
    if (await limited(env, `submit:${ip}`, 5, 3600)) return fail(429, "Terlalu banyak unggahan. Coba lagi nanti");
    const queue = await env.DB.prepare("SELECT COUNT(*) AS c FROM submissions WHERE status = 'pending'").first();
    if (queue.c >= 50) return fail(429, "Antrean moderasi penuh. Coba lagi nanti");
  }
  if (Number(request.headers.get("content-length") || 0) > MAX_FILE + 100000) return fail(413, "File terlalu besar (maksimal 5 MB)");
  const form = await request.formData();
  const file = form.get("file");
  let meta;
  try { meta = JSON.parse(form.get("metadata")); } catch { return fail(400, "Metadata tidak valid"); }
  if (!file || typeof file === "string") return fail(400, "File audio wajib ada");
  if (file.size > MAX_FILE) return fail(413, "File terlalu besar (maksimal 5 MB)");
  if (meta.rightsDeclaration !== true) return fail(400, "Pernyataan hak wajib disetujui");
  const title = text(meta.title, 80);
  if (!title) return fail(400, "Judul wajib diisi");
  const bytes = new Uint8Array(await file.arrayBuffer());
  const kind = detectFormat(bytes);
  if (!kind) return fail(400, "Format harus WAV, MP3, atau OGG");
  const id = "u" + crypto.randomUUID().replace(/-/g, "").slice(0, 16);
  const tags = text(meta.tags, 200).split(",").map((t) => t.trim()).filter(Boolean).slice(0, 15);
  const status = isAdmin ? "approved" : "pending";
  await saveFile(env, id, bytes);
  await env.DB.prepare(
    "INSERT INTO submissions (id,title,description,tags,categoryId,licenseId,proof,device,uid,status,format,mime,fileSize,duration,createdAt) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
  ).bind(id, title, text(meta.description, 500), JSON.stringify(tags), text(meta.categoryId, 40) || "other",
    ["cc0", "by", "personal"].includes(meta.licenseId) ? meta.licenseId : "personal", text(meta.proof, 500), device, uid,
    status, kind[0], kind[1], bytes.length, Math.max(0, Number(meta.duration) || 0), now()).run();
  if (isAdmin) await audit(env, `unggah ${id} ${title}`);
  return json({ id, status }, 201);
}

const audit = (env, action) => env.DB.prepare("INSERT INTO audit (action, createdAt) VALUES (?, ?)").bind(action, now()).run();

async function admin(env, request, path, origin, body) {
  const db = env.DB;
  const count = async (sql) => (await db.prepare(sql).first()).c;
  if (request.method === "GET") {
    if (path === "stats") return json({
      sounds: await count("SELECT COUNT(*) AS c FROM submissions WHERE status='approved' AND hidden=0"),
      pending: await count("SELECT COUNT(*) AS c FROM submissions WHERE status='pending'"),
      reports: await count("SELECT COUNT(*) AS c FROM reports WHERE status='open'"),
      downloads: await count("SELECT COUNT(*) AS c FROM downloads"),
      devices: await count("SELECT COUNT(DISTINCT device) AS c FROM downloads"),
      crashes: await count("SELECT COUNT(*) AS c FROM crashes"),
    });
    if (path === "submissions") {
      const rows = await all(db.prepare("SELECT * FROM submissions WHERE status='pending' ORDER BY createdAt LIMIT 50"));
      const items = [];
      for (const s of rows) items.push({ ...s, previewUrl: await signedUrl(env, origin, s.id, 3600) });
      return json({ items });
    }
    if (path === "reports") return json({ items: await all(db.prepare("SELECT *, createdAt AS date FROM reports WHERE status='open' ORDER BY id DESC LIMIT 50")) });
    if (path === "audit") return json({ items: await all(db.prepare("SELECT action, createdAt AS date FROM audit ORDER BY id DESC LIMIT 50")) });
    if (path === "crashes") return json({ items: await all(db.prepare("SELECT * FROM crashes ORDER BY id DESC LIMIT 20")) });
    return fail(404, "Tidak ditemukan");
  }
  if (request.method !== "POST") return fail(405, "Metode tidak didukung");
  let m;
  if ((m = /^submissions\/(\w+)$/.exec(path))) {
    if (!["approve", "reject"].includes(body.action)) return fail(400, "Tindakan tidak dikenal");
    const status = body.action === "approve" ? "approved" : "rejected";
    await db.prepare("UPDATE submissions SET status = ?, note = ? WHERE id = ?").bind(status, text(body.note, 300), m[1]).run();
    if (status === "rejected") await deleteFile(env, m[1]);
  } else if ((m = /^reports\/(\d+)$/.exec(path))) {
    await db.prepare("UPDATE reports SET status='resolved' WHERE id = ?").bind(Number(m[1])).run();
  } else if (path === "announcements") {
    if (!text(body.title, 100)) return fail(400, "Judul wajib diisi");
    await db.prepare("INSERT INTO announcements (title, body, createdAt) VALUES (?,?,?)").bind(text(body.title, 100), text(body.body, 1000), now()).run();
  } else if (path === "banner") {
    await db.prepare("INSERT OR REPLACE INTO meta (key, value) VALUES ('banner', ?)").bind(text(body.text, 160)).run();
  } else if (path === "categories") {
    const name = text(body.name, 40);
    const slug = name.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");
    if (!slug) return fail(400, "Nama kategori tidak valid");
    await db.prepare("INSERT OR REPLACE INTO categories (categoryId,name,nameEn,sortOrder) VALUES (?,?,?,99)").bind(slug, name, text(body.nameEn, 40) || name).run();
  } else if ((m = /^sounds\/(\w+)$/.exec(path))) {
    if (body.hidden === true) {
      await db.prepare("INSERT OR IGNORE INTO hidden (soundId) VALUES (?)").bind(m[1]).run();
      await db.prepare("UPDATE submissions SET hidden = 1 WHERE id = ?").bind(m[1]).run();
    } else {
      await db.prepare("UPDATE submissions SET title = COALESCE(?, title), licenseId = COALESCE(?, licenseId) WHERE id = ?")
        .bind(text(body.title, 80) || null, text(body.licenseId, 20) || null, m[1]).run();
    }
  } else if (path === "suspend") {
    await db.prepare("INSERT OR IGNORE INTO suspended (device) VALUES (?)").bind(text(body.device, 64)).run();
  } else {
    return fail(404, "Tidak ditemukan");
  }
  await audit(env, `${path} ${JSON.stringify(body).slice(0, 200)}`);
  return json({ ok: true });
}

export default {
  async fetch(request, env) {
    try {
      const url = new URL(request.url);
      const { pathname: p, origin } = url;
      const ip = request.headers.get("cf-connecting-ip") || "local";
      const device = text(request.headers.get("x-device-id"), 64) || ip;
      const key = request.headers.get("x-admin-key") || "";
      const isAdmin = !!env.ADMIN_KEY && same(key, env.ADMIN_KEY);
      if (key && !isAdmin) {
        if (await limited(env, `badkey:${ip}`, 10, 900)) return fail(429, "Terlalu banyak percobaan");
        return fail(401, "Kunci admin salah");
      }
      const get = request.method === "GET";
      const post = request.method === "POST";
      let m;

      if (get && p === "/") return json({ name: "SONORA FX API", ok: true });
      if (get && p === "/v1/config") return json({ firebaseApiKey: env.FIREBASE_API_KEY || "", firebaseProjectId: env.FIREBASE_PROJECT_ID || "" });
      if (get && p === "/v1/catalog") return await catalog(env, origin);
      if (get && (m = /^\/v1\/preview\/(\w+)$/.exec(p))) {
        const s = await env.DB.prepare("SELECT id, mime FROM submissions WHERE id = ? AND status='approved' AND hidden=0").bind(m[1]).first();
        return s ? await serve(env, request, s) : fail(404, "Tidak ditemukan");
      }
      if (get && (m = /^\/v1\/download\/(\w+)$/.exec(p))) {
        if (await limited(env, `dl:${ip}`, 60, 3600)) return fail(429, "Batas unduhan per jam tercapai");
        const s = await env.DB.prepare("SELECT id FROM submissions WHERE id = ? AND status='approved' AND hidden=0").bind(m[1]).first();
        return s ? json({ url: await signedUrl(env, origin, s.id, 600) }) : fail(404, "Tidak ditemukan");
      }
      if (get && (m = /^\/v1\/file\/(\w+)$/.exec(p))) {
        const exp = Number(url.searchParams.get("exp"));
        const sig = url.searchParams.get("sig") || "";
        if (!env.ADMIN_KEY || !exp || exp < Date.now() / 1000 || !same(sig, await hmac(env.ADMIN_KEY, `${m[1]}.${exp}`))) return fail(403, "Tautan kedaluwarsa");
        const s = await env.DB.prepare("SELECT id, mime FROM submissions WHERE id = ?").bind(m[1]).first();
        return s ? await serve(env, request, s) : fail(404, "Tidak ditemukan");
      }
      if (p === "/v1/submissions" && post) return await submit(env, request, device, isAdmin, ip);
      if (p === "/v1/submissions/mine" && get) {
        const items = await all(env.DB.prepare("SELECT id, title, status, note, createdAt AS date FROM submissions WHERE device = ? ORDER BY createdAt DESC LIMIT 30").bind(device));
        return json({ items });
      }

      let body = {};
      if (post) {
        const raw = await request.text();
        if (raw.length > 10000) return fail(413, "Permintaan terlalu besar");
        try { body = raw ? JSON.parse(raw) : {}; } catch { return fail(400, "JSON tidak valid"); }
      }
      if (p.startsWith("/v1/admin/")) return isAdmin ? await admin(env, request, p.slice(10), origin, body) : fail(401, "Kunci admin diperlukan");
      if (post && p === "/v1/reports") {
        if (await limited(env, `report:${ip}`, 10, 3600)) return fail(429, "Terlalu banyak laporan");
        await env.DB.prepare("INSERT INTO reports (soundId,reason,details,device,createdAt) VALUES (?,?,?,?,?)")
          .bind(text(body.soundId, 40), text(body.reason, 60), text(body.details, 1000), device, now()).run();
        return json({ ok: true }, 201);
      }
      if (post && p === "/v1/downloads") {
        if (await limited(env, `count:${ip}`, 200, 3600)) return json({ ok: true });
        await env.DB.prepare("INSERT INTO downloads (soundId,device,createdAt) VALUES (?,?,?)").bind(text(body.soundId, 40), device, now()).run();
        return json({ ok: true }, 201);
      }
      if (post && p === "/v1/crash") {
        if (await limited(env, `crash:${ip}`, 5, 3600)) return json({ ok: true });
        await env.DB.prepare("INSERT INTO crashes (log,version,android,createdAt) VALUES (?,?,?,?)")
          .bind(text(body.log, 4000), text(body.version, 20), text(body.android, 10), now()).run();
        return json({ ok: true }, 201);
      }
      return fail(404, "Tidak ditemukan");
    } catch (e) {
      console.error(e);
      return fail(500, "Kesalahan server");
    }
  },
};
