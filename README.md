# MarginTime

Aplikasi Android minimalis (Kotlin + XML View murni, tanpa Jetpack Compose) untuk menyinkronkan jadwal Google Calendar lokal menjadi **pill indikator mengambang permanen di tepi layar** dan **alarm layar penuh ala panggilan masuk**.

Dirancang ringan untuk pemakaian pribadi (sideload APK) dan kompilasi cloud sepenuhnya lewat GitHub Actions tanpa Android Studio lokal.

## Fitur Utama

- **Sinkronisasi Google Calendar Langsung**: Membaca jadwal hari ini (termasuk jadwal berulang) dari database kalender perangkat lewat `CalendarContract.Instances` tanpa OAuth. Event sepanjang hari (`ALL_DAY`) otomatis diabaikan.
- **Pill Mengambang Permanen (`SYSTEM_ALERT_WINDOW`)**: Menampilkan judul jadwal aktif + hitung mundur menit tersisa (atau `Next: [judul]` saat jeda) di tepi kanan atas layar, diperbarui tiap 15 detik, tanpa `AccessibilityService`, dan kompatibel Android 15+ (`specialUse` foreground service setelah overlay terpasang).
- **Alarm Layar Penuh ala Panggilan Masuk**: Menggunakan `AlarmManager.setAlarmClock()` (menembus mode Doze) dan `USE_FULL_SCREEN_INTENT` untuk menyalakan layar di atas lockscreen dengan 2 tombol tegas: **Mulai** dan **Tunda 5 menit**, serta penjadwalan berantai otomatis (termasuk setelah HP restart).
- **Dasbor Izin Minimalis**: Tema gelap dengan status live seluruh izin dan shortcut langsung ke pengaturan Android.

## Spesifikasi Teknis

- **Package**: `com.margintime.app`
- **SDK**: `minSdk = 26` (Android 8.0) | `targetSdk = 35` | `compileSdk = 35`
- **Build**: AGP `8.5.2`, Gradle `8.7`, Kotlin `1.9.24`, JDK `17`

## Cara Build & Download APK (GitHub Actions)

1. Push repositori ini ke branch `main` di GitHub (atau jalankan manual lewat tab **Actions → Build MarginTime APK → Run workflow**).
2. Tunggu proses kompilasi selesai.
3. Unduh artifact **`MarginTime-debug-apk`** dari halaman run GitHub Actions, ekstrak `app-debug.apk`, lalu pasang di HP Android Anda.

## Pengaturan Awal di HP

1. Buka **MarginTime**.
2. Aktifkan keempat tombol izin secara berurutan (Kalender & Notifikasi, Overlay, Alarm Layar Penuh untuk Android 14+, dan Bebas Optimasi Baterai).
3. Tekan **Sinkronisasi & Aktifkan MarginTime**.

## Lisensi

Open-source untuk pemakaian pribadi maupun pengembangan lanjutan.
