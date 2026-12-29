# MarginTime — UI & Feature Update Blueprint (FINAL v2.0)

> **Status**: FINAL & DISETUJUI PENUH  
> **Aplikasi**: **MarginTime** (`com.margintime.app`) — Repo: `Taznrul/MarginTime`  
> **Aturan Sinkronisasi Wajib**: Seluruh UI, animasi, interaksi, warna, teks, dan alur fitur dalam dokumen ini WAJIB diterapkan secara sinkron pada **Aplikasi Android Asli (Kotlin/XML)** DAN **Preview Web Interaktif (`preview/index.html` → GitHub Pages)**.  
> **Kendala Perangkat**: Laptop lokal hanya memiliki RAM 4 GB. **DILARANG** menjalankan build Gradle, Android SDK, atau emulator secara lokal. Semua build APK dan deploy Web Preview berjalan 100% di cloud melalui **GitHub Actions**.

---

## 1. Elemen Global (Wajib Ada di Seluruh Halaman Aplikasi)

### A. Sidebar (Menu Garis Tiga `≡`)
- **Posisi**: Pojok kiri atas layar (wajib selalu tampil di halaman Home, Customize, maupun Settings).
- **Animasi & Visual**:
  - Saat ditekan, panel sidebar meluncur dengan animasi geser dari **kiri ke kanan**, menutup **1/3 lebar layar**.
  - Area layar di belakang sidebar menjadi **blur halus**.
- **Isi Sidebar (Simpel)**:
  1. Informasi **versi APK MarginTime saat ini** (contoh: `v2.0.x` dari `BuildConfig.VERSION_NAME`).
  2. **Bilah Info** berisi ringkasan/daftar fitur-fitur mendatang (*roadmap*).

### B. Bilah Navigasi Bawah (Bottom Navigation Bar — 3 Kartu Utama)
- **Posisi Permanen**: Seluruh kartu navigasi bawah **tidak pernah berpindah tempat** (selalu menempel tetap di bagian bawah layar pada semua halaman).
- **Transisi Antar-Halaman**:
  - Menggunakan transisi **geser horizontal yang smooth** (misal Home ↔ Customize menggeser kiri/kanan, seakan seluruh halaman berada di 1 lembar kanvas yang sama).
  - **Ilusi Background Parallax**: Background utama ikut diberi ilusi gerakan geser halus berlawanan/mengikuti saat berpindah tab.
- **Konsep Visual & Perbedaan Frame**:
  - 3 tombol bergaya **kartu (card)** berjejer horizontal dengan bentuk/model *frame* tiap kartu dibuat **berbeda**.
  - **Kartu Home** dibuat paling spesial (konsep *card rank legend*).
- **Efek Cahaya Aurora LED (Background Navigasi)**:
  - Di sekeliling/belakang deretan kartu bawah terdapat siluet cahaya LED seperti **Aurora** yang melengkung ke bawah (**garis cahaya di ujung kiri dan kanan lebih tinggi dibanding bagian tengah**), dengan gradasi (*fade*) smooth menyatu ke warna background utama yang gelap.
- **Status Visual 3 Kartu Utama di Masing-Masing Halaman**:
  1. **Saat di Halaman `Home`**:
     - **Card Home (Aktif)**: Beranimasi keluar dari selipan kartu kanan-kirinya sehingga tampak lebih **maju dan lebih besar**, berdiri tegak di tengah dengan warna cerah & *colorful*, serta **efek cahaya LED Aurora berwarna KUNING** di sekeliling/belakangnya.
     - **Card Customize (Kiri) & Card Settings (Kanan) — Tidak Aktif**: Miring sesuai arahnya (kiri/kanan), ukuran mengecil, warna dasar kartu **abu-abu**, namun **ikon/logonya tetap berwarna hanya saja lebih gelap**.
  2. **Saat di Halaman `Customize`**:
     - **Card Customize (Aktif)**: Berdiri tegak di layer teratas, full berwarna cerah, dengan **siluet cahaya neon smooth** di belakang deck-nya.
     - **Card Home (Tidak Aktif — Perlakuan Spesial)**: Memiring ke kanan dan sedikit terpotong (tertutup layer Customize di atasnya). Ukuran mengecil, redup, dan tak berwarna, **NAMUN khusus kartu Home, siluet cahaya di belakangnya tetap ada dalam bentuk siluet putih ke abu-abuan**.
     - **Card Settings (Tidak Aktif)**: Lebih miring lagi ke kanan dan hanya muncul sedikit (tertutup 2 layer), redup/tak berwarna biasa **tanpa** siluet cahaya putih.
  3. **Saat di Halaman `Settings`**:
     - **Card Settings (Aktif)**: Berdiri tegak paling depan & paling tinggi di layer teratas, full berwarna cerah, dengan **siluet cahaya neon smooth** di belakang deck-nya.
     - **Card Home (Tidak Aktif — Perlakuan Spesial)**: Bergeser miring ke kiri dan tertutup sebagian oleh layer kartu Settings, mengecil/redup/tak berwarna, **NAMUN tetap memiliki siluet cahaya putih ke abu-abuan** di belakangnya.
     - **Card Customize (Tidak Aktif)**: Posisi sedikit lebih rendah dibanding Home dan lebih miring lagi ke kiri, redup/tak berwarna biasa **tanpa** siluet cahaya putih.

