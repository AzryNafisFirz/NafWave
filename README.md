# NafWave (Tahap 6a)
Selesai: kerangka aplikasi, Liquid Glass (Haze), gradien pinggir hidup, navigasi, pemutar offline, pencarian dan streaming YouTube Music (NewPipeExtractor, lisensi GPL-3.0).
Tahap 3: pemutar layar penuh, seek, acak, ulangi, lirik tersinkron dari LRCLIB.
Tahap 4: favorit, riwayat, playlist (tersimpan di perangkat).
Tahap 5: equalizer, timer tidur, pilihan refresh rate, gradien bisa dimatikan.
Tahap 6a: akun, rating 0-10, komentar dan balasan.
Tahap 6b: tab Teman (cari, tambah, terima/tolak, hapus) dan chat 1-lawan-1 (polling 3 detik). Jalankan `supabase/tahap6b.sql` sekali di SQL Editor (sudah juga ditambahkan ke schema.sql).

Server: jalankan `supabase/schema.sql` di SQL Editor project Supabase, lalu tambahkan ke `gradle.properties`:
`SUPABASE_URL=https://xxxx.supabase.co` dan `SUPABASE_KEY=<publishable key>` (jangan pakai secret/service_role key).

Build APK: upload isi folder ini ke repo GitHub (termasuk `.github`), buka tab Actions > Build APK, unduh artifact `NafWave-debug`.
Atau buka di Android Studio lalu Run.

Catatan: belum pernah dikompilasi. Blur kaca aktif di Android 12+.

Tahap 6c: catatan dengar (dihitung setelah 30 detik), streak, profil sendiri dan orang lain (teman, lagu didengar, total putar, rating). Jalankan `supabase/tahap6c.sql` sekali.

Tahap 6d: 10 badge dengan progres (tampil di profil siapa pun) dan recap bulanan/tahunan di profilku (lagu dan artis teratas). Jalankan `supabase/tahap6d.sql` sekali. Putaran lama tanpa judul tampil sebagai "Lagu tanpa judul".

Tahap 6e: playlist bisa dijadikan publik (salinan; hanya lagu YouTube Music), dijelajahi di tab Teman dan profil, diberi rating 0-10 oleh pengguna lain, dan disimpan ke Koleksi. Jalankan `supabase/tahap6e.sql` sekali.

Tahap 7a: playlist otomatis di Koleksi > Otomatis (paling sering bulan ini, baru diputar, favorit sepanjang masa), dibuat dari riwayat dengar di server; bisa disimpan ke Koleksi. Jalankan `supabase/tahap7a.sql` sekali.

Tahap 7b: scrobbling ke ListenBrainz/Last.fm (DIHAPUS di tahap 19).

Tahap 7c: impor playlist (Koleksi > Playlist > Impor). Link publik Deezer (API resmi) dan Spotify (halaman embed, sekitar 100 lagu pertama) dibaca langsung; Apple Music, Tidal, dan Amazon Music lewat tempel daftar "Artis - Judul" atau CSV Exportify. Tiap lagu dicocokkan ke YouTube Music (maks 150); yang tidak cocok dilewati. Tidak butuh server.

Tahap 7d: pengenalan lagu lewat mikrofon dengan AudD (DIHAPUS di tahap 19, termasuk izin mikrofon).

Tahap 8: Setelan > Refresh rate dan FPS: pilihan 60/90/120/144/165/240 Hz dan Tertinggi, diminta lewat preferredDisplayModeId, preferredRefreshRate, dan (Android 15+) requestedFrameRate; peringatan penghemat baterai ikut berubah langsung; meter FPS opsional. Catatan: layar tidak bisa melebihi Hz panelnya, dan FPS tampilan di Android = refresh rate.

Berikutnya: (9) perapian tampilan (tumpang tindih teks/UI di layar kecil), uji semua alur (butuh server, mis. Supabase).


## Tahap 10: Supabase, project NafWave (semua-lagu)

