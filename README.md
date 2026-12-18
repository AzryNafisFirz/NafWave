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

## Tahap 8
Proxy HTTP/SOCKS (Setelan > Antarmuka & tampilan > Proxy; `Net.loadProxy`, berlaku setelah aplikasi dibuka ulang). Daftar fitur Metrolist/Auvalys dan statusnya ada di `FITUR.md`. Belum dikompilasi.

## Tahap 9
Setelan > Konten: sembunyikan lagu pendek (batas detik) dan lagu eksplisit (tanda (Explicit) di judul), lewat `ContentPrefs.hides` di `YouTube.search` dan `albumSongs`. Belum dikompilasi.

## Tahap 10
Koleksi > Podcast (`ui/PodcastScreen.kt`, `playback/Podcasts.kt`, `YouTube.podcasts`): cari, ikuti (disimpan lokal), putar episode lewat `CollectionSheet`. Belum dikompilasi.

## Tahap 11
Song links: Setelan > Konten memilih tautan bagikan (YouTube Music, YouTube, song.link) lewat `playback/ShareLinks.kt`, dipakai menu Bagikan di pemutar. Belum dikompilasi.

## Tahap 12
Audit scrobbling: ListenBrainz ternyata masih ada (catatan 'dihapus' di tahap 7b sudah usang). Ditambah Last.fm (`LastFm` di `Scrobbler.kt`, pilihan layanan di Setelan > Scrobbling; API key dan secret milik pengguna, sesi disimpan, kata sandi tidak). Belum dikompilasi.

## Tahap 13
Impor: link playlist YouTube/YouTube Music (`fromYoutube`) dan Apple Music publik (`appleMusic`, membaca JSON-LD halaman web; belum diuji pada halaman asli). Tidal dan Amazon Music tetap tempel daftar. Belum dikompilasi.

## Tahap 14
Cadangan v2 (`playback/Backup.kt`): selain favorit dan playlist, riwayat kini ikut dipulihkan dan semua setelan (SharedPreferences nafwave_ext, settings, island, lock, reminder, lirik, taste) ikut dicadangkan tanpa token/kata sandi/sesi. Berlaku penuh setelah aplikasi dibuka ulang. Belum dikompilasi.

## Tahap 15
Normalisasi per lagu: `YouTube.loudnessDb` (InnerTube player, klien ANDROID_VR, playerConfig.audioConfig.loudnessDb) dipakai `AudioExtras` (norm_level track14/16/18): gain positif lewat LoudnessEnhancer, redaman lewat volume pemain. Belum dikompilasi dan belum diuji; bila YouTube tidak mengirim loudnessDb, lagu tidak diubah.

## Tahap 16
Halaman Tentang: kartu Lisensi sumber terbuka (daftar pustaka + lisensi, ketuk membuka repo). Audit: preset equalizer dan riwayat pembaruan sudah ada. Klip sampul Spotify sengaja tidak dibuat (tidak ada API resmi). Belum dikompilasi.

## Tahap 16b
Tautan ke situs GitHub Pages dihapus dari Tentang; pesan error pembaruan tidak lagi menyebut GitHub. Pemeriksaan pembaruan tetap memakai API rilis GitHub di latar belakang, sehingga repo harus publik; lihat catatan di bawah bila ingin repo privat.

---

# PANDUAN UNTUK CLAUDE (akun atau sesi mana pun): baca ini dulu sebelum mengerjakan apa pun

Bagian ini adalah prosedur terbaru. Bila bertentangan dengan catatan tahap lama di atas, ikuti bagian ini. Perbarui bagian ini setiap kali ada fitur, izin, atau aturan baru, lalu ikut sertakan README di zip.

