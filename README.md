# SONORA FX
The Ultimate Sound Effects Library. Aplikasi Android native (Kotlin + Jetpack Compose).

## Unduh
Versi terbaru: https://github.com/gurundanatan-sketch/SONORA-FX/releases/latest

## Isi repo
| Folder | Isi |
|---|---|
| `app/` | Layar, navigasi, pembaruan aplikasi |
| `core/data` | Katalog, pencarian, Room, DataStore, API, Firebase |
| `core/player` | Media3/ExoPlayer, sesi media, papan suara |
| `core/download` | Unduhan dengan WorkManager |
| `core/design` | Tema dan komponen |
| `functions/` | API Cloudflare Workers + D1 |
| `docs/` | Aturan Firestore, catatan rilis, sidik jari tanda tangan |
| `tools/` | Pembuat 108 suara demo (CC0) |

## Arsitektur
Aplikasi -> HTTPS -> Cloudflare Worker (`sonora-fx-api`) -> D1 (metadata, kiriman, laporan) dan R2 (opsional, audio).
Identitas, favorit, dan koleksi akun: Firebase Authentication + Cloud Firestore (REST).

## API
Publik: `GET /v1/config`, `/v1/catalog`, `/v1/preview/:id`, `/v1/download/:id` (tautan 10 menit), `POST /v1/submissions`, `GET /v1/submissions/mine`, `POST /v1/reports|downloads|crash`.
Admin (header `X-Admin-Key`): `GET /v1/admin/stats|submissions|reports|audit|crashes`, `POST /v1/admin/submissions/:id|reports/:id|announcements|banner|categories|sounds/:id|suspend`.

## Build dan tanda tangan
GitHub Actions membangun setiap push ke `main`. Tambahkan secret `SONORA_SIGNING` (dari file kunci pribadi) di Settings > Secrets and variables > Actions.
Dengan secret itu, APK dan AAB ditandatangani dengan kunci yang sama dan terbit sebagai rilis, sehingga versi baru menimpa versi lama.
Jangan pernah mengganti atau kehilangan kunci tersebut.

Termux (mengirim perubahan):
```
pkg install git
git clone https://github.com/gurundanatan-sketch/SONORA-FX
cd SONORA-FX
git add -A && git commit -m "perubahan" && git push
```

## Mengaktifkan akun (Firebase)
1. Buat proyek Firebase, aktifkan Authentication (Email/Password) dan Firestore.
2. Tempel `docs/firestore.rules` di Firestore > Rules.
3. Isi variabel Worker `FIREBASE_API_KEY` dan `FIREBASE_PROJECT_ID`. APK tidak perlu dibangun ulang.

## R2
Aktifkan R2 di dashboard Cloudflare, buat bucket `sonora-fx-audio`, lalu pasang binding `AUDIO` (lihat `functions/wrangler.toml`). Pindahkan file lama sebelum mengganti bila sudah ada kiriman.

## Belum termasuk
- Pembayaran paket berbayar (harga belum ditentukan; semua gratis).
- Firebase Crashlytics/Analytics: diganti laporan crash sederhana ke server.
- Rilis Google Play: hapus izin `REQUEST_INSTALL_PACKAGES` dan pembaruan mandiri dulu, karena Play tidak mengizinkannya.

## Daftar tes di HP
TalkBack di semua layar, putar/jeda dan geser posisi, unduh lalu buka di Download/SONORA FX, mode pesawat, unggah dan moderasi, pasang versi baru menimpa versi lama.
