# Kalender Falak (Android APK + Widget Live + Notifikasi Sholat)

Proyek Android siap build otomatis melalui **GitHub Actions** (tanpa perlu install Android Studio).

## Fitur Utama (v16)
- **Widget Layar Utama Live (Anti Macet):** Menggunakan `Chronometer` *native* Android untuk hitung mundur berjalan setiap detik serta alarm transisi tepat waktu (`USE_EXACT_ALARM` / `SCHEDULE_EXACT_ALARM`), sinkronisasi jadwal & tanggal Hijriyah 7 hari (Hisab Qath'i Al Anwar / Meeus / Isbat), dan mengikuti zona waktu markaz aktif.
- **Notifikasi Waktu Sholat & Menu Tambah Nada (Pengaturan):** Saklar notifikasi latar belakang untuk Imsak & 5 waktu sholat, nada dering default sederhana, serta **Menu Tambah Nada** manual untuk menambahkan file audio `.mp3` (Azan / Tarhim Imsak) dari memori HP.
- **Kalkulator Hisab (Trigonometri & Rumus Falak):** Lengkap dengan tombol tanda negatif `(-)` dan `π` dalam tata letak rapi, perkalian implisit (`2sin(30)`, `2π`), pangkat bilangan/sudut negatif (`-2^2`, `-6°44'^2`), serta 15 template rumus falak.
- **Hisab Lengkap Offline:** Kalender Hijriyah–Masehi, Ijtima' (*Hisab Qath'i Al Anwar* & *Ephemeris Jean Meeus* berkoreksi ΔT), Waktu Sholat (*Tafshilul Hisab*), Kompas & Arah Qiblat, Roshdul Qiblat, Selisih WIB/WIS, Selisih Antar Daerah, dan Deklinasi Matahari.

## Cara Build APK di GitHub
1. Ekstrak seluruh isi file ZIP ini dan unggah ke repositori GitHub (pastikan folder `.github/workflows/build-apk.yml` ikut terunggah).
2. Buka tab **Actions** pada repositori GitHub Anda.
3. Pilih workflow **Build Kalender Falak APK** lalu tunggu selesai (hijau).
4. Unduh file **`Kalender-Falak-APK`** (`Kalender-Falak-v16.apk`) pada bagian **Artifacts**.