## Cara kerja dengan pemilik proyek
- ATURAN PEMILIK: repo GitHub pemilik tidak boleh terlihat atau bisa dibuka dari dalam aplikasi (tanpa tautan, nama akun, atau nama repo di layar, pesan error, atau teks). Pustaka pihak ketiga di Lisensi boleh.
- Bahasa: Indonesia. Singkat, langsung ke implementasi, tanpa penjelasan panjang.
- Kerjakan bertahap: satu tahap (satu fitur sampai selesai) per giliran, lalu kirim zip. Jangan menganalisis ulang seluruh proyek; baca hanya file yang menyangkut tahap itu.
- Setelah mengubah kode, cek dasar (impor, nama fungsi, tanda tangan fungsi, tag XML, manifest) karena Claude tidak bisa mengompilasi. Selalu tulis jujur bahwa belum dikompilasi dan minta pemilik mengirim pesan error bila build gagal.
- Jangan berhenti hanya untuk melapor progres.
- Keluaran: zip utuh seluruh proyek (folder `NafWave/`), nama `NafWave_tahapN_<topik>.zip` dengan N naik terus (terakhir: tahap 10 = pembaruan; README ini = tahap 11). Zip sebelumnya sudah termasuk semua perubahan lama.
- Pemilik membangun lewat GitHub Actions dan mendorong dari Termux. Bila build gagal, ia mengirim log; perbaiki dari log itu.
- Bawaan tampilan: mode tidak hemat (audio tertinggi, gambar resolusi tertinggi, unduhan resolusi tertinggi, 120 Hz). Jangan diubah tanpa diminta.

## Identitas dan versi
- Aplikasi: NafWave, paket `com.nafwave.app`, repo GitHub `AzryNafisFirz/NafWave`.
- Versi saat ini: `versionName = "1.1.1"`, `versionCode = 12` (di `app/build.gradle.kts`). Pemilik menolak lompatan besar seperti 2.0.0: naikkan versi sedikit saja (mis. 1.1.1 menjadi 1.1.2) dan hanya bila ia memintanya atau ada rilis baru.
- Aturan pembaruan: pengguna hanya diberi tahu bila `versionName` di rilis GitHub lebih tinggi dari yang terpasang. Jadi setiap rilis yang harus sampai ke pengguna WAJIB menaikkan `versionName` (dan `versionCode`).

## Tampilan di Android (disamakan dengan Metrolist dan Auvalys)
- Ikon launcher adaptif dengan lapisan monokrom (`mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_monochrome.xml`) agar mengikuti tema HP (ikon bertema, Android 13+). Jangan menaruh PNG `ic_launcher` di folder `mipmap-nodpi` atau densitas lain untuk API 26+: itu menimpa ikon adaptif dan ikon tidak lagi mengikuti tema. `mipmap-xxxhdpi/ic_launcher.png` hanya cadangan untuk API 24-25.
- Shortcut tekan lama ikon (`res/xml/shortcuts.xml`): Cari, Koleksi, Crash logs. Dibuka lewat extra `open` dan diproses `ui/Launch.kt`, lalu `ui/App.kt`. Tombol "Konfigurasikan di NafWave" di Info aplikasi memakai `activity-alias .Settings` (`APPLICATION_PREFERENCES`) dan membuka tab Setelan.
- Crash logs: `playback/CrashLog.kt` mencatat maksimal 10 crash terakhir (versi, perangkat, stack trace); layar Crash logs bisa membuka, menyalin, membagikan satu/semua, dan hapus semua. Crash sebelum fitur ini ada tidak tercatat.

## Izin dan fitur sistem (manifest)
- `SYSTEM_ALERT_WINDOW`: "Muncul di atas".
- `REQUEST_INSTALL_PACKAGES`: "Instal aplikasi yg tdk dikenal", dipakai pembaruan di aplikasi.
- `SCHEDULE_EXACT_ALARM`: "Alarm & pengingat", dipakai pengingat dengar harian.
- `RECEIVE_BOOT_COMPLETED`: menjadwalkan ulang pengingat setelah HP menyala atau aplikasi diperbarui.
- Gambar dalam gambar (PiP): `MainActivity` memakai `supportsPictureInPicture` dan `configChanges`. Saat panel video terbuka (`ui/VideoPanel.kt` mengatur `PipState.videoActive`) dan pengguna menekan Home, aplikasi masuk PiP 16:9 yang hanya berisi video (`ui/Pip.kt`).
- "Atur sebagai default": `MainActivity` punya intent filter VIEW untuk file audio dan tautan YouTube (`music.youtube.com`, `youtu.be`, `www.youtube.com`, `m.youtube.com`). Catatan: filter ini baru membuat aplikasi muncul sebagai pilihan; belum ada kode yang memutar URI yang diterima. Tambahkan bila diminta.
- Setelan > "Izin & sistem" (`ui/PermissionSettings.kt`): pengingat harian dan pintasan ke halaman izin sistem di atas.

## Pengingat dengar harian
`playback/Reminder.kt`: satu alarm per hari (tepat bila izin alarm diberikan, bila tidak tetap jalan tapi bisa meleset), notifikasi "Waktunya dengar musik", dijadwalkan ulang setiap kali berbunyi dan setelah boot. Pengaturan: saklar dan jam (bawaan 19:00) di Setelan.

