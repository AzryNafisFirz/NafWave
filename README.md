# NafWave (Tahap 6a)
Selesai: kerangka aplikasi, Liquid Glass (Haze), gradien pinggir hidup, navigasi, pemutar offline, pencarian dan streaming YouTube Music (NewPipeExtractor, lisensi GPL-3.0).
Tahap 3: pemutar layar penuh, seek, acak, ulangi, lirik tersinkron dari LRCLIB.
Tahap 4: favorit, riwayat, playlist (tersimpan di perangkat).
Tahap 5: equalizer, timer tidur, pilihan refresh rate, gradien bisa dimatikan.
Tahap 6a: akun, rating 0-10, komentar dan balasan.
Tahap 6b: tab Teman (cari, tambah, terima/tolak, hapus) dan chat 1-lawan-1 (polling 3 detik).

Server: sejak tahap 9 memakai server NafWave sendiri (folder `server/` di repo ini, jalan di HP lewat Termux; lihat `server/README.md`), bukan Supabase. Alamatnya diisi di Setelan > Alamat server. Opsional: isi bawaan lewat `SERVER_URL=https://...` di `gradle.properties`.

Build APK: upload isi folder ini ke repo GitHub (termasuk `.github`), buka tab Actions > Build APK, unduh artifact `NafWave-debug`.
Atau buka di Android Studio lalu Run.

Catatan: belum pernah dikompilasi. Blur kaca aktif di Android 12+.

Tahap 6c: catatan dengar (dihitung setelah 30 detik), streak, profil sendiri dan orang lain (teman, lagu didengar, total putar, rating).

Tahap 6d: 10 badge dengan progres (tampil di profil siapa pun) dan recap bulanan/tahunan di profilku (lagu dan artis teratas). Putaran lama tanpa judul tampil sebagai "Lagu tanpa judul".

Tahap 6e: playlist bisa dijadikan publik (salinan; hanya lagu YouTube Music), dijelajahi di tab Teman dan profil, diberi rating 0-10 oleh pengguna lain, dan disimpan ke Koleksi.

Tahap 7a: playlist otomatis di Koleksi > Otomatis (paling sering bulan ini, baru diputar, favorit sepanjang masa), dibuat dari riwayat dengar di server; bisa disimpan ke Koleksi.

Tahap 7b: scrobbling ke ListenBrainz (token pengguna) dan Last.fm (API key+secret milikmu, login sekali; kata sandi tidak disimpan), dengan antrean offline. Setelan > Scrobbling. Tidak butuh server.

Tahap 7c: impor playlist (Koleksi > Playlist > Impor). Link publik Deezer (API resmi) dan Spotify (halaman embed, sekitar 100 lagu pertama) dibaca langsung; Apple Music, Tidal, dan Amazon Music lewat tempel daftar "Artis - Judul" atau CSV Exportify. Tiap lagu dicocokkan ke YouTube Music (maks 150); yang tidak cocok dilewati. Tidak butuh server.

Tahap 7d: pengenalan lagu lewat mikrofon (ikon mikrofon di tab Cari). Memakai AudD dengan token milikmu (Setelan > Pengenalan lagu), BUKAN Shazam: ShazamKit Android perlu file AAR manual dan token pengembang Apple berbayar. Hasil bisa langsung diputar dari YouTube Music.

Tahap 8: Setelan > Refresh rate dan FPS: pilihan 60/90/120/144/165/240 Hz dan Tertinggi, diminta lewat preferredDisplayModeId, preferredRefreshRate, dan (Android 15+) requestedFrameRate; peringatan penghemat baterai ikut berubah langsung; meter FPS opsional. Catatan: layar tidak bisa melebihi Hz panelnya, dan FPS tampilan di Android = refresh rate.

Tahap 9: Supabase diganti server NafWave sendiri (akun, rating, komentar, teman, chat, riwayat dengar, playlist publik; semua fitur lama tetap). Isi **Setelan > Alamat server** (mis. `https://xxxx.trycloudflare.com`, atau `http://127.0.0.1:8080` bila server di HP yang sama). Akun lama di Supabase tidak ikut pindah: daftar ulang. Folder `supabase/` dihapus.

Berikutnya: (10) perapian tampilan (tumpang tindih teks/UI di layar kecil), uji semua alur.