---

## 2. Halaman Home (Base — Card Tengah)

- **Fokus Utama**: Hanya menampilkan preview acara/jadwal harian dalam bentuk **tumpukan kartu vertikal ala kartu payment** yang dapat digulir (*scroll*) ke atas dan ke bawah.

### A. Area Atas: Pull-to-Refresh & Header Tanggal
- **Fitur Pull-to-Refresh (Area Gradasi LED Atas)**:
  - Disediakan beberapa persen area di bagian paling atas aplikasi yang ditandai dengan **gradasi ala cahaya LED**.
  - Saat user menekan dan menarik dari atas ke bawah di area tersebut, data kartu jadwal dan tampilan akan di-refresh.
  - **Posisi Scroll Tetap**: Setelah refresh selesai, posisi kartu yang terakhir dilihat user **tetap diam di situ** (tidak otomatis kembali ke kartu jadwal saat ini).
  - **Indikator Logo Refresh (`↻`)**: Muncul di area gradasi atas **hanya jika ada perubahan** (perubahan jadwal dari Google Calendar dibandingkan data sebelumnya, atau setelah user menekan `Save` pada perubahan di menu Customize). Logo otomatis **hilang** setelah user melakukan *pull-to-refresh*.
- **Header Hari & Tanggal Dinamis**:
  - Format: **`Hari - Tanggal Bulan Tahun`** (contoh: `Selasa - 06 JANUARI 2027`).
  - Berubah secara dinamis mengikuti tanggal dari kartu jadwal yang sedang berada di tengah layar saat user men-scroll.
  - **Batas Rentang Jadwal**: Scroll kartu dibatasi pada rentang **3 minggu** (**Minggu kemarin, Minggu ini, dan Minggu depan**).

### B. Tumpukan Kartu Jadwal (Scroll, Animasi, Isi & Warna)
- **Mekanisme & Animasi Scroll**:
  - **Scroll Reveal**: Kartu muncul dengan halus saat digulir.
  - **Scroll Snap**: Pengguliran berhenti rapi tepat mengunci di tengah kartu.
  - **Zoom In**: Kartu membesar secara halus saat bergerak menuju tengah layar (posisi fokus).
  - **Blur to Focus**: Sedikit efek buram (*blur*) di ujung kartu bagian atas dan bawah, lalu menjadi tajam (*focus*) saat berada di tengah layar.
- **Struktur Isi & Kotak Info Waktu (`Box Time`) di Tiap Kartu**:
  - Bagian kiri kartu: **Judul Jadwal** dan **Deskripsi**.
  - Pojok kanan atas kartu: **Kotak (`Box Time`) dengan *shape* rapi** berisi:
    - Baris atas: **Ikon Jam + Durasi jadwal** (contoh: `1j`, `45m`, `50m`).
    - Baris bawah:
      - **Kartu Sudah Lewat (Atas)**: Tanda strip (**`-`**).
      - **Kartu Saat Ini (Tengah)**: Keterangan sisa waktu menuju jadwal selanjutnya (contoh: `next: -28m`).
      - **Kartu Akan Datang (Bawah)**: Hitung mundur menuju dimulainya kartu tersebut (contoh: `-28m`).
