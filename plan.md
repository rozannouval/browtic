# Browtic · Rencana v0.9

**Mulai di sini · Android 0.9.0-alpha.1 · 31 Desember 2026.** Perubahan lokal di atas `main`, `6edce7f` (tag `v0.8`, kode 9). Build debug ARM64 `id.browtic.mobile.preview`, kode 10, label Browtic Preview. Data terpisah. Branch dan rilis GitHub belum dibuat. Bagian setelah ringkasan ini adalah sasaran produk.

**Sudah ada.** ✨ Isi soal pada bilah di bawah alamat atau lewat menu. Halaman ini atau semua dari sini, maksimal N soal kosong lintas halaman, tanpa kirim akhir. `QuizRun.kt` memvalidasi ID dan membaca ulang jawaban. `agent_dom.js` memisahkan observasi dari pembersih iklan serta memberi label gambar. URL eksplisit bisa dibuka tanpa model dan Turbo tetap di navigasi jika instruksi ambigu. Detail implementasi di awal bagian terkait `spec.md`.

**Bukti.** 28/28 tes JVM, dua skrip DOM dan 11/11 kontrak Playwright lulus. Kelima kegagalan awal v0.8 sudah menjadi tes ketat. Uji Q5 memakai dua halaman demo dalam satu tab dan jawaban tetap. Ini menguji mekanisme, bukan akurasi AI. Belum ada bukti kinerja, IME Android atau akurasi model asli. Emulator Pixel 7 tidak muncul di ADB. Shared AI, penyimpanan progres setelah proses mati dan cache navigasi masih dalam rencana.

**Berikutnya · U1 + Q5.** Uji di Pixel 7 dengan `Browtic-0.9.0-alpha.1.apk`. Coba Demo Soal tanpa API key, lalu input pencarian dalam tab dengan pemblokir aktif dan nonaktif. Cek fokus, ketikan dan rotasi, lalu bandingkan pengisian dan akurasi pada formulir berizin. Risiko utama lain ada pada perubahan DOM, gambar lintas asal dan batas konteks model lokal.

**Hemat konteks.** `git status --short --branch` lalu `node tools/brief.cjs U Q`. Tanpa argumen tampilkan indeks. S privasi, U tampilan, R tugas, Q soal, M media, N navigasi, L model, H laptop, V validasi. Baca hanya simbol terkait dan perbarui blok ini setelah mengubah perilaku.

## Dua alur utama yang dituju

### Mengisi latihan pada tab aktif

1. Pemindaian lokal mendeteksi soal dan menampilkan aksi ✨ **Isi soal** beserta ringkasan cakupan. Bila pemindaian belum yakin, **Pindai lagi** tersedia. Pengguna tetap dapat memilih **Navigasi**.
2. Ketuk ikon untuk memakai setelan yang tampak. Ketuk panah untuk memilih **Halaman ini** atau **Semua halaman** serta **Semua soal kosong** atau **Maksimal N**. Default awal hanya halaman ini dan semua yang kosong. Contoh `Semua halaman · maks. 5` memilih lima soal kosong pertama sepanjang formulir.
3. Agen melengkapi teks dan media per soal, meminta jawaban, memvalidasi ID lalu mengisi dan membaca ulang. Tampilkan jumlah yang bertahan di halaman, yang perlu diperiksa dan yang belum dicoba. Pengguna dapat menjeda, mengambil alih atau berhenti.
4. Agen berhenti pada batas, akhir terverifikasi, atau hambatan yang dijelaskan. Pengguna meninjau dan mengirim sendiri. Rincian di `node tools/brief.cjs U Q M`.

### Menemukan tujuan dengan cepat

Contoh permintaan **“Buka rilis Browser Use 1.0.12 di GitHub.”** Tentukan situs, repositori dan versi. Coba alamat langsung bila jelas, lalu jalur yang pernah berhasil, pencarian publik, dan browser interaktif sesuai kebutuhan. Periksa pemilik, repositori dan versi di halaman akhir. Jangan menganggap hasil pencarian pertama sudah memenuhi tujuan.

