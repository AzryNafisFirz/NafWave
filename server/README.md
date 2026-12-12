# NafWave Server

Folder `server/` di repo NafWave. Semua perintah di bawah dijalankan dari folder ini.

Server untuk aplikasi NafWave: akun, rating lagu, komentar, teman, chat, catatan dengar (streak, badge, recap), dan playlist publik. Pengganti Supabase, dibuat ringan untuk dijalankan di HP lewat Termux. Satu file (`server.js`), tanpa dependensi, data di satu file SQLite.

Butuh Node.js 22.13 atau lebih baru (SQLite bawaan Node).

## Menjalankan di HP (Termux)

Pasang Termux dari **F-Droid** atau GitHub (versi Play Store sudah usang).

```bash
pkg install -y git
git clone https://github.com/AzryNafisFirz/NafWave
cd NafWave/server
bash scripts/termux-setup.sh   # sekali saja
bash scripts/start.sh tunnel
```

Perintah terakhir menjalankan server dan terowongan Cloudflare. Cari baris seperti `https://xxxx-xxxx.trycloudflare.com` di layar. Tempel alamat itu di NafWave: **Setelan > Server**.

Alamat `trycloudflare.com` **berubah tiap dijalankan ulang**, jadi ubah lagi di Setelan setelah restart. Untuk alamat tetap, pakai terowongan bernama Cloudflare (butuh domain di Cloudflare).

Uji di HP yang sama tanpa terowongan: jalankan `bash scripts/start.sh`, lalu isi `http://127.0.0.1:8080` di Setelan > Server.

### Agar tidak mati sendiri
- Setelan Android > Aplikasi > Termux > Baterai > **Tanpa batasan**.
- Tarik notifikasi Termux, ketuk **Acquire wakelock** (skrip sudah mencoba otomatis).
- Biarkan HP tercolok dan terhubung wifi. Lepas casing/hindari panas.
- Opsional: pasang **Termux:Boot** dan salin `scripts/boot.sh` ke `~/.termux/boot/nafwave.sh`.

## Pengaturan (variabel lingkungan)

| Nama | Bawaan | Fungsi |
|---|---|---|
| `PORT` | 8080 | Port server |
| `HOST` | 0.0.0.0 | Alamat dengar |
| `DATA_DIR` | `./data` | Lokasi database dan kunci rahasia |
| `SECRET` | dibuat otomatis di `data/secret` | Kunci penanda token |

## Data dan cadangan

Semua data ada di folder `data/`. Jangan dibagikan: `data/secret` adalah kunci token. Cadangan:

```bash
npm run backup   # simpan 7 cadangan terakhir di backups/
```

Salin folder `backups/` ke tempat lain (mis. Google Drive) secara berkala. Kalau HP hilang, data ikut hilang.

## Pembaruan

```bash
bash scripts/update.sh
```

## API singkat

Semua jalur (kecuali `/health` dan `/auth/*`) butuh header `Authorization: Bearer <access_token>`. Galat berbentuk `{"error":"pesan"}`.

- `POST /auth/signup`, `/auth/login`, `/auth/refresh`, `/auth/logout`
- `GET /rating`, `/my-rating`; `PUT /rating`
- `GET|POST /comments`, `DELETE /comments/:id`
- `GET /users?q=`; `GET|POST /friendships`, `POST /friendships/:id/accept`, `DELETE /friendships/:id`
- `GET|POST /messages`
- `POST /plays`; `GET /stats`, `/progress`, `/recap`, `/auto-playlist`
- `PUT|DELETE|GET /playlists`, `/playlists/mine`, `/playlists/:id/songs|rating|my-rating`

## Keamanan

- Kata sandi disimpan dengan scrypt; token berumur 1 jam, token pembaruan 90 hari dan dirotasi.
- Ada pembatas percobaan masuk dan daftar.
- Server hanya bicara HTTP biasa; **selalu pakai terowongan HTTPS** untuk akses dari luar rumah.
- Tidak ada konfirmasi email atau pemulihan kata sandi. Pengguna yang lupa sandi harus dihapus manual dari database.

## Tes

```bash
npm test
```

Lisensi GPL-3.0-or-later.
