# Browtic · Rencana v0.9

**Mulai di sini · Android 0.9.0-alpha.3 · 31 Desember 2026.** Basis `main` pada `a58480c` (alpha.2). Perubahan lokal. Paket debug ARM64 `id.browtic.mobile.preview` kode 12. APK `Browtic-0.9.0-alpha.3.apk` di root diabaikan Git. Bagian setelah ringkasan ini adalah roadmap.

**Migrasi bertahap.** Flutter menjalankan panel tugas serta beranda, riwayat, markah, unduhan dan hapus data. Masuk lewat `agent_ui/lib/main.dart`, `browser.dart` dan `maintenance.dart`. `ui/flutter/BrowserPane.kt` menghubungkan Flutter ke layanan Android. WebView, bilah alamat, tab, HUD, chat dan pengaturan masih di Android. Rust mengelola batas navigasi dan perencanaan soal per tugas lewat `agent/QuizPlanner.kt` dan `core/src/quiz.rs`. `QuizRun.kt` tetap memeriksa hasil di DOM. Navigasi menolak tautan yang berubah dan menjeda aksi saat kolom aktif berisi ketikan. Shared AI masih [prototipe HTTPS](shared/README.md).

**Bukti.** 34/34 JVM dengan JNI Windows, 6/6 Rust, 12/12 widget Flutter, dua skrip DOM, 15/15 Playwright serta satu tes HTTPS lokal lulus. `dart analyze lib test` bersih dengan `material_ui` 1.14.0. Gradle `testDebugUnitTest assembleDebug`, `apksigner` dan `zipalign` lulus. Sertifikat cocok dengan alpha.2. Tidak ada perangkat ADB, emulator gagal dimulai. Belum ada uji pada Pixel 7, model nyata atau laptop lewat Wi-Fi.

**Berikutnya · U1, N4, N5.** Cek fokus dan keyboard WebView saat pindah layar, tombol Kembali, pergantian profil serta pemakaian memori saat membuka dan menutup Flutter. Uji DNS gagal, 403 dan redirect terlambat di situs berizin sambil mengoreksi domain saat inferensi. Catat latensi sebelum memigrasikan pemilih tab dengan ID stabil. Belum ada klaim percepatan, pemulihan setelah proses mati, pairing QR atau aplikasi desktop penuh.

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

Dari root repo di PowerShell, gunakan Node 20+ (diuji dengan 24), npm, JDK 17 dan Android SDK sesuai `build.gradle`. Siapkan Flutter 3.50.4 di `FLUTTER_ROOT`, Rust stable dengan target ARM64 Android dan NDK 28.2.13676358 di `ANDROID_HOME`. Kedua skrip lama memakai Edge di Windows. Set `BROWSER_PATH` ke berkas Chrome/Edge/Chromium jika lokasinya berbeda.

```powershell
rustup target add aarch64-linux-android
cargo test --locked --manifest-path core/Cargo.toml
Push-Location agent_ui
flutter pub get
flutter test --no-pub
Pop-Location
npm.cmd ci --ignore-scripts
npm.cmd test
npm.cmd run test:target
npm.cmd run test:target -- -g "[QM][12]"
.\gradlew.bat testDebugUnitTest assembleDebug
```

- `npm test` menjalankan dua skrip DOM lama, tes HTTPS dengan keytool dari JDK dan proyek Playwright `baseline`. `test:target` menjalankan kontrak yang sama tanpa skrip lama. Keduanya ketat tanpa pengecualian. Hasil lokal ada di `build/playwright/` dan `build/test-results/testDebugUnitTest/`.
- Saat akses jaringan terbatas dan cache lengkap, tambahkan `--offline` pada `npm ci`. Jika wrapper perlu mengunduh Gradle, gunakan distribusi lokal dengan versi yang sama. Contoh lingkungan uji ini memakai cache dependensi Gradle baca-saja dan direktori kerja sementara.

```powershell
$env:GRADLE_RO_DEP_CACHE = "$env:USERPROFILE\.gradle\caches"
$env:GRADLE_USER_HOME = Join-Path $env:TEMP 'browtic-gradle-check'
$gradle = (Get-Item "$env:USERPROFILE\.gradle\wrapper\dists\gradle-9.7.1-bin\*\gradle-9.7.1\bin\gradle.bat").FullName
& $gradle --offline --no-daemon --no-problems-report --max-workers=2 "-Pkotlin.compiler.execution.strategy=in-process" testDebugUnitTest assembleDebug
```

Untuk Windows GNU bila MinGW eksternal gagal menautkan, gunakan linker bawaan Rust sebelum Cargo dan Gradle.

```powershell
$env:CARGO_TARGET_X86_64_PC_WINDOWS_GNU_LINKER = "$(rustc --print sysroot)\lib\rustlib\x86_64-pc-windows-gnu\bin\rust-lld.exe"
$env:CARGO_TARGET_X86_64_PC_WINDOWS_GNU_RUSTFLAGS = '-C linker-flavor=ld.lld'
```

Gunakan sesi PowerShell terpisah untuk contoh offline. Flutter memerlukan SDK yang cache-nya bisa ditulis. Di sesi ini SDK terpasang hanya bisa dibaca, sehingga kompilasi menggunakan salinan kerja sementara untuk alat dan cache. `gradle/agent.gradle` menyusun panel Flutter AOT dan library Rust sebelum packaging. Versi `window-java` mengikuti 1.2.0 dari embedding Flutter karena versi 1.5.0 tidak tersedia di cache. Modul inti Window menggunakan 1.5.0. Uji lagi pada perangkat lipat dan rotasi sebelum rilis. Opsi `--no-problems-report` menghindari kegagalan penulisan HTML diagnostik Gradle pada lingkungan ini. Hasil APK ada di `build/outputs/apk/debug/`. Tes DOM memakai halaman lokal dan data sintetis. Tes JVM tidak membuka WebView Android. Untuk rilis, ikuti V di [spec.md](spec.md).

## Serah terima

Perbarui ringkasan teratas di tempatnya. Simpan detail bug baru di tes atau bagian spesifikasi yang sesuai. Catat keputusan yang berubah dan alasannya. Hindari menempelkan log build, isi formulir, token, atau riwayat percakapan. Contoh serah terima singkat berikut dapat diisi setelah perubahan berikutnya.

> Basis dan ID · Perubahan · Tes yang dijalankan beserta hasil · Sisa risiko · Satu tindakan berikutnya beserta simbol dan perintah uji