- **Aturan Warna Berdasarkan 3 Status Kartu**:
  1. **Kartu Sudah Terlewat (di atas kartu saat ini)**: Otomatis berubah menjadi **abu-abu smooth** (kombinasi abu-abu, putih, dan hitam) dengan style/layout tetap sama, memberi kesan waktu sudah berlalu.
  2. **Kartu Saat Ini (di tengah layar)**: Menampilkan **100% warna asli** yang cerah sesuai pengaturan di menu Customize (bagian `CARD`).
  3. **Kartu Akan Datang (di bawah kartu saat ini)**: **Tidak** menggunakan abu-abu, melainkan tetap memakai warna aslinya namun **diredupkan (rekomendasi 50%–80% lebih redup dari warna asli)** dengan **transparansi tetap 100%**.

### C. Baris Informasi Bawah (Di Atas Navigasi 3 Kartu)
- **Sebelah Kiri — Keterangan Jadwal Selanjutnya**:
  - Format: **`Selanjutnya : [JUDUL]`** disertai ikon jam & hitung mundur (contoh: `-28m`).
  - Gaya visual: Teks dibuat lebih cerah dengan **efek neon smooth** agar kontras dan terpisah jelas antara gradasi cerah aurora bawah dan warna background yang gelap.
- **Sebelah Kanan — Tombol Balik ke Kartu Saat Ini (FAB)**:
  - Gaya **Floating Action Button (FAB)** dengan ikon panah dinamis:
    - **Panah ke Atas (`↑`)**: Muncul saat user sedang men-scroll ke bawah (melihat kartu yang akan datang).
    - **Panah ke Bawah (`↓`)**: Muncul saat user sedang men-scroll ke atas (melihat kartu yang sudah lewat).
    - **Hilang Halus (Sembunyi)**: Otomatis menghilang secara halus ketika user sudah berada tepat di kartu jadwal saat ini.

---

## 3. Halaman Customize (Deck Card Kiri)

### A. Mekanisme Deck, 3 Kartu Sub-Menu & Aturan Save Global
- Saat deck **Customize** ditekan, deck beranimasi **mengeluarkan 3 kartu sub-menu secara berurutan ke sebelah kirinya** (urutan kanan → kiri di samping deck Customize):
  1. **`CARD`** *(paling dekat dengan Customize — otomatis menjadi halaman default/base view saat deck Customize dibuka)*
  2. **`PIL & MarginBar`** *(tengah)*
  3. **`ALARM`** *(paling kiri)*
- **Skema Warna & Siluet Sub-Menu**:
  - Ketiga kartu sub-menu (`CARD`, `PIL & MarginBar`, `ALARM`) menggunakan **nuansa warna biru yang berbeda-beda** (harmonis, rapi, tidak terlalu kontras/berantakan).
  - Hanya kartu sub-menu yang sedang aktif yang memunculkan **siluet cahaya biru** di belakangnya; dua lainnya tidak bersiluet sampai dipilih.
- **Aturan Tombol `Save` Manual & Proteksi Alert Belum Save (Berlaku di SEMUA Sub-Menu Customize: `CARD`, `PIL`, `MarginBar`, `ALARM`)**:
  - Perubahan pada live preview baru benar-benar diterapkan secara nyata setelah user menekan tombol **`Save`**.
  - Jika sudah ada perubahan yang belum disimpan lalu user menekan tombol navigasi lain / berpindah halaman, sistem otomatis memunculkan **notifikasi pop-up peringatan**, **memblur background**, dan **menonaktifkan sementara seluruh tombol** kecuali 2 tombol di bawah pop-up: **`Save`** dan **`Lupakan`**.
- **Aturan Scrollbar Auto-Hide (Berlaku di Semua Panel Opsi Customize & Settings)**:
  - Bilah geser vertikal (*scrollbar*) di sisi kanan panel setting **disembunyikan saat diam**, dan baru **muncul otomatis ketika user melakukan gerakan scroll**.

### B. Sub-Menu 1: `CARD` (Kustomisasi Kartu Jadwal)
- **Area Atas**: Siluet gradasi cahaya **Aurora** di ujung atas tetap ada + header **Hari - Tanggal Bulan Tahun** yang dinamis mengikuti jadwal yang sedang digeser di daftar jadwal menu Card ini.
- **Area Sticky (Tetap Diam di Tempat saat panel setting di-scroll)**:
  1. **Daftar Geser Jadwal Ramping (Compact Schedule Picker)**: Menampilkan daftar jadwal berisi **judul lengkap saja tanpa deskripsi** agar ramping, dapat digeser untuk memilih kartu yang ingin dikustomisasi, ditandai **panah penunjuk (`▷`)** di sisi kiri.
  2. **Live Preview Kartu** + **Tombol `Save`** (terhubung dengan indikator refresh `↻` di Home setelah disimpan).
