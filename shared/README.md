# Shared AI di Windows · pratinjau

Pixel tetap membuka situs, memegang sesi dan memeriksa hasil. Laptop menerima pesan model dan lampiran yang dipilih oleh alur AI. Gunakan hanya dengan laptop, jaringan dan server model yang Anda percaya. Prototipe ini memakai Node 24, Zod yang sudah ada dalam repo, HTTPS dan kontrak chat yang sama dengan aplikasi. Belum ada instalator Windows, pairing QR atau pengukuran kecepatan di ProBook.

## Menjalankan host

1. Jalankan model lokal dengan API kompatibel OpenAI di `127.0.0.1:8080/v1/chat/completions`. Atur nama/alias model yang sama di server, host dan HP. Server hanya perlu mendengarkan pada loopback. Gunakan model visual bila perlu membaca gambar.
2. Siapkan nama DNS yang dapat diakses dari HP dan sertifikat TLS beserta kunci privat PEM untuk nama itu. Sertifikat harus dipercaya Android. Simpan kunci di luar repo. Jangan abaikan validasi TLS. Jika syarat ini belum tersedia, tetap gunakan model di HP.
3. Dari root repo setelah `npm ci`, sesuaikan contoh untuk alamat dan berkas sendiri.

```powershell
$env:BROWTIC_BIND = '192.168.1.20'
$env:BROWTIC_MODEL = 'nama-model-di-server'
$env:BROWTIC_CERT = 'D:\browtic-private\fullchain.pem'
$env:BROWTIC_KEY = 'D:\browtic-private\key.pem'
npm.cmd run shared
```

Tanpa `BROWTIC_BIND`, host mendengarkan hanya di `127.0.0.1`. `BROWTIC_LOCAL_PORT` dapat mengganti port 8080. Host membuat kunci acak untuk satu sesi dan menampilkannya satu kali. Jangan bagikan layar terminal. Bila mengisi `BROWTIC_TOKEN` sendiri gunakan rahasia acak minimal 32 karakter. Hentikan host dengan Ctrl+C dan ganti kunci untuk mencabut akses. Tidak ada port forwarding ke internet yang diperlukan.

4. Di Browtic buka pengaturan Agentic AI dan tambahkan model. Pilih HTTPS dengan URL lengkap seperti `https://laptop.contoh.id:9443/browtic/v1/chat/completions`, masukkan nama model dan kunci sesi sebagai API key. Pilih model ini untuk peran yang dibutuhkan. Untuk isolasi, pilih sebagai utama tanpa model cadangan.
5. Uji dengan formulir sintetis, lalu putuskan Wi-Fi dan periksa laporan. Jangan gunakan Demo Soal untuk membuktikan inferensi laptop karena demo memakai jawaban lokal tetap.

## Kontrak dan batasan

- `GET /browtic/v1/capabilities` dan `POST /browtic/v1/chat/completions` membutuhkan Bearer token. Identitas laptop diverifikasi lewat TLS biasa.
- Maksimal satu permintaan inferensi bersamaan, 4 MiB, satu model tetap, batas 60 detik. Pemutusan aliran klien membatalkan koneksi ke server model. Penghentian komputasi GPU bergantung pada server tersebut.
- Host hanya meneruskan skema pesan yang diizinkan. Tidak meneruskan header HP, URL lampiran eksternal atau target arbitrer. Pengguna harus memeriksa sendiri isi yang akan dikirim dan kebijakan log server model.
- Tes `node --test tests/shared.test.cjs` memakai sertifikat sementara dari JDK, port loopback acak dan server tiruan. Belum menguji dua perangkat.
