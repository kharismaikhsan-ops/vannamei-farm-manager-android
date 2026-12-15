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


## Integrasi Google Sheets (sinkronisasi otomatis)

Aplikasi mendukung sinkronisasi snapshot data lokal ke Google Sheets melalui Google Apps Script.
Data tetap disimpan di SQLite pada perangkat. Sinkronisasi dicoba saat aplikasi dibuka, setiap data berubah,
dan ketika koneksi internet kembali tersedia.

### Penyiapan satu kali

1. Buat Google Spreadsheet baru. Tab `Kolam`, `Siklus`, `Catatan`, dan `Sinkronisasi` akan dibuat otomatis.
2. Buka **Extensions → Apps Script** pada spreadsheet tersebut.
3. Salin isi file `integrations/google-apps-script/Code.gs` ke editor Apps Script.
4. Pada **Project Settings → Script Properties**, tambahkan:
   - `SPREADSHEET_ID`: ID spreadsheet (bagian URL di antara `/d/` dan `/edit`).
   - `API_TOKEN`: token rahasia acak yang panjang. Gunakan nilai yang sama di aplikasi.
5. Deploy → New deployment → **Web app**. Execute as: **Me**. Set access sesuai opsi akun Google Anda; endpoint publik harus tetap dilindungi token rahasia.
6. Salin URL deployment yang berakhiran `/exec`.
7. Di aplikasi, tekan ikon cloud di kanan atas, masukkan URL `/exec` dan API token, lalu tekan **Simpan & sinkronkan**.

### Perilaku dan batasan

- Aplikasi mengirim snapshot penuh dari SQLite; Apps Script mengganti isi tab data setiap sinkronisasi. Jangan menaruh catatan manual di tab data tersebut.
- Penghapusan data di aplikasi tercermin pada snapshot berikutnya.
- Jika offline, data tetap aman di SQLite dan dikirim ulang saat koneksi kembali atau aplikasi dibuka.
- Sinkronisasi ini satu arah: Android → Google Sheets. Perubahan manual di Sheets tidak ditarik kembali ke aplikasi.
- Gunakan token rahasia yang kuat dan jangan membagikannya. Akses spreadsheet tetap mengikuti izin Google Sheets pemiliknya.