- **Panel Opsi Custom (Scroll Vertikal — Scrollbar Auto-Hide)**:
  1. **Mode Warna (`COLOUR` vs `GRADIENT`)**:
     - Terdapat **kotak ceklist / pemilih mode eksklusif** untuk memilih **1 Warna (`COLOUR`)** di kiri atau **Gradient (`GRADIENT` — 2 warna)** di kanan.
     - Memilih satu mode otomatis **meredupkan & menonaktifkan** seluruh opsi mode lawannya.
     - **5 Template Gaya Gradient** (warna bebas diisi user, maksimal 2 warna):
       1. Linear Horizontal (`0°`)
       2. Linear Vertikal (`90°`)
       3. Diagonal Kiri → Kanan (`45°`)
       4. Diagonal Kanan → Kiri (`135°`)
       5. Radial (Tengah Memudar ke Luar)
     - **Tombol Auto-Color (Flat, bukan gradient)**: Sistem otomatis memberi warna *flat* per kartu. Jika judul jadwal mengandung emoji warna (🟣, 🟢, 🔴, 🔵, 🟡, 🟠), otomatis mengikuti warna emoji tersebut; jika tidak ada emoji, sistem menentukan warna *flat* yang kontras.
     - **Pengelompokan Warna Otomatis**: Jadwal dengan judul/kegiatan serupa di kartu lain otomatis disamakan warnanya (user tetap bebas mengubah manual per kartu).
  2. **Transparansi Kartu (`Transparency`)**: Bilah geser (*slider*) kanan-kiri dengan keterangan persentase di kanan atas bar (contoh: `88%`).
  3. **Efek Glass 3D (`Efek Glass 3D`)**: Kotak ceklist. Jika aktif, menambahkan *shape* bayangan lebih dalam dan **efek cahaya pantulan putih** seakan kaca 3D nyata **tanpa menghilangkan warna utama dominan kartu**.
  4. **Pengaturan Box Time**:
     - Toggle tampilkan/sembunyikan durasi jadwal (menit/jam).
     - Toggle tampilkan/sembunyikan ikon jam.
     - Pilihan warna font hitungan waktu.
     - Toggle tampilkan/sembunyikan hitungan menit menuju jadwal akan datang di baris bawah.
  5. **Opsi Custom Tambahan (Disetujui)**:
     - **Kelengkungan Sudut (Corner Radius)**: Slider kelengkungan sudut kartu.
     - **Garis Tepi & Glow (Card Border)**: Ketebalan garis tepi tipis + warna border/efek neon halus.
     - **Tipografi Kartu**: Warna teks Judul & Deskripsi (Putih / Hitam / Auto-Kontras) dan ukuran font (Kecil / Normal / Besar).
     - **Toggle Deskripsi**: ON/OFF tampilkan teks deskripsi di kartu Home.
     - **Aksi Cepat**: Tombol *"Terapkan ke semua jadwal dengan judul ini"* dan tombol *"Reset ke Default"*.

### C. Sub-Menu 2: `PIL & MarginBar` (Kartu Tengah)
- **Bar 2 Pilihan Atas (Segmented Toggle)**: Bar horizontal berisi **`PIL`** (kiri — *default/base*) dan **`MarginBar`** (kanan). Saat memencet `MarginBar`, *shape* lonjong penanda aktif **bergeser halus** mengurung teks `MarginBar`.

