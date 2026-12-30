# Browtic 0.4.0

![Browtic Icon](docs/assets/browtic-icon-v0.3.png)

Browser **Agentic AI** Android modern berbasis **Native Kotlin + Jetpack Compose Material 3 Expressive** dan **Kotlin Coroutines**. Memerlukan Android 9+ dan Android System WebView mutakhir.

## Pembaruan Besar v0.4.0

- **Chrome-Style Dropdown Menu (`⋮`) & Cari di Halaman:** Menu kini muncul sebagai *dropdown* ringkas tepat di bawah ikon `⋮` seperti Chrome, lengkap dengan fitur **Cari di halaman** (*Find in Page*) inline bar (`▲ / ▼ / ×`).
- **Instant Native Streaming Downloader:** Mengganti `DownloadManager` sistem yang kerap tersangkut di *"Menunggu..."* dengan engine streaming HTTP native + `MediaStore.Downloads`, lengkap dengan kecepatan download real-time, persentase, dan opsi **Konfirmasi sebelum mengunduh** (ON/OFF) di Setelan.
- **Kompatibilitas Penuh Google Forms & Web Modern:** Parsing URL fleksibel (`android.net.Uri`), Chrome-compatible User-Agent, dan dukungan cookie/popup login Google agar Google Forms terbuka mulus seperti di Chrome.
- **Notifikasi Latar Belakang (`BrowticForegroundService`):** Notifikasi progres langsung untuk unduhan aktif dan tugas AI yang berjalan di latar belakang, lengkap dengan tombol **Hentikan** untuk agen AI.
- **Pemblokir Iklan & Popup 3-Lapis (Gaya Brave):** Filter jaringan 120+ domain iklan/popunder, perisai `onCreateWindow` terhadap iklan *fake-close* yang membuka tab baru, dan pembersih DOM otomatis (*overlay/scroll-lock*).
- **AI Lebih Cepat & Pemindai Soal 50+ Nomor:** Waktu tunggu DOM dipangkas drastis, pemindaian **Google Forms (`listitem > radiogroup`)** diperbaiki, dan soal banyak (50–120 soal) diproses dalam **batch 8 soal** agar akurat dan terisi langsung secara bertahap sambil **mengikuti bahasa prompt pengguna**.
- **Chat Bubble ala Gemini (`Chat & Hasil AI`):** Semua prompt dan jawaban AI kini tampil sebagai gelembung chat interaktif lengkap dengan kolom balas lanjutan, sumber klikable, dan tombol salin.
- **Tampilan Anti-AI-Slop & Check Update GitHub Releases:** UI disederhanakan menjadi lebih tenang, rapi, dan responsif ala Pixel/Chrome, plus tombol **Periksa pembaruan** di **Setelan → Tentang Browtic**.

## Pengujian & Build

```bash
npm install --legacy-peer-deps
npm test
./gradlew testDebugUnitTest assembleRelease
```
