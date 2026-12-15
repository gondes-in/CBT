# 03. Keystore Rilis di GitHub B (Akun Gmail Berbeda)

> **Akun yang dipakai:** GitHub **B**.

Keystore adalah "stempel resmi" APK. Keystore tidak terikat ke akun Google maupun GitHub mana pun, sehingga keystore yang sudah ada **wajib dipakai ulang**. Membuat keystore baru berarti identitas aplikasi berganti.

> **Yang harus Anda pegang di akhir panduan ini:**
> 1. Password keystore (di *password manager*, bukan di Lembar Data).
> 2. `SHA1` dan `SHA256` tercatat di Lembar Data.
> 3. File `my-upload-key.jks` tercadang di dua tempat.
> 4. Isi teks `RELEASE_KEYSTORE_BASE64.txt` siap ditempel ke Secrets.

---

## Bagian A: Tentukan Jalur

| Kondisi | Jalur |
| :--- | :--- |
| Sudah pernah membuat keystore untuk aplikasi ini (di repositori atau akun lain) | **Pakai ulang** → langsung ke Bagian D |
| Belum pernah sama sekali | **Buat baru** → Bagian B, C, lalu E |
| Pernah membuat, tetapi file `.jks` atau password hilang | Buat baru. APK lama tidak bisa diperbarui; pengguna harus menghapus aplikasi lama dulu. |

---

## Bagian B: Membuat Keystore Baru (Sekali Saja)

> ⚠️ **Setiap run workflow ini membuat keystore BARU yang berbeda.** Jangan menjalankannya lagi setelah Secrets dan Firebase terisi.

1. Pastikan `generate-keystore.yml` di repositori B sama dengan README Bagian 8. Versi ini membaca password dari file event dan menyamarkannya, sehingga password tidak tercetak di log.
2. Buka tab **Actions** > **Generate Release Keystore (Mobile Friendly)** > **Run workflow**.
3. Isi **`keystore_password`**: disarankan **10 karakter atau lebih**, huruf dan angka saja, tanpa spasi dan simbol agar tidak salah ketik di HP. Simpan di *password manager*.
4. Klik **Run workflow**. Tunggu 30–60 detik hingga muncul **centang hijau**, lalu buka run tersebut.

---

## Bagian C: Mengambil SHA & Mengunduh Keystore (Batas 24 Jam)

1. Di halaman **Summary**, salin **SHA-1** dan **SHA-256** ke Lembar Data (`SHA1`, `SHA256`). Alias tertera `upload`.
2. Di bagian **Artifacts**, unduh **`release-keystore-bundle`** (harus login GitHub B). Artefak ini **terhapus otomatis setelah 1 hari**.
3. Ekstrak ZIP. Isinya `my-upload-key.jks` dan `RELEASE_KEYSTORE_BASE64.txt`.
4. Buka `RELEASE_KEYSTORE_BASE64.txt` dengan editor teks, pilih semua, lalu salin. Spasi atau baris baru yang tidak sengaja ikut akan dibersihkan otomatis oleh workflow build.

---

## Bagian D: Memakai Ulang Keystore yang Sudah Ada

1. Ambil dari cadangan Anda: `my-upload-key.jks` (atau isi `RELEASE_KEYSTORE_BASE64.txt`) dan password-nya.
2. **Jangan** menjalankan *Generate Release Keystore* di repositori B.
3. Jika `SHA1`/`SHA256` belum tercatat, ambil dengan salah satu cara:
   - **Dari catatan lama:** Summary run pembuat keystore sebelumnya, atau Firebase project lama (**Project settings > Your apps**).
   - **Dari Termux (Android):**

```bash
pkg install openjdk-21        # sekali saja (bila gagal, coba openjdk-17)
termux-setup-storage          # izin akses penyimpanan, sekali saja
cd ~/storage/downloads        # folder tempat my-upload-key.jks
keytool -list -v -keystore my-upload-key.jks -alias upload
```

   Masukkan password saat diminta, lalu salin baris `SHA1:` dan `SHA256:`.
   - **Jika hanya punya isi Base64:** ubah kembali menjadi file `.jks` di Termux, lalu jalankan perintah di atas.

```bash
base64 -d RELEASE_KEYSTORE_BASE64.txt > my-upload-key.jks
```

---

## Bagian E: Cadangkan & Bersihkan (Wajib)

1. **Cadangkan** `my-upload-key.jks` di dua tempat terpisah, misalnya folder privat Google Drive **akun B** dan flashdisk. Simpan password di *password manager*.
2. **Hapus run pembuat keystore** setelah semua nilai tersalin: buka run > menu **⋯** > **Delete workflow run**. Log dan artefaknya ikut terhapus.
3. **Jangan pernah** meng-commit `my-upload-key.jks` atau `RELEASE_KEYSTORE_BASE64.txt`.
4. Jika keystore hilang, pengguna harus menghapus aplikasi lama (data lokal ikut hilang), SHA di Firebase harus diganti, dan pendaftaran di Android Developer Console ikut terdampak.

---

## Penanganan Masalah Umum

| Gejala | Penyebab | Solusi |
| :--- | :--- | :--- |
| Workflow tidak muncul di tab Actions | File workflow belum ada di branch `main` | Periksa Panduan 02 Bagian F. |
| `Password harus minimal 6 karakter!` | Password terlalu pendek | Jalankan ulang dengan password lebih panjang. |
| Artefak sudah hilang | Lewat dari 24 jam | Jalankan ulang Bagian B (keystore dan SHA baru), selama belum ada APK yang dibagikan. |
| Termux: `keytool: command not found` | OpenJDK belum terpasang | `pkg install openjdk-21` (atau `openjdk-17`). |
| `keytool error: ... password was incorrect` | Password salah | Gunakan password asli keystore tersebut. |

---

## Daftar Periksa Akhir Panduan 03

- [ ] Jalur sudah dipilih: pakai ulang atau buat baru.
- [ ] `SHA1` dan `SHA256` tercatat.
- [ ] `my-upload-key.jks` dan password tercadang di dua tempat.
- [ ] Isi Base64 siap untuk Secrets.
- [ ] Run pembuat keystore (bila ada) sudah dihapus.