## Pembaruan aplikasi (jalur rilis)
- `playback/Updater.kt`: cek `https://api.github.com/repos/AzryNafisFirz/NafWave/releases/latest`, bandingkan tag dengan `BuildConfig.VERSION_NAME`, unduh aset `.apk`, pasang lewat `PackageInstaller` (Android 12+ bisa tanpa konfirmasi untuk update berikutnya; pemasangan pertama dan HP tertentu tetap minta konfirmasi, ditangani `InstallReceiver`).
- Pemeriksaan latar belakang tiap 6 jam (WorkManager, `UpdateWorker`): notifikasi "NafWave X tersedia" bila saklar "Beri tahu" menyala; bila "Perbarui otomatis" menyala, izin instal diberikan, dan koneksi tidak berbayar per data, aplikasi mengunduh dan memasang sendiri.
- UI: Setelan > Pembaruan (`ui/UpdateSettings.kt`): versi terpasang, cek, "Perbarui sekarang", dua saklar (bawaan: beri tahu = nyala, otomatis = mati).
- Workflow `.github/workflows/rilis.yml` sekarang juga menerbitkan rilis GitHub bertag `v<versionName>` berisi `NafWave-<versionName>.apk` (butuh `permissions: contents: write`, sudah ada). Repo harus publik agar API rilis bisa dibaca tanpa token. APK harus ditandatangani dengan kunci yang sama setiap rilis (secret `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`), kalau tidak Android menolak update.

## Belum dikompilasi
Tahap 7 sampai 10 dari rangkaian ini (shortcut, crash logs, izin, PiP, pengingat, pembaruan) belum pernah dikompilasi. Bila ada error, perbaiki dulu sebelum menambah fitur.

## Terjemahan lirik (tahap 12)
`playback/LyricTranslate.kt`: terjemahan tampil sebagai baris kecil di bawah tiap baris lirik (`ui/LyricsView.kt`). Saklar "Terjemahan" di pemutar (pojok kanan atas panel lirik) dan di Setelan > Pemutaran dan lirik, pilihan bahasa tujuan di Setelan (bawaan Indonesia). Memakai endpoint terjemahan Google tanpa API key (tidak resmi, bisa berubah atau dibatasi); hasil disimpan di memori per lagu dan bahasa. Lirik yang sudah berbahasa tujuan tidak diterjemahkan. Belum dikompilasi.

## Unduh offline: paket isi dan unduh cepat (tahap 13)
- Isi unduhan (`playback/Downloads.kt`): lagu selalu ikut; opsional lirik (file `.lrc` JSON), gambar sampul (file `.art`, alamat gambar di daftar offline diganti ke file lokal), dan terjemahan lirik (disimpan di `.lrc`, bahasa = bahasa tujuan terjemahan saat itu; butuh lirik). Dipilih di dialog unduh (`ui/DownloadQuality.kt`, tampil bila Setelan > "Tanya tiap unduh" menyala; saklar "Jadikan default" menyimpan juga isi unduhan) dan sebagai bawaan di Koleksi > Offline (bawaan: lirik dan gambar nyala, terjemahan mati). Lirik/terjemahan terunduh dipakai lebih dulu oleh `LyricsView` dan `LyricTranslate`, jadi jalan tanpa internet. Lirik dicari setelah lagu selesai, memakai durasi file; kegagalan lirik/gambar tidak menggagalkan unduhan lagu.
- Unduh cepat (saklar di Koleksi > Offline, bawaan nyala): file dipecah menjadi blok 2 MB dan diambil lewat 6 koneksi (4 di data seluler) memakai header Range, HTTP/1.1 supaya tiap blok punya koneksi TCP sendiri; tiap blok diulang sampai 4 kali. Bila server tidak mendukung Range atau file kecil, otomatis satu koneksi. Maksimal dua lagu diunduh bersamaan. Mati = satu koneksi berurutan.
- (Dikerjakan di tahap 14, lihat di bawah.) Belum dikompilasi.

