// Uji API di runtime Workers lokal: npm i --no-save miniflare@3 && node functions/test/api.test.mjs
import { Miniflare } from "miniflare";
import { readFileSync } from "node:fs";
import assert from "node:assert/strict";

const root = new URL("..", import.meta.url).pathname;
const mf = new Miniflare({ modules: true, scriptPath: root + "src/worker.js", compatibilityDate: "2026-01-01", d1Databases: ["DB"], bindings: { ADMIN_KEY: "kunci-uji" } });
const db = await mf.getD1Database("DB");
for (const sql of readFileSync(root + "schema.sql", "utf8").split(";").map((s) => s.trim()).filter(Boolean)) await db.prepare(sql).run();

const call = (path, init = {}) => mf.dispatchFetch("http://api.test" + path, init);
const admin = { "x-admin-key": "kunci-uji" };
const post = (path, body, headers = {}) => call(path, { method: "POST", headers: { "content-type": "application/json", ...headers }, body: JSON.stringify(body) });

assert.equal((await (await call("/v1/config")).json()).firebaseApiKey, "");
assert.equal((await (await call("/v1/catalog")).json()).sounds.length, 0);

// unggah 2 MB (diuji pemecahan potongan)
const wav = new Uint8Array(2 * 1024 * 1024);
wav.set(new TextEncoder().encode("RIFF0000WAVE"));
wav[wav.length - 1] = 7;
const upload = async (bytes, meta) => {
  const form = new FormData();
  form.append("metadata", JSON.stringify(meta));
  form.append("file", new Blob([bytes]), "a.wav");
  const req = new Request("http://x", { method: "POST", body: form });
  return call("/v1/submissions", { method: "POST", headers: { "content-type": req.headers.get("content-type"), "x-device-id": "hp1" }, body: new Uint8Array(await req.arrayBuffer()) });
};
assert.equal((await upload(wav, { title: "Tes" })).status, 400, "tanpa pernyataan hak ditolak");
assert.equal((await upload(new Uint8Array(100), { title: "x", rightsDeclaration: true })).status, 400, "bukan audio ditolak");
const created = await upload(wav, { title: "Tes", tags: "a, b", rightsDeclaration: true, duration: 1.5 });
assert.equal(created.status, 201);
const { id } = await created.json();

assert.equal((await call(`/v1/preview/${id}`)).status, 404, "belum disetujui");
assert.equal((await call("/v1/admin/stats")).status, 401);
assert.equal((await call("/v1/admin/stats", { headers: { "x-admin-key": "salah" } })).status, 401);
const pending = (await (await call("/v1/admin/submissions", { headers: admin })).json()).items;
assert.equal(pending.length, 1);
assert.equal((await (await call(pending[0].previewUrl.replace("http://api.test", ""))).arrayBuffer()).byteLength, wav.length);

assert.equal((await post(`/v1/admin/submissions/${id}`, { action: "approve" }, admin)).status, 200);
assert.equal((await (await call("/v1/catalog")).json()).sounds[0].soundId, id);
const ranged = await call(`/v1/preview/${id}`, { headers: { range: `bytes=${wav.length - 1}-` } });
assert.equal(ranged.status, 206);
assert.equal(new Uint8Array(await ranged.arrayBuffer())[0], 7);
const { url } = await (await call(`/v1/download/${id}`)).json();
assert.equal((await call(url.replace("http://api.test", ""))).status, 200);
assert.equal((await call(`/v1/file/${id}?exp=9999999999&sig=palsu`)).status, 403);

assert.equal((await post("/v1/reports", { soundId: id, reason: "Hak cipta" })).status, 201);
assert.equal((await (await call("/v1/admin/reports", { headers: admin })).json()).items.length, 1);
assert.equal((await post("/v1/admin/announcements", { title: "Halo", body: "isi" }, admin)).status, 200);
assert.equal((await post("/v1/admin/categories", { name: "Suara Pasar" }, admin)).status, 200);
assert.equal((await post(`/v1/admin/sounds/${id}`, { hidden: true }, admin)).status, 200);
const cat = await (await call("/v1/catalog")).json();
assert.equal(cat.sounds.length, 0);
assert.equal(cat.announcements[0].title, "Halo");
assert.equal(cat.categories[0].categoryId, "suara-pasar");
assert.equal((await post("/v1/downloads", { soundId: "sfx001" })).status, 201);
assert.equal((await post("/v1/crash", { log: "x" })).status, 201);
assert.equal((await (await call("/v1/admin/stats", { headers: admin })).json()).downloads, 1);

await mf.dispose();
console.log("SEMUA UJI API LULUS");
