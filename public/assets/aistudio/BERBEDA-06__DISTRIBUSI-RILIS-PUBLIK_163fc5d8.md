# 06. Distribusi Rilis Publik (Akun Gmail Berbeda)

> **Akun yang dipakai:** GitHub **B** (rilis), Google **B** (Android Developer Console).

Panduan ini menerbitkan APK rilis ke **GitHub Releases** di repositori akun B dan mendaftarkan aplikasi atas nama akun B.

> **Prasyarat:**
> - Repositori `REPO_B` bersifat **publik** (Panduan 02 Bagian A).
> - Panduan 05 selesai: build memakai keystore tetap, dan ketiga uji terbukti di project B.

> **Yang harus Anda pegang di akhir panduan ini:**
> 1. Rilis berlabel **Latest** di repositori B.
> 2. Tautan unduh permanen untuk dibagikan.
> 3. Keputusan pendaftaran di Android Developer Console memakai akun B.

---

## Bagian A: Cara Utama — Terbitkan Langsung dari Build

1. Tab **Actions** > **Build Android Release APK** > **Run workflow**.
2. Pilih branch `main`, **centang `publish_release`**, lalu klik **Run workflow**.
3. Tunggu hingga centang hijau. Workflow akan:
   - membangun APK dan menampilkan SHA-256 sertifikatnya,
   - **membatalkan rilis** bila APK memakai keystore sementara atau SHA-256 tidak sama dengan `EXPECTED_CERT_SHA256`,
   - membuat checksum `app-release.apk.sha256`,
   - menerbitkan keduanya ke **Releases** dengan tag waktu WIB (contoh `v2026.12.11-0930`) dan label **Latest**.

---

## Bagian B: Cara Alternatif — Lewat Folder `apk-distribution/`

Gunakan hanya bila APK dibangun di luar `build-apk.yml`, **dan** APK itu ditandatangani keystore rilis yang sama.

1. Siapkan dua file: `app-release.apk` dan `app-release.apk.sha256`.

**Termux (Android)**

```bash
termux-setup-storage          # sekali saja
cd ~/storage/downloads
sha256sum app-release.apk > app-release.apk.sha256
cat app-release.apk.sha256
```

Format isi yang benar: kode hash, dua spasi, lalu nama file.

**Windows (PowerShell)**

```powershell
$hash = (Get-FileHash -Algorithm SHA256 .\app-release.apk).Hash.ToLower()
"$hash  app-release.apk" | Out-File -Encoding ascii -NoNewline .\app-release.apk.sha256
```

2. Di GitHub B, buka folder `apk-distribution/` > **Add file > Upload files**, unggah kedua file, lalu **Commit changes** ke `main`. Batas unggah lewat browser adalah 25 MB per file.
3. Push tersebut memicu **Publish APK to GitHub Releases** secara otomatis. Bisa juga dijalankan manual dari tab **Actions**.

Setiap APK yang di-commit menetap selamanya di riwayat Git dan membuat repositori membengkak. Karena itu Cara Utama lebih disarankan.

---

## Bagian C: Membagikan Tautan

1. Halaman utama repositori > panel **Releases** > rilis berlabel **Latest**. Di **Assets** tersedia `app-release.apk` dan `app-release.apk.sha256`.
2. Bagikan salah satu tautan berikut:
   - Halaman rilis terbaru: `https://github.com/GITHUB_B/REPO_B/releases/latest`
   - **Tautan unduh langsung yang tidak pernah berubah:** `https://github.com/GITHUB_B/REPO_B/releases/latest/download/app-release.apk`

---

## Bagian D: Agar Pembaruan Bisa Dipasang di Atas Versi Lama

Android hanya mau memperbarui aplikasi bila:

1. **Tanda tangan sama** (keystore rilis yang sama), dan
2. **`versionCode` tidak lebih kecil** dari versi yang terpasang. Sebaiknya selalu naik.

Agar `versionCode` naik otomatis di setiap build CI, isi `defaultConfig` di `app/build.gradle.kts` (opsional):

```kotlin
defaultConfig {
    // ...
    val runNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0
    versionCode = 100 + runNumber          // 100 = titik awal; harus di atas versionCode lama
    versionName = "1.0.$runNumber"
}
```

Penting di seri ini: jika aplikasi sebelumnya pernah dibagikan dari repositori lain, nomor run di repositori B dimulai dari awal. Naikkan titik awal (misalnya `500`) agar tetap di atas `versionCode` lama.

---

## Bagian E: Verifikasi Developer Android (Akun Google B)