#### 1) Tab `#PIL`
- **Area Preview (`Preview PIL`)**: Ilustrasi **HP bagian atas** (lengkap dengan bezel atas & lensa/notch kamera), ukuran **< ½ bagian HP** karena bagian bawahnya tertutup **gradasi neon ala Aurora** dengan **tombol `Save`** di tengah-tengah gradasi tersebut.
- **Panel Opsi Custom Pil** *(scroll vertikal, scrollbar auto-hide)*:
  - **Position**: `left` | `center` | `right` (opsi terpilih berwarna berbeda tipis & tampak seperti tombol timbul).
  - **Manual (sebelah kanan Position)**: 4 tombol panah arah (**`△`, `◁`, `▷`, `▽`**) menggeser posisi Pil sedikit demi sedikit tiap ketukan.
  - **Width & Length**: Range **`20` (min) – `100` (max)** dengan nilai default wajar di kisaran **`50–60`**, dilengkapi tombol lompat cepat: **`-10`**, **`-5`**, **`▽`**, `[angka]`, **`△`**, **`+5`**, **`+10`**.
  - **Color**: Pilihan **1 Color**, **Gradient (2 warna)**, atau **Mengikuti Warna (Based On) Kartu Home**.
  - **Konten Informasi Waktu**: Pilihan tampilkan durasi total jadwal / sisa waktu hingga selesai / keduanya / judul + sisa waktu.
  - **Opsi Tambahan**: Transparansi Pil, Corner Radius, Tipografi (ukuran & warna teks), Efek Neon Border/Shadow, Reset Default.

#### 2) Tab `#MARGINBAR`
- **Area Preview (`Preview MarginBar`)**: Ilustrasi **HP bagian bawah (Bezel Bawah HP)** ukuran **< ½ bagian HP**, transisi gradasi halus ke arah atas agar tidak kaku, serta **siluet cahaya Aurora neon** dengan **tombol `Save`** di tengah-tengahnya.
- **Panel Opsi Custom MarginBar** *(scroll vertikal, scrollbar auto-hide)*:
  - **Model**: Pilihan **Ujung ke Ujung (Full-Width)** atau **Bentuk Pil Panjang Mengambang (Floating Pill)**.
  - **Manual Position**: 4 tombol panah gerak bebas (**Atas, Bawah, Kiri, Kanan**).
  - **Width & Length**: Sama seperti Pil (`-10`, `-5`, `▽`, `[angka]`, `△`, `+5`, `+10`).
  - **Color**: **1 Color**, **Gradient (2 warna)**, atau **Mengikuti Warna Kartu Home**.
  - **Opsi Tambahan**: Konten Teks (**Judul Saja** wajib 1 baris auto-resize vs **Judul + Sisa Menit**), Transparansi (default rekomendasi **85%–90%** AMOLED, bisa diubah ke **100% solid**), Corner Radius (mode floating), Glow/Shadow tipis, Reset Default.

### D. Sub-Menu 3: `ALARM` (Kartu Paling Kiri)
- **Area Atas**: Bar label **`ALARM`** + teks **`Preview Alarm`**, **Preview HP utuh (1 layar penuh)**, diikuti gradasi Aurora neon halus dengan **tombol `Save`** di tengah-tengahnya.
- **Struktur Visual Layar Alarm (di Preview & `AlarmActivity` Asli)**:
  1. **Ikon Jam Alarm**: Tanda waktu jadwal telah tiba.
  2. **Keterangan Jam Jadwal**: Rentang waktu (contoh: `09:00 - 10:30`).
  3. **Teks Motivasi (Opsional)**: Letaknya di bawah jam jadwal dan sebelum judul. **Default kosong** (maks 60 karakter).
  4. **Judul Jadwal**: Ukuran font besar, **maksimal 2 baris**.
  5. **Kotak Deskripsi**: Dibungkus *shape* persegi panjang rapi menyesuaikan panjang teks dengan **aksen visual pada frame/pinggiran**. Jika mode *"Deskripsi Separuh"* aktif, muncul **kotak panah ke bawah (`▼`)** yang jika ditekan menampilkan deskripsi utuh.
  6. **Tombol `Mulai`**: Berbentuk bar/shape utama dengan **aksen visual** (tidak polos).
  7. **Bar `Tunda` dengan Mekanisme Trek/Lintasan Menantang**:
     - Berbentuk bar/shape beraksen visual. Awalnya menampilkan teks **`Tunda [X] menit`** di sebelah kiri **lingkaran geser (`○`)**.
     - **1 Trek Acak per Alarm**: Hanya muncul **1 trek** dalam 1 sesi alarm, dipilih secara **random** dari banyak variasi pola trek menantang (6 pola sketsa referensi: zigzag tajam, gelombang, patah-patah, berliku, tangga, serta variasi tambahan).
     - **Efek Saat Lingkaran Mulai Ditekan & Digeser**:
       - Teks `Tunda ... menit` langsung **menghilang** dan **digantikan oleh trek/lintasan yang baru muncul**.
       - Separuh layar atas (dari atas ke tengah) berubah menjadi **gradasi warna merah pekat ke memudar** menampilkan **Teks Peringatan** (elemen latar atas seperti ikon jam, jam jadwal, motivasi diredupkan/disembunyikan sementara agar teks peringatan terbaca sangat jelas tanpa bertabrakan).
     - **Saat Selesai Sampai Ujung (Finish)**: Perangkat **bergetar** (mengikuti pengaturan getar di Settings) dan jadwal resmi ditunda.
