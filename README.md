# Browtic 0.5.0

![Browtic Icon](docs/assets/browtic-icon-v0.3.png)

Browser **Agentic AI** Android modern berbasis **Native Kotlin + Jetpack Compose Material 3 Expressive** (gaya Google Pixel Android 16/17) dan **Kotlin Coroutines**. Memerlukan Android 9+ dan Android System WebView mutakhir.

## Pembaruan Besar v0.5.0

- **Zero-Loop Parallel Coding Quiz Engine:**
  - Memperbaiki bug **looping tak berujung** setelah seluruh soal selesai dengan *page-question fingerprinting* (`seenFingerprints`), normalisasi URL, deteksi `answered`, dan pengabaian tombol *Next/Berikutnya* yang `disabled`.
  - Memperbaiki bug **soal koding salah**: blok `<pre><code>` di bawah heading `<h3>` / `.M7eMe` kini **tidak lagi terbuang** dan indentasi/baris baru Python, JS, Java, C++, SQL dipertahankan utuh!
  - Menggunakan strategi **Trace-Before-Answer Chain-of-Thought** (`trace` sebelum `choices`/`text`) sehingga model cepat seperti **Gemini 3.1 Flash Lite** jauh lebih akurat saat menelusuri kode.
  - Batch paralel (**`Semaphore(3)`**) — hingga 3 batch soal dikerjakan serentak dan langsung diisikan ke halaman begitu selesai.
- **3-Mode Collapsible Agent HUD:** Kartu status AI kini bisa tetap **Diperluas**, **Diperkecil menjadi ikon bulat melayang** dengan border gradien Gemini berputar (ketuk untuk perluas, tahan untuk sembunyikan), atau **Disembunyikan penuh** sehingga hanya border berputar pada ikon Tabs navbar yang tampak berjalan.
- **Balas Langsung ke AI Saat Dijeda/Bingung:** Saat AI berhenti (misal meminta URL LMS atau login), tersedia **kolom input balasan langsung di kartu HUD** (contoh: *"buka https://lms... masukkan username ini dan pw ini"*). AI otomatis melanjutkan dan memproses arahan Anda di halaman!
- **Redesign Total Pixel Android 16/17 Material 3 Expressive (Anti-AI-Slop):**
  - Menghapus seluruh kotak warna-warni di belakang ikon (*bare monochrome 24dp icons*).
  - **Connected Segmented Card Groups** khas Pixel (sudut luar `24dp`, sudut dalam `6dp`, celah `2dp`).
  - **Collapsing `LargeTopAppBar`**, **`ExpressiveSwitch`** berikon centang/silang di dalam *thumb*, dan **`SingleChoiceSegmentedButtonRow`** untuk Autopilot, Tema, Kapasitas Agen, dan Ukuran Teks.
  - Check Update GitHub Releases diperbarui ke **v0.5.0**.

## Pengujian & Build

```bash
npm install --legacy-peer-deps
npm test
./gradlew testDebugUnitTest assembleRelease
```
