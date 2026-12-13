# Vannamei Farm Manager

Aplikasi Android untuk pencatatan operasional budidaya udang vaname, multi-kolam dan multi-siklus.

## Fitur yang sudah tersedia di fondasi aplikasi

- Dashboard ringkasan jumlah kolam, siklus aktif, total pakan, dan total biaya.
- Data kolam: tambah dan hapus kolam, luas, serta lokasi/keterangan.
- Siklus: buat siklus per kolam, tanggal tebar, jumlah benur, target MBW, dan tutup siklus.
- Catatan siklus: pakan (kg), biaya (rupiah), sampling MBW (gram), mortalitas (ekor), dan panen (kg).
- Laporan per siklus: total pakan, biaya, panen, mortalitas, sampling terakhir, SR indikatif, FCR indikatif, dan biaya per kg.
- Penyimpanan lokal SQLite: data tetap tersimpan di perangkat dan aplikasi dapat digunakan tanpa internet.

## Teknologi

- Native Android, Kotlin, Jetpack Compose, Material 3.
- SQLite lokal melalui Android SQLiteOpenHelper.
- Minimum Android 8.0 (API 26).
- Build APK debug melalui GitHub Actions.

## Cara mendapatkan APK

1. Buka tab **Actions** pada repository.
2. Pilih workflow **Android APK**.
3. Tunggu proses build selesai.
4. Buka hasil run yang sukses, lalu unduh artifact `vannamei-farm-manager-debug`.
5. Ekstrak ZIP dan pasang `app-debug.apk` pada perangkat Android.

## Catatan operasional dan batasan versi awal

- Catatan dikaitkan ke siklus aktif; pilih siklus di halaman Catatan untuk menyaring riwayat.
- Penghapusan kolam akan menghapus seluruh siklus dan catatan di bawah kolam tersebut. Tindakan ini tidak dapat dibatalkan.
- SR indikatif dihitung dari benur awal dikurangi mortalitas yang dicatat. Jika pencatatan mortalitas tidak lengkap, hasilnya bukan SR aktual.
- FCR indikatif dihitung dari total pakan dibagi total panen yang dicatat.
- Sinkronisasi cloud, ekspor/impor cadangan, edit data, dan autentikasi belum termasuk dalam build awal ini. Lakukan pencadangan perangkat secara berkala sebelum pembaruan besar.

## Tahapan lanjutan

- [x] Fondasi Android dan dashboard.
- [x] Database lokal dan pengelolaan kolam.
- [x] Siklus budidaya.
- [x] Catatan pakan, sampling, mortalitas, biaya, dan panen.
- [x] Rekap laporan per siklus.
- [x] Otomatisasi build APK.
- [ ] Pengujian langsung di perangkat Android dan perbaikan berdasarkan hasil.
- [ ] Edit data, ekspor/impor backup, serta sinkronisasi online.