## Lengkapi unduhan lama dan unduh banyak lagu (tahap 14)
- Lengkapi tanpa unduh ulang audio (`Downloads.complete`, `completeAll`, `missing`): mengambil lirik, gambar sampul, dan terjemahan yang belum ada untuk lagu yang sudah terunduh, sesuai pilihan isi di Koleksi > Offline. Di Koleksi > Offline muncul "N lagu belum lengkap" + tombol "Lengkapi sekarang" (tiga lagu sekaligus, bisa dibatalkan); per lagu lewat menu pemutar > "Lengkapi lirik dan gambar unduhan". Lirik yang LRCLIB tidak punya ditandai huruf `N` di `packs` supaya tidak dicari terus; lirik yang sudah berbahasa tujuan ditandai `trSkip` di file `.lrc`; kegagalan internet tidak ditandai (dicoba lagi lain kali). Terjemahan ditambahkan per bahasa tujuan ke file `.lrc` yang ada (`LyricTranslate.translateStrict` melempar error jaringan, null hanya bila lirik sudah berbahasa tujuan).
- Unduh banyak lagu (`Downloads.downloadAll`, `cancelBatch`): tombol "Unduh semua (N)" (`DownloadAllButton` di `ui/DownloadQuality.kt`) di detail playlist Koleksi, Favorit, Riwayat, playlist publik, dan playlist Otomatis. Dialog memilih resolusi (ikut default / tertinggi / sedang / hemat; satu untuk semua lagu) dan isi unduhan. Lagu diantre berurutan dengan batas dua sekaligus; yang gagal dilewati; progres "x/N" dan tombol "Batalkan sisa" di Koleksi > Offline; toast ringkasan di akhir. Hanya lagu YouTube Music (alamat http) yang diunduh.
- Batasan: unduhan berjalan di proses aplikasi (belum foreground service), jadi bila Android mematikan aplikasi di latar belakang, antrean berhenti dan harus diulang (lagu yang sudah selesai tetap ada). Belum dikompilasi.

## Profil tiga gaya (tahap 15)
- Bar progres bergelombang sudah ada sejak tahap sebelumnya (`ui/WaveSeek.kt`: `WaveSeekBar` 10 gaya animasi, `MiniWave` di mini player); tidak diubah.
- `ui/ProfileScreen.kt`: chip "Gaya: ..." di pojok kanan atas profil mengganti gaya TikTok (avatar bercincin di tengah + deretan angka), YouTube (banner dari foto, avatar kiri, ringkasan satu baris, tombol selebar layar), Spotify (gradien besar dari warna nama, avatar dan nama besar rata kiri, tombol putar hijau yang memutar riwayat atau favorit). Pilihan disimpan di HP (`MyProfile.style`, prefs "profile" key "style"), bawaan TikTok; berlaku juga saat melihat profil orang lain. Tab dan isi di bawah header sama untuk ketiganya. Belum dikompilasi.

## Optimasi ringan tanpa mengubah tampilan (tahap 16)
- `ui/ArtImage.kt`: mode tidak hemat tidak lagi memaksa `size(ORIGINAL)`; Coil men-decode gambar sebesar kotak tampilannya (sumber URL tetap resolusi tertinggi). Sebelumnya tiap thumbnail kecil menyimpan bitmap penuh (~5 MB untuk 1200 px) di memori dan men-decode-nya saat menggulir. Mode hemat tidak berubah.
- `ui/Ambient.kt`: satu jam bersama `AmbientClock` (satu loop frame, 30 Hz, dipasang lewat `AmbientClockHost()` di `MainActivity`) menggantikan loop terpisah di tiap `livingEdges`, `driftingDots`, dan `GlassEnv`. `rememberAmbientPhase` kini `derivedStateOf` dari jam itu; `GlassEnv.phase` dihitung dari jam yang sama. Mode hemat: jam berhenti. Jangan menambah loop `withFrameNanos` baru untuk animasi latar; baca `AmbientClock`.
- `ui/PlayerScreen.kt`: posisi lagu dibaca sekitar 30 kali per detik saat diputar (bukan tiap frame). Gelombang seekbar tetap per frame lewat fasenya sendiri.
- `ui/FriendsScreen.kt` (`ChatScreen`): polling chat 1-lawan-1 hanya saat aplikasi STARTED (sama seperti `ChatPanel`). Polling "Dengar bersama" sengaja tidak dibatasi agar host tetap tersinkron saat layar mati.
- Tidak disentuh: shader kaca AGSL, animasi vinyl/seekbar, resolusi gambar sumber, dan semua bawaan mode tidak hemat. Belum dikompilasi dan belum diukur di HP; bila ada yang terasa berubah (misalnya kilau kaca atau gradien latar diam), kirim kabar.

