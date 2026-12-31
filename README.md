# Browtic 0.8.0

![Browtic Icon](docs/assets/browtic-icon-v0.3.png)

Browser **Agentic AI** Android berbasis **Native Kotlin + Jetpack Compose Material 3** (gaya Google Chrome / Pixel GM3), **Kotlin Coroutines**, dan engine AI **Hybrid (Cloud SSE Streaming + On-Device Offline LiteRT-LM)**.

## Pembaruan Utama v0.8.0
- **Zero Token Overflow (`Input token ids are too long`)**: `buildCompactDomContext()` merangking elemen relevan terhadap tujuan dan meringkas DOM ke format ultra-ringkas (`≤ 1.450` karakter untuk model lokal, `≤ 3.400` karakter untuk cloud), lengkap dengan *auto-shrink retry* otomatis di `LocalLlmEngine`.
- **Aksi Cepat 0 ms (Deterministic Fast-Path)**: `tryFastPathAutopilotAction()` langsung mengeklik tautan unduhan bersih, tautan yang sangat cocok, atau mengisi kolom pencarian **tanpa menunggu analisis LLM** bila langkahnya sudah jelas.
- **Multi-Backup Failover Chain**: Setiap tugas AI (`Autopilot`, `Ringkas & Riset`, `Kerjakan Soal`) kini mendukung **`Utama` → `Cadangan 1` → `Cadangan 2` → …** tanpa batas lewat tombol **`+ Tambah cadangan`**.
- **Telemetri Live `tok/s` & Model Aktif**: HUD agen menampilkan nama model aktif (`Utama` / `Cadangan 1` / `Aksi cepat · 0 ms`), kecepatan generasi (`tok/s` + total token), dan waktu tunggu real-time. Cloud provider kini mendukung **SSE streaming** OpenAI-compatible.
- **Perbaikan Keyboard Google AI Overview**: `WebView` kini dibuat memakai Activity Context (`WindowToken`) dengan short-circuit recomposition di `AndroidView` serta pengecualian cleaner overlay pada domain Google agar keyboard tidak otomatis turun.
- **Perbaikan Browser Default**: menambahkan `android.intent.category.APP_BROWSER` dan `ActivityResultLauncher` untuk `RoleManager.ROLE_BROWSER`, serta fallback ke Setelan Aplikasi Default Android.
- **Setelan Penyimpanan & Cache**: halaman baru **Setelan → Penyimpanan** untuk melihat dan membersihkan cache web, cache shader AI, cache ikon situs, serta pintasan ke manajemen model offline & hapus data penjelajahan.

## Pengujian & Build

```bash
npm install --legacy-peer-deps
npm test
./gradlew testDebugUnitTest assembleRelease
```
