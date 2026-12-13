# Vannamei Farm Manager

Aplikasi Android untuk mengelola banyak kolam dan siklus budidaya udang vaname.

## Arah produk

- Mempertahankan alur aplikasi sebelumnya, dengan antarmuka yang lebih modern, rapi, dan mudah digunakan.
- Android native menggunakan Kotlin dan Jetpack Compose.
- Offline-first: data utama tersimpan lokal; arsitektur disiapkan untuk sinkronisasi online.
- Pengelolaan banyak kolam dan beberapa siklus budidaya per kolam.

## Modul aplikasi

1. Dashboard: ringkasan kolam aktif, siklus berjalan, DOC, pakan hari ini, dan indikator produksi.
2. Data kolam: tambah, ubah, arsipkan, dan lihat detail kolam.
3. Siklus budidaya: tanggal tebar, jumlah benur, PL, target panen, status, dan riwayat siklus.
4. Pencatatan harian: pakan, sampling MBW, kualitas air, kematian, dan catatan lapangan.
5. Biaya operasional: benur, pakan, listrik, solar, probiotik, obat, tenaga kerja, dan biaya lain.
6. Panen dan produksi: berat panen, SR, ABW/MBW, FCR, produktivitas, dan hasil penjualan.
7. Laporan: biaya per siklus, biaya per kg, pendapatan, laba/rugi, dan rekap antar kolam.

## Prinsip data

- Setiap catatan operasional terhubung ke satu siklus budidaya.
- Siklus yang sudah ditutup tetap dapat dilihat sebagai riwayat dan tidak tercampur dengan siklus baru.
- Perhitungan seperti SR, FCR, biaya/kg, dan laba menggunakan data aktual yang dicatat; asumsi harus ditandai sebagai estimasi.
- Sediakan ekspor/cadangan data sebelum fitur sinkronisasi cloud diaktifkan.

## Tahapan pengembangan

- [ ] Fondasi proyek Android dan navigasi utama.
- [ ] Database lokal dan pengelolaan kolam.
- [ ] Siklus budidaya.
- [ ] Pencatatan pakan, sampling, kualitas air, dan mortalitas.
- [ ] Biaya operasional dan laporan produksi/keuangan.
- [ ] Sinkronisasi online dan pencadangan.
- [ ] Pengujian dan build APK.

## Status

Repositori baru dimulai ulang karena source code versi sebelumnya tidak tersedia.