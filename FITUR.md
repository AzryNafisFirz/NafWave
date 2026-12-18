# Daftar fitur Metrolist + Auvalys -> NafWave (dikerjakan bertahap)

Sumber: rekaman layar (Metrolist 14.1.0 dan Auvalys) + pemeriksaan kode NafWave tahap 7.
Status: [ada] sudah ada di kode, [BARU] dikerjakan tahap ini, [cek] ada jejaknya tapi perlu diuji/dilengkapi, [belum] belum ada.

## Metrolist
- [ada] Beranda: speed dial, mix lagu, selera (Akrab/Campur/Baru), suasana hati, streak, banner Wrapped
- [ada] Wrapped/recap, statistik
- [ada] Discord Rich Presence, scrobbling Last.fm/ListenBrainz (DIAUDIT tahap 12: ListenBrainz sudah ada; Last.fm BARU, butuh API key milik sendiri)
- [ada] Dengar Bersama (ruang, volume host, pengguna diblokir, URL server, log server)
- [ada] Lirik: baris aktif, gulir otomatis, romanisasi, terjemahan, lirik di atas sampul
- [ada] Konten: bahasa & negara, SponsorBlock, lewati hening
- [BARU] Proxy HTTP/SOCKS (Setelan > Antarmuka > Proxy)
- [DIAUDIT tahap 13] Impor playlist: Spotify, Deezer, YouTube Music (akun) sudah ada; BARU: link playlist YouTube/YouTube Music dan Apple Music publik. Tidal & Amazon Music tetap lewat tempel daftar (butuh login/API resmi)
- [DIAUDIT tahap 14] Cadangan & pulihkan: sebelumnya hanya favorit/riwayat/playlist (riwayat tidak ikut dipulihkan); sekarang riwayat dan semua setelan ikut (tanpa token/kata sandi)
- [BARU] Sembunyikan lagu pendek (batas detik bisa diatur) dan lagu eksplisit (hanya yang bertanda (Explicit) di judul; NewPipe tidak punya penanda eksplisit)
- [BARU tahap 17] Mode hanya eksplisit (Setelan > Konten; dikenali dari tanda (Explicit) di judul, tidak bisa menyala bersama "Sembunyikan lagu eksplisit")
- [BARU] Tab Podcast di Koleksi: cari, ikuti, putar episode (podcast = daftar putar YouTube)
- [BARU] Song links: pilih tautan bagikan YouTube Music / YouTube / song.link (Setelan > Konten)

- [BARU tahap 18] Scrobbling ke Sonosphere (token, API kompatibel ListenBrainz) dan teal.fm (handle + app password atproto; hanya laporan dengar, belum status sedang diputar)
- [BARU tahap 18] Pencarian Android Auto/suara kini mencari juga di YouTube Music, bukan hanya pustaka
- [BARU tahap 19] Dengar Bersama: "Setujui otomatis permintaan bergabung" (host Terima/Tolak orang baru; yang ditolak diblokir dari ruang). Butuh supabase/tahap52_izin_masuk.sql. Pilihan server tidak berlaku (NafWave punya server sendiri)
- [BARU tahap 17] Saran lagu di Dengar Bersama + "Setujui otomatis saran lagu" (host). Butuh menjalankan supabase/tahap51_saran_lagu.sql
- [BARU tahap 17] Musik pagi (Setelan > Pemutaran lanjutan): notifikasi pada jam pilihan, ketuk untuk memutar playlist pilihan

