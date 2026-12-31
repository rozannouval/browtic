# ADR-001: Arsitektur Flutter + Zero-Dependency Rust Core + Android WebView

- **Status:** Diterima (diimplementasikan pada `0.9.0-alpha.4`)
- **Tanggal:** 31 Desember 2026

## Konteks

Browtic membutuhkan:
1. UI yang konsisten antara Android dan Windows desktop tanpa duplikasi besar.
2. Runtime agen deterministik (state machine, kunci penulis tunggal, validasi, penganggaran konteks, karantina host) yang dapat diuji di desktop dan dipakai lintas platform.
3. Ukuran APK terkendali, build *offline* reproducible di Windows tanpa Android Studio, dan kestabilan keyboard/IME Android di atas halaman web.

## Keputusan

1. **Zero-dependency Rust + batched JSON `ByteArray` JNI / C-ABI** alih-alih `flutter_rust_bridge` atau `UniFFI` untuk tahap ini.
   - *Alasan:* Repo dan lingkungan Windows dibangun `--locked --offline` dengan NDK tanpa crates.io runtime. Kontrak `dispatch(cmd, payload)` meminimalkan jumlah crossing JNI (satu panggilan per keputusan besar, bukan per properti) dan langsung mengekspor `browtic_dispatch_json` untuk `dart:ffi` Windows.
   - *Tradeoff:* Skema diketik di batas Kotlin/Dart dan diuji bersama lewat `CoreRuntimeTest.kt`. Jika jumlah pesan FFI membesar di desktop, evaluasi `flutter_rust_bridge` setelah Android stabil.
2. **Satu `FlutterEngine` browser ter-cache via `FlutterEngineGroup`** (`BrowserEngineHost`) alih-alih satu engine per layar/tab.
   - *Alasan:* Menghilangkan pembuatan/penghancuran engine berulang saat berpindah tab atau overlay, serta menekan pemakaian memori dan jeda transisi.
   - *Tradeoff:* Membutuhkan handoff permukaan `FlutterTextureView` eksplisit dan penerusan `BackHandler` manual saat modal/bottom-sheet Flutter terbuka.
3. **Mempertahankan Android WebView** alih-alih GeckoView atau fork Chromium.
   - *Alasan:* Belum ada bukti kebutuhan teknis yang membenarkan lonjakan ukuran APK dan biaya pemeliharaan fork Chromium. Masalah fokus/IME terdahulu berasal dari pembuatan ulang `WebView`, recomposition saat loading, dan cleaner overlay yang terlalu agresif — semuanya dapat ditutup di lapisan shell + `agent_dom.js`.
4. **Native `BrowserTopBar` & `AgentHudOverlay`** tetap di atas `WebView`.
   - *Alasan:* Menjaga perilaku IME Android, *window token*, dan respons cepat tanpa memindahkan fokus dari input web saat telemetri agen diperbarui.
5. **Pola open-source yang diadaptasi (tanpa menyalin kode runtime):**
   - *browser-use/browser-use* (MIT): pengembalian keadaan pasca-aksi dan referensi elemen terikat revisi dokumen.
   - *browserbase/stagehand* (MIT): cache rute terverifikasi yang aman dan invalidasi saat struktur berubah.
   - *microsoft/playwright* & *playwright-mcp* (Apache-2.0): kontrak pengujian DOM ketat berbasis halaman sintetis dan peran ARIA.
   - *Skyvern-AI/skyvern* (AGPL-3.0, hanya pola arsitektur): pemecahan pekerjaan per item dengan kondisi berhenti dan laporan tersendiri.
   - *google-ai-edge/LiteRT-LM* (Apache-2.0, dependensi Maven terpin): inferensi lokal on-device tanpa ketergantungan biaya langganan cloud.
