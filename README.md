<div align="center">

<img src="docs/assets/nimzz_camera_icon.png" alt="Nimzz Camera app icon" width="112" height="112" />

# Nimzz Camera

**Beranda kamera bawaan HP, kamera Nimzz, filter film, editor GPU lanjutan, dan versi iOS**
**Phone-camera home, Nimzz camera, film filters, an advanced GPU editor and an iOS version**

<p>
  <img src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/CameraX-1.5.0-3DDC84?style=flat-square&logo=android&logoColor=white" alt="CameraX" />
  <img src="https://img.shields.io/badge/OpenGL%20ES-2.0-5586A4?style=flat-square&logo=opengl&logoColor=white" alt="OpenGL ES 2.0" />
  <img src="https://img.shields.io/badge/Min%20SDK-24-0A0A0C?style=flat-square" alt="Min SDK 24" />
  <img src="https://img.shields.io/badge/Target%20SDK-36-0A0A0C?style=flat-square" alt="Target SDK 36" />
  <img src="https://img.shields.io/badge/Icons-Font%20Awesome%20Free-528DD7?style=flat-square&logo=fontawesome&logoColor=white" alt="Font Awesome Free" />
  <img src="https://img.shields.io/badge/100%25-Offline-E5392F?style=flat-square" alt="100% offline" />
</p>

<img src="docs/assets/preview-hero.png" alt="Nimzz Camera: permission screen, camera with film rail, and darkroom" width="900" />

<sub>Semua gambar di dokumen ini adalah ilustrasi desain yang dirender dari token desain aplikasi, bukan tangkapan layar dari perangkat. / All images in this document are design illustrations rendered from the app's design tokens, not device screenshots.</sub>

</div>

---

## Daftar isi / Contents