```mermaid
flowchart TD
    A["Perintah pada tab"] --> B{"Jenis tugas"}
    B -->|Isi soal| C["Pilih soal sesuai batas"]
    B -->|Navigasi| D["Cari rute terpendek"]
    C --> E["Periksa konteks dan izin"]
    D --> E
    E --> F["Lakukan satu tindakan"]
    F --> G{"Bukti hasil"}
    G -->|Sesuai| H["Simpan progres"]
    G -->|Berubah| I["Amati ulang secara terbatas"]
    I --> E
    G -->|Terhambat| J["Jeda dan jelaskan"]
    H --> K{"Masih ada pekerjaan?"}
    K -->|Ya| B
    K -->|Tidak| L["Tampilkan hasil terverifikasi"]
```

## Urutan implementasi

Tahap 0 memakai modul aplikasi yang ada sebagai pembanding. Tulis ulang mesin tugas dalam Kotlin murni di balik antarmuka, lalu pindahkan satu alur pada satu waktu. Pertahankan tag, data pengguna dan fitur browser yang masih bekerja. Hindari dua mesin menulis tab yang sama. Nama tahap di bawah adalah usulan, belum ada rilis baru.

| Tahap | Pekerjaan dan syarat selesai | Baca |
|---|---|---|
| 0 · Fondasi uji | **Selesai untuk DOM dan JVM.** Bekukan kasus regresi, simpan versi alat dan catat hasil awal. Rekam waktu v0.8 di perangkat sebelum mengganti navigasi. | V |
| 1 · Keamanan dan fokus | Tutup S1, U1. Lindungi data sebelum melewati batas WebView. Buktikan kolom tetap aktif di Android dengan agen dan pemblokir iklan hidup maupun mati. | S U |
| 2 · Mesin dan tombol | Pisahkan jenis tugas dari Turbo. Kunci satu penulis per tab, tangani pembatalan dan penyimpanan progres. Jalankan satu formulir lokal dengan penyedia jawaban simulasi dari tombol sampai laporan. | U R Q |
| 3 · Kelengkapan | Perbaiki Q1, M1, M2. Uji batas lintas halaman, lampiran tiap opsi, halaman dinamis, balasan parsial dan pemulihan. Sertakan tes data yang benar-benar dikirim ke penyedia simulasi. | Q M R |
| 4 · Navigasi | Implementasi tujuan langsung, pengamatan setelah aksi, cache rute dan hasil di tab terpisah. Ukur kecepatan dari perintah sampai bukti. | N R |
| 5 · Model nyata | Uji LiteRT-LM, penyedia resmi opsional, anggaran token, kuota dan kapabilitas per model. Nilai kualitas dengan kunci jawaban terpisah. | L M S |
| 6 · Shared AI | Uji host Windows minimal dengan model lokal dan pasangan perangkat. Bandingkan waktu ujung ke ujung dan beban Pixel. Android tetap dapat dipakai tanpa laptop. | H L S |
| 7 · Kandidat rilis | Jalankan tes ketat, migrasi preferensi, pemeriksaan sertifikat, fitur lama dan uji perangkat. Pisahkan label eksperimental dari fitur yang telah lulus. | V |
| Setelah Android stabil | Evaluasi browser desktop Windows dan penyerahan tugas publik. Streaming, sinkronisasi profil dan eksekusi jarak jauh penuh di luar v0.9. | H |

**Aturan kerja.** Satu perubahan untuk satu perilaku yang dapat dibuktikan. Tambah kasus gagal dahulu, perbaiki, keluarkan penanda `knownGap` yang relevan ketika lulus, lalu jalankan ulang tes lama. Pertahankan kasus ujinya. Jika format jembatan berubah, perbarui pembaca dan tes bersama. Jika menemukan kegagalan baru, catat ID dan reproduksinya di bagian yang terkait.

## Mengambil kemampuan dari proyek terbuka