## Auvalys
- [ada] Dynamic Island & widget, mode performa (hemat), tes ponsel, kualitas gambar/video
- [ada] Data: kualitas unduhan, batas cache lagu/gambar, kosongkan simpanan
- [ada] Poster lagu, mode ambient, layar kunci pemutar, PiP, equalizer
- [DIAUDIT tahap 15] Sudah ada: kecepatan/nada, fade antar lagu, float 32-bit, DAC USB, equalizer. BARU: normalisasi kerasan per lagu (-14/-16/-18 LUFS) dari data loudness YouTube (belum diuji di jaringan nyata)
- [DIAUDIT tahap 16] Preset equalizer sudah ada (11 preset + penguat bass + virtualizer); Riwayat pembaruan (log versi dari GitHub) sudah ada; BARU: Lisensi sumber terbuka di halaman Tentang
- [TIDAK DIBUAT] Klip sampul Spotify (Canvas): tidak ada API publik; hanya bisa lewat akses tidak resmi yang melanggar ketentuan Spotify dan rapuh
- [BARU tahap 17] Menu "Atur suara" di titik tiga pemutar (kecepatan, nada, fade, kerasan, pintasan equalizer)
- [ada] Halaman Info/Tentang aplikasi (versi, kreator, tautan, lisensi)

Tahap berikutnya (usul): 20 = uji silang daftar fitur dengan rekamanmu layar demi layar (cari yang terlewat), lalu perbaikan dari log build.

## Tahap 20 (v1.2.4): poles tampilan, chat dan layar lain
- [BARU] Chat (pribadi, grup, ruang dengar): tekan lama atau ketuk gelembung untuk menu Balas/Salin/Bagikan/Buka tautan/Hapus (dengan getar); gelembung terpilih diberi bingkai
- [BARU] Chat: gulir otomatis hanya bila pembaca di dasar (tidak lagi menarik pembaca yang sedang membaca riwayat); pesan baru saat membaca ke atas dihitung di tombol "↓ N pesan baru"
- [BARU] Chat: pemisah hari "Hari ini"/"Kemarin", avatar inisial pengirim di grup, ekor gelembung hanya di pesan terakhir tiap rangkaian, emoji 1-3 tampil besar tanpa gelembung, kutipan balasan dengan garis aksen dan bisa diketuk untuk loncat ke pesan asli, kartu "Membalas", penghitung karakter mendekati batas, keadaan kosong bergambar
- [BARU] Komponen bersama (Polish.kt): NafEmptyState (ikon bercahaya + judul + petunjuk, otomatis dari teks "Belum ada X. Lakukan Y."), NafSkeletonRows (kerangka berkilau saat memuat), NafErrorState (Coba lagi)
- [BARU] Dipasang di: semua daftar lagu (Koleksi, Favorit, Riwayat, Unduhan, Playlist), grup dan grup publik, ulasan, podcast, rekap teman, riwayat rilis

## Tahap 21 (v1.2.5): perbaikan layar Profil
- [BARU] Foto profil dikecilkan (maks 768 px), arah EXIF diluruskan, disimpan JPEG (sebelumnya disalin utuh, bisa belasan MB)
- [BARU] Panel Edit profil bergaya kartu: penghitung karakter, bio bisa 3 baris, tombol Batal/Simpan, notifikasi "Profil disimpan"
- [BARU] Pita "ganti foto" di avatar milik sendiri (ketiga gaya header), tombol Gaya lebih besar
- [BARU] Angka ringkas (1,2 rb / 3,4 jt); saat statistik server belum ada, gaya TikTok menampilkan Favorit/Playlist/Riwayat dari HP
- [BARU] Keadaan: belum masuk akun (petunjuk), gagal memuat (Coba lagi), kosong bergambar di tab Playlist/Disukai/Badge/Recap
- [BARU] Tab menampilkan jumlah, tab Disukai punya "Tampilkan semua", label "Sedang didengar"/"Terakhir diputar", teks bagikan profil lebih informatif

### Perbaikan v1.2.5 (zip dilengkapi)
- `playback/Social.kt` dilengkapi lagi: `editComment`, `aspects`, `saveAspects`, `publicGroups`, `joinGroup`, `deleteMessage`, `createGroup(name, members, public, desc)`, kelas `AspectRow` dan `PublicGroup`, serta kolom `at`/`edited`/`isPublic`/`desc` pada Comment, Message, Group, GroupMsg. Semuanya dipakai Reviews, ReviewExtras, TogetherScreens, dan FriendsScreen.
