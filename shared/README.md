# Shared AI di Windows (HP ProBook / Laptop)

Pixel tetap membuka situs, memegang sesi login/cookie, dan memeriksa hasil. Laptop hanya menerima paket inferensi model dan lampiran gambar yang dipilih alur AI.

## Quick Start (Pairing Terkelola + TLS Pinning)

1. Jalankan server model lokal OpenAI-compatible (misalnya `llama.cpp` server / Ollama / LM Studio) pada loopback `127.0.0.1:8080`.
2. Dari root repository (Node.js 20+ dan JDK 17 `keytool`):

```powershell
$env:BROWTIC_MODEL = 'nama-model-di-server'
npm.cmd run shared:setup
```

Opsi tambahan:
- `BROWTIC_BIND` (default: deteksi IPv4 LAN otomatis)
- `BROWTIC_PORT` (default: `9443`)
- `BROWTIC_LOCAL_PORT` (default: `8080`)
- `BROWTIC_VISION=1` bila model lokal mendukung gambar
- `BROWTIC_DATA_DIR` (default: `%LOCALAPPDATA%\BrowticSharedAI`, di luar Git)

3. Terminal menampilkan tautan `browtic-pair://pair?host=...&port=9443&fp=...&code=...&model=...` yang berlaku **sekali pakai selama 5 menit**.
4. Di Browtic Android buka **Setelan → Agentic AI → Shared AI (Laptop)**, tempel tautan pairing, lalu ketuk **Hubungkan**. Aplikasi memverifikasi sidik jari SHA-256 sertifikat TLS laptop secara ketat (tidak mematikan verifikasi TLS) dan menyimpan token perangkat terenkripsi di Android KeyStore.
5. Perintah di terminal host:
   - `pair` — buat kode pairing sekali pakai baru
   - `devices` — tampilkan perangkat yang dipasangkan
   - `revoke <id>` — cabut akses perangkat seketika (permintaan berikutnya langsung HTTP 401)
   - `quit` — hentikan host

## Mode Manual (CA / Sertifikat Sendiri)

```powershell
$env:BROWTIC_BIND = '192.168.1.20'
$env:BROWTIC_MODEL = 'nama-model-di-server'
$env:BROWTIC_CERT = 'D:\browtic-private\fullchain.pem'
$env:BROWTIC_KEY = 'D:\browtic-private\key.pem'
npm.cmd run shared
```

## Kontrak Endpoint
- `POST /browtic/v1/pair` — menukar kode sekali pakai + nama perangkat dengan `deviceId` dan Bearer token unik (dibatasi 5 percobaan/menit per IP).
- `GET /browtic/v1/health` — status hidup/sibuk (Bearer required).
- `GET /browtic/v1/capabilities` — versi `2`, daftar model hasil deteksi `/v1/models`, dukungan `vision`, `maxContext`, `stream`, `cancel` (Bearer required).
- `POST /browtic/v1/chat/completions` — proxy streaming/non-streaming ke `127.0.0.1:<port>/v1/chat/completions` (maks 1 bersamaan, 4 MiB, timeout 60 detik, putus koneksi membatalkan request upstream).