| Referensi primer | Keputusan untuk Browtic |
|---|---|
| [Browser Use · Ultrafast](https://docs.browser-use.com/open-source/ultrafast) dan [hasil](https://docs.browser-use.com/open-source/output) | Kembalikan keadaan baru bersama hasil aksi, bedakan berakhir dan berhasil. Gunakan referensi elemen milik adaptor yang berlaku satu revisi. |
| [Acid Browser · Android](https://github.com/AcidGr/Acid-Browser/blob/main/README_EN.md) | Uji nilai sesudah pengisian dan efek klik, termasuk kontrol ARIA. Q1 menguji halaman yang menolak perubahan. |
| [Stagehand · cache](https://docs.stagehand.dev/v4/best-practices/caching) | Simpan langkah navigasi yang aman dan validasi ulang ketika struktur berubah. Hindari memutar ulang pengiriman data. |
| [Skyvern · workflow](https://github.com/Skyvern-AI/skyvern/blob/main/docs/concepts.mdx) | Pecah pekerjaan per item dengan hasil dan kondisi berhenti tersendiri. |
| [Playwright MCP](https://github.com/microsoft/playwright-mcp) dan [ARIA snapshot](https://playwright.dev/docs/aria-snapshots) | N1 memakai API Playwright untuk memeriksa struktur aksesibilitas secara independen dari pembacaan agen. Tidak perlu server MCP untuk tes ini. |
| [Playwright Test](https://playwright.dev/docs/test-annotations) dan [Zod](https://zod.dev/basics) | Terpasang sebagai dependensi pengembangan. Jalankan halaman simulasi dan validasi bentuk keluaran pemindai di Node. Tidak masuk APK. |

Pola arsitektur diadaptasi. Tidak ada salinan kode proyek pembanding. Sebelum mengambil dependensi runtime atau kode pihak ketiga, catat versi, lisensi, atribusi, dampak ukuran dan uji kompatibilitas. WebView + Kotlin + Compose dipertahankan untuk iterasi pertama. Belum ada bukti masalah di atas membutuhkan fork Chromium atau penggantian mesin browser. Uji banding engine hanya jika kegagalan juga muncul pada WebView minimal tanpa skrip dan tanpa UI Browtic.

## Menjalankan pemeriksaan

Dari root repo di PowerShell, gunakan Node 20+ (diuji dengan 24), npm, JDK 17 dan Android SDK sesuai `build.gradle`. Kedua skrip lama memakai Edge di Windows. Set `BROWSER_PATH` ke berkas Chrome/Edge/Chromium jika lokasinya berbeda.

```powershell
npm.cmd ci --ignore-scripts
npm.cmd test
npm.cmd run test:target
npm.cmd run test:target -- -g "[QM][12]"
.\gradlew.bat testDebugUnitTest
```

- `npm test` menjalankan dua skrip DOM lama dan proyek Playwright `baseline`. `test:target` menjalankan kontrak yang sama tanpa skrip lama. Keduanya ketat tanpa pengecualian. Hasil lokal ada di `build/playwright/` dan `build/test-results/testDebugUnitTest/`.
- Saat akses jaringan terbatas dan cache lengkap, tambahkan `--offline` pada `npm ci`. Jika wrapper perlu mengunduh Gradle, gunakan distribusi lokal dengan versi yang sama. Contoh lingkungan uji ini memakai cache dependensi Gradle baca-saja dan direktori kerja sementara.

```powershell
$env:GRADLE_RO_DEP_CACHE = "$env:USERPROFILE\.gradle\caches"
$env:GRADLE_USER_HOME = Join-Path $env:TEMP 'browtic-gradle-check'
$gradle = (Get-Item "$env:USERPROFILE\.gradle\wrapper\dists\gradle-9.7.1-bin\*\gradle-9.7.1\bin\gradle.bat").FullName
& $gradle --offline --no-daemon --no-problems-report --max-workers=2 "-Pkotlin.compiler.execution.strategy=in-process" testDebugUnitTest assembleDebug
```

Gunakan sesi PowerShell terpisah untuk contoh terakhir. Opsi `--no-problems-report` menghindari kegagalan penulisan HTML diagnostik Gradle pada lingkungan ini. Hasil APK ada di `build/outputs/apk/debug/`. Tes DOM memakai halaman lokal dan data sintetis. Tes JVM tidak membuka WebView Android. Untuk rilis, ikuti V di [spec.md](spec.md).

## Serah terima

Perbarui ringkasan teratas di tempatnya. Simpan detail bug baru di tes atau bagian spesifikasi yang sesuai. Catat keputusan yang berubah dan alasannya. Hindari menempelkan log build, isi formulir, token, atau riwayat percakapan. Contoh serah terima singkat berikut dapat diisi setelah perubahan berikutnya.

> Basis dan ID · Perubahan · Tes yang dijalankan beserta hasil · Sisa risiko · Satu tindakan berikutnya beserta simbol dan perintah uji