Sejak **30 September 2026**, Google memberlakukan verifikasi developer Android untuk pengguna di Indonesia, Brasil, Singapura, dan Thailand. Pada tahap awal, pemeriksaan resmi berlaku untuk pemasangan lewat toko aplikasi mitra, dan perluasan ke seluruh perangkat tersertifikasi direncanakan pada 2027. Aplikasi yang tidak terdaftar masih bisa dipasang, tetapi pengguna diarahkan ke *advanced flow* yang sengaja dibuat panjang (diaktifkan di Opsi Pengembang, autentikasi, mulai ulang HP, lalu menunggu 24 jam).

**Daftarkan dengan akun B**, karena identitas developer sebaiknya sama dengan pemilik project dan repositori.

| Jenis | Cocok untuk | Catatan |
| :--- | :--- | :--- |
| *Limited distribution* | Pemakaian pribadi atau kelompok kecil | Maksimal 50 perangkat, tanpa verifikasi identitas; pengguna menerima undangan. |
| *Full distribution* | Distribusi luas | Perlu verifikasi identitas dan biaya pendaftaran US$25. |
| Tidak mendaftar | Uji coba | Pengguna mungkin harus melalui *advanced flow*. |

Pendaftaran package name meminta APK yang ditandatangani kunci privat Anda. Gunakan APK hasil Bagian A. Kebijakan ini masih berkembang, jadi periksa halaman resmi *Android developer verification* sebelum membagikan aplikasi secara luas.

---

## Bagian F: Panduan Singkat untuk Pengguna

Sertakan teks seperti ini saat membagikan tautan:

1. Buka tautan unduhan di HP, lalu unduh `app-release.apk`.
2. Ketuk file yang sudah terunduh. Jika diminta, izinkan **Pasang aplikasi tak dikenal** untuk browser atau pengelola file.
3. Jika Play Protect menampilkan peringatan, baca dengan saksama; pemasangan dari luar Play Store memang memicu pemeriksaan tambahan.
4. Untuk memperbarui, unduh APK terbaru dari tautan yang sama dan pasang di atas versi lama. **Tidak perlu menghapus aplikasi lama.**
5. **Data tersimpan di HP masing-masing.** Memasang aplikasi di HP lain tidak membawa data. Untuk pindah HP: login Gmail di HP lama, buat cadangan cloud di menu **Backup & Restore**, lalu login dengan Gmail yang sama di HP baru dan pulihkan cadangannya.
6. **Buat cadangan sebelum menghapus aplikasi**, karena menghapus aplikasi ikut menghapus data di HP.

(Butir 5–6 adalah contoh untuk Koreksi.in. Sesuaikan nama menu dengan aplikasi Anda.)

**Khusus bila aplikasi sebelumnya pernah dibagikan dari project lama:** versi baru memakai project B. Pengguna perlu login ulang, dan data di project lama tidak terlihat.

---

## Penanganan Masalah Umum

| Pesan / Gejala | Penyebab | Solusi |
| :--- | :--- | :--- |
| `Rilis dibatalkan: APK ditandatangani keystore sementara` | Secret keystore belum terbaca | Selesaikan Panduan 05 Bagian A, lalu ulangi. |
| `SHA-256 ... tidak sama dengan EXPECTED_CERT_SHA256` | APK ditandatangani kunci lain | Gunakan APK dari keystore rilis tetap; periksa nilai variable. |
| `Resource not accessible by integration` | Izin token hanya baca | **Settings > Actions > General > Workflow permissions** = *Read and write*. |
| `Validation Failed ... already_exists` | Dua rilis dibuat di menit yang sama | Tunggu satu menit, lalu jalankan ulang. |
| Tautan unduhan meminta login | Repositori privat | Ubah ke publik (**Settings > General > Danger Zone > Change visibility**). |
| Pengguna: **Aplikasi tidak terpasang** saat memperbarui | Tanda tangan berbeda, atau `versionCode` lebih kecil | Pastikan keystore sama dan `versionCode` naik (Bagian D). |
| Pengguna di Indonesia diarahkan ke *advanced flow* | Aplikasi belum terdaftar | Lihat Bagian E. |

---

## Daftar Periksa Akhir Panduan 06

- [ ] Rilis **Latest** terbit dari repositori B.
- [ ] Tautan unduh permanen berfungsi tanpa login.
- [ ] `versionCode` dipastikan naik dari versi yang pernah dibagikan.
- [ ] Jenis pendaftaran Android Developer Console sudah diputuskan; dikerjakan dengan akun B.
- [ ] Teks panduan untuk pengguna sudah disiapkan.
