# Browtic 0.2.0

Browser Android berbasis System WebView dengan beranda tanpa berita, tema Material 3 dan kontrol AI di kolom alamat serta menu ⋮. Versi uji ini memerlukan Android 9 atau lebih baru dan Android System WebView mutakhir.

## Coba langsung

1. Pasang APK uji. Versi 0.1 dan 0.2.0 memakai nama paket serta sertifikat uji yang sama. Jangan bagikan kunci penandatanganan.
2. Buka **⋮ → Setelan → Tentang Browtic → Coba dua halaman soal**. Pilih **⋮ → Kerjakan soal**. Dua halaman ini menggunakan contoh lokal. Tidak perlu API key.
3. Periksa kedua tab dan **⋮ → Hasil AI**. Demo mengisi kolom secara lokal. Di situs biasa, pengisian langsung perlu diaktifkan sendiri.
4. Pilih **Setelan → Tampilan** untuk tema Sistem, Gelap atau Terang. Di **Privasi dan keamanan**, pilih apakah sesi berikutnya perlu membuka ulang URL dan grup tab. Isian formulir tidak dipulihkan.
5. Gunakan tombol plus untuk membuka tab. Ketuk angka tab untuk mengelola tab. Beri nama grup yang sama untuk mengelompokkan beberapa tab.

## Konfigurasi AI

Buka **⋮ → Setelan → Agentic AI → Tambah model**. Pilih Gemini, OpenAI, OpenRouter, Groq, Mistral atau endpoint HTTPS Chat Completions yang menerima Bearer token dan respons non-streaming. Masukkan ID dari akun Anda dan kunci untuk penyedia tersebut. Kunci dienkripsi menggunakan Android Keystore. Kunci tidak ditampilkan kembali. Saat mengedit, biarkan kosong untuk mempertahankannya apabila alamat endpoint sama. Hanya gunakan endpoint tepercaya.

Model pertama otomatis dipakai untuk tiga tugas. Ubah pilihan utama dan cadangan per tugas di layar yang sama. Misalnya model Flash untuk navigasi, model cepat untuk membaca, model penalaran untuk soal. Cadangan dicoba untuk gangguan I/O dan HTTP 402, 404, 408, 429 atau 5xx. Model yang tidak mendukung format JSON yang diminta mungkin menghasilkan jawaban yang hanya dapat ditinjau di catatan. Setiap permintaan dapat berbiaya.

- Kolom alamat biasa membuka URL atau mesin telusur terpilih. Ketuk bintang AI untuk memberi instruksi, misalnya “Buka GitHub dan Wikipedia dalam dua tab”. AI menyarankan alamat. Batas 1–5 tab. Periksa domain dan tautan. Opsi buka otomatis hanya berlaku untuk beranda HTTPS sederhana. Alamat lain memerlukan persetujuan.
- Di halaman yang sedang dibuka, gunakan “Ringkas artikel ini” atau “Kerjakan semua soal” maupun perintah di ⋮. Pengenalan maksud memakai kata kunci. Agen dapat membuka alamat, meringkas dan menjawab soal teks. Tidak ada eksekusi kode dari model atau aksi pembayaran.
- Matikan **Tampilkan proses AI** agar pembukaan tab AI tidak mengambil alih tab aktif. Ketuk indikator AI bergerak atau buka Hasil AI untuk melihat status dan menghentikan tugas. Tetap buka aplikasi selama pemrosesan. Tidak ada layanan latar belakang permanen. Izin mengirim data, login dan tinjauan alamat bisa memerlukan interaksi.
- Izin AI berlaku per sesi, situs dan jenis tugas. Prompt, teks halaman atau teks soal dapat dikirim ke penyedia terpilih dan cadangan. Hindari data sensitif. Hasil hanya disimpan dalam memori. Pembatalan tidak menarik kembali permintaan yang sudah terkirim.

## Pengisian dan batas situs

**Isi jawaban di situs** mati secara default. Jika diaktifkan, agen hanya menulis ke kontrol HTML kosong saat teks soal dan urutan pilihan masih cocok. Ia tidak mengeklik Kirim atau Berikutnya dan tidak memicu event input/change. Situs dapat membaca atau menyimpan perubahan sendiri. Beberapa framework bisa mengabaikan nilai yang diisi oleh skrip. Periksa langsung semua jawaban. Menyunting catatan Hasil AI tidak mengubah halaman.

Pemindai mendukung blok .que, .question, [data-question], fieldset dan sebagian listitem berisi kontrol. Batas 60 soal dan sekitar 21.000 karakter per halaman. Tautan halaman harus memakai asal dan path yang sama dengan parameter angka page, p atau halaman. Halaman dibuka dalam tab baru hingga batas 25 halaman dan 32 tab total. Halaman yang membutuhkan POST, tombol Next, iframe, diagram, rumus dan kontrol kustom dapat memerlukan interaksi manual. Deteksi CAPTCHA terbatas. Verifikasi dilakukan sendiri. Gunakan hanya pada materi dan situs yang mengizinkannya.

## Profil, privasi dan sistem

Pemilih akun Google Android mengaitkan alamat akun perangkat dengan profil lokal. Histori dan bookmark terpisah per profil. Tidak ada autentikasi Google OAuth, sinkronisasi data Chrome, atau login otomatis ke layanan Google. Cookie dan konfigurasi model dipakai bersama di sesi biasa. Histori mencatat hingga 400 URL berbeda, bookmark hingga 300. Profil bukan pengamanan antar pengguna perangkat.

Samaran menggunakan proses dan direktori WebView terpisah. Histori, bookmark, pemulihan tab, AI dan isi otomatis sistem tidak aktif. Cache, cookie dan penyimpanan web dibersihkan saat sesi ditutup dan dibuat ulang. Tutup semua tab samaran untuk mengakhiri sesi. File unduhan tetap berada di perangkat. Download menggunakan DownloadManager untuk tautan HTTPS langsung, tanpa penerusan cookie login. Tautan blob dan unduhan terautentikasi bisa gagal. Layanan isi otomatis, sandi, suara, akun dan browser default bergantung pada dukungan Android.

## Build

Gunakan JDK 17, Android SDK 36, Gradle Wrapper dan koneksi untuk mengambil dependensi Google Maven dan Maven Central. Di Windows, dari folder ini jalankan `gradlew.bat assembleDebug`. Untuk distribusi, siapkan signing key pribadi dan tanda tangani build release. ZIP tidak berisi kunci atau cache build. Build ulang dengan sertifikat lain tidak dapat dipasang di atas APK uji. APK terlampir dibuat dengan dependensi yang tersedia secara lokal. Gradle di paket sumber memakai repositori standar untuk mesin lain.

Aset antarmuka sudah dibundel di src/main/assets. Untuk membangun ulang ikon dan font, gunakan Node.js, `npm install --legacy-peer-deps`, lalu `node tools/bundle.cjs`. Lisensi Lucide dan Inter disertakan. Pengujian antarmuka dan formulir menggunakan `npm test` dengan Edge di Windows atau variabel BROWSER_PATH yang menunjuk Chromium. `node tests/preview.cjs` merender tiga layar dari aset lokal dengan data simulasi. Tes ini tidak menjalankan siklus hidup Activity atau koneksi API nyata.