## Foreground service unduhan (tahap 17)
`playback/DownloadService.kt` (tipe `dataSync`, izin `FOREGROUND_SERVICE_DATA_SYNC`): dimulai dari `Downloads.downloadAll` dan `completeAll`, menampilkan notifikasi progres "Mengunduh lagu x/N" / "Melengkapi unduhan x/N", dan berhenti sendiri saat tidak ada pekerjaan. Unduhan tetap dikerjakan `Downloads`; service hanya menjaga proses hidup. Unduhan satu lagu belum memakainya. Catatan: Android 15 membatasi `dataSync` sekitar 6 jam per hari. Belum dikompilasi.

## Yang masih direncanakan
- Memutar URI yang diterima dari "Atur sebagai default" (file audio dan tautan YouTube).

## Tahap 29
Pengaturan > Tampilan: 6 warna tema, latar AMOLED, 5 font, ukuran teks, dan 3 pilihan tampilan pemutar (warna dari sampul, latar sampul buram, titik melayang). Belum dikompilasi.

v1.2.0 tahap 2: Daftar blokir (Pengaturan > Privasi, data & penyimpanan > Daftar blokir). Lagu dan artis diblokir tidak muncul di Beranda, pencarian, antrean, dan putar otomatis; blokir dari menu titik tiga pemutar. Disimpan di perangkat.

v1.2.0 tahap 3: Android Auto (saklar Layar mobil fokus pengemudi kini berfungsi, daftar blokir diterapkan) dan Car lights (BLE, eksperimental, protokol ELK-BLEDOM).

## Tahap 4 (v1.2.1): Pemutaran lanjutan, tampilan lirik, performa
- Setelan > Pemutaran & audio > **Pemutaran lanjutan**: kecepatan, nada, fade antar lagu, penyeragam kerasan (penguat tetap), keluaran float 32-bit (butuh buka ulang), utamakan DAC USB, lanjut putar saat Bluetooth tersambung, layar tetap menyala, info keluaran suara.
- **Tampilan lirik**: rata kiri/tengah/kanan, ikuti baris aktif, baris lain samar, titik saat jeda, blur baris jauh.
- **Performa & tes ponsel** (Antarmuka): tes RAM/inti dengan saran mode, gambar kecil saja, blur lirik, animasi streak.
- Belum dikompilasi. Bila build gagal, kirim log GitHub Actions. Duet dua sisi belum ada (LRCLIB tak punya data penyanyi).

## Tahap 5 (v1.2.2): Pustaka, cache, item tersembunyi
- Koleksi: bagian baru **Lagu kamu** (semua lagu dari favorit, playlist, riwayat; cari + putar/acak), playlist bisa **disematkan** (ikon bintang, tampil paling atas).
- Setelan > Penyimpanan: **Cache lagu & gambar**: simpan lagu yang diputar (cache streaming, kunci stabil per lagu), batas ukuran lagu dan gambar, ukuran terpakai, lokasi, **lihat lagu tersimpan** (hapus satuan), hapus cache. Batas berlaku setelah aplikasi dibuka ulang.
- **Item koleksi tersembunyi**: matikan bagian Pustaka (Favorit, Riwayat, Lagu kamu, Playlist, Artis, Otomatis, Offline) dan sembunyikan playlist tertentu.
- Sudah ada sebelumnya: Speed dial, Mix lagu, chip suasana hati Beranda, daftar "Disembunyikan dari Beranda". Animasi artwork belum ada.
- Belum dikompilasi.

## Tahap 2 (integrasi Metrolist/Auvalys): menu lagu
Tekan lama baris lagu mana pun, atau buka menu titik tiga di pemutar: Putar berikutnya, Tambah ke akhir antrean, Mulai radio, Bagikan (plus favorit). Belum dikompilasi: hanya diperiksa sintaksnya.

## Tahap 3 (integrasi Metrolist/Auvalys): Dynamic Island
Kapsul pemutar di atas layar (di dalam aplikasi) yang melebar jadi kartu. Pengaturan > Antarmuka > Dynamic Island: warna dan cahaya, bentuk kapsul, kartu (lengkap/ringkas, progres), letak dan ukuran, sentuhan (ketuk, tekan lama, geser, getaran), atur ulang. Belum dikompilasi.

## Tahap 4 (integrasi Metrolist/Auvalys): layar kunci pemutar
Layar gelap berisi jam besar, tanggal, kartu lagu (sampul, judul, lirik berjalan, seekbar, kontrol). Buka lewat menu titik tiga pemutar > Layar kunci, atau Pengaturan > Layar kunci pemutar (jam 24/12, detik, tanggal, lirik, latar sampul, layar tetap menyala, redup). Berjalan di dalam aplikasi; bukan layar kunci sistem Android. Belum dikompilasi.