- **Panel Opsi Custom Alarm** *(scroll vertikal, scrollbar auto-hide)*:
  1. **Dropdown Tampilan Deskripsi**: `Tidak menampilkan deskripsi sama sekali` / `Menampilkan deskripsi separuh` / `Menampilkan seluruh deskripsi`.
  2. **Durasi Tunda (`Tunda ... menit`)**: Default **`5` menit**.
  3. **Isi Peringatan**: Maksimal **80 karakter**. Default: *"Menunda sekarang hanya memindahkan beban ke nanti. Yakin mau mundur?"*.
  4. **Kolom Motivasi**: Maksimal **60 karakter**. Default: **kosong**.

---

## 4. Halaman Settings (Deck Card Kanan)

### A. Mekanisme Deck & 3 Kartu Sub-Menu
- Saat deck **Settings** ditekan, deck beranimasi **mengeluarkan 3 kartu sub-menu secara berurutan ke sebelah kanannya** (urutan kiri → kanan di samping deck Settings):
  1. **`PIL & MarginBar`** *(default/base view saat deck Settings dibuka)*
  2. **`ALARM`** *(tengah)*
  3. **`DATA`** *(paling kanan)*
- Hanya kartu sub-menu yang sedang aktif yang memunculkan siluet cahaya neon Aurora di belakangnya.

### B. Sub-Menu 1: `PIL & MarginBar` (Settings)
- **Area Atas (Sticky — Tetap Diam saat opsi di bawah di-scroll)**:
  1. **Bar 2 Pilihan (`PIL` | `MarginBar`)**: Shape lonjong bergeser halus sama seperti di Customize.
  2. **Saklar Utama ON/OFF Besar (Gaya Khusus: Haptic Squish Neon)**:
     - Menyalakan/mematikan fitur Pil atau MarginBar secara instan **tanpa mematikan izin mengambang sistem HP** (izin tetap dikelola di menu `DATA`).
     - **Animasi & Visual**: Glow neon + gradasi cahaya radial di sekitar toggle (**Merah** saat OFF, **Hijau** saat ON). Saat ditekan, lingkaran di dalam toggle **bergetar sebentar di tempat**, lalu **melesat ke sisi seberang** dan **menghantam dengan efek *haptic squish*** disertai elemen visual getaran keluar dari toggle.
     - **Eksekusi Sinkron Animasi**: Fitur tidak langsung berubah pada milidetik sentuhan, melainkan **menunggu hingga lingkaran sampai ke sisi seberang**, barulah status Pil/MarginBar benar-benar berubah.
     - **Label Status**: Teks **`ON`** (saat nyala) / **`OFF`** (saat mati) tepat di bawah toggle besar.
  3. **Garis Pemisah (Heading Divider)**: Garis horizontal dengan **ikon petir kecil (`⚡`) bergerak** di tengahnya.