Aplikasi memakai project Supabase yang sama dengan versi web (akun dipakai bersama). `SUPABASE_URL` dan `SUPABASE_KEY` (kunci *publishable*, aman di dalam aplikasi karena data dilindungi RLS) sudah diisi di `gradle.properties`, jadi pengguna cukup memasang APK lalu daftar. Skema database sudah dipasang di project tersebut (file referensi di `supabase/`).

Folder `server/` adalah server cadangan buatan sendiri (Node.js + SQLite, jalan di Termux). Tidak dipakai oleh aplikasi saat ini; lihat `server/README.md` bila ingin memakainya kelak.


## Versi rilis (tahap 11)

Workflow **Bangun APK Rilis** membangun APK rilis (R8 + pengecilan resource) yang ditandatangani. Butuh tiga secret di repo (Settings > Secrets and variables > Actions): `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`. Hasil: artifact **NafWave-rilis**. Artifact **mapping-R8** dipakai untuk membaca log kerusakan.


## Tahap 27: kaca di semua halaman, lebih variatif dan interaktif

- Komponen baru (`ui/GlassExtras.kt`): `GlassField` (kolom isian kaca, tepi menyala saat dipilih), `GlassSlider` (gagang cair yang membesar saat disentuh), `GlassMini` (tombol kecil kaca), `GlassTopBar` dan `GlassBackButton`, `GlassSectionTitle`, `EmptyHint`, `Modifier.stagger` (muncul berurutan dengan pegas), dan `Modifier.driftingDots` (titik halus melayang di latar, ikut dibiaskan kaca; mati di mode hemat).
- Teman, chat, profil, badge, recap, playlist publik, Koleksi (chip, daftar playlist, dialog playlist), halaman artis, Dengar bersama, Grup, dan Setelan (akun, equalizer, kartu berwarna dengan dot) kini memakai liquid glass. Gelembung chat, kartu streak, statistik, dan tile aksi juga kaca.
- Mode tidak hemat tetap bawaan: gambar artis/album/lagu resolusi tertinggi, kaca penuh, audio tertinggi. Mode hemat dan resolusi unduhan default (Setelan > Mode performa dan Unduhan) tidak berubah dari tahap sebelumnya.
- Belum dikompilasi: hanya diperiksa sintaksnya. Bila build gagal, kirim log GitHub Actions.
- Tahap 28: Onboarding, ulasan, Dengar bersama, Grup baru, dan dialog impor juga sudah kaca. Bawaan tetap mode tidak hemat (saver=false, audio tinggi, unduhan resolusi tertinggi, 120 Hz).
- Sisa polos: tombol 'Balas/Hapus' di ulasan dan tombol dompet donasi.

- Tahap 29: latar pemutar punya titik melayang berwarna aksen, gagang seekbar memantul dengan pegas dan bercahaya. Mode hemat hanya berubah bila kamu menyalakannya sendiri (bawaan: mati).

## Tahap 47
Foto artis, form daftar/masuk (tanpa akun otomatis), sapaan mengecil, navigasi dan mini player tidak tembus, "Mode default". Belum dikompilasi.

## Tahap 48
Profil artis (deskripsi Wikipedia, pendengar total/bulanan, lagu diurutkan), pendengar per lagu. SQL tahap48 sudah dipasang. Belum dikompilasi.

## Tahap 49
Jumlah pendengar di semua daftar lagu. Belum dikompilasi.
Pendengar juga di kartu beranda dan hasil teratas pencarian.

## Tahap 51
Angka dari YouTube Music (putaran lagu, pendengar bulanan artis), artis di pencarian, ketuk notifikasi membuka app, ikon N di notifikasi, kontras teks. Belum dikompilasi.

## Tahap 52
Impor playlist dan lagu disukai dari akun YouTube Music (login WebView Google, cookie lokal). Belum dikompilasi.

## Tahap 53
Identitas visual baru: palet hangat (koral+emas), kartu jadi permukaan tonal bergaris tipis, kaca cair hanya untuk elemen melayang, huruf judul serif, butiran film. Belum dikompilasi.