## Tahap 5 (integrasi Metrolist/Auvalys): poster lagu lengkap
Pemutar > titik tiga > Buat poster lagu. Tab: Gaya siap (Konser, Kamar, Hujan, Kota, Film, Bersih, Acak), Latar (8 latar, termasuk Hujan, Kota, Konser, Kamar), Susun (Tunggal, Kisi, Rak, Utama, Lingkar memakai sampul dari antrean), Cahaya, Film (vinyet dan butiran), Teks (rata, artis, album, keterangan, ukuran), Stiker, Lagu (pilih sampul dari antrean), Ukuran (9:16, 1:1, 4:5). Simpan ke Galeri atau bagikan. Belum dikompilasi.

## Tahap 6 (integrasi Metrolist/Auvalys): pembaruan (tanpa nightly)
Dialog "Apa yang baru" berisi catatan rilis lengkap (Tidak sekarang / Perbarui), muncul sekali per versi baru saat NafWave dibuka bila "Beri tahu" aktif, dan bisa dibuka dari Pengaturan > Pembaruan. Tombol Pengaturan notifikasi Android. Pengaturan > Buka tautan yang didukung kini menampilkan daftar alamat web. Nightly builds sengaja tidak dibuat. Belum dikompilasi.

## Tahap 17 (integrasi Metrolist/Auvalys): saran lagu, Musik pagi, Atur suara, hanya eksplisit
- **Dengar Bersama**: tombol "Sarankan lagu" (cari lagu YouTube) untuk semua anggota ruang. Host melihat daftar saran (Terima/Tolak) dan punya saklar **Setujui otomatis saran lagu**; saran yang disetujui masuk ke akhir antrean host. Jalankan `supabase/tahap51_saran_lagu.sql` lebih dulu.
- **Musik pagi** (Pengaturan > Pemutaran lanjutan): pilih playlist dan jam (05.00-10.00); notifikasi muncul tiap pagi, ketuk untuk langsung memutar. Android melarang aplikasi memulai pemutaran sendiri dari latar belakang, jadi satu ketukan tetap diperlukan.
- **Atur suara**: menu titik tiga pemutar > kecepatan, nada, fade, samakan kerasan, dan pintasan ke equalizer.
- **Mode hanya eksplisit** (Pengaturan > Konten): hanya lagu bertanda (Explicit) di judul. Tanda ini satu-satunya penanda yang tersedia dari sumber data, jadi lagu eksplisit tanpa tanda di judul ikut tersembunyi.
- Belum dikompilasi. Bila build gagal, kirim log GitHub Actions.

## Tahap 18 (integrasi Metrolist/Auvalys): Sonosphere, teal.fm, pencarian layar mobil
- **Scrobbling** (Pengaturan > Scrobbling): pilihan layanan kini ListenBrainz, Last.fm, **Sonosphere** (buat token di sonosphere.fm, Settings > Applications; API kompatibel ListenBrainz) dan **teal.fm** (masuk dengan handle dan app password atproto; tiap dengar ditulis sebagai record `fm.teal.alpha.feed.play` ke akunmu; server bawaan bsky.social, bisa diganti). Gagal kirim diantrekan dan dicoba lagi. teal.fm belum mengirim status sedang diputar. Skema teal.fm masih alpha dan bisa berubah.
- **Android Auto / perintah suara**: pencarian kini menggabungkan lagu di pustaka dengan hasil YouTube Music.
- Belum dikompilasi dan belum diuji dengan akun nyata (Sonosphere, teal.fm). Bila gagal, kirim log atau pesan galatnya.

## Tahap 19 (integrasi Metrolist/Auvalys): izin masuk Dengar Bersama
- Host punya saklar **Setujui otomatis permintaan bergabung** (bawaan NYALA, sama seperti sebelumnya: siapa pun dengan kode bisa masuk). Bila dimatikan, orang yang memasukkan kode menunggu; host melihat "X ingin bergabung" dengan Terima/Tolak. Yang ditolak diblokir dari ruang itu. Ruang, obrolan, dan saran lagu kini hanya untuk anggota yang disetujui.
- Jalankan `supabase/tahap52_izin_masuk.sql` setelah `tahap51_saran_lagu.sql`.
- Belum dikompilasi. Bila build gagal, kirim log GitHub Actions.