- [Preview](#preview)
- [Bahasa Indonesia](#bahasa-indonesia)
- [English](#english)
- [Megapiksel dan mode bawaan ponsel / Megapixels and phone modes](#megapixel)
- [Galeri, stabilizer, dan kualitas video / Gallery, stabilizer and video quality](#media)
- [Kamera bawaan, editor lanjutan, dan iOS / Stock camera, advanced editor and iOS](#studio)
- [Gestur dan cara pakai / Gestures and usage](#usage)
- [Bahasa desain / Design language](#design)
- [Arsitektur / Architecture](#architecture)
- [Struktur proyek / Project structure](#structure)
- [Izin / Permissions](#permissions)
- [Build dan instalasi / Build and install](#build)
- [Signing key otomatis / Automatic signing keys](#keys)
- [GitHub Actions CI/CD](#ci)
- [Pemecahan masalah / Troubleshooting](#troubleshooting)
- [Lisensi dan kredit / License and credits](#credits)

---

<a id="preview"></a>
## <img src="docs/assets/icons/images.svg" width="22" height="22" align="top" alt="" /> Preview

<table>
  <tr>
    <td align="center" width="25%"><img src="docs/assets/preview-camera.png" alt="Camera screen with film rail open" /><br /><sub><b>Kamera + film rail</b><br />Camera with the film rail</sub></td>
    <td align="center" width="25%"><img src="docs/assets/preview-video.png" alt="Video recording with progress ring" /><br /><sub><b>Rekam video</b><br />Recording, ring fills over 60 s</sub></td>
    <td align="center" width="25%"><img src="docs/assets/preview-darkroom.png" alt="Darkroom editor with before and after split" /><br /><sub><b>Kamar gelap</b><br />Darkroom, split compare</sub></td>
    <td align="center" width="25%"><img src="docs/assets/preview-settings.png" alt="Camera settings sheet" /><br /><sub><b>Pengaturan</b><br />Camera settings</sub></td>
  </tr>
</table>

<table>
  <tr>
    <td align="center" width="26%"><img src="docs/assets/preview-home.png" alt="Home with phone camera photos, new-photo banner and action bar" /><br /><sub><b>Beranda</b>: buka kamera bawaan HP, foto baru langsung bisa diedit<br />Home: open the phone's own camera, new shots are one tap from the editor</sub></td>
    <td align="center" width="74%"><img src="docs/assets/preview-editor.png" alt="Editor tabs: curves, color wheels, local brush" /><br /><sub><b>Editor lanjutan</b>: kurva, color balance, masker lokal<br />Advanced editor: curves, color balance, local masks</sub></td>
  </tr>
</table>

<table>
  <tr>
    <td align="center"><img src="docs/assets/preview-gallery.png" alt="Gallery grid with video badges and the photo viewer with share, edit and delete" width="620" /><br /><sub><b>Galeri dan penampil</b>: foto dan video hasil jepretan, bagikan, edit, hapus<br />Gallery and viewer: photos and videos you shot, share, edit, delete</sub></td>
  </tr>
</table>

<table>
  <tr>
    <td align="center" width="60%"><img src="docs/assets/preview-level.png" alt="Horizon level, tilted and level" /><br /><sub><b>Level horizon</b>: putih saat miring, hijau saat rata / white when tilted, green when level</sub></td>
    <td align="center" width="40%"><img src="docs/assets/preview-permission.png" alt="Camera permission screen" width="260" /><br /><sub><b>Izin kamera</b><br />Permission screen</sub></td>
  </tr>
</table>

---

<a id="bahasa-indonesia"></a>
## <img src="docs/assets/icons/language.svg" width="22" height="22" align="top" alt="" /> Bahasa Indonesia

### Ringkasan

**Nimzz Camera** adalah aplikasi kamera foto dan video native Android dengan antarmuka gelap yang netral, supaya warna foto di viewfinder tidak terpengaruh warna antarmuka. Seluruh pipeline kamera, deteksi kemampuan perangkat keras, filter warna GPU real-time, penyimpanan preset, dan editor foto **Darkroom** berjalan **100% offline**. Tidak ada kontrol palsu: setiap fitur dicek dulu ke sensor lewat CameraX `CameraInfo` dan Camera2 `CameraCharacteristics` sebelum muncul di layar.

### Fitur utama

| Modul | Kemampuan |
| :--- | :--- |
| **Kamera foto** | Pratinjau real-time, ganti lensa depan/belakang, flash (`Off`, `Auto`, `On`, `Torch`), pinch-to-zoom dan tombol zoom, kompensasi eksposur (EV), fokus manual berbasis diopter bila sensor mendukung, panduan komposisi (sepertiga, rasio emas, garis bidik, diagonal), pilihan resolusi JPEG langsung dari sensor. |
| **Mode bawaan ponsel** | HDR, Malam, Potret, Haluskan wajah, dan Otomatis lewat CameraX Extensions. Memakai pemrosesan multi-frame milik pembuat ponsel dan hanya muncul bila ponsel membukanya untuk aplikasi pihak ketiga. |
| **Film rail** | 26 filter bawaan (11 awal ditambah 15 baru: Sunday 200, Harbor 400, Neon Night 800, Tungsten 500T, Teal and Orange, Bleach Bypass, Cross Process, Instant Fade, Matte Pastel, Dusk Cine, Super 8 Warm, Expired 1998, Noir High Contrast, Silver Soft, Sepia Tone), slider intensitas 0 sampai 100%, dan preset kustom yang disimpan di Room. Setiap frame memperlihatkan **foto terakhirmu yang sudah terkena filter** (bukan kotak warna), dan memakai foto contoh bila galeri masih kosong. Dirender GPU yang sama untuk pratinjau, foto tersimpan, dan Darkroom. |
| **Video** | Pilihan kualitas 4K, 1080p, 720p, dan 480p sesuai yang dilaporkan ponsel, timer dan cincin progres, pilihan FPS sesuai sensor. |
| **Stabilizer** | Tiga pilihan: Mati, Standar (stabilisasi bawaan ponsel), dan **Gyro** (stabilizer perangkat lunak berbasis gyroscope, kamera belakang, mode Video). Ada juga **rana stabil** yang menunggu ponsel berhenti bergerak sebelum memotret. |
| **Galeri** | Semua foto dan video dari `Pictures/Nimzz Camera` dan `Movies/Nimzz Camera`, tetap ada setelah aplikasi ditutup. Grid dengan lencana durasi video, penampil geser, putar video, bagikan, edit di Darkroom, dan hapus. |
| **Level horizon** | Garis level dari accelerometer, muncul bersama panduan komposisi apa pun selain Off. Berubah hijau saat ponsel rata (toleransi sekitar 1 derajat). |
| **Beranda** | Layar pertama. Tombol Foto dan Video membuka **aplikasi kamera bawaan HP** (resolusi, fps, dan mode penuh sesuai ponsel). Foto baru dari kamera bawaan muncul sebagai banner dan bisa langsung diedit. Kamera Nimzz tetap tersedia sebagai pilihan kedua. |
| **Darkroom** | 9 tab: Filter, Sesuaikan, Warna (HSL, color balance 3 roda, channel mixer), Kurva (master, R, G, B), Efek (halation, bloom, filter lembut, light leak, double exposure), Lokal (linear, radial, kuas, rentang luminans), Potong (rasio sinema, luruskan, perspektif), Bingkai (strip 35mm, film 120, cap tanggal, watermark), dan Resep. Perbandingan sebelum/sesudah (geser atau tekan-tahan), simpan sebagai preset, impor lewat Photo Picker tanpa izin penyimpanan luas, ekspor resolusi penuh ke `Pictures/Nimzz Camera`. |
| **Alur kerja** | Simpan resep (filter + penyesuaian + efek) lalu terapkan ke banyak foto sekaligus (pilih beberapa foto, Terapkan resep), susun **half-frame** dari dua foto, dan **cull** (tolak/pulihkan foto, filter Semua, Dipertahankan, Ditolak). |
| **Dua bahasa** | Bahasa Indonesia dan English, mengikuti sistem atau dipilih langsung di Pengaturan tanpa memuat ulang kamera. |

### Yang baru di desain ini

| Area | Sebelumnya | Sekarang |
| :--- | :--- | :--- |
| Warna | Hitam kebiruan, aksen merah dan kuning dipakai dekoratif | Abu netral murni. Warna hanya untuk status: kuning = diubah manual, merah = merekam, hijau = level |
| Font | Inter satu file (semua weight tampil Regular) dan JetBrains Mono untuk semua label | Fira Sans Regular, Medium, SemiBold yang benar-benar terpisah; JetBrains Mono hanya untuk angka (EV, timer, persen) |
| Ikon | Material Icons | Font Awesome Free, tanpa emoji |
| Layar kamera | Pita atas dan bawah solid menutup viewfinder | Gradasi transparan, viewfinder terlihat penuh |
| Shutter | Cincin statis | Animasi tekan, berubah jadi kotak saat merekam, cincin merah terisi per 60 detik |
| Mode foto/video | Dua label kecil | Saklar kapsul dengan indikator bergeser, merah saat Video |
| Preset | Chip kecil | **Film rail**: bingkai film berlubang perforasi dengan nomor frame |
| Slider | Mengisi dari kiri | Slider bipolar mengisi dari titik nol untuk EV dan semua penyesuaian Darkroom |
| Umpan balik | Tanpa getar | Haptic halus saat ganti mode, zoom, preset; haptic tegas saat shutter |
| Label | HURUF BESAR monospace | Sentence case |

---

<a id="english"></a>
## <img src="docs/assets/icons/language.svg" width="22" height="22" align="top" alt="" /> English

### Overview

**Nimzz Camera** is a native Android photo and video camera with a neutral dark interface, so the interface never tints how you judge the colors in the viewfinder. The whole camera pipeline, hardware capability probing, real-time GPU color grading, preset storage and the **Darkroom** photo editor run **100% offline**. There are no fake controls: every feature is probed through CameraX `CameraInfo` and Camera2 `CameraCharacteristics` before it is shown.

### Key features

- **Photo camera**: live preview, front/rear switch, flash (`Off`, `Auto`, `On`, `Torch`), pinch zoom and zoom stops, hardware EV compensation, diopter-based manual focus where the sensor supports it, composition guides (thirds, golden ratio, crosshair, diagonal) and sensor-reported JPEG resolutions.
- **Phone modes**: HDR, Night, Portrait, Face retouch and Auto through CameraX Extensions. They use the phone maker's own multi-frame processing and only appear when the phone exposes them to third-party apps.
- **Film rail**: 26 built-in filters, each frame showing your latest photo with the filter applied (a sample scene when the gallery is empty), 0 to 100% intensity, and custom presets persisted with Room. The same GLSL shader renders the live preview, the saved photo and the Darkroom, so the look is identical everywhere.
- **Video**: 1080p with a timer and a progress ring, sensor-reported FPS options, and EIS / Preview Stabilization enabled only when the hardware reports support.
- **Horizon level**: accelerometer-based line shown with any composition guide other than Off. It turns green when the phone is level (about 1 degree tolerance).
- **Home**: the Photo and Video buttons open the phone's own camera app, so you get its full resolution, frame rate and modes. New shots show up as a banner you can edit in one tap. The Nimzz camera stays as the second option.
- **Advanced darkroom**: 9 tabs (Filters, Adjust, Color with HSL / 3-way balance / channel mixer, Curves, Effects with halation, bloom, soft filter, light leak and double exposure, Local masks with linear, radial, brush and luminance range, Crop with cine aspect ratios, straighten and perspective, Frame with 35mm strip, 120 film, date back and watermark, and Looks).
- **Workflow**: save a look, batch-apply it to many photos, build a half-frame pair from two photos, and cull (reject / restore with All, Kept, Rejected filters).
- **Darkroom basics**: 10 GPU adjustments, before/after by split wipe or press-and-hold, save as preset, zero-permission Photo Picker import, full-resolution export to `Pictures/Nimzz Camera`.
- **Bilingual**: Bahasa Indonesia and English, following the system language or switched in Settings without reloading the camera.

---

<a id="megapixel"></a>
## <img src="docs/assets/icons/camera.svg" width="22" height="22" align="top" alt="" /> Megapiksel dan mode bawaan ponsel / Megapixels and phone modes

**Apakah angka megapiksel di aplikasi benar? / Are the megapixel numbers real?**

Angka yang tampil adalah ukuran JPEG yang dilaporkan driver kamera ponsel (lebar kali tinggi), jadi bukan angka karangan. Tetapi ada tiga hal yang perlu diketahui:

| Situasi | Hasilnya |
| :--- | :--- |
| Sensor 50, 108, atau 200 MP | Keluaran standar hampir selalu 12 sampai 12,5 MP karena piksel digabung (pixel binning). Pilihan **Max** muncul hanya bila sensor membuka mode resolusi penuh ke aplikasi pihak ketiga (Camera2 ultra high resolution, Android 12 ke atas). Banyak ponsel menyimpannya khusus untuk aplikasi kamera bawaan. |
| Filter film aktif atau kamera depan | Foto diproses GPU dan disimpan dengan sisi terpanjang maksimal 6144 px bila RAM ponsel 5 GB ke atas (sekitar 24 MP), atau 4096 px (sekitar 12 MP) bila RAM lebih kecil. |
| Filter **Original** dan kamera belakang | JPEG dari sensor disimpan utuh tanpa diubah, jadi resolusinya persis seperti yang dipilih. |

Mode **Max** lambat dan bisa gagal di sebagian perangkat. Bila gagal, aplikasi otomatis kembali ke sesi kamera standar.

Megapixel values come from the sizes the camera driver reports, so they are real. Sensors of 50, 108 or 200 MP normally output about 12 MP because pixels are binned; **Max** appears only when the phone exposes the sensor's full-resolution mode to third-party apps. A film filter or the front camera limits the saved photo to a 6144 px long side on phones with 5 GB of RAM or more, and 4096 px (about 12 MP) otherwise. With **Original** on the rear camera, the sensor JPEG is saved untouched.

**Mode bawaan ponsel, mirip GCam? / Phone modes, like GCam?**

Menu **Pengaturan > Mode bawaan ponsel** memakai CameraX Extensions: HDR, Malam, Potret, Haluskan wajah, dan Otomatis. Ini adalah algoritma milik pembuat ponsel (Samsung, Google Pixel, Xiaomi, OnePlus, Oppo, dan lainnya), bukan HDR+ milik Google Camera. Konsekuensinya:

- Mode hanya muncul bila ponsel mengimplementasikan Extensions untuk lensa tersebut. Jika tidak ada, menu menjelaskan bahwa ponsel tidak membukanya.
- Aplikasi tidak bisa meniru HDR+ atau Night Sight milik Google. Yang bisa dilakukan adalah memanggil pemrosesan yang sudah ada di ponsel.
- Saat mode aktif, kontrol manual tidak tersedia, stabilisasi pratinjau dimatikan, dan pada Android 12 ke bawah pratinjau film langsung tidak tampil. Filter film tetap diterapkan ke foto yang disimpan.
- Hanya untuk mode Foto, bukan Video.

The **Settings > Phone modes** section uses CameraX Extensions (HDR, Night, Portrait, Face retouch, Auto). These are the phone maker's own algorithms, not Google's HDR+, and they appear only when the phone implements Extensions for that lens. Manual controls and preview stabilization are off while a mode is active, and photo mode only.

---

<a id="media"></a>
## <img src="docs/assets/icons/video.svg" width="22" height="22" align="top" alt="" /> Galeri, stabilizer, dan kualitas video / Gallery, stabilizer and video quality

### Galeri / Gallery

Thumbnail kiri bawah di layar kamera membuka galeri. Galeri membaca langsung dari MediaStore, jadi foto dan video lama tetap muncul setelah aplikasi dibuka ulang. Ketuk item untuk membuka penampil (geser kiri-kanan), putar video, bagikan, **Edit** (foto, dibuka di Darkroom), atau hapus. Di Android 11 ke atas, hapus memunculkan dialog konfirmasi dari sistem.

The bottom-left thumbnail on the camera screen opens the gallery. It reads straight from MediaStore, so older photos and videos still show after the app restarts. Tap an item for the viewer (swipe between items), play video, share, **Edit** (photos open in the Darkroom) or delete. On Android 11 and newer, deleting shows the system confirmation dialog.

### Stabilizer

| Mode | Cara kerja / How it works |
| :--- | :--- |
| **Mati / Off** | Tanpa stabilisasi. Cocok memakai tripod. |
| **Standar / Standard** | Stabilisasi elektronik bawaan ponsel (video dan pratinjau). Hanya muncul bila ponsel melaporkannya. |
| **Gyro** | Stabilizer perangkat lunak. Gyroscope dibaca sekitar 200 kali per detik, gerak cepat dan lambat dipisah, lalu bingkai digeser dan diputar di GPU untuk meredam getaran tangan. Bingkai dipotong sekitar 12% sebagai ruang gerak. Berlaku di **kamera belakang, mode Video**. Kamera depan memakai stabilisasi bawaan. |
| **Rana stabil / Steady shutter** | Saat memotret, aplikasi menunggu sampai 0,45 detik agar ponsel berhenti bergerak, lalu menjepret. Tidak mengubah bingkai. |

Hal yang perlu diketahui / Things to know:

- Gyro butuh sensor gyroscope. Bila ponsel tidak melaporkannya, pilihan Gyro tidak muncul. / Gyro needs a gyroscope; the option is hidden when the phone does not report one.
- Stabilizer ini dibuat tanpa bisa diuji di perangkat fisik oleh pembuatnya. Bila video terlihat **lebih goyang** daripada tanpa stabilizer, nyalakan **Balik arah koreksi** di Pengaturan. Bila masih tidak membaik, pilih Standar atau Mati dan kirim laporan lewat Issues. / The stabilizer could not be tested on a physical phone by its author. If video looks shakier than without it, turn on **Flip correction direction** in Settings. If it still does not help, choose Standard or Off and open an issue.
- Gyro tidak menggantikan OIS optik. Ia meredam getaran kecil saat berjalan atau memegang ponsel, bukan guncangan keras. 1080p disarankan; 4K lebih berat. / Gyro is not optical stabilization. It smooths small hand shake, not hard jolts. 1080p is recommended; 4K is heavier.
- Bila Gyro gagal dimulai, aplikasi kembali ke kamera standar dan menampilkan pesan. / If Gyro fails to start, the app falls back to the standard camera and says so.
- Filter film saat ini hanya diterapkan ke foto dan pratinjau, belum ke video. / Film filters currently apply to photos and the preview, not to recorded video.

### Kualitas video / Video quality

Pilihan di **Pengaturan > Kualitas video** dibuat dari daftar yang dilaporkan ponsel lewat CameraX (`Recorder.getVideoCapabilities`), jadi tidak ada opsi palsu. Pilihan FPS mengikuti sensor. / The options in **Settings > Video quality** come from what the phone reports through CameraX, so there are no fake choices. FPS options follow the sensor.

### Catatan untuk POCO M5s / Notes for the POCO M5s

Spesifikasi menurut [GSMArena](https://m.gsmarena.com/xiaomi_poco_m5s-11832.php): kamera utama 64 MP, video sampai 4K 30 fps dan 1080p 30/60/120 fps, kamera depan 13 MP. Tidak ada OIS yang dilaporkan, itulah alasan stabilizer Gyro dibuat.

Specs according to GSMArena: 64 MP main camera, video up to 4K at 30 fps and 1080p at 30/60/120 fps, 13 MP selfie camera, and no reported OIS, which is why the Gyro stabilizer exists.

| Hal | Kenyataannya / Reality |
| :--- | :--- |
| Foto 64 MP | Standar keluar sekitar 16 MP (pixel binning). **Max** hanya muncul bila Xiaomi membuka mode resolusi penuh ke aplikasi pihak ketiga, dan banyak ponsel MediaTek tidak melakukannya. Aplikasi menampilkan apa yang dilaporkan ponsel, tidak lebih. |
| Video 4K | Muncul di Kualitas video hanya bila ponsel melaporkan 4K ke CameraX. Gyro di 4K bisa menjatuhkan frame, jadi 1080p lebih aman. |
| Mode bawaan (HDR, Malam) | Muncul bila MIUI mengimplementasikan CameraX Extensions untuk lensa itu. Bila tidak, menunya menjelaskan hal tersebut. |

---

<a id="studio"></a>
## <img src="docs/assets/icons/camera.svg" width="22" height="22" align="top" alt="" /> Kamera bawaan, editor lanjutan, dan iOS / Stock camera, advanced editor and iOS

### Kamera bawaan HP

Aplikasi pihak ketiga hanya mendapat sebagian kemampuan sensor. Karena itu tombol Foto dan Video di Beranda memanggil kamera bawaan ponsel lewat intent sistem (`STILL_IMAGE_CAMERA` dan `VIDEO_CAMERA`). Resolusi tinggi (misalnya mode 50 atau 64 MP), 4K, 60 fps, dan mode malam milik pabrikan tetap berada di aplikasi kamera ponsel. Nimzz Camera membaca folder `DCIM` setelah kamu memberi izin foto dan video, lalu menawarkan hasilnya untuk diedit. Tanpa izin itu Beranda hanya menampilkan hasil Nimzz.

Phone makers only expose part of the sensor to third-party apps, so the Photo and Video buttons launch the phone's own camera through the system intents. High-resolution modes, 4K, 60 fps and the maker's night mode stay inside that app. Nimzz Camera reads `DCIM` once you grant the photo and video permission and offers the new shot for editing. Without the permission the Home screen only lists Nimzz shots.

### Editor lanjutan / Advanced editor

| Tab | Isi / Content |
| :--- | :--- |
| Warna / Color | HSL 8 pita, color balance (roda shadows, midtones, highlights), channel mixer 3x3 |
| Kurva / Curves | Kurva master, merah, hijau, biru. Seret titik, ketuk dua kali untuk menghapus / drag points, double tap to remove |
| Efek / Effects | Halation, bloom, filter lembut, 5 gaya light leak, double exposure dengan foto kedua |
| Lokal / Local | Hingga 3 lapisan: linear, radial, kuas (lukis di foto), rentang luminans. Eksposur, kontras, saturasi, kehangatan per lapisan |
| Potong / Crop | 1:1, 4:5, 3:2, 4:3, 16:9, 1.85, 2.39, Super 8, XPan. Putar 90, balik, luruskan, perspektif, zoom |
| Bingkai / Frame | Border putih, strip 35mm dengan sprocket, film 120, cap tanggal, watermark teks |
| Resep / Looks | Simpan dan terapkan ulang filter + penyesuaian + efek (file JSON lokal) |

Urutan render: geometri (CPU) lalu grading GPU lalu tahap GPU kedua (mixer, HSL, balance, kurva, lokal, halation, bloom, leak, double exposure) lalu overlay bingkai dan watermark (CPU). Semuanya offline.

### iOS

Folder [`ios/`](ios/) berisi proyek SwiftUI terpisah (iOS 16+, Core Image). Proyek dibuat dengan XcodeGen dari `ios/project.yml`, dan workflow [`ios-build.yml`](.github/workflows/ios-build.yml) membangun IPA **tanpa tanda tangan** di runner macOS. IPA itu harus ditandatangani sendiri (misalnya lewat Sideloadly atau akun developer) sebelum bisa dipasang. Sumber iOS belum pernah dikompilasi di lingkungan pembuatnya, jadi log CI pertama bisa memuat error yang perlu diperbaiki. Jika build gagal, ringkasan error Swift muncul di halaman ringkasan run (Summary) dan log lengkap diunggah sebagai artifact `ios-build-log`.

The [`ios/`](ios/) folder holds a separate SwiftUI project (iOS 16+, Core Image) generated with XcodeGen from `ios/project.yml`. The [`ios-build.yml`](.github/workflows/ios-build.yml) workflow builds an **unsigned** IPA on a macOS runner; you must sign it yourself (Sideloadly, or a developer account) before installing. The iOS sources have never been compiled where they were written, so the first CI run may surface errors to fix.

### Batas yang jujur / Honest limits

- Mesin film fisik dari proyek referensi tidak dibawa. Efek di sini (halation, bloom, light leak, butiran) adalah pendekatan GLSL buatan sendiri, bukan simulasi emulsi.
- The reference project's physical film engine is not included. The effects here are our own GLSL approximations, not an emulsion simulation.
- Stabilizer Gyro bersifat eksperimen dan belum diuji di perangkat. Mode Standar (bawaan ponsel) adalah default.
- The Gyro stabilizer is experimental and untested on a device. Standard (the phone's own) is the default.

---

<a id="usage"></a>
## <img src="docs/assets/icons/hand-pointer.svg" width="22" height="22" align="top" alt="" /> Gestur dan cara pakai / Gestures and usage

| Aksi / Action | Cara / How |
| :--- | :--- |
| Fokus dan ukur cahaya / Focus and meter | Ketuk viewfinder. Kurung fokus mengunci dengan animasi singkat; kuning bila fokus manual aktif. |
| Zoom | Cubit viewfinder, atau ketuk `.5x`, `1x`, `2x`, `5x` (hanya yang didukung lensa). |
| Ganti Foto / Video | Saklar kapsul di tengah dek bawah. |
| Eksposur dan fokus manual / Manual exposure and focus | Chip **Manual** di kiri dek. Slider EV mengisi dari titik nol; **Reset** mengembalikan ke 0. |
| Filter film / Film filters | Chip kode preset di kanan dek (mode Foto). Geser film rail, ketuk frame yang menampilkan fotomu, atur intensitas. Frame **New** membuat preset kustom. |
| Panduan dan level / Guides and level | Ikon kotak di bar atas mengganti panduan. Selain Off, level horizon ikut tampil. |
| Pengaturan / Settings | Ikon slider di bar atas, atau ketuk pil telemetri di tengah. |
| Buka galeri / Open gallery | Ketuk thumbnail media terakhir di kiri bawah. Ikon tongkat sihir di galeri membuka Darkroom untuk impor foto, dan tombol **Edit** di penampil membuka foto itu. |
| Bandingkan di Darkroom / Compare | Tombol **Compare** untuk split geser, atau tekan-tahan foto untuk melihat versi asli. |

---

<a id="design"></a>
## <img src="docs/assets/icons/palette.svg" width="22" height="22" align="top" alt="" /> Bahasa desain / Design language

<img src="docs/assets/preview-design.png" alt="Palette, type and icon specimen" width="900" />

**Prinsip / Principles**

1. **Chrome netral / Neutral chrome.** Antarmuka tidak boleh mengubah persepsi warna foto, jadi permukaan memakai abu netral tanpa rona biru atau cokelat.
2. **Warna adalah status / Color is state.** Kuning berarti kamu mengubah sesuatu secara manual, merah hanya untuk merekam, hijau hanya untuk level. Tidak ada warna dekoratif.
3. **Satu momen yang diingat / One memorable moment.** Film rail: preset tampil sebagai bingkai film 35 mm dengan perforasi dan nomor frame. Sisanya dibuat tenang.
4. **Viewfinder dulu / Viewfinder first.** Kontrol mengambang di atas gradasi transparan, bukan pita solid.
5. **Zona jempol / Thumb zone.** Shutter, mode, zoom, dan profil ada di bagian bawah. Ukuran sentuh minimal 40 sampai 56 dp.

**Token / Tokens** (`ui/theme/Color.kt`, nama kode dipertahankan agar kode lama tetap valid)

| Nama desain | Token kode | Nilai | Dipakai untuk |
| :--- | :--- | :--- | :--- |
| Shutter Black | `ObsidianBlack` | `#000000` | Latar viewfinder, teks di atas tombol terang |
| Chassis | `MatteChassis` | `#121213` | Sheet, console, drawer |
| Surface | `AnodizedSurface` | `#1B1B1C` | Chip, ubin, kartu |
| Elevated | `MachinedElevated` | `#262627` | Tab terpilih |
| Hairline | `HairlineTitanium` | `#38383A` | Pemisah, track slider |
| Paper | `OpticalWhite` | `#F2F1EE` | Teks utama, state terpilih |
| Silver | `SilverEngraving` | `#B9B8B3` | Teks sekunder |
| Muted | `MutedTitanium` | `#8A8985` | Teks tersier |
| Amber | `TelemetryAmber` | `#FFB020` | Diubah manual, nilai terbaca |
| Record | `LeicaCrimson` | `#E5392F` | Hanya merekam dan mode Video |
| Level | `SignalGreen` | `#5FD38D` | Level horizon rata |
| Film base | `FilmBase` | `#0B0B0B` | Dasar film rail |

**Tipografi / Typography** (`ui/theme/Type.kt`)

| Peran | Font | Catatan |
| :--- | :--- | :--- |
| Antarmuka | Fira Sans Regular, Medium, SemiBold | Tiga file asli di `res/font`, angka tabular lewat `tnum` |
| Angka terbaca | JetBrains Mono | Hanya untuk EV, timer, persen, nomor frame (`NimzzReadout`) |

**Ikon / Icons**: Font Awesome Free (solid), dikonversi ke vector drawable `ic_fa_*.xml` dan dipanggil lewat `FaIcon` (`ui/theme/FaIcon.kt`). Tidak ada emoji di UI, string, maupun dokumentasi.

**Komponen bersama / Shared components** (`ui/components/NimzzComponents.kt`)

| Komponen | Fungsi |
| :--- | :--- |
| `NimzzSlider` | Slider dengan track kustom. `fromZero = true` membuat isian mulai dari titik nol dengan tanda pusat. |
| `filmPerforations()` | Modifier yang menggambar lubang perforasi di atas dan bawah bingkai film. |
| `NimzzBrushes` | Gradasi scrim atas dan bawah untuk HUD dan dek. |
| `rememberSoftTick()` / `rememberFirmClick()` | Haptic halus untuk pilihan, tegas untuk shutter. |

---

<a id="architecture"></a>
## <img src="docs/assets/icons/sitemap.svg" width="22" height="22" align="top" alt="" /> Arsitektur / Architecture

```text
+-----------------------------------------------------------------------------+
|                         Jetpack Compose UI (Material 3)                     |
|   CameraScreen  ViewfinderOverlays  CameraControlPanels  FilterPresetDrawer |
|   PhotoEditorScreen  GalleryScreen   ui/components  ui/theme (tokens, FaIcon)|
+---------------------------+-------------------------------+-----------------+
                            | StateFlow / events            | CompositionLocal (ID/EN)
+---------------------------v-------------------------------v-----------------+
|                              MVVM ViewModels                                |
|              CameraViewModel            PhotoEditorViewModel                |
+--------------+----------------------+------------------------+--------------+
               |                      |                        |
+--------------v------+  +------------v-----------+  +---------v--------------+
|   Camera hardware   |  |    OpenGL ES 2.0 GPU   |  |   Offline persistence  |
| NimzzCameraController|  |    ColorGradeShader    |  |  Room (custom presets) |
| CameraCapabilityDet. |  | GlCameraSurfaceProc.   |  | DataStore (prefs, lang)|
| CameraX + Camera2    |  | GpuPhotoRenderer       |  | Scoped MediaStore      |
| GyroStabilizer       |  | preset thumbnails      |  | MediaRepository        |
+---------------------+  +------------------------+  +------------------------+
```

Pratinjau filter memakai `CameraX SurfaceProcessor` (semua versi Android) dan, di Android 13+, efek AGSL tambahan lewat `AgslPreviewEffect`. / The live preview filter uses a CameraX `SurfaceProcessor` on every supported Android version and an extra AGSL effect on Android 13 and newer.

<a id="structure"></a>
## <img src="docs/assets/icons/folder-tree.svg" width="22" height="22" align="top" alt="" /> Struktur proyek / Project structure

```text
.
+-- .github/workflows/
|   +-- android-ci.yml            debug APK + lint
|   +-- android-release.yml       signed APK + AAB, GitHub Release on tag
|   +-- generate-keys.yml         manual key generator (private repos only)
|   +-- ios-build.yml             unsigned IPA on a macOS runner
+-- ios/                          separate SwiftUI project (XcodeGen, Core Image)
+-- scripts/
|   +-- setup-keys.sh             one command: keystore + secret values (+ upload with gh)
+-- docs/assets/                  app icon and README illustrations
+-- licenses/                     Fira Sans (OFL) and Font Awesome Free licenses
+-- app/src/main/
|   +-- java/com/example/
|   |   +-- MainActivity.kt
|   |   +-- camera/               CameraCapabilityDetector, NimzzCameraController
|   |   +-- data/                 DataStore preferences, Room presets, MediaRepository, RecipeStore, BatchExporter, CullStore
|   |   +-- filter/               ColorGradeShader, GlCameraSurfaceProcessor, GpuPhotoRenderer, AdvancedPhotoRenderer, EditPipeline, GyroStabilizer, AgslPreviewEffect, MediaStorageHelper
|   |   +-- model/                CameraModels (capabilities, ColorGradeParams, 26 presets), EditRecipe
|   |   +-- ui/
|   |   |   +-- camera/           CameraScreen, ViewfinderOverlays, CameraControlPanels, FilterPresetDrawer
|   |   |   +-- components/       NimzzSlider, filmPerforations, haptics, Thumbnails (filter thumbnails)
|   |   |   +-- editor/           PhotoEditorScreen, AdvancedPanels
|   |   |   +-- gallery/          GalleryScreen (home, select, cull, viewer, delete)
|   |   |   +-- theme/            Color, Type, Theme, FaIcon
|   |   +-- viewmodel/            CameraViewModel, PhotoEditorViewModel
|   +-- res/
|       +-- drawable/             ic_fa_*.xml (Font Awesome vectors)
|       +-- font/                 fira_sans_{regular,medium,semibold}.ttf, jetbrains_mono.ttf
|       +-- values/ values-in/    strings EN / ID
+-- keys/                         generated, git-ignored
```

---

<a id="permissions"></a>
## <img src="docs/assets/icons/shield-halved.svg" width="22" height="22" align="top" alt="" /> Izin / Permissions

| Izin / Permission | Tujuan / Purpose | Cakupan / Scope |
| :--- | :--- | :--- |
| `CAMERA` | Pratinjau, foto, video | Diminta saat dibutuhkan / runtime |
| `RECORD_AUDIO` | Audio video (opsional) | Runtime. Video tetap jalan tanpa suara bila ditolak |
| `WRITE_EXTERNAL_STORAGE` | Simpan media di Android lama | Hanya `maxSdkVersion="28"`. Android 10+ memakai Scoped MediaStore tanpa izin |
| Photo Picker | Impor foto ke Darkroom | Tanpa izin penyimpanan (`PickVisualMedia`) |
| `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` | Beranda membaca `DCIM` agar foto dari kamera bawaan HP muncul dan bisa diedit | Runtime, opsional. Android 12 ke bawah memakai `READ_EXTERNAL_STORAGE`. Tanpa izin, hanya hasil Nimzz yang tampil |
| Accelerometer | Level horizon | Tidak butuh izin runtime |
| Gyroscope | Stabilizer Gyro dan rana stabil | Tidak butuh izin runtime (sampling 200 Hz) |
| MediaStore | Galeri membaca foto dan video milik aplikasi | Android 10+ tanpa izin tambahan. Android 9 ke bawah memakai izin penyimpanan yang sama dengan untuk menyimpan |

Tidak ada izin internet dan tidak ada pelacakan. / There is no internet permission and no tracking.

---

<a id="build"></a>
## <img src="docs/assets/icons/screwdriver-wrench.svg" width="22" height="22" align="top" alt="" /> Build dan instalasi / Build and install

**Prasyarat / Prerequisites**

- Android Studio (versi terbaru yang mendukung AGP 9) atau JDK 17 atau lebih baru (21 dipakai di CI)
- Android SDK 36, perangkat atau emulator Android 7.0 (API 24) ke atas
- Perangkat fisik sangat disarankan: emulator tidak punya sensor kamera, fokus manual, atau stabilisasi yang asli.

```bash
./gradlew :app:assembleDebug        # debug APK  -> app/build/outputs/apk/debug/
./gradlew :app:lintDebug            # Android Lint
./gradlew :app:assembleRelease      # release APK (butuh signing key, lihat bagian berikut)
./gradlew :app:bundleRelease        # release AAB
```

`applicationId`: `com.aistudio.nimzzcamera.v8k2rq`. Debug build memakai `debug.keystore` di root proyek; `scripts/setup-keys.sh` membuatnya otomatis, dan workflow CI membuatnya sendiri bila belum ada.

---

<a id="keys"></a>
## <img src="docs/assets/icons/key.svg" width="22" height="22" align="top" alt="" /> Signing key otomatis / Automatic signing keys

Release APK/AAB harus ditandatangani. Kamu **tidak perlu mengisi apa pun manual**. Pilih salah satu cara:

| Cara | Langkah | Hasil |
| :--- | :--- | :--- |
| **A. Satu perintah (disarankan)** | `bash scripts/setup-keys.sh` | Membuat `keys/my-upload-key.jks` dengan password acak, file `keys/github-secrets.txt`, dan jika GitHub CLI (`gh`) sudah login, **langsung mengunggah ketiga secret** ke repositori. |
| **B. Dari GitHub, tanpa komputer** | Tab **Actions**, pilih **Generate Signing Keys**, **Run workflow**, lalu unduh artifact `nimzz-camera-signing-keys` | Berisi keystore dan nilai secret. Hanya jalan di repositori **private** (artifact repositori publik bisa diunduh siapa saja) dan artifact dihapus setelah 1 hari. |
| **C. Nol setup (default)** | Cukup push ke `main` tanpa mengisi secret apa pun | Workflow membuat key otomatis, menyimpannya di cache Actions, membangun APK dan AAB bertanda tangan, lalu membuat tag `v1.0.N` dan GitHub Release sendiri. Key di cache bisa hilang bila repositori tidak ada aktivitas lebih dari 7 hari, jadi untuk rilis jangka panjang pakai cara A atau B. |

Tiga secret yang dipakai release workflow / The three secrets the release workflow uses:

| Secret | Isi / Value |
| :--- | :--- |
| `RELEASE_KEYSTORE_BASE64` | Isi `keys/my-upload-key.jks.base64` (alias key selalu `upload`) |
| `STORE_PASSWORD` | Password keystore (dibuat acak) |
| `KEY_PASSWORD` | Password key. Sama dengan `STORE_PASSWORD` karena format PKCS12 mewajibkannya |

Urutan yang dipakai workflow: secret repositori lebih dulu; jika kosong, key hasil generate di cache; jika belum ada, buat baru dan tampilkan peringatan di ringkasan build.

**Penting / Important**

- **Cadangkan folder `keys/`** di tempat aman (password manager atau penyimpanan terenkripsi). Aplikasi hanya bisa diperbarui di atas instalasi lama bila ditandatangani dengan key yang sama. Key hasil cara C bisa berganti, jadi jangan dipakai untuk rilis sungguhan.
- `keys/`, `.autokeys/`, `*.jks`, dan `*.keystore` sudah ada di `.gitignore`. Jangan pernah commit key.
- Build release lokal: `set -a; source keys/keystore.env; set +a; KEYSTORE_PATH=$PWD/keys/my-upload-key.jks ./gradlew :app:assembleRelease`
- Aplikasi ini offline sehingga tidak memakai API key apa pun. `.env.example` hanya contoh bawaan template dan tidak dipakai.

---

<a id="ci"></a>
## <img src="docs/assets/icons/rocket.svg" width="22" height="22" align="top" alt="" /> GitHub Actions CI/CD

| Workflow | Pemicu / Trigger | Hasil / Output |
| :--- | :--- | :--- |
| `android-ci.yml` | Push atau PR ke `main`/`master`, atau manual | Debug APK `nimzz-camera-debug-apk` dan laporan lint |
| `android-release.yml` | Push ke `main`/`master` (selain perubahan dokumen), tag `v*`, atau manual | APK + AAB bertanda tangan, tag `v1.0.N` dan GitHub Release dibuat otomatis, ringkasan build menyebut sumber key |
| `generate-keys.yml` | Manual (repositori private) | Keystore dan nilai secret sebagai artifact 1 hari |

Rilis berjalan otomatis setiap push ke `main`. Untuk memberi nomor versi sendiri / To pick your own version number:

```bash
git tag v1.0.0
git push origin v1.0.0
```

---

<a id="troubleshooting"></a>
## <img src="docs/assets/icons/triangle-exclamation.svg" width="22" height="22" align="top" alt="" /> Pemecahan masalah / Troubleshooting

| Gejala / Symptom | Penyebab dan solusi / Cause and fix |
| :--- | :--- |
| `assembleRelease` gagal: keystore tidak ditemukan | Release lokal butuh `my-upload-key.jks` di root atau variabel `KEYSTORE_PATH`. Jalankan `bash scripts/setup-keys.sh` lalu pakai perintah build lokal di atas. |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | APK yang terpasang ditandatangani key lain (misalnya key otomatis cara C atau debug). Hapus instalasi lama atau selalu pakai satu key permanen. |
| Release workflow memberi peringatan kuning soal key otomatis | Belum ada secret. Jalankan `scripts/setup-keys.sh` sekali. |
| Fokus manual, EIS, atau zoom `.5x` tidak muncul | Memang disembunyikan karena sensor perangkat tidak melaporkannya. Lihat tabel Sensor capability di Pengaturan. |
| Video lebih goyang saat Gyro aktif | Nyalakan **Balik arah koreksi** di Pengaturan, atau pilih Standar atau Mati. Stabilizer ini belum diuji di perangkat fisik oleh pembuatnya. |
| Pilihan 4K tidak ada di Kualitas video | Ponsel tidak melaporkan 4K ke CameraX. Aplikasi tidak menampilkan opsi yang tidak dilaporkan. |
| Thumbnail filter terlihat polos sebentar | Dirender GPU satu per satu saat pertama dibuka lalu disimpan sementara. Bila tetap polos, ponsel gagal membuat konteks GL offscreen dan frame memakai warna cadangan. |
| Galeri kosong padahal ada foto | Galeri hanya menampilkan folder `Pictures/Nimzz Camera` dan `Movies/Nimzz Camera`. |
| Menu Mode bawaan ponsel kosong atau tidak ada pilihan Max | Ponsel tidak membukanya untuk aplikasi pihak ketiga. Ini batas perangkat, bukan galat aplikasi. Lihat bagian Megapiksel di atas. |
| Level horizon tidak tampil | Pilih panduan komposisi selain Off, dan pastikan ponsel punya accelerometer. Level disembunyikan saat ponsel datar menghadap atas atau bawah. |
| Teks tidak berganti bahasa | Pilih bahasa di Pengaturan, bukan hanya bahasa sistem, atau pilih **System** untuk mengikuti sistem. |
| Emulator: layar kamera hitam | Gunakan perangkat fisik atau emulator dengan kamera virtual (`Webcam0`/`VirtualScene`). |

---

<a id="credits"></a>
## <img src="docs/assets/icons/scale-balanced.svg" width="22" height="22" align="top" alt="" /> Lisensi dan kredit / License and credits

- **Fira Sans** (Regular, Medium, SemiBold; subset Latin): SIL Open Font License 1.1, lihat [`licenses/FiraSans-OFL.txt`](licenses/FiraSans-OFL.txt).
- **JetBrains Mono**: SIL Open Font License 1.1.
- **Font Awesome Free 7** (ikon solid): [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), (c) Fonticons, Inc., lihat [`licenses/FontAwesome-Free-LICENSE.txt`](licenses/FontAwesome-Free-LICENSE.txt). Ikon diubah formatnya menjadi Android vector drawable dan SVG berwarna untuk README.
- **SpektraCam** (HLyu3, GPL-3.0) menjadi inspirasi daftar fitur editor dan alur kerja (kurva, HSL, halation, light leak, half-frame, resep). Tidak ada kode, shader, atau data yang disalin: semuanya ditulis ulang dari nol di sini. / **SpektraCam** (HLyu3, GPL-3.0) inspired the editor and workflow feature list. No code, shaders or data were copied; everything was rewritten from scratch here.
- Ilustrasi di `docs/assets/preview-*.png` dibuat dari token desain aplikasi dengan pemandangan abstrak buatan sendiri; bukan foto dan bukan tangkapan layar perangkat.

<div align="center">
  <sub>Dibuat dengan presisi optik / Built with optical precision. <strong>Nimzz Camera</strong></sub>
</div>
