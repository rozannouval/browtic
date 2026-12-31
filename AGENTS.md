# Browtic

Untuk melanjutkan pekerjaan, jalankan `node tools/brief.cjs` dari root repo. Tanpa Node, baca bagian awal [plan.md](plan.md) sampai judul kedua. Cocokkan status dengan `git status --short --branch`.

Pilih hanya bagian [spec.md](spec.md) yang terkait, misalnya `node tools/brief.cjs Q M` untuk soal dan media atau `node tools/brief.cjs N` untuk navigasi. `npm test` menjalankan tes lama dan seluruh kontrak tanpa pengecualian. Gunakan `npm run test:target` untuk kontrak Playwright saja.

Setelah mengubah perilaku, perbarui ringkasan di awal plan.md dengan bukti tes, risiko yang tersisa dan langkah berikutnya.
