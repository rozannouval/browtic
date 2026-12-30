# Browtic 0.3.0

![Browtic Icon](docs/assets/browtic-icon-v0.3.png)

Browser **Agentic AI** Android modern yang dibangun ulang total menggunakan **Native Kotlin + Jetpack Compose Material 3 Expressive** dengan mesin eksekusi otonom multi-tab berbasis **Kotlin Coroutines**. Memerlukan Android 9+ dan Android System WebView mutakhir.

## Pembaruan Utama v0.3.0

### 🤖 Live Autonomous Agentic AI (Bukan Sekadar Meninjau Hasil)
- **Eksekusi Langsung di Layar:** Beri perintah seperti *"download anime kimetsu no yaiba di web otakudesu episode 12"* — agen langsung membuka situs, mengetik pencarian, menekan submit, masuk ke halaman detail/episode, menggulir, dan mengeklik tautan unduhan dengan **kursor & highlight animasi langsung di WebView**.
- **Multitasking Paralel (Multi-Tab):** Untuk riset seperti *"carikan referensi banyak jurnal..."*, agen otomatis membuka beberapa tab riset secara paralel (Google Scholar, Semantic Scholar, arXiv, dll.), mengekstrak sumber, dan merangkum hasilnya lengkap dengan tautan.
- **Indikator Multitasking Bergaya Gemini:** Saat satu atau lebih agen aktif bekerja di layar/latar belakang, **border ikon Tabs counter otomatis berputar dengan gradien warna-warni ala Gemini**.
- **3 Mode Autopilot di Setelan:**
  - **Tanya Dulu** — meminta persetujuan sebelum agen mulai berjalan.
  - **Otomatis (Default)** — langsung jalan jika perintah jelas, meminta izin jika masih ragu/berisiko.
  - **Turbo** — langsung eksekusi penuh tanpa dialog awal.
- **Pengaman Cerdas:** Dialog konfirmasi tetap muncul sebelum setiap file diunduh (baik manual maupun lewat AI), dan agen otomatis dijeda saat menemui CAPTCHA, login, atau halaman pembayaran.

### 🧩 Pemindai & Pengerjaan Soal Universal + Ringkas Halaman
- **Deteksi Lintas Framework (`agent_dom.js`):** Mendukung `<input type="radio/checkbox">`, `<select>`, `<textarea>`, `contenteditable` essay, **custom clickable `div`/`button` option cards (React/Vue/Tailwind)**, dan penulisan dengan event `input`/`change`/`click` asli agar terdeteksi framework modern.
- **Auto-Submit Mati Secara Default:** Browtic mengisi jawaban dengan aman tanpa menekan Kirim/Selesai kecuali Anda mengaktifkan **Kirim / Submit soal otomatis** di **Setelan → Agentic AI**.
- **Bug Ringkas Halaman Diperbaiki:** Elemen `<input type="password">` tersembunyi (modal login/header popup) tidak lagi memblokir pembacaan artikel.

### ✨ Redesign Total Material 3 Expressive (Android 17 Pixel / Chrome-feel)
- **Native Jetpack Compose:** Menggantikan shell HTML/JS v0.2 yang kaku dengan animasi pegas organik, dynamic color (Material You), dan dukungan edge-to-edge penuh.
- **Swipe-to-Close Tabs + Thumbnail Halaman Asli:** Kartu tab menampilkan pratinjau screenshot asli halaman web, border gradien Gemini saat dipakai AI, dan bisa ditutup dengan gestur geser samping (+ snackbar **Urungkan**).
- **Geser Omnibox untuk Pindah Tab:** Geser kolom alamat ke kiri/kanan seperti Chrome untuk berpindah antar tab dengan haptic feedback.
- **Shortcut Beranda Otomatis + Favicon Asli:** Dihitung otomatis dari frekuensi & kebaruan kunjungan Anda, lengkap dengan favicon asli situs yang di-cache lokal (tekan lama untuk Sematkan / Hapus).
- **Download Manager In-App:** Menu **Download** membuka manajer unduhan langsung di dalam Browtic lengkap dengan progres bar, status, tombol Buka/Bagikan/Ulangi/Hapus, serta penerusan Cookie/User-Agent/Referer.
- **Setelan Visual:** Setiap opsi **Mesin Telusur** dan **Penyedia AI** kini tampil dengan logo vektor masing-masing, plus kartu pratinjau visual tema **Sistem / Terang / Gelap**.
- **Ikon Aplikasi Baru:** Simbol aperture optik presisi yang ditembus pointer navigasi otonom, lengkap dengan Adaptive Icon & Monochrome Themed Icon.

## Mengapa Tanpa Rust?
Bottleneck utama browser agentic di Android bukan komputasi berat sisi CPU, melainkan fluiditas UI sentuhan native, orkestrasi DOM WebView paralel, dan latensi API LLM. Kombinasi **Kotlin + Jetpack Compose + Coroutines** memberikan performa 60/120fps dan ukuran APK yang jauh lebih efisien tanpa kompleksitas JNI/Rust.

## Pengujian & Build

```bash
# Tes DOM Universal & Autopilot (Playwright Edge/Chromium)
npm install --legacy-peer-deps
npm test

# Unit Test JVM & Build APK v0.3.0
./gradlew testDebugUnitTest assembleDebug
```

Output APK berada di `build/outputs/apk/debug/` (dirilis sebagai `Browtic-0.3.apk` di GitHub Releases).
