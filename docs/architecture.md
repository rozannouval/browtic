# Arsitektur Browtic v0.9

Browtic memisahkan **antarmuka lintas platform (Flutter)**, **runtime logika deterministik (Rust)**, dan **integrasi browser/sistem (Android Kotlin + WebView)** dengan satu sumber kebenaran per tanggung jawab.

```mermaid
flowchart LR
  subgraph Flutter["Flutter UI (agent_ui/)"]
    Home["Home / History / Bookmarks / Downloads / Clear"]
    Tabs["Tabs Overview (thumb bridge)"]
    Chat["Chat AI & Checkpoints"]
    Settings["Settings, Models & Shared AI"]
    TaskPanel["AgentActivity (TaskScreen)"]
  end

  subgraph Android["Android Native Shell (src/main/java/)"]
    Host["BrowserEngineHost (1 cached engine)"]
    Main["Main / Private (WebView + IME + TopBar + HUD)"]
    Orch["AgentOrchestrator / QuizRun / NavigationRun"]
    Models["ModelStore + LocalLlmEngine + SharedAiClient"]
    DOM["agent_dom.js (WebView bridge)"]
  end

  subgraph Rust["Rust Core (core/src/, zero crates)"]
    Task["task.rs (state machine + single-writer + checkpoint)"]
    Ctx["context.rs (token budget + sanitizer)"]
    Route["route_cache.rs (resolve + verify + TTL cache/quarantine)"]
    Val["validate.rs (quiz + action validator)"]
    Policy["lib.rs + quiz.rs (loop + batch ledger)"]
    ABI["jni.rs (JNI ByteArray + Desktop C-ABI)"]
  end

  subgraph Shared["Shared AI Host (shared/)"]
    Pair["cli.cjs + devices.cjs (pairing + revocation)"]
    Proxy["host.cjs (TLS 1.2+, streaming, cancel)"]
  end

  Flutter <-->|"MethodChannel"| Host
  Host --> Main
  Main --> Orch
  Main --> DOM
  Orch --> ABI
  ABI --> Task & Ctx & Route & Val & Policy
  Orch --> Models
  Models <-->|"HTTPS + SHA-256 TLS Pin"| Proxy
  Pair --> Proxy
```

## Batas Kepemilikan

- **Flutter (`agent_ui/lib/`)**: Presentasi Material 3 untuk beranda, histori, markah, unduhan, hapus data, pemilih tab, chat AI, setelan umum, manajemen model, model offline, pairing Shared AI, dan panel tugas. Tidak menyimpan API key atau mengakses WebView langsung.
- **Native Android (`src/main/java/id/browtic/mobile/`)**:
  - `BrowserEngineHost` mengelola satu `FlutterEngineGroup` dan satu `FlutterEngine` browser ter-cache per proses (`Private` berjalan di proses terpisah). `AgentActivity` memakai engine modal ringan dari grup yang sama.
  - `WebView`, bilah alamat (`BrowserTopBar`), dan `AgentHudOverlay` tetap native di atas permukaan web untuk mencegah gangguan fokus/IME.
  - `ModelStore` mengenkripsi kunci API/token perangkat dengan Android KeyStore AES-GCM, mendukung *cert pinning* SHA-256 untuk Shared AI, penemuan model, uji koneksi, dan failover berbeda menurut kode HTTP.
  - `LocalLlmEngine` menjalankan model LiteRT-LM di perangkat dengan pemeriksaan memori, status termal Android, dan penganggaran konteks Rust.
- **Rust Core (`core/src/`)**: Nol dependensi eksternal (`std` saja) sehingga dapat dibangun *offline* pada Windows host dan Android ARM64.
  - `task.rs`: state machine eksplisit (`READY`, `RUNNING`, `PAUSED`, `NEEDS_USER`, `RECOVERING`, `COMPLETED`, `PARTIAL`, `FAILED`, `CANCELLED`), kunci penulis tunggal per tab, validasi `(doc_revision, cancel_generation)`, serta redaksi rahasia pada checkpoint.
  - `context.rs`: estimasi token konservatif, pemangkasan tengah yang mempertahankan instruksi akhir/blok kode, dan penyaringan karakter tak terlihat/prompt-injection.
  - `route_cache.rs`: resolusi deterministik (mis. rilis GitHub), verifikasi halaman tujuan, cache rute TTL aman, dan karantina host TTL per kelas kegagalan.
  - `validate.rs`: validator tunggal jawaban soal (termasuk penyelamatan objek JSON terpotong) dan aksi agen.
  - `jni.rs`: bridge batch `ByteArray` JNI (`NativePolicy.dispatch`) serta C-ABI (`browtic_dispatch_json` / `browtic_free_bytes`) siap pakai untuk `dart:ffi` Windows desktop.
- **Shared AI (`shared/`)**: Host HTTPS lokal untuk laptop tepercaya (`npm run shared:setup`), kode pairing sekali pakai 5 menit, penyimpanan hash token perangkat yang dapat dicabut seketika, dan pembatalan stream upstream saat klien terputus.

## Invarian Keamanan & Privasi

1. Isi halaman selalu dianggap tidak tepercaya (`agent_dom.js` menghapus elemen jebakan tersembunyi + `context.rs` menyaring direktif prompt-injection).
2. Sandi, OTP, cookie, dan header otorisasi tidak pernah masuk observasi mentah atau checkpoint.
3. Pengisian soal tidak pernah melakukan pengiriman akhir otomatis dan membedakan verifikasi pengisian dari kebenaran jawaban.
4. Tab samaran berjalan di proses terpisah dan tidak menulis histori, markah, atau checkpoint.
5. `FLAG_SECURE` aktif saat tab samaran, pengeditan API key, atau konfigurasi pairing Shared AI dibuka.