- **Area Bawah (Scroll Vertikal — Scrollbar Auto-Hide, memakai Toggle Ceklist Normal & Kotak Ceklist Normal)**:
  - **1) Tab `#PIL` (Nilai Default Terkunci)**:
    - **Auto-Hide Saat Layar Penuh (Per-App Fullscreen)**: **Default `OFF`** *(tetap nyala walau fullscreen; jika dinyalakan, menggunakan sistem daftar aplikasi + `+ Add Your App` yang hanya sembunyi saat fullscreen)*.
    - **Sembunyikan Saat Keyboard Terbuka**: **Default `OFF`** *(tetap nyala walau memakai keyboard)*.
    - **Tampilkan di Lock Screen (Layar Kunci)**: **Default `ON`** *(tampil di lockscreen)*.
    - **Ketuk Pil untuk Buka MarginTime**: **Default `OFF`** *(tetap tembus sentuhan / click-through)*.
    - **Tampilkan Saat Jam Kosong**: **Default `OFF`** *(disembunyikan otomatis saat tidak ada jadwal; jika `ON`, tetap tampilkan info jadwal berikutnya)*.
  - **2) Tab `#MARGINBAR`**:
    - **Perilaku Saat Keyboard Terbuka**: Opsi sembunyikan otomatis saat mengetik vs biarkan tetap tampil.
    - **Daftar Aplikasi & Deteksi Fullscreen (Per-App Toggle)**:
      - Gaya kontrol: Toggle ceklist normal / kotak ceklist normal (default semua aktif).
      - **Aturan Kunci**: MarginBar **hanya** disembunyikan saat aplikasi terkait benar-benar berada dalam **mode Fullscreen** (menonton video layar penuh / bermain game). Selama tidak fullscreen (contoh: scroll beranda YouTube), MarginBar **tetap muncul**.
      - Daftar bawaan (YouTube, TikTok, Instagram, Chrome/Browser, Netflix, dll.) + tombol **`+ Add Your App`** untuk menambah aplikasi terinstal di perangkat tanpa batas.

### C. Sub-Menu 2: `ALARM` (Settings — Toggle/Checkbox Normal, Scrollbar Auto-Hide)
1. **Getar Saat Alarm Berbunyi**: Toggle ON/OFF (izin `VIBRATE`).
2. **Getar Saat Trigger Tunda Selesai (Finish Trek)**: Toggle ON/OFF.
3. **Durasi Alarm Berbunyi (Jika Tanpa Respon)**: Pilihan durasi (30 detik / 1 menit / 2 menit / 5 menit).
4. **Add Alarm Replay (Ulangi Jika Tidak Direspon)**: Mengatur setelah berapa menit alarm berbunyi lagi dan sampai berapa kali pengulangan (tombol `+ Add Alarm Replay`).
5. **Nada Dering Alarm**: Default **musik/nada bawaan perangkat**, dengan opsi memilih **file audio lokal dari perangkat**.
6. **Volume Naik Bertahap (Fade-In)**: **Default `ON`** *(agar tidak mengagetkan)*.
7. **Tembus Mode Hening / DND**: **Default `OFF`** *(jika HP sedang mode hening, alarm tidak berbunyi)*.
8. **Tombol `Uji Alarm Sekarang (Test Alarm)`**: Membuka langsung layar alarm untuk menguji bunyi, getar, deskripsi, dan trek tunda.
9. **Kartu Sneak Peek (Paling Bawah)**:
   - Teks di dalam *shape* khusus di ujung bawah halaman:
     > *"Sneak peek: Update selanjutnya bisa custom alarm di masing-masing jadwal, maka akan berbeda bunyi tiap alarm jadwal."*

### D. Sub-Menu 3: `DATA` (Settings — Titik Awal Aplikasi & Zona Bahaya)
- **Alur Pengguna Baru (First-Time Onboarding)**:
  - Saat user pertama kali membuka MarginTime (belum ada link iCal / pertama kali install), aplikasi **otomatis masuk ke halaman `DATA` ini terlebih dahulu** (bukan Home), lengkap dengan **panduan tutorial singkat sekali pakai** khusus di halaman ini.
- **1. Koneksi Google Calendar (iCal / `.ics`) — Paling Atas**:
  - Kolom input/paste link iCal Google Calendar + tombol **`Save`** di sebelah kanan.
  - Setelah berhasil dibaca, muncul **indikator teks sukses** di bawahnya beserta **jumlah acara/jadwal yang terbaca** (contoh: `✓ Berhasil! 14 jadwal terbaca dari Google Calendar`).
