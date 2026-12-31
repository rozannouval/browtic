# Browtic 0.9.0-alpha.4 (Preview)

![Browtic Icon](docs/assets/browtic-icon-v0.3.png)

Browser **Agentic AI** lintas platform berbasis **Flutter Material 3** (UI utama), **Zero-Dependency Rust Core** (`core/src/`, runtime tugas, penganggaran konteks, navigasi deterministik & validator), **Android Kotlin + WebView**, **LiteRT-LM** (offline), dan **Shared AI HTTPS** dengan *certificate pinning* SHA-256.

> **Status:** Pratinjau (`id.browtic.mobile.preview`, `versionCode 13`), dapat dipasang berdampingan dengan `v0.8.0` stabil. Lihat checkpoint terbaru di [plan.md](plan.md) dan arsitektur di [docs/architecture.md](docs/architecture.md).

## Build & Pengujian Reproducible (Windows)

```powershell
# Menjalankan seluruh tes (Rust, Flutter, DOM, Shared AI, Playwright, JVM) + build & verifikasi APK
powershell -ExecutionPolicy Bypass -File tools/build.ps1 -RunBenchmarks

# Menjalankan host Shared AI dengan pairing sekali pakai & TLS pin di laptop
$env:BROWTIC_MODEL = 'nama-model-di-server'
npm.cmd run shared:setup
```

## Dokumentasi Utama
- [plan.md](plan.md) — checkpoint terkini & langkah berikutnya (`node tools/brief.cjs`)
- [spec.md](spec.md) — kontrak perilaku per bagian (`node tools/brief.cjs S U R Q M N L H V`)
- [docs/architecture.md](docs/architecture.md) — arsitektur Flutter + Rust + Android + Shared AI
- [docs/decisions/001-flutter-rust-architecture.md](docs/decisions/001-flutter-rust-architecture.md) — keputusan arsitektur & atribusi open-source
- [docs/performance.md](docs/performance.md) — benchmark DOM sintetis & daftar metrik perangkat yang belum diukur
- [shared/README.md](shared/README.md) — panduan Shared AI di Windows
