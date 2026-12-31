# Browtic · Spesifikasi v0.9

Kontrak target untuk pembangunan ulang Android. Untuk status, urutan, dan perintah uji baca [plan.md](plan.md). `node tools/brief.cjs Q M` memilih bagian tertentu. Lokasi Kotlin relatif terhadap `src/main/java/id/browtic/mobile/`. **Ada** menunjukkan titik masuk v0.8. **Target** dan angka batas awal adalah keputusan rancangan yang dapat disesuaikan setelah uji, bukan fitur atau hasil yang sudah tersedia.

## S. Privasi, izin dan sesi

**Alpha 4.** `agent_dom.js` menyaring elemen jebakan prompt-injection tersembunyi (`opacity:0`, `font-size:0`, `clip-path:inset(100%)`, offscreen) pada `observe`, `extract`, dan `scan_questions` (uji Playwright `S3`). `core/src/context.rs` menyaring karakter tak terlihat & direktif injeksi sebelum konten halaman masuk model. `core/src/task.rs` dan `AgentCheckpointStore.kt` menolak penyimpanan di mode samaran serta meredaksi pola rahasia (`password`, `sandi`, `sk-`, `otp`, `cvv`, dll.). `BrowserController.onReceivedSslError` membatalkan koneksi TLS gagal (`LoadProblem.TLS`). `FLAG_SECURE` aktif pada `MODEL_EDIT`, `AGENT` (pairing Shared AI), dan tab samaran.

**Alpha 1.** Agen meminta login manual dan menolak pengisian kredensial. S1 dan S2 memeriksa nilai sandi, OTP dan pengiriman formulir biasa. Ini belum mencakup semua pola informasi pribadi atau tombol kustom.

**Ada** · `src/main/assets/agent_dom.js` → `observeDom`, `detectBlocker`, `extractArticle`. `agent/AgentOrchestrator.kt` → `consumeReply`, `evalDom`. `agent/AgentActionParser.kt` → `buildCompactDomContext`. `data/ModelStore.kt` → `chatCompletion`.

**S1 · penghambat rilis.** Tes lokal dengan `allowLogin=true` memperlihatkan nilai kata sandi sintetis sebagai label elemen pada observasi mentah. Tes tidak menghubungi penyedia model. Hilangkan nilai tersebut sedini mungkin, sebelum JSON meninggalkan WebView. Balasan biasa di HUD tidak memberi izin untuk membaca kredensial. Ganti perilaku lama yang mempersilakan model mengisi login.

