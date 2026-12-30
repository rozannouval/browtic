# Browtic 0.6.0

![Browtic Icon](docs/assets/browtic-icon-v0.3.png)

Browser **Agentic AI** Android modern berbasis **Native Kotlin + Jetpack Compose Material 3** (filosofi desain Google Chrome / Pixel GM3), **Kotlin Coroutines**, dan engine AI **Hybrid (Cloud + On-Device Offline LiteRT-LM)**.

## Pembaruan Utama v0.6.0

### 🧠 Built-in On-Device Offline LLM (Google LiteRT-LM — Optimal untuk Pixel 7)
- Jalankan AI **100% offline tanpa API key & tanpa limit harian** langsung dari **Setelan → Agentic AI → Model Offline (Lokal)**!
- File model tidak dibundel di dalam APK (APK tetap ramping!), melainkan diunduh on-demand dari repositori resmi ungated `litert-community` di HuggingFace:
  - **Gemma 3 1B IT (INT4 · 557 MB)** — Sangat cepat & dingin di Pixel 7 Tensor G2.
  - **Qwen 3.5 2B (INT8 · 1,95 GB)** — Rekomendasi utama Pixel 7 (8 GB RAM).
  - **DeepSeek R1 Qwen 1.5B (Q8 · 1,6 GB)** — Penalaran bertahap / *thinking*.
  - **Gemma 4 E2B IT (1,92 GB)** — Generasi terbaru Gemma on-device.
  - **Qwen 3.5 4B (Mixed INT4 · 2,29 GB)** — Penalaran lebih berat (hemat tab).
- Mendukung **impor file `.litertlm` dari penyimpanan** serta **mode Hybrid Otomatis**: tetapkan model offline sebagai Utama atau Cadangan (otomatis *fallback* saat cloud terkena limit `HTTP 429`!).

### 🛡️ Zero Force-Close Stability
- Memperbaiki crash `ForegroundServiceDidNotStartInTimeException` dengan kontrak `startForeground()` aman dan update notifikasi langsung saat service sudah aktif.
- Memperbaiki crash WebView popup `onCreateWindow` dengan `AtomicBoolean` + *deferred* `post { destroy() }`.
- Memperbaiki potensi race `Already resumed` di `ModelStore` dengan `AtomicBoolean`.
- Menambahkan `CoroutineExceptionHandler`, `supervisorScope` per batch soal, serta pelepasan memori native LLM otomatis pada `onTrimMemory`.

### 📋 Briefed Agentic Workflows (`AgentWorkflows.kt`)
- Setiap fitur AI kini dibekali SOP terstruktur (Alur Unduh Media/Anime, Alur Portal/LMS/Login, Alur Navigasi Umum, Alur Soal Koding/STEM dengan *Trace-Before-Answer*, Ringkas Editorial, dan Riset Multi-Tab).
- Mode **adaptive batching**: paralel 3× di Cloud (`Semaphore(3)`), berurutan hemat RAM di Offline (`Semaphore(1)`, 2 soal/batch).

### 🎨 Filosofi Desain Anak Google (Chrome / Pixel Material 3)
- Palet GM3 autentik (`#131314` / `#1E1F20` / `#A8C7FA` dark & `#FFFFFF` / `#F0F4F9` / `#0B57D0` light + Material You Dynamic Color).
- Beranda tenang ala Chrome dengan satu pill omnibox terintegrasi (Voice + AI) dan grid favicon bulat.
- Tab Switcher minimalis ala Chrome Android.
- Setelan bersih dengan **`MediumTopAppBar`**, **Connected Grouped Rows** (`24dp` luar / `4dp` dalam, celah `2dp`), ikon monokrom tanpa kotak warna-warni, dan blok kode monospace rapi di **Chat AI**.

## Pengujian & Build

```bash
npm install --legacy-peer-deps
npm test
./gradlew testDebugUnitTest assembleRelease
```