- **2. Pusat Seluruh Izin Aplikasi (Toggle Ceklist Normal)**:
  - Izin **Overlay / Tampil di Atas Aplikasi Lain** (`SYSTEM_ALERT_WINDOW`)
  - Izin **Alarm Layar Penuh** (`USE_FULL_SCREEN_INTENT`)
  - Izin **Notifikasi & Alarm Tepat Waktu** (`POST_NOTIFICATIONS` / `SCHEDULE_EXACT_ALARM`)
  - Izin **Matikan Pembatasan Baterai (Unrestricted)** (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`)
  - Izin **Akses Penggunaan / Deteksi Fullscreen** (`PACKAGE_USAGE_STATS` — untuk auto-hide fullscreen)
  - Izin **Pasang Aplikasi Tidak Dikenal** (`REQUEST_INSTALL_PACKAGES` — untuk Auto-Update APK)
- **3. Interval Sinkronisasi Otomatis**:
  - Pilihan: **`15 menit` / `30 menit` / `1 jam` / `Manual`** + indikator teks **`Terakhir disinkronkan: [waktu]`**.
- **4. Auto-Update APK (`Cek Update APK`)**:
  - Menampilkan versi aplikasi saat ini (`v2.0.x`) + tombol **`Cek Update APK`** yang terhubung ke GitHub Releases (`version.json` + `DownloadManager` + `FileProvider`).
- **5. Backup & Restore Pengaturan Customize (Export / Import JSON)**:
  - Tombol **Export JSON** dan **Import JSON** agar seluruh pengaturan warna kartu, posisi/ukuran Pil & MarginBar, dan teks alarm aman saat ganti HP atau instal ulang.
- **6. Zona Berbahaya — `Reset Data / Hapus Cache Jadwal` (WARNA MERAH KONTRAS MENCENGKAM)**:
  - Dipisahkan dalam kontainer/kartu **Zona Bahaya** berwarna **merah kontras mencengkam** (`#D50000` / `#FF1744`, border merah menyala, ikon peringatan `⚠️`) agar user langsung sadar ini aksi berisiko/hati-hati.
  - Dilengkapi **dialog konfirmasi** sebelum benar-benar menghapus cache jadwal atau mereset seluruh data.

---

## 5. Spesifikasi Teknis MarginBar (Taskbar Jadwal Bawah)
- **Overlay**: `WindowManager` dengan `TYPE_APPLICATION_OVERLAY`, `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL`.
- **Posisi Adaptif**: Membaca `WindowInsets.Type.navigationBars()` — menempel bawah pada navigasi gestur, dan otomatis terangkat tepat di atas bilah navigasi pada HP navigasi 3 tombol.
- **Bersih Saat Alarm**: Otomatis disembunyikan saat `AlarmActivity` aktif, lalu muncul kembali setelah tombol `Mulai` atau trek `Tunda` selesai.
- **Aturan Teks**: Wajib 1 baris (`maxLines="1"`, `autoSizeTextType="uniform"` minimal `9sp`) agar judul panjang selalu muat.

---

## 6. Referensi Visual 5 Sketsa (Lengkap 5/5)
1. **Sketsa 1 (`HP - TAMPILAN HOME`)**: Sidebar `≡`, gradasi Pull-to-Refresh `↻`, header tanggal dinamis, stack 3 kartu (Box Time pojok kanan atas), teks neon `Selanjutnya : JUDUL -28m`, FAB panah dinamis, bottom nav 3 kartu + Aurora melengkung.
2. **Sketsa 2 (`HP - TAMPILAN CUSTOMIZE — CARD`)**: Deck 3 sub-menu biru, daftar jadwal ramping + panah `▷`, live preview sticky, scrollbar auto-hide, ceklist eksklusif Colour/Gradient, Transparency, Efek Glass 3D, Box Time.
3. **Sketsa 3 (`HP - TAMPILAN CUSTOMIZE — PIL & MARGINBAR`)**: Segmented toggle `PIL | MarginBar`, preview bezel atas/bawah HP (< ½ layar) + Aurora & tombol `Save`, alert belum save, Position timbul, Manual 4 arah, Width/Length (`-10/-5/+5/+10`).
4. **Sketsa 4 (`HP - TAMPILAN CUSTOMIZE — ALARM`)**: Preview HP utuh 1 layar penuh, Aurora & tombol `Save`, 6+ pola trek menantang acak, gradasi merah peringatan separuh atas, dropdown deskripsi, input menit tunda, isi peringatan, motivasi.
5. **Sketsa 5 (`HP - TAMPILAN SETTINGS`)**: Deck Settings (`PIL & MarginBar`, `ALARM`, `DATA`), saklar besar Haptic Squish Neon + ON/OFF, divider garis petir bergerak, kontrol toggle/checkbox normal, kartu Sneak Peek, dan Zona Bahaya merah di DATA.
