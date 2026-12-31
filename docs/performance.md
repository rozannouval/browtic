# Benchmark Kinerja Browtic v0.9.0-alpha.4

## Hasil Sintetis yang Sudah Diukur (31 Desember 2026)

Pengukuran dilakukan memakai `node tools/benchmark.cjs` pada lingkungan desktop **win32 x64**, Edge headless, viewport `393×820` (dengan warmup 1× sebelum pengambilan sampel):

| Skenario DOM (`agent_dom.js`) | Sampel (`n`) | Median | p95 | Maks |
|---|---:|---:|---:|---:|
| `observe_40_links` | 30 | 12.69 ms | 23.97 ms | 24.07 ms |
| `extract_article` | 30 | 6.46 ms | 8.02 ms | 8.06 ms |
| `scan_questions_10` | 25 | 9.59 ms | 19.79 ms | 21.56 ms |
| `scan_questions_50` | 25 | 24.49 ms | 26.92 ms | 357.52 ms |
| `scan_questions_100` | 25 | 46.75 ms | 48.27 ms | 49.44 ms |

Cara menjalankan ulang:

```powershell
npm.cmd run bench
```

## Metrik yang Belum Diukur (Membutuhkan Perangkat Fisik)

- **Google Pixel 7 (Android WebView + Gboard + Tensor G2)**:
  - Cold/warm startup & time to interactive.
  - Overhead `BrowserEngineHost` single-engine pool vs v0.9.0-alpha.3.
  - Latensi pindah tab & penggunaan memori per tab.
  - Uji 100 interaksi input/keyboard dengan pemblokir iklan hidup/mati dan agen aktif.
  - Time-to-first-token, `tok/s`, RAM, dan suhu untuk LiteRT-LM (`Qwen 3 0.6B`, `Qwen 3.5 0.8B`, `Qwen 3 1.7B`).
- **HP ProBook 445 G8 (Wi-Fi lokal + Shared AI)**:
  - Perbandingan waktu ujung-ke-ujung vs inferensi lokal Pixel 7 pada model sebanding.
  - Latensi streaming SSE dan pemulihan saat Wi-Fi terputus.
- **Navigasi 100 tugas berlabel vs v0.8.0**:
  - Belum tersedia karena tidak ada perangkat ADB dan model LLM nyata pada lingkungan build ini.

*Catatan: Angka desktop sintetis di atas tidak mewakili kecepatan WebView Android atau akurasi/kecepatan model AI nyata.*
