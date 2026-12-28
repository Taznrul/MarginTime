# Aturan Sinkronisasi Wajib MarginTime (APK Android ↔ Preview Web)

Aturan ini berlaku permanen untuk setiap revisi, fitur baru, maupun perbaikan tampilan di repositori **MarginTime** (`com.margintime.app`).

## 1. Perubahan pada Aplikasi Android → Wajib Update Preview Web
Setiap kali ada perubahan pada:
- Layout XML (`app/src/main/res/layout/*`)
- Warna, string, drawable, atau tema (`app/src/main/res/values/*`, `app/src/main/res/drawable/*`)
- Logika UI, tombol, status izin, jadwal, pill overlay, layar alarm, atau dialog update (`app/src/main/java/com/margintime/app/*`)

Agen **WAJIB** langsung memperbarui `preview/index.html` di dalam commit yang sama agar tampilan, palet warna, teks, tombol, dan alur interaksi Preview Web di GitHub Pages selalu **100% sejalan** dengan APK Android asli.

## 2. Perubahan pada Preview Web → Selaraskan ke Aplikasi Android
Sebaliknya, jika ada permintaan untuk mengubah desain, warna, teks, atau perilaku di `preview/index.html`, agen wajib menanyakan atau langsung menerapkan perubahan yang setara ke file XML/Kotlin di folder `app/` agar APK asli dan Preview Web tidak pernah melenceng satu sama lain.

## 3. Larangan Build Lokal (Laptop RAM 4 GB)
- **DILARANG** menjalankan build Android, Gradle (`./gradlew`, `gradle`), Android SDK, atau emulator secara lokal di perangkat ini.
- Seluruh kompilasi APK (`assembleRelease`) dan publikasi (`GitHub Releases`) dijalankan 100% di cloud via `.github/workflows/build-apk.yml`.
- Seluruh publikasi Preview Web dijalankan 100% di cloud via `.github/workflows/deploy-preview.yml`.
