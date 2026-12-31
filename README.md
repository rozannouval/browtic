# Browtic 0.7.1

![Browtic Icon](docs/assets/browtic-icon-v0.3.png)

Browser **Agentic AI** Android berbasis **Native Kotlin + Jetpack Compose Material 3** (gaya Google Chrome / Pixel GM3), **Kotlin Coroutines**, dan engine AI **Hybrid (Cloud + On-Device Offline LiteRT-LM)**.

## Hotfix v0.7.1
- **Perbaikan crash dropdown `⋮`**: menghapus `verticalScroll()` ganda di dalam Material 3 `DropdownMenu` yang memicu `IllegalStateException` saat tombol `⋮` diketuk.
- **Perbaikan native `SIGSEGV` pada LLM lokal**: `LocalLlmEngine` kini berjalan default pada **`Backend.CPU(threadCount = 4)`** (YNNPACK/XNNPACK ARM64 NEON) tanpa memaksa `ActivationDataType.FLOAT16`, dilengkapi toggle **Akselerasi GPU (Eksperimental)** dengan *crash sentinel* otomatis agar `SIGSEGV` pada driver GPU tidak mematikan aplikasi.
- **Hardening startup & foreground service**: mencegah race `startForegroundService` / `stopService`, membuat `emitState()` & `showToast()` aman lintas thread, menunda muat ulang tab setelah frame awal UI, dan menambahkan proteksi pemulihan otomatis bila terjadi crash-loop cepat.

## Pembaruan Utama v0.7.0

### ⚡ LLM Lokal Lebih Cepat & URL Model Ungated
- Memperbaiki tautan model `Gemma 3 1B` yang sebelumnya mengembalikan `HTTP 401` dengan katalog **LiteRT-LM ungated (terverifikasi HTTP 200)**:
  - **Qwen 3 0.6B (INT4 · 328 MB)** — Tercepat · Pixel 7
  - **Qwen 3.5 0.8B (GPU Fast · 848 MB)** — Cepat & Ringan
  - **Qwen 3 1.7B (INT4 · 932 MB)** — Rekomendasi Pixel 7
  - **Qwen 3.5 2B (FP16 GPU · 1,90 GB)** — Seimbang · Akurat
  - **DeepSeek R1 Qwen 1.5B (Q8 · 1,71 GB)** — Penalaran / Soal
  - **Gemma 4 E2B IT (GPU · 2,22 GB)** — Google Next-Gen
- Mempercepat respons LLM lokal secara signifikan melalui `ThinkingConfig` (mematikan token `<think>` tak terbatas secara default), `cacheDir` persisten untuk shader GPU, `ActivationDataType.FLOAT16`, fallback `Backend.CPU(threadCount = 4)` pada inti cepat Tensor G2, `maxOutputToken`, streaming token real-time di `AiChatScreen`, serta `withTimeout(45s)` + `cancelProcess()`.
- Penanganan `HTTP 416` otomatis untuk file `.part` lama saat melanjutkan unduhan.

### 🤫 Mode AI Beranda Senyap (Tanpa Tab Pencarian & Tanpa Histori)
- Pertanyaan umum dari Beranda langsung dijawab lewat **Chat AI** dengan streaming live tanpa membuka tab penelusuran.
- Perintah navigasi/unduh (`autopilot`) mencari situs tujuan secara senyap melalui HTTP (`resolveTargetUrlSilently`) dan menandai `suppressHistory = true`, sehingga langsung membuka situs tujuan tanpa meninggalkan tab pencarian maupun histori.

### 🔙 Perbaikan Gesture Back & Persistensi Tab
- `BrowserController.goBack()` kini melewati entri redirect duplikat / `about:blank`, dan otomatis kembali ke tab induk (`parentTabId`) untuk tautan yang dibuka di tab baru sebelum kembali ke Beranda.
- `restoreTabs` kini aktif secara default dan tab disimpan pada setiap perubahan penting serta di `onPause()` / `onStop()`.
- `onRenderProcessGone()` mendaur ulang `WebView` yang crash tanpa menutup tab atau menghilangkan URL.

### 🎨 Redesign Dropdown `⋮`, URL Bar & Setelan Ringkas
- **Menu Dropdown `⋮`**: Strip aksi cepat dalam pill tonal, tombol `Kerjakan soal` + `Ringkas` berdampingan, ikon monokrom bersih, dan badge status pill (`Autopilot`, `Chat AI`, `Pemblokir iklan`).
- **URL Bar dalam Web**: Lebar penuh ala Chrome Android (tombol `+` redundan dihapus dari top bar saat membuka web), indikator loading/keamanan halus, dan tombol AI tonal di dalam pill.
- **Omnibox (`AddressOverlay`)**: Desain bersih tanpa border pelangi, kartu halaman aktif dengan tombol cepat **Salin**, **Bagikan**, dan **Edit URL**, serta tombol sisip riwayat (`↖`).
- **Setelan Ringkas**: Menghapus teks deskripsi/subjudul di semua halaman setelan — hanya ikon dan judul yang jelas dan cepat dipindai (pencarian tetap menemukan kata kunci tersembunyi).

## Pengujian & Build

```bash
npm install --legacy-peer-deps
npm test
./gradlew testDebugUnitTest assembleRelease
```