- Samaran menonaktifkan agen dan penyimpanan progres. Pada tab normal, pemindaian pasif lokal hanya mengenali jenis dan jumlah kandidat. Permintaan ke model memerlukan tindakan pengguna dan izin untuk sumber komputasi yang dipilih.
- Perlakukan teks situs sebagai data. Situs tidak dapat mengubah tujuan, batas, provider, perizinan, atau memerintahkan pengiriman. Model hanya mengusulkan aksi bertipe. Tolak skrip bebas, alamat internal, hasil kedaluwarsa dan operasi di luar cakupan. Periksa tab, asal, revisi, skema dan parameter setiap aksi. [Pedoman jembatan WebView](https://developer.android.com/privacy-and-security/risks/insecure-webview-native-bridges).
- Nilai input bebas, sandi, OTP, cookie, header, kunci, URL bertoken dan data pembayaran dikecualikan dari observasi model, log, memori dan gambar. Gunakan daftar kolom yang boleh keluar. Perbandingan isi manual dilakukan lokal. Bila pemotongan gambar berisiko menyertakan data pribadi, blokir lampiran hingga ditinjau.
- Login, CAPTCHA dan autentikasi tambahan dijeda untuk pengguna di sesi asli. Lanjutkan dengan pemeriksaan asal dan halaman baru. Pembayaran, publikasi, hapus, unggah dan unduh yang memerlukan persetujuan tetap meminta konfirmasi. Pengiriman akhir formulir dilakukan pengguna. Hormati pembatasan situs dan jangan menyamarkan aktivitas.
- Uji dengan penanda sintetis melalui DOM, prompt akhir, lampiran, log, penyedia simulasi, dan pemulihan sesi. Pastikan tidak ada penanda sensitif keluar dan tab berbeda tidak dapat mengambil alih tugas. S1 saat ini hanya menguji observasi mentah.

## U. Tombol AI, fokus dan kontrol

**Alpha 5 (hotfix).** Memperbaiki *force close* saat cold start pada `alpha.4`: `BrowserEngineHost.prepareEngineGroup` kini memanggil `FlutterLoader.startInitialization` + `ensureInitializationComplete` + `FlutterEngineGroup` **sebelum** `findAppBundlePath()` (tes regresi `flutterLoaderInitializesBeforeFindingBundlePath` di `PaneOwnerStackTest.kt`). Terverifikasi hidup tanpa crash di emulator `Pixel_7` Android 37.2 (`PID 4593`, 0 `AndroidRuntime`/`flutter:E`/`libc:F`, `HomeScreen` ter-render, `AgentActivity` terbuka).

**Alpha 4.** Flutter menjadi UI utama untuk beranda, histori, markah, unduhan, hapus data, pemilih tab (`TabsScreen`), chat AI & checkpoint (`ChatScreen`), setelan umum (`SettingsPageView`), manajemen model/offline/Shared AI (`SettingsAiView`), dan panel tugas (`TaskScreen`). `BrowserEngineHost` memakai satu `FlutterEngine` ter-cache per proses dengan `PaneOwnerStack` sehingga penutupan overlay mengembalikan permukaan ke panel sebelumnya dan recomposition latar belakang tidak merebut fokus/layar (uji JVM `PaneOwnerStackTest`). `AgentActivity` berbagi `FlutterEngineGroup`. `BrowserController` men-throttle `onProgressChanged` dan berhenti memanggil `emitState()` saat thumbnail latar selesai. `agent_dom.js` memakai `deepActiveElement()` untuk melindungi input di Shadow DOM (`U6`). WebView, `BrowserTopBar`, dan `AgentHudOverlay` tetap native demi stabilitas IME.

**Alpha 3.** `browserMain` menampilkan beranda, riwayat, markah, unduhan dan hapus data. `BrowserPane` mengirim snapshot ke Flutter melalui `id.browtic.mobile/browser` dan memeriksa aksi terhadap item yang masih ada. Halaman web tidak mendapat akses ke kanal. Saat menu pintasan tampil, Kembali menutup menu terlebih dahulu. Hapus entri unduhan hanya menghapus catatan. Pilihan hapus data yang berubah membatalkan konfirmasi lama.

**U4.** Saat kolom aktif berisi teks, navigasi AI harus memberi pengguna kesempatan menyelesaikan ketikan. Periksa ulang sebelum aksi yang tertunda. Tes widget membuktikan fokus Flutter saat ukuran berubah. Uji DOM memeriksa teks dan fokus halaman. Keyboard Android tetap perlu uji perangkat.

**Alpha 2.** `AgentActivity` adalah layar Flutter internal dari ikon ✨ di bilah alamat atau menu. `Main` memvalidasi identitas tab dan revisi untuk tugas baru. HUD juga menerima koreksi selama navigasi. Panel Flutter belum menggantikan seluruh UI Compose. Tes widget mencakup cadangan, koreksi dan batas soal.

**Alpha 1.** `ui/components/QuizControls.kt` dan `ui/BrowticApp.kt` menempatkan aksi pada bilah tersendiri agar tombol perintah tetap tersedia. Ketuk ringkasan untuk pengaturan. Awal penggunaan cloud dari bilah memerlukan konfirmasi. Jika deteksi terlambat, buka menu Kerjakan soal. U1 adalah tes DOM desktop. IME Android belum diuji.

**Ada** · `ui/components/BrowserTopBar.kt` → `onAiClick`, `ui/BrowticApp.kt` → `AndroidView` dan `AppOverlay`, `ui/components/AgentHudOverlay.kt`, `ui/screens/AddressOverlay.kt`, `data/BrowserPrefs.kt`. Periksa juga `browser/BrowserController.kt` → `onPageFinished` dan `agent_dom.js` → `cleanAds`.

**U1 · mengetik.** Observasi tidak boleh menghapus elemen halaman, mengubah scroll atau mengambil fokus. Pisahkan `cleanAds` dari observasi dan ekstraksi. Pembersih eksplisit melindungi elemen aktif, leluhurnya, dialog dan panel berisi formulir. Pertahankan WebView yang sama selama perubahan HUD, ukuran dan animasi keyboard. Tunda tindakan agen yang bersaing dengan ketikan pengguna. Tes DOM U1 mereproduksi hilangnya input. Konfirmasi penyebab IME di perangkat dengan pencatatan fokus dan siklus hidup tanpa isi teks.

**U2 · satu ketukan.** Aksi utama di ujung bilah alamat memakai ikon kilau khas Browtic dengan label aksesibilitas dinamis. Area panah terpisah membuka panel bawah. Jangan mengandalkan tekan lama. Saat lebar sempit, tampilkan ringkasan cakupan di bawah bilah. Pertahankan akses ke navigasi, chat, riset dan ringkasan.

| Keadaan | Ketuk ✨ | Ketuk panah |
|---|---|---|
| Soal ditemukan | Mulai `FillQuestions` dengan setelan yang terlihat | Ubah cakupan dan batas, atau pilih Navigasi |
| Halaman biasa atau tab kosong | Buka perintah Navigasi | Pilih Pindai soal, Ringkas, Riset atau Chat |
| Belum siap atau izin belum ada | Jelaskan yang kurang dan tawarkan penyiapan | Pilih model dan periksa izin |
| Tugas aktif | Buka progres yang sama, cegah tugas ganda | Jeda, lanjutkan, ambil alih atau hentikan |
| Selesai sebagian | Tampilkan item dan alasan | Coba ulang hanya yang belum terverifikasi |

Panel memuat pilihan tunggal **Halaman ini / Semua halaman**, **Semua soal kosong / Maksimal N**, input angka, tujuan pemrosesan dan tombol **Terapkan**. Tampilkan contoh “Halaman ini · maks. 5 · HP”. Cakupan berlaku untuk run baru di tab dan formulir itu saja. Setelah berganti formulir atau profil, kembali ke default. Hindari perluasan cakupan diam-diam.

**U3 · visual.** Gunakan Material 3, target sentuh minimal 48 dp, TalkBack, font besar, mode terang/gelap, dan opsi kurangi gerak. Gunakan teks dan ikon untuk status. HUD ringkas memperlihatkan pekerjaan, perangkat, progres dan tombol stop. Detail hanya atas permintaan. Jangan membacakan setiap token. Jangan mengganti halaman atau memaksa fokus ke Chat saat agen melapor. Preview tetap menampilkan kondisi halaman aktual.

**U5.** Pengisian otomatis pada kolom yang sudah fokus tidak boleh membuat agen menjeda tugasnya sendiri. Tandai asal input tanpa menyalin isinya. Hapus penanda saat ada input baru atau fokus lepas. Tes di `tests/contracts.spec.cjs` menyimulasikan pengguna mengambil alih setelah agen mengetik.

## R. Mesin tugas dan penyimpanan progres

**Alpha 4.** `core/src/task.rs` menyediakan state machine eksplisit (`READY`, `RUNNING`, `PAUSED`, `NEEDS_USER`, `RECOVERING`, `COMPLETED`, `PARTIAL`, `FAILED`, `CANCELLED`), kunci penulis tunggal per tab, dan pemeriksaan `(doc_revision, cancel_generation)` untuk menolak balasan model kedaluwarsa lewat `CoreBridge.kt` (`NativePolicy.dispatch` ByteArray JNI + desktop C-ABI `browtic_dispatch_json`). `startSummarize` kini ikut menjaga kunci penulis tunggal. `AgentCheckpointStore.kt` menyimpan progres atomik per profil (mati di samaran) dan memulihkan tugas dalam status `PAUSED` dengan `requires_reobserve=true`.

**Alpha 1.** `agent/QuizRun.kt` mengelola target satu sesi dalam memori. `AgentOrchestrator.startSolveQuiz` membatasi satu pekerjaan aktif per tab dan durasi 10 menit. Belum ada pemulihan setelah aplikasi dimatikan.

**Ada** · `agent/AgentModels.kt`, `agent/AgentOrchestrator.kt` → `submitPrompt`, `stopTab`, `startAutopilot`, `agent/AgentActionParser.kt` → `classifyPrompt`, `shouldExecuteImmediately`. Saat ini klasifikasi dapat memilih Chat sebelum pemeriksaan Turbo.

**Target** · inti Kotlin tanpa ketergantungan Android. UI mengirim perintah bertipe dan mengamati satu sumber status. `TaskRunner` mengatur antrean, kebijakan, pembatalan dan bukti. `BrowserPort` mengamati dan mengeksekusi di WebView. `ModelPort` menerima konteks terpilih. `RunStore` menyimpan checkpoint. Nama ini adalah antarmuka usulan. Desktop dapat mengimplementasikan kontrak yang sama melalui protokol berversi tanpa memindahkan WebView.

| Kontrak minimal | Invarian |
|---|---|
| `Run(id, profileId, tabId, origin, intent, goal, scope, policy, budget, generation)` | Tujuan dan batas tidak berubah tanpa persetujuan. Identitas run terpisah dari ID tab. |
| `Observation(documentId, revision, elements, pageKey, blockers)` | Referensi elemen valid hanya dalam dokumen dan revisi yang diamati. |
| `Action(runId, generation, revision, target, kind, args, expected)` | Batalkan saat sasaran hilang, sesi berubah atau hasil terlambat. Tidak ada perintah kode bebas. |
| `Result(status, observed, evidence, error, nextObservation)` | Bukti berasal dari halaman atau sistem. Balasan `done` dari model perlu diperiksa. |
| `Checkpoint(runId, pending, verified, failed, reserved, pageKey, next)` | Simpan atomik sebelum dan sesudah efek samping. Pulihkan tanpa menulis ulang buta. |

**R1 · routing.** `FillQuestions`, `Navigate`, `Chat`, `Summarize` dan `Research` dipilih eksplisit. Klasifikasi teks hanya membantu bila pengguna belum memilih. `AskFirst` meninjau rencana, `Auto` mulai saat jelas, `Turbo` melewati dialog awal untuk tindakan yang diizinkan. Instruksi ambigu meminta klarifikasi di HUD. Mode kecepatan tidak mengubah maksud, izin, atau tujuan model.

**R2 · siklus.** `Ready → Running ↔ Paused/NeedsUser → Completed | Partial | Failed | Cancelled`. Tampilkan alasan dan pekerjaan tersisa saat timeout, model tidak tersedia, login, konflik, batas langkah atau halaman. `Completed` membutuhkan bukti target. `Partial` berarti ada progres tetapi cakupan belum terpenuhi. `Failed` berarti tugas tidak dapat dilanjutkan dan belum ada hasil terverifikasi. Tab ditutup membatalkan run. Pengguna mengetik atau mengambil alih menjeda penulisan.

**R3 · konsistensi.** Maksimal satu penulis per tab. Gunakan structured concurrency, antrean serial untuk mutasi dan batas waktu pada tiap callback WebView/model. Stop menaikkan `generation` dan membatalkan anak tugas. Periksa token pembatalan lagi sebelum mutasi, abaikan respons lama. Setelah proses mati atau hasil aksi tidak pasti, cocokkan halaman dan baca ulang sebelum melanjutkan atas pilihan pengguna. Jika ambigu, minta tinjauan. Simpan minimal ID, status dan bukti tersanitasi per profil dalam penyimpanan privat. Hapus ketika riwayat tugas dihapus. Jangan simpan gambar mentah sebagai checkpoint.

## Q. Pengisian latihan satu ketukan

**Alpha 4.** Validasi jawaban kini satu sumber kebenaran di Rust (`core/src/validate.rs`, termasuk penyelamatan objek JSON terpotong). `QuizOptions`, `QuizControls.kt`, dan `TaskScreen` mendukung pilihan **Isi otomatis / Hanya saran** per tugas. `QuizRun.completionReport()` menghasilkan status jujur (`COMPLETED` / `PARTIAL` / `FAILED`) dan membedakan verifikasi isi DOM dari kebenaran jawaban. `agent_dom.js` mendukung tabel HTML (`T1`), ARIA `combobox`/`listbox` (`Q6`), same-origin `iframe` (`Q7`), serta diuji pada fixture 10 soal pra-isi (`Q8`) dan 100 soal multi-halaman di JVM (`QuizRunTest`).

**Alpha 3.** `QuizPlanner` membuka satu sesi Rust per `QuizRun` dan menutupnya saat selesai, gagal atau dibatalkan. Hanya ID numerik dan penanda yang melewati JNI. ID soal berlaku per halaman. Soal terisi dilewati. Setiap target memakai satu slot dari batas lintas halaman, termasuk jika pengisian gagal. Model lokal, kode dan gambar diproses satu per satu. Batch teks cloud maksimal lima. Coba ulang sekali untuk teks tanpa jawaban valid, kecuali model menolak. Dalam mode isi, hanya ID yang berhasil ditulis dan terbaca kembali yang dihitung satu kali. Verifikasi ini memastikan isi kolom, bukan kebenaran jawaban.

**Alpha 1.** `QuizRunTest.kt` meliputi seluruh contoh Q3. Maksimal lima soal teks per batch cloud. Lokal, media dan kode satu per satu. ID teks yang hilang dicoba ulang sekali. Penolakan eksplisit ditandai untuk ditinjau. Verifikasi akhir halaman memakai `verify_questions`. Hanya mengikuti Berikutnya yang dikenali dari posisi saat ini. Batas awal 10 halaman. Tidak ada klaim bahwa akhir formulir atau penyimpanan server terbukti.

**Ada** · `agent/AgentOrchestrator.kt` → `startSolveQuiz`, `agent/AgentActionParser.kt` → `parseQuizAnswers` dan `computePageFingerprint`, `src/main/assets/agent_dom.js` → `scanQuestions`, `fillQuestions`, `clickNextButton`. Sebelumnya kegagalan batch bisa menghasilkan daftar kosong lalu menaikkan progres. Halaman yang sudah penuh juga dapat mengakhiri seluruh run terlalu awal.

**Q1 · aturan batas.** Untuk latihan dan formulir yang mengizinkan otomasi. Default `CURRENT_PAGE + ALL_EMPTY`. Pengguna dapat memilih `ALL_PAGES` dan/atau `MAX(N)`. N adalah bilangan bulat positif. Tolak nol, pecahan, kosong saat MAX dan angka di luar rentang tipe sebelum mulai. Tidak ada batas N implisit saat memilih semua. Batas pengaman halaman dan durasi tetap berlaku.

1. Kenali formulir aktif dan urutan baca. Jika ada beberapa formulir, minta pilih. Kecualikan kontrol pencarian, data identitas, input terkunci dan jawaban yang sudah diisi pengguna. Lindungi pula checkbox yang sudah terisi sebagian.
2. Pilih N soal kosong **pertama** menurut urutan halaman dan urutan baca. Reservasi ID sebelum inferensi. Satu soal multi-pilihan menghabiskan satu slot. Reservasi global tidak direset saat halaman berubah, retry, pindah model atau lanjut setelah jeda.
3. Soal gagal, tidak lengkap atau berubah tetap punya slot. Jangan menggantinya dengan soal ke-N+1. Jangan kirim soal di luar cakupan ke model. Begitu batas terpenuhi, selesaikan slot yang tersisa tanpa mengeklik Berikutnya.
4. Cocokkan setiap jawaban dengan ID dan versi soal. Abaikan ID asing, ganda, pilihan di luar daftar, tipe salah atau payload tidak lengkap. Sebelum menulis periksa lagi tujuan dan nilai terkini. Lewati perubahan manual, termasuk yang terjadi saat model bekerja.
5. Tulis satu per satu. Baca ulang nilai setelah perubahan UI stabil, termasuk setelah render ulang. Bandingkan nilai teks, pilihan tunggal, himpunan checkbox atau ARIA sesuai jenis. Klik terkirim atau input nonkosong belum cukup. Hanya kecocokan aktual menjadi `VERIFIED`. Label **Terisi** merujuk ke kondisi di halaman. Klaim tersimpan di server memerlukan bukti terpisah.
6. Ulangi hanya ID yang belum berhasil, maksimal dua percobaan tambahan untuk kegagalan sementara. Jika satu kelompok gagal, kecilkan kelompok atau pisah per item. Bedakan `NEEDS_REVIEW`, `FAILED` dan `SKIPPED_USER_EDIT`. Jawaban model tidak boleh memicu pengiriman formulir.

**Q2 · halaman.** `CURRENT_PAGE` berhenti sebelum navigasi walau N belum tercapai. `ALL_PAGES` dimulai dari awal formulir yang dapat dijangkau dengan aman. Jika mulai di tengah dan awal tidak dapat dipastikan, tawarkan kembali ke awal atau **Dari sini** dengan cakupan eksplisit. Jangan melaporkan seluruh formulir selesai jika ada cabang yang belum dapat dijangkau.

Gunakan sesi tab yang sama dan tombol lanjut yang aman. Periksa progres dan jawaban halaman saat ini sebelum berpindah. Jangan klik tombol dengan dampak kirim/selesai atau label ambigu. Jika perpindahan berisiko menghapus isian, berhenti untuk tinjauan. Halaman penuh tetap boleh dilalui. Bedakan pemuatan lambat, halaman tanpa soal dan akhir terverifikasi. Tunggu perubahan kunci halaman atau konten meski URL tetap. Identifikasi siklus melalui kombinasi langkah formulir, ID stabil dan isi, bukan URL atau potongan awal teks saja. Jika terjadi siklus atau mencapai 10 halaman, jeda dengan pilihan lanjut. Penghitung batas N tetap sama.

**Q3 · contoh penerimaan.** Anggap halaman pertama memiliki 5 soal dengan nomor 1 dan 3 terisi manual, halaman kedua memiliki 4 soal kosong (6–9).

| Pilihan | Soal yang boleh diproses | Bukti |
|---|---|---|
| Halaman ini, semua atau maksimal 5 | 2, 4, 5 | Tiga target, tidak berpindah |
| Semua halaman, maksimal 2 | 2, 4 | Tidak menyentuh 5 atau membuka halaman kedua |
| Semua halaman, maksimal 5 | 2, 4, 5, 6, 7 | Jika 4 gagal, lapor 4/5 dan ID 4, jangan pilih 8 |
| Semua halaman, semua | 2, 4, 5, 6, 7, 8, 9 | Tujuh target bila akhir terbukti |
| Halaman ini, tak ada soal kosong | Tidak ada | Nol panggilan model dan penulisan |

Saat total belum pasti, tampilkan “4 terisi · 1 perlu tinjauan · halaman 2” tanpa persentase fiktif. Saat batas N lebih besar dari jumlah tersedia dan akhir telah terbukti, laporkan jumlah tersedia beserta batas. Retry dari laporan mempertahankan daftar awal. Pengiriman akhir selalu manual, termasuk saat preferensi lama `autoSubmit=true`.


## M. Teks, gambar dan data model

**Alpha 1.** `question_media` mengambil JPEG per elemen img/canvas dalam blok soal, maksimal delapan, total 3 juta karakter Base64. Label `question` atau `option-N`. Gambar lintas asal yang terblokir, belum termuat atau model lokal teks saja memerlukan tinjauan. M3 menguji label dan isolasi antarblok, belum akurasi visual.

**Ada** · `src/main/assets/agent_dom.js` → `extractQuestionPrompt`, `getOptionLabel`, `scanQuestions`. `browser/BrowserTab.kt` → `captureVisionSnapshotBase64`. `agent/AgentOrchestrator.kt` → `visionImg` dan `batchIdx`. `data/ModelStore.kt` → `ChatMessage`, `callSingleModel`. v0.8 hanya menyertakan satu tangkapan layar di batch pertama. Mendeteksi tanda `[Gambar]` tidak membuktikan piksel sampai ke model.

**M1 · pemetaan.** Baca struktur semantik HTML, label, peran ARIA dan hubungan spasial. Dukung radio, checkbox, dropdown, teks, esai, komponen terkontrol dan Shadow DOM terbuka. Temukan gambar pertanyaan **dan setiap pilihan** sebelum membuang elemen opsi dari teks. Gunakan identitas situs yang stabil bila ada. Jika tidak, cocokkan identitas formulir, bagian, teks lengkap, opsi dan konteks sekitar. Dua soal serupa harus tetap terpisah. Jika pemetaan ambigu, tinjau dahulu.

- Bentuk internal `Question(id, pageKey, revision, type, prompt, options[], media[], existingState)`. `Option(id, label, media[])` mempertahankan urutan. `Media(id, ownerId, mime, dimensions, status, localRef)` menyimpan relasi ke soal/opsi. Jangan kirim locator, URL privat atau state isian pengguna.
- Tunggu media termuat sesuai tenggat. Pakai gambar sumber yang diizinkan atau potongan visual lokal per elemen. Gunakan OCR sebagai bantuan untuk teks, pertahankan diagram asli bila diperlukan. Cegah kebocoran bidang lain. Jika elemen belum dapat dilihat, beri pilihan tampilkan dan tinjau atau lewati. Jangan menebak isi canvas, iframe lintas asal atau media gagal.
- Susun permintaan multimodal dengan ID eksplisit pada setiap bagian. Validasi jumlah, kepemilikan, tipe, ukuran dan kemampuan model untuk setiap batch, termasuk setelah pindah model. Jika bukti penting hilang, hentikan item itu dengan alasan `MISSING_MEDIA`. Tugas lain dapat berlanjut.
- Tes integrasi wajib menangkap permintaan di penyedia simulasi. Letakkan gambar berbeda pada opsi A dan B, soal ke-9 di luar layar dan batch terakhir, serta gambar lambat dan rusak. Cocokkan piksel/identitas lampiran ke soal. M1 saat ini hanya memeriksa sinyal deteksi gambar opsi.

**M2 · integritas.** Pertahankan negasi, satuan, tabel, rumus, indentasi kode, semua opsi dan instruksi akhir. Hapus batas buta v0.8 pada 900/2.200 karakter pertanyaan, 220 karakter opsi, serta 320 karakter dan enam opsi untuk lokal. Hindari pemotongan instruksi navigasi pada 160 karakter. Jika tidak muat, gunakan kebijakan L. Data panjang disimpan per bagian dan diminta berdasarkan ID agar satu panggilan jembatan tidak membawa seluruh dokumen.

**M3 · jawaban.** Contoh kontrak internal untuk satu soal. Model hanya menerima data yang diperlukan dan mengembalikan usulan. Model tidak menentukan tab, selector atau perintah browser.

```json
{
  "questionId": "p2-q6",
  "revision": 3,
  "status": "answered",
  "optionIds": ["p2-q6-b"],
  "text": null
}
```

Untuk isian teks, `optionIds` kosong dan `text` wajib. Untuk `needs_review`, kosongkan keduanya dan sertakan alasan singkat. Validasi skema dan keanggotaan pilihan, lalu jalankan pembacaan ulang Q1. Uji kebenaran jawaban dengan kunci latihan independen. Validasi bentuk JSON tidak mengukur akurasi.

## N. Navigasi cepat

**Alpha 4.** `core/src/route_cache.rs` menambahkan resolusi deterministik (mis. rilis GitHub `browser-use/browser-use` `1.0.12`), verifikasi tujuan (`verify_destination`), cache rute aman ber-TTL per `(profile, origin, goal)`, dan karantina host ber-TTL yang memisahkan `dns`/`http_5xx`/`timeout`/`redirect_loop` dari `http_403`/`tls`/`offline`/`empty`. `awaitDomInteractive` memakai sinyal `onPageFinished` berbasis `CompletableDeferred` dengan batas waktu.

**N5 · Alpha 3.** Jika href tujuan berubah sejak observasi, batalkan klik dan amati halaman lagi. Saat tugas aktif, abaikan pembaruan URL dari callback awal, riwayat dan akhir untuk host terlarang. Redirect lama yang diblokir tidak boleh menandai halaman koreksi yang diizinkan sebagai gagal. Uji Playwright mencakup perubahan href. Redirect WebView memerlukan uji perangkat.

**N4 · Alpha 2.** `BrowserController` mengumpulkan kegagalan frame utama. `NavigationRun` memberi ID lokal pada host dan aksi untuk `core/src/lib.rs`. Tidak ada URL, cookie, kredensial atau isi tugas di JNI. Rust menyimpan status selama satu tugas dan membersihkannya saat berakhir. Dua aksi identik diizinkan. Upaya ketiga menjeda tugas walau diselingi aksi lain. Dua usulan kembali ke alamat terlarang juga memicu jeda.

- Koreksi di HUD atau panel ✨ menerima nama domain tanpa skema, termasuk `.host`. Contoh `buka otakudesu.host bukan otakudesu.cloud`. Pengujian hanya memakai nama sebagai string. Domain tersebut tidak diverifikasi. Koreksi membatalkan inferensi sebelumnya, menaikkan revisi dan memblokir host yang diganti. Pemeriksaan dilakukan sebelum eksekusi dan saat perpindahan WebView.
- Jika koneksi ke situs gagal, karantina host. Utamakan domain cadangan yang dimasukkan pengguna atau pasangan alamat yang berhasil dimuat pada profil aktif selama sesi. Pencarian alternatif terbatas memakai nama situs publik dan menyarankan nama yang sama dengan akhiran domain lain. Minta konfirmasi untuk kandidat dari pencarian. Kesamaan nama tidak membuktikan kepemilikan. Tanpa bukti atau kandidat, jeda.
- Kegagalan subresource tidak memicu penggantian situs. Path 404 dalam navigasi bertahap dapat kembali ke akar sekali. Untuk alamat langsung yang tidak ditemukan, minta koreksi. Masalah login, pembatasan akses, TLS dan koneksi perangkat yang hilang memerlukan tindakan manual. Tujuan navigasi kompleks masih bergantung pada penilaian model.
- Bukti awal di `NavigationRunTest.kt`, `core/src/lib.rs` dan tes Playwright N2. Belum ada pengukuran WebView Android untuk pembatalan inferensi dan redirect bersamaan.


**Alpha 1.** `AgentActionParser.directAddress` untuk alamat sederhana dan `routePrompt` untuk Turbo. Aksi DOM memeriksa hasil dan menunggu indikasi perubahan saat diperlukan. Dua keluaran tidak valid menjeda agen. Verifikasi tujuan semantik, cache, ukuran latensi dan tab tugas masih perlu dikerjakan.

**Ada** · `agent/AgentOrchestrator.kt` → `startAutopilot`, `resolveTargetUrlSilently`, `awaitDomInteractive`, `askNextAutopilotAction`. `agent/AgentActionParser.kt` → `tryFastPathAutopilotAction`. `agent_dom.js` → `observeDom`, `performAct`. `browser/BrowserController.kt` mengelola lifecycle. Di v0.8, `watchAgent` hanya mengendalikan pemilihan tab pada sebagian alur. Menghilangkan animasi saja belum menghilangkan latensi.

**N1 · eksekusi.** Tetapkan tujuan terukur sebelum mulai. Gunakan URL/markah yang pasti tanpa LLM, lalu cache rute terverifikasi, pencarian publik terbatas, dan akhirnya browser interaktif. Alamat eksplisit tidak dikirim ke mesin pencari. Jangan mengubah instruksi privat menjadi kueri web. Untuk tugas publik yang independen, mulai dengan maksimal dua pembacaan paralel dan batalkan sisanya saat tujuan terbukti.

1. Amati elemen relevan sebagai `ref, role, name, state`. Jangan kirim seluruh halaman setiap langkah. Jika cukup, gunakan struktur tersebut. Ambil visual hanya saat kekurangan bukti dan diizinkan.
2. Izinkan model mengusulkan maksimal tiga aksi aman berurutan. Periksa ulang syarat dan hasil setiap aksi. Hentikan sisa rencana jika navigasi mengubah revisi atau target hilang. Amati ulang dan cocokkan semantik. Jangan pakai ID lama pada dokumen baru.
3. Ganti jeda tetap 350–750 ms dengan sinyal tujuan, misalnya perubahan rute, elemen siap, isi berubah, atau unduhan selesai. [Callback WebView](https://developer.android.com/reference/android/webkit/WebViewClient#onPageFinished(android.webkit.WebView,java.lang.String)) menjadi petunjuk awal. Beri tenggat, cegah callback menggantung. Jika dua percobaan tidak memberi kemajuan, pilih rute alternatif atau jeda. Batas awal 15 langkah, lanjut dengan persetujuan. Gagal parsing tidak pernah mengalihkan ke Chat.
4. Simpan hanya pola navigasi aman per profil, asal, tujuan dan versi struktur. Jangan simpan jawaban, nilai formulir, token, transaksi atau URL privat. Uji prasyarat rute pada tiap pemakaian dan buang cache yang tidak cocok.

**N2 · tampilan.** Default untuk pencarian tujuan adalah tab tugas latar dengan progres yang bisa dibuka. Jangan ganggu fokus atau keyboard di tab lain. Bila pengguna masih menunggu di tab peminta, tampilkan sesi hasil yang sama setelah verifikasi. Jika pengguna sedang mengetik atau pindah tab, tawarkan **Buka hasil**. **Langsung** menampilkan langkah secara aktual. **Tetap di halaman** untuk formulir mempertahankan sesi dan posisi baca selama memungkinkan. Pilihan semua halaman dapat memerlukan perpindahan nyata. Jika WebView latar tidak dapat bekerja, tawarkan tampilkan atau jeda. Hindari janji berjalan terus saat Android menangguhkan aplikasi.

**N3 · bukti.** Untuk rilis GitHub `browser-use/browser-use` versi `1.0.12`, cocokkan host, repositori dan tag yang terlihat. Tolak halaman error, login atau tag berbeda. Untuk unduhan, bedakan tautan ditemukan, izin, proses dan file selesai. Untuk navigasi berulang ukur rute pertama dan rute tersimpan terpisah.

## L. Model lokal dan cloud opsional

**Alpha 4.** `ModelCapabilities.kt` mengelola kapabilitas model, klasifikasi error HTTP (`400`/`401`/`403` fail-fast tanpa retry identik vs `413`/`429`/`5xx`), dan pemilihan model visual sesuai kebutuhan media. `ModelStore.kt` mendukung `testConnection`, `discoverModels`, dan `certPinSha256` opsional. `LocalLlmEngine.kt` menerapkan anggaran konteks Rust (`CoreBridge.budgetContext`) serta pemeriksaan RAM dan status termal Android sebelum memuat GPU.

**Alpha 1.** Untuk soal, pilih satu model sesuai konfigurasi. Bila model utama lokal, cadangan cloud disaring. Batas 3.000 karakter untuk masukan soal lokal adalah pengaman sementara. Tidak ada pemotongan akhir soal saat gagal. Perhitungan token per model dan uji LiteRT nyata masih diperlukan.

**Ada** · `data/LocalLlmEngine.kt` → `generate`, `ensureEngineLoaded`, `data/ModelStore.kt` → `candidatesForRole`, `chatCompletion`, `callSingleModel`, `agent/AgentWorkflows.kt`. v0.8 memilih strategi berdasarkan model pertama dan dapat menggunakan model lain saat daftar kosong. Hilangkan pemilihan provider di luar kebijakan pengguna.

**L1 · memilih model.** Simpan kemampuan aktual per model dan runtime, termasuk input gambar, keluaran terstruktur, kapasitas konteks, anggaran output, pengaturan penalaran, kuota dan ketersediaan. Tanpa model yang sesuai, navigasi deterministik dan pemindaian lokal tetap tersedia. Tampilkan alasan sebelum berhenti.

| Pilihan | Sumber yang diizinkan |
|---|---|
| Hanya HP | Runtime di HP |
| Lokal saja (default) | HP dan host pribadi yang telah diberi izin |
| Utamakan laptop | Host terpasang, HP jika diizinkan, selainnya jeda |
| Cloud pilihan | Hanya provider yang disetujui dan sesuai batas biaya |

Pisahkan trafik situs, pencarian dan inferensi. Jangan beralih dari lokal ke cloud, gratis ke berbayar, atau melintasi akun diam-diam. Pilih sumber ulang sesuai aturan saat host gagal. Dukung login provider hanya melalui jalur resmi yang terbukti mendukung akun, platform dan media tersebut. Kuota web dan API tidak diasumsikan sama. Jangan mengambil sesi chat konsumen sebagai kredensial. [Akses paket ChatGPT untuk aplikasi terbuka](https://developers.openai.com/siwc/token-sharing-open-source) masih memerlukan uji kelayakan.

**L2 · konteks.** Hitung `input + format percakapan + media + cadangan keluaran + margin ≤ konteks runtime` dengan tokenizer yang sesuai atau estimasi konservatif terkalibrasi. Susun ulang setiap kali model berganti. Lindungi tujuan asli dan batas. Buang observasi kedaluwarsa, pilih potongan relevan dan kurangi jumlah soal per permintaan sampai satu. Jika satu soal tetap melebihi kapasitas, minta model yang memadai sesuai izin atau tandai `CONTEXT_LIMIT`. Jangan menebak atau memotong opsi terakhir.

**L3 · evaluasi.** Uji Flash-Lite yang pernah lancar di v0.8 sebagai pembanding jika masih tersedia, dengan aturan [thinking Gemini](https://aistudio.google.com/docs/thinking) sesuai model. Bandingkan penalaran ringan dan tinggi pada input identik. Sediakan penyedia simulasi untuk pengujian tanpa kunci. Tangani 429 dengan waktu tunggu provider, 401 dengan penyiapan ulang, 404 dengan pemeriksaan ID, timeout dan stream terpotong dengan retry terbatas. Jika kuota habis simpan progres dan tampilkan waktu coba ulang bila diketahui. Jangan menanam kunci di APK atau repo.

## H. Shared AI dan Windows

**Alpha 4.** `shared/devices.cjs` dan `shared/cli.cjs` (`npm.cmd run shared:setup`) menyediakan pairing sekali pakai 5 menit (`browtic-pair://`), pembuatan/penyimpanan sertifikat TLS lokal di luar repo, daftar perangkat, dan pencabutan akses seketika (`401`). `shared/host.cjs` mendukung `/browtic/v1/pair`, `/browtic/v1/health`, dan `/browtic/v1/capabilities` v2. `SharedAiClient.kt` menerapkan TLS SHA-256 certificate pinning ketat tanpa mematikan verifikasi TLS. Uji integrasi loopback `tests/shared.test.cjs` lulus (2/2); uji dua perangkat fisik Wi-Fi ProBook ↔ Pixel 7 masih menunggu perangkat.

**Target** · Pixel 7 menyimpan browser, sesi login, izin dan verifikasi. HP ProBook 445 G8 menyediakan inferensi melalui Wi-Fi lokal. Laptop bersifat opsional. Alpha 2 menyertakan prototipe HTTPS `shared/host.cjs`. Baca [cara pakai](shared/README.md). Endpoint `/browtic/v1/chat/completions` ditandai Laptop. Jika terpilih pertama, penyedia cadangan disaring. Server menggunakan Node dan Zod agar TLS dan streaming dapat diuji dengan dependensi yang sudah tersedia. Model lokal perlu disediakan terpisah. Belum ada pairing QR, daftar perangkat, aplikasi Windows penuh atau hasil pengukuran antarperangkat.

1. Prototipe layanan Windows kecil terlebih dahulu. Evaluasi [llama.cpp](https://github.com/ggml-org/llama.cpp) di loopback. Pasangkan aplikasi melalui QR sekali pakai dengan verifikasi identitas kedua sisi, koneksi terenkripsi dan daftar perangkat yang dapat dicabut. Gunakan implementasi TLS terpelihara. Jangan menonaktifkan pemeriksaan sertifikat atau `usesCleartextTraffic=false`. [Panduan Android](https://developer.android.com/privacy-and-security/risks/cleartext-communications).
2. Negosiasi versi protokol dan kemampuan. Kirim hanya paket tersanitasi yang dipilih dan ID permintaan sementara. Host menerima `capabilities`, `infer` dan `cancel`. Tidak ada akses umum ke tab, cookie atau kendali perangkat. Verifikasi jawaban di HP berdasarkan run dan revisi. Saat Wi-Fi putus, hentikan permintaan lama, simpan progres dan lanjut sesuai L1 tanpa menulis dua kali.
3. Bandingkan model dan kuantisasi sebanding untuk waktu muat, token pertama, total hingga verifikasi, memori, temperatur, daya HP dan lalu lintas Wi-Fi. Ukur saat dingin, sudah termuat dan setelah pemakaian berulang. Aktifkan preferensi otomatis hanya untuk beban yang terbukti menguntungkan.
4. Setelah Android stabil, nilai desktop lengkap untuk tugas publik terpisah. Mengirim URL hasil tidak memulihkan sesi privat. Jangan memindahkan cookie atau menjanjikan kelanjutan saat HP mati untuk tugas yang masih dijalankan HP. Jangan mengunci pilihan Rust/Kotlin Multiplatform sebelum prototipe perbandingan.

## V. Validasi dan rilis

**Alpha 5 (hotfix).** Lihat bukti tes, hasil uji emulator `Pixel_7` Android 37.2, dan SHA-256 `Browtic-0.9.0-alpha.5.apk` di awal [plan.md](plan.md).

**Alpha 4.** Build reproducible lewat `tools/build.ps1` (auto-detect `FLUTTER_ROOT`/`ANDROID_NDK_HOME` di `gradle/agent.gradle`), `.github/workflows/ci.yml`, dan benchmark DOM sintetis `tools/benchmark.cjs`. Lihat bukti tes, ukuran APK, SHA-256, serta daftar keterbatasan perangkat fisik di awal [plan.md](plan.md) dan [docs/performance.md](docs/performance.md).

**Alpha 3.** Lihat bukti build dan batas pengujian di awal [plan.md](plan.md).

**Alpha 1.** 28 tes JVM, dua skrip DOM dan 11 kontrak Playwright. S2, M3, Q4 dan Q5 melengkapi tujuh kasus lama. Tabel di bawah mencatat hasil historis v0.8. Semua kontrak dijalankan tanpa pengecualian pada alpha.

**Bukti per 31 Desember 2026.** Lihat [plan.md](plan.md) untuk perintah. `tests/contracts.spec.cjs` memanggil skrip produk di Edge headless pada halaman sintetis 393 × 820. Playwright dan Zod hanya dependensi pengembangan. Ini tidak menguji respons model, akun Google asli atau keyboard Android.

| ID | Hasil v0.8 di `test:target` | Kriteria penerimaan |
|---|---|---|
| S1 | Gagal, nilai sandi sintetis ada di observasi | Tidak ada nilai privat dalam observasi mentah |
| U1 | Gagal, panel pencarian hilang | Kolom tetap terfokus dan teks utuh |
| Q1 | Gagal, laporan 2, halaman 0 | Jumlah terisi 0 ketika kedua input ditolak |
| M1 | Gagal, dua gambar opsi tak terdeteksi | Media terdeteksi dan pemetaan diuji lanjut di lapisan provider |
| M2 | Gagal, teks berhenti di karakter 900 | Instruksi terakhir dipertahankan |
| Q2 | Lulus pada jembatan DOM | Soal terisi terdeteksi dan tombol lanjut mengubah isi di URL tetap. Uji mesin lintas halaman masih diperlukan |
| N1 | Lulus pada jembatan DOM | Aksi pada elemen yang dihapus mengembalikan kegagalan. Uji pemulihan runner masih diperlukan |

**Sebelum rilis stabil, buktikan per lapisan.**

- JVM · uji reducer dan antrean memakai jam, penyedia dan browser simulasi. Cakup 10/50/100 soal, N di tengah halaman, N tepat di batas, balasan acak, retry, duplikat, ganti tab saat inferensi, stop dan proses mati. Nol penulisan di luar batas, penimpaan manual, pengiriman otomatis, atau status sukses palsu.
- Halaman · jalankan semua tes lama dan `test:target` tanpa penanda kegagalan untuk rilis. Tambah variasi HTML asli, ARIA, React/Vue, opsi gambar, konten dinamis, dialog, iframe terbatas dan instruksi halaman yang berusaha mengubah tujuan. Uji minimal 30 variasi. Gunakan halaman sendiri atau yang mengizinkan pengujian.
- Android · gunakan [Espresso-Web](https://developer.android.com/training/testing/espresso/web) untuk DOM dan pengujian UI Android untuk keyboard, fokus dan tab. Di Pixel 7, catat versi Android, WebView dan IME. Ulangi 100 interaksi input termasuk textarea, contenteditable dan overlay dengan pemblokir hidup/mati. Target nol kehilangan fokus akibat aplikasi dan nol pengalihan Chat dalam 100 perintah Agent Turbo. Uji rotasi, TalkBack, memori rendah dan tab samaran.
- Kinerja · rekam v0.8 dan kandidat pada perangkat, jaringan, situs uji dan model yang sama. Sedikitnya 100 tugas navigasi berlabel, pisahkan cache dingin/hangat dan laporkan jumlah gagal, median, p95, jumlah inferensi dan waktu muat halaman. Hitung dari ketuk hingga bukti, bukan hingga animasi berhenti. Target awal ≥95% tujuan benar dan median turun ≥50% pada pasangan yang sama-sama berhasil, tanpa kenaikan kegagalan. Ukur p95 dan laporkan penyebab regresi sebelum promosi.
- Kualitas · ukur cakupan deteksi terhadap total kunci, kesesuaian lampiran, jawaban benar terhadap seluruh target dan terhadap yang dijawab, persentase abstain, isian terbukti serta kuota terpakai. Pisahkan teks, kode, gambar dan soal sulit. Bandingkan dengan v0.8 menggunakan data berizin dan kunci tetap. Jangan memakai demo dengan jawaban tertanam sebagai bukti kemampuan model.
- Privasi · pemeriksaan jaringan lokal memakai penyedia simulasi, nol permintaan inferensi cloud di mode lokal, nol data sensitif di log, pembatalan dan pencabutan pasangan berfungsi. Pastikan kombinasi backup, kegagalan dan retry tidak melewati izin.

**Kompatibilitas.** Uji kembali URL/pencarian manual, tombol kembali, pemulihan tab, kelompok tab, bookmark, riwayat, samaran, unduhan, izin, pemblokir, profil, pengaturan model, chat, ringkasan, riset, peran browser default dan pembaruan. Migrasikan preferensi dengan skema berversi, pertahankan data asli hingga berhasil. Jangan memigrasikan izin kirim otomatis. Pastikan data dan sesi profil terpisah.

**Distribusi.** Lanjutkan repo dan tag lama. Gunakan branch usulan `rebuild/v0.9` dan build pratinjau ber-ID terpisah untuk uji berdampingan. Hindari menerbitkan APK pratinjau sebagai pembaruan stabil. Basis `build.gradle` memakai `signingConfigs.debug` untuk release, `id.browtic.mobile`, kode 9. Periksa [penandatanganan](https://developer.android.com/studio/publish/app-signing) dan [kompatibilitas pembaruan](https://developer.android.com/google/play/app-updates) sebelum rilis. Uji kenaikan kode versi dan sertifikat yang kompatibel pada instalasi lama. Jika kunci produksi berbeda, rencanakan migrasi data yang diuji dan jelaskan dampaknya sebelum distribusi. Jangan mengandalkan pembaruan langsung. Simpan kunci di luar Git. Rilis stabil `v0.9.0` hanya setelah bukti di atas lengkap dan lampiran APK, checksum serta catatan perubahan sesuai. Untuk pemulihan, nonaktifkan mesin baru dan gunakan build perbaikan berkode lebih tinggi bila perlu.
