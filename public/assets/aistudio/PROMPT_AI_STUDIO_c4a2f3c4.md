# Prompt untuk Google AI Studio (Build): CBT TSAMACO

Buat aplikasi web **CBT TSAMACO** untuk lomba Tsanawiyah Ma'arif Competition: React + Vite + TypeScript, Firebase Auth + Firestore + Storage + Cloud Functions. Bahasa antarmuka Indonesia. Logo MTs Amtsilati (`public/logo.png`, akan ditambahkan pengguna) dipakai sebagai favicon dan logo layar masuk. Selama file itu belum ada, pakai kotak placeholder abu-abu; jangan menggambar logo sendiri.

## 0. Aturan kerja

1. Kerjakan **per tahap** (bagian 10). Selesaikan satu tahap, jelaskan singkat apa yang sudah berjalan dan langkah manual yang harus pengguna lakukan di Firebase Console, lalu **berhenti** dan tunggu perintah "lanjut".
2. File berikut disediakan pengguna dan **wajib dipakai persis**. Jangan ditulis ulang, diringkas, diperbaiki, atau diubah isinya:
   `src/lib/tsamaco-guard.js`, `src/lib/tsamaco-firebase.js`, `src/lib/firebase-config.js`, `firestore.rules`, `storage.rules`, `src/seed/ke-nu-an.seed.json`.
   Jika salah satunya belum ada di proyek, berhenti dan minta pengguna menambahkannya. Modul `.js` diimpor apa adanya (aktifkan `allowJs` atau buat file `.d.ts`, jangan ubah modulnya).
3. Pakai paket npm `firebase` (modular, v10 ke atas), bukan CDN. Jika AI Studio menyediakan integrasi Firebase otomatis, boleh dipakai untuk Firestore, tetapi `firestore.rules` tetap yang terlampir.
4. **Rahasia tidak boleh ada di kode klien, `.env`, repositori, atau prompt ini.** Kode guru dan kode darurat disimpan sebagai Functions secret `KODE_GURU` dan `KODE_DARURAT`. Pengguna mengisinya sendiri lewat `firebase functions:secrets:set`. Jangan menanyakan atau menuliskan nilainya.
5. Jangan membuat data contoh yang tampak seperti data nyata. Satu-satunya data uji adalah berkas `ke-nu-an.seed.json` (bagian 9), berlabel **[UJI]**.

## 1. Tampilan

Terkesan buatan developer berpengalaman. Tanpa gradien, tanpa glow, tanpa emoji. Palet netral hitam-putih-abu dengan satu aksen. Font IBM Plex Sans dan IBM Plex Mono (angka, timer). Garis tipis 1px, radius 6-8px, spasi rapi. Mendukung layar HP dan laptop.

- Pintasan keyboard di halaman ujian: **A-D** (atau A-E bila ada lima opsi) memilih jawaban sesuai **posisi yang tampil**, bukan huruf asli, karena opsi bisa diacak. **Panah kiri/kanan** pindah soal. **R** tandai ragu. Pada soal pilihan ganda kompleks (`multi`), huruf menjadi toggle.
- Kosongkan area kiri bawah layar (sekitar 200 x 60 px): modul anti-curang menaruh tombol darurat di sana.
- Watermark nama siswa samar di belakang soal: lapisan `position:fixed; inset:0; z-index:0; pointer-events:none`, teks berulang miring sekitar -20 derajat, opacity 0.05-0.07. Kartu soal berlatar transparan agar watermark terlihat.
- CSS ujian: `@media print { body { display:none } }`, `user-select:none` (kecuali `input, textarea`), `-webkit-touch-callout:none`.
- Halaman ujian **tidak boleh memakai router berbasis history**; pakai state biasa. Modul anti-curang memanipulasi `history` untuk menetralkan tombol Kembali.
- **Halaman ujian tidak boleh punya `<input>` atau `<textarea>`.** Keyboard layar di HP mengecilkan tinggi jendela dan modul akan mencatatnya sebagai "layar terbagi" lalu membunyikan alarm.

## 2. Peran dan cara masuk

Tidak ada NIS, password, maupun daftar siswa. Identitas peserta adalah pasangan **Nama Mapel + Nama siswa**.

**Siswa**: layar masuk berisi dua isian dan tombol Masuk:
- **Nama Mapel**: pilihan dropdown (bukan ketik bebas), dikelompokkan per bidang dari `DAFTAR_MAPEL` (12 mapel), ditambah satu pilihan terakhir **Lainnya / Soal Google Form** (`mapelId: 'form'`).
- **Nama siswa**: 3-60 karakter; huruf, spasi, titik, apostrof, tanda hubung.

Aplikasi memanggil callable `masukSiswa({mapelId, nama})`, menerima custom token, lalu `signInWithCustomToken`. Pakai `setPersistence(auth, browserSessionPersistence)`. Pasangan yang sama (tanpa membedakan huruf besar/kecil dan spasi ganda) selalu menjadi uid yang sama, sehingga peserta bisa melanjutkan ujian setelah refresh atau pindah perangkat, dan tidak bisa mengulang dari awal. Nama yang sama dengan mapel berbeda dianggap peserta berbeda.

**Setelah berhasil masuk, siswa langsung menuju halaman pilihan soal** (bagian 6). Mapel yang diisi saat masuk dicatat sebagai `mapelLogin` pada dokumen peserta; mapel soal yang akhirnya dikerjakan dicatat sebagai `mapel`.

**Guru**: layar masuk guru berisi satu kolom **Kode guru**. Aplikasi memanggil `masukGuru({kode})`, menerima custom token dengan claim `guru`, lalu `signInWithCustomToken`. Setelah masuk, `getIdToken(true)`.

Tidak perlu mengaktifkan provider Auth apa pun di Console; keduanya memakai custom token.

## 3. Model data

```
ujian/{ujianId}   {
  judul, mapel, mapelId, bidang: 'agama' | 'sains' | 'form',
  sumber: 'tsamaco' | 'form' | 'manual',
  durasi (menit), jumlahSoal,
  skema: 'persen' | 'poin', poin: { benar, salah, kosong },
  acakSoal, acakOpsi, aktif, antiCurang, batas, tampilNilai,
  petunjuk: string[], kunciTerverifikasi
}
ujian/{ujianId}/soal/{nnnn}   { no, teks, opsi: {A..E}, wacanaId?, multi }
ujian/{ujianId}/wacana/{w}    { isi }
Storage: ujian/{ujianId}/gambar/{gid}        (dirujuk di teks soal sebagai [gambar:gid])
kunci/{ujianId}   { k: { "1": ["A"], "2": ["B","D"] } }      // siswa tidak bisa baca
ujian/{ujianId}/peserta/{uid} {
  nama, mapelLogin, mapel, mulai (server timestamp), tambahMenit,
  urutan: { ids: [no...], opsi: { no: ["C","A","B","D"] } },
  jawaban: { no: "A" | "A,C" }, ragu: { no: true },
  deviceId, lastSeenMs, pelanggaran, darurat,
  selesai, nilai, maks, persen, benar, sebagian, salah, kosong, selesaiPada
}
ujian/{ujianId}/peserta/{uid}/pelanggaran/{auto}  { jenis, detik, t }
```

- `ujianId` untuk mapel TSAMACO: `'tsamaco-' + mapelId`. Daftar mapel (konstanta `DAFTAR_MAPEL` di klien):

  | Bidang | Mapel (`mapelId`) |
  |---|---|
  | Agama (Religious Subjects) | Al-Qur'an Hadits (`alquran-hadits`), Akidah Akhlak (`akidah-akhlak`), Fiqih (`fiqih`), SKI / Sejarah Kebudayaan Islam (`ski`), Bahasa Arab (`bahasa-arab`), Ke-NU-an (`ke-nu-an`) |
  | Sains dan Umum (Science & General Subjects) | Matematika (`matematika`), IPA (`ipa`), IPS (`ips`), PKn / PPKn (`pkn`), Bahasa Indonesia (`bahasa-indonesia`), Bahasa Inggris (`bahasa-inggris`) |

- `batas` = jumlah pelanggaran maksimal sebelum jawaban terkirim otomatis (0 = tanpa batas). Bila `antiCurang` false, jangan membuat guard sama sekali.
- `jawaban` menyimpan huruf **asli** opsi, bukan posisi tampil.
- Field `mulai`, `urutan`, `nama`, `mapelLogin`, `mapel`, `selesai`, `nilai`, dan seterusnya hanya ditulis Cloud Function. Siswa hanya boleh menulis `deviceId`, `lastSeenMs`, `pelanggaran`, `darurat`, `jawaban`, `ragu` (sudah ditegakkan `firestore.rules`).
- `kunciTerverifikasi: false` berarti kunci masih sementara. Dasbor guru menampilkan banner peringatan selama nilainya false, dan guru bisa menandainya true setelah mencocokkan dengan kunci resmi.

## 4. Cloud Functions

Folder `functions/`: Node 20, TypeScript, `firebase-functions` v2 `onCall`, region `asia-southeast2` (Jakarta) bila tersedia. Secrets: `KODE_GURU`, `KODE_DARURAT`.

| Callable | Pemanggil | Tugas |
|---|---|---|
| `masukSiswa({mapelId, nama})` | siapa pun | Validasi `mapelId` (harus salah satu id di `DAFTAR_MAPEL` atau `'form'`) dan nama (3-60 karakter). Normalisasi nama: hapus diakritik, huruf kecil, spasi dirapatkan. `uid = 's_' + sha256(mapelId + '\|' + namaTernormalisasi).hex.slice(0, 24)`. Kembalikan custom token dengan claim `{siswa: true, nama: <nama sebagaimana diketik>, mapelId}`. Batasi 20 panggilan per menit per IP (simpan hash IP di koleksi tertutup `batas/`). |
| `masukGuru({kode})` | siapa pun | Bandingkan sha256 dari `kode` dengan sha256 dari `KODE_GURU` memakai `timingSafeEqual`. Cocok: kembalikan custom token uid `guru` dengan claim `{guru: true}`. Batasi 5 kali salah per 10 menit per IP (hash) dan 30 kali per menit global; lewat batas, lempar `resource-exhausted`. |
| `verifikasiKodeDarurat({ujianId, kode})` | siswa | Bandingkan dengan `KODE_DARURAT` dengan cara yang sama. Batasi 5 kali salah per 10 menit per uid. Kembalikan `{ok: true/false}`. Kode tidak pernah dikirim ke klien. |
| `mulaiUjian({ujianId, deviceId})` | siswa | Dalam transaksi: periksa claim `siswa` dan `ujian.aktif`. Jika `peserta.mulai` belum ada: set `mulai` = server timestamp, `nama` dan `mapelLogin` dari claim, `mapel` dari dokumen ujian, buat `urutan` (acak `ids` bila `acakSoal`, acak `opsi` per soal bila `acakOpsi`), `jawaban:{}`, `ragu:{}`, `pelanggaran:0`, `darurat:0`, `tambahMenit:0`. Jika sudah ada, **jangan** membuat urutan baru. Tolak bila `deviceId` di dokumen peserta berbeda dan tidak null. Jika waktu sudah lewat batas atau sudah `selesai`, nilai bila belum lalu kembalikan `{selesai:true}`. Selain itu kembalikan soal sesuai `urutan` (wacana disisipkan inline, opsi sudah diurutkan, **tanpa kunci**), `jawaban`, `ragu`, `pelanggaran`, `sisaDetik`, `serverNowMs`. |
| `selesaiUjian({ujianId, deviceId, jawaban?, ragu?})` | siswa | Idempoten. Tolak bila `deviceId` dokumen berbeda dan tidak null. Jika waktu belum lewat `mulai + (durasi + tambahMenit) menit + 90 detik`, gabungkan `jawaban`/`ragu` kiriman klien (setelah dibersihkan) ke dokumen; jika sudah lewat, abaikan kiriman dan pakai yang tersimpan. Baca `kunci/{ujianId}`, hitung nilai sesuai `skema`, tulis `selesai:true` beserta hasil dan `selesaiPada`. Kembalikan nilai hanya bila `tampilNilai` true. |
| `rekapUjian({ujianId})` | guru | Nilai semua peserta yang belum `selesai` tetapi waktunya sudah lewat. Kembalikan jumlah yang diproses. |
| `imporGoogleForm({ujianId, url})` | guru | Tahap 4, lihat bagian 8. |

Penting: custom token dibuat dengan Admin SDK `createCustomToken`. Itu memerlukan peran IAM **Service Account Token Creator** pada service account runtime functions; sebutkan ini di langkah manual Tahap 1.

Pembersih jawaban (dari versi lama, pertahankan): kunci harus angka, nilai harus cocok `/^[A-E](,[A-E])*$/` setelah di-uppercase; yang lain dibuang. Untuk `ragu`, hanya kunci angka yang diterima.

**Penilaian**, pakai logika ini persis. Skema `persen` (nilai parsial untuk pilihan ganda kompleks):

```js
function hitung(ids, kunci, jawaban) {
  const c = { benar: 0, sebagian: 0, salah: 0, kosong: 0 };
  let total = 0;
  ids.forEach(id => {
    const k = kunci[id] || [];
    const p = String(jawaban[id] || '').split(',').filter(Boolean);
    if (!p.length) { c.kosong++; return; }
    let b = 0, s = 0;
    p.forEach(x => (k.includes(x) ? b++ : s++));
    const skor = k.length ? Math.max(0, Math.min(1, (b - s) / k.length)) : 0;
    total += skor;
    c[(b === k.length && s === 0) ? 'benar' : (skor > 0 ? 'sebagian' : 'salah')]++;
  });
  const nilai = ids.length ? Math.round(total / ids.length * 10000) / 100 : 0;
  return { nilai, maks: 100, persen: nilai, ...c };
}
```

Skema `poin` (dipakai TSAMACO: benar +3, salah -1, kosong 0; nilai boleh negatif). Jawaban dianggap benar hanya jika himpunan huruf jawaban sama persis dengan himpunan kunci:

```js
function hitungPoin(ids, kunci, jawaban, poin) {
  const c = { benar: 0, sebagian: 0, salah: 0, kosong: 0 };
  ids.forEach(id => {
    const k = (kunci[id] || []).slice().sort().join(',');
    const p = String(jawaban[id] || '').split(',').filter(Boolean).sort().join(',');
    if (!p) c.kosong++; else if (p === k) c.benar++; else c.salah++;
  });
  const nilai = c.benar * poin.benar + c.salah * poin.salah + c.kosong * poin.kosong;
  const maks = ids.length * poin.benar;
  return { nilai, maks, persen: maks ? Math.round(nilai / maks * 10000) / 100 : 0, ...c };
}
```

## 5. Aturan keamanan

Pakai `firestore.rules` dan `storage.rules` terlampir tanpa perubahan. Ringkasnya: claim `guru` dan `siswa` hanya dari custom token buatan Cloud Function; siswa tidak bisa membaca `soal`, `wacana`, atau `kunci`; siswa hanya bisa menulis enam field `peserta` miliknya, dan hanya sebelum `mulai + durasi + tambahan + 90 detik`; `pelanggaran` hanya create oleh pemilik dan read oleh guru. Jika menurut Anda aturan perlu diubah, jelaskan alasannya dan minta persetujuan pengguna, jangan mengubahnya diam-diam.

## 6. Alur siswa dan pemasangan modul anti-curang

Urutan layar: masuk (Nama Mapel + Nama siswa), **halaman pilihan soal**, petunjuk, ujian, hasil. Halaman pilihan soal menampilkan nama siswa dan mapel yang diisi saat masuk di bagian atas, serta tombol Keluar (kembali ke layar masuk).

**Halaman pilihan soal** memuat tiga kelompok, dari satu query `ujian where aktif == true`. Item yang cocok dengan mapel saat masuk (`mapelLogin`) diberi penanda "Mapel Anda" dan diurutkan paling atas dalam kelompoknya; semua item yang tersedia tetap bisa dipilih:
1. **Soal dari link Google Form**: ujian aktif berisi `sumber == 'form'`, ditampilkan dengan `judul`.
2. **Bidang Agama (Religious Subjects)**: enam mapel dari `DAFTAR_MAPEL`.
3. **Bidang Sains dan Umum (Science & General Subjects)**: enam mapel dari `DAFTAR_MAPEL`.

Mapel hanya bisa dipilih bila ada ujian aktif dengan `mapelId` itu dan `jumlahSoal > 0`; selain itu tampil abu-abu dengan keterangan "Belum tersedia". Tampilan ringkas berupa daftar bergaris, bukan kartu besar.

Layar petunjuk menampilkan `ujian.petunjuk` dan nama mapel. Timer memakai waktu server: dari `mulaiUjian` ambil `sisaDetik` dan `serverNowMs`; hitung sisa dengan `performance.now()` sebagai penghitung berjalan (jangan percaya `Date.now()` perangkat). Pantau dokumen peserta milik sendiri dengan `onSnapshot` untuk membaca `tambahMenit` dari guru. Saat sisa mencapai 0, panggil `kirimSelesai()`.

Simpan jawaban: debounce sekitar 800 ms, `updateDoc(pesertaRef, { jawaban, ragu, deviceId, lastSeenMs: Date.now() })`. Tampilkan status "Tersimpan / Menyimpan / Offline". Setiap simpan berhasil panggil `guard.notifySyncOk()`. Bila simpan ditolak karena waktu habis, langsung `kirimSelesai()`.

Pemasangan modul (ikuti persis urutan ini):

```js
import { createGuard } from './lib/tsamaco-guard.js';
import { createSesi }  from './lib/tsamaco-firebase.js';

// Satu tab = satu perangkat; reload tetap sama.
const deviceId = sessionStorage.getItem('tsamaco.dev')
  || (() => { const v = crypto.randomUUID(); sessionStorage.setItem('tsamaco.dev', v); return v; })();

let guard = null;
const sesi = createSesi({
  db, auth, ujianId, uid: auth.currentUser.uid, deviceId,
  onKunci:  () => { guard?.stop(); /* layar "Sesi diambil perangkat lain"; hentikan simpan jawaban */ },
  onSyncOk: () => guard?.notifySyncOk()
});

// 1) Tepat setelah memilih mapel
const r = await sesi.ambil();
if (!r.ok)      { /* tampilkan r.pesan, kembali ke layar pilih soal */ }
else if (r.selesai) { /* layar hasil */ }

// 2) Di layar petunjuk, buat guard SEBELUM tombol diklik. `awal` dibaca dari dokumen peserta
//    (0 bila belum ada), `batas` dari dokumen ujian.
guard = createGuard({
  root: document.getElementById('root'),
  batas: ujian.antiCurang ? ujian.batas : 0,
  awal: pelanggaranTersimpan,
  aktif: () => ujianBerjalan,
  onViolation: (jenis, detik) => sesi.catat(jenis, detik),
  onLimit:     () => kirimSelesai(),
  onEmergency: () => bukaKeypadDarurat()      // lihat di bawah, BUKAN langsung logoutDarurat
});

// 3) Handler klik tombol "Mulai ujian" / "Lanjutkan ujian"
async function onMulaiClick() {
  guard.unlockAudio();            // wajib di dalam gestur klik
  await guard.masukLayarPenuh();  // wajib di dalam gestur klik, panggil sebelum await lain
  const d = await mulaiUjian({ ujianId, deviceId });   // callable
  /* simpan soal, jawaban, ragu, timer ke state */
  ujianBerjalan = true;
  guard.start();
  sesi.mulaiDetak();
}

// 4) Satu-satunya jalur mengakhiri ujian: tombol Selesai, waktu habis, dan onLimit
let sudahKirim = false;
async function kirimSelesai() {
  if (sudahKirim) return;         // onLimit bisa terpanggil berkali-kali
  sudahKirim = true;
  ujianBerjalan = false; guard.stop(); sesi.berhenti();
  /* panggil selesaiUjian({ ujianId, deviceId, jawaban, ragu }); ulangi dengan backoff bila jaringan gagal,
     tampilkan "Mengirim..." sampai berhasil; lalu layar hasil */
}
```

**Keluar darurat dengan kode.** Tombol "Keluar darurat (tahan 3 detik)" milik modul memanggil `onEmergency`. Ubah itu menjadi: tampilkan modal "Masukkan kode darurat dari pengawas" dengan **keypad angka buatan sendiri** (tombol 0-9, Hapus, OK; kolom tampilan `readOnly`, tanpa keyboard sistem). Saat OK, panggil `verifikasiKodeDarurat({ujianId, kode})`. Bila `ok`, panggil `sesi.logoutDarurat()`; bila salah, tampilkan "Kode salah" dan biarkan ujian berjalan. Kode tidak pernah disimpan atau dibandingkan di klien.

Catatan perilaku modul yang harus dihormati: `onLimit` terpanggil pada setiap pelanggaran setelah batas tercapai; logout darurat tidak menghentikan waktu dan jawaban tetap tersimpan; dua logout darurat pertama melepas kunci perangkat, setelah itu hanya guru yang bisa mereset.

Soal ditampilkan dari format teks berikut (parser sendiri, **tanpa `dangerouslySetInnerHTML` untuk teks mentah**; semua teks di-escape):
`[gambar:ID]` (ambil URL lewat `getDownloadURL` untuk `ujian/{ujianId}/gambar/{ID}`), `[tabel]a|b\nc|d[/tabel]` (baris dipisah newline, sel dipisah `|`, jadi tabel HTML), `$...$` dan `$$...$$` (KaTeX + ekstensi mhchem, `throwOnError:false`, `trust:false`), `\$` untuk tanda dolar biasa, newline dipertahankan.

## 7. Dasbor guru

Halaman terpisah, hanya untuk claim `guru`. Daftar peserta lewat `onSnapshot` pada `ujian/{id}/peserta` untuk ujian yang dipilih. Tidak ada daftar siswa terdaftar; baris muncul ketika siswa mulai masuk ke ujian itu.

- Banner kuning tipis bila `kunciTerverifikasi` false: "Kunci jawaban belum diverifikasi".
- Kolom: nama, status (Sudah login / Mengerjakan / Selesai), progres (terjawab/total), sisa waktu (tik tiap detik; hitung dari `mulai + (durasi + tambahMenit)`), jumlah pelanggaran, jumlah logout darurat, indikator daring (`lastSeenMs` kurang dari 45 detik lalu), nilai dan nilai maksimal.
- Baris bisa dibuka untuk melihat daftar pelanggaran (subkoleksi, urut waktu).
- Aksi per siswa: **Tambah waktu** (1-180 menit, `increment` pada `tambahMenit`), **Lepas kunci perangkat** (`deviceId: null, lastSeenMs: 0`), **Ulang dari awal** (hapus semua dokumen `pelanggaran` lalu dokumen `peserta`, dengan konfirmasi; `deleteDoc` tidak menghapus subkoleksi).
- Bila ada peserta yang waktunya sudah lewat tetapi belum `selesai`, panggil `rekapUjian` otomatis (maksimal sekali per menit). Tombol **Rekap sekarang** juga memanggilnya.
- Pengelolaan ujian: **Siapkan 12 mapel TSAMACO** (membuat dokumen `ujian` kosong untuk tiap `DAFTAR_MAPEL`, `aktif:false`, `durasi:120`, `skema:'poin'`, poin 3/-1/0, `jumlahSoal:0`; lewati yang sudah ada), ubah pengaturan tiap ujian (judul, durasi, skema dan poin, acak, tampil nilai, anti-curang, batas pelanggaran, petunjuk), tombol **Buka / Tutup ujian** (`aktif`), dan **Muat data uji Ke-NU-an** (bagian 9).
- Unduh nilai ke `.xlsx`.

## 8. Impor soal (halaman guru)

Semua proses baca file dilakukan di browser. Setelah baca: tampilkan **pratinjau** dengan rumus dan tabel sudah dirender, izinkan mengisi atau mengubah **kunci yang kosong**, dan **jangan izinkan simpan** bila ada soal tanpa kunci atau dengan kurang dari 2 opsi. Pilihan mode: **Tambah** atau **Ganti semua**. **Tolak simpan bila sudah ada dokumen peserta**; minta guru mengulang semua siswa dulu. Penulisan ke `soal`, `wacana`, dan `kunci/{ujianId}` memakai `writeBatch` per 200 dokumen; setelah itu perbarui `ujian.jumlahSoal`. Soal dengan lebih dari satu huruf kunci otomatis `multi: true`. Guru memilih mapel tujuan dari `DAFTAR_MAPEL` (atau membuat ujian baru bersumber Google Form) sebelum menyimpan.

1. **Word `.docx`**: tag `[SOAL]`, `[A]` sampai `[E]`, `[KUNCI]` (kunci boleh `A` atau `A,C`). Opsional (usulan): `[WACANA]...[/WACANA]` berlaku untuk soal berikutnya sampai wacana baru; wacana yang sama disimpan sekali di koleksi `wacana`.
   - **Jangan pakai mammoth untuk rumus**: mammoth membuang OMML. Buka `.docx` dengan JSZip, urai `word/document.xml` dengan `DOMParser`, jalan per paragraf dan run.
   - `m:oMath` dan `m:oMathPara` diubah ke LaTeX dengan fungsi rekursif sendiri: minimal `m:f` (pecahan), `m:sSup`, `m:sSub`, `m:sSubSup`, `m:rad`, `m:nary` (sigma, integral), `m:d` (kurung), `m:acc`, `m:bar`, `m:func`, `m:eqArr`, `m:m` (matriks), `m:r`/`m:t`. Hasil `$...$` (satu baris) atau `$$...$$`. Bila ada elemen yang tidak dikenali, sisipkan teksnya apa adanya dan beri tanda peringatan di pratinjau.
   - Gambar: ikuti `word/_rels/document.xml.rels` ke `word/media/*`, kecilkan di canvas (lebar maks 1200 px), unggah ke Storage `ujian/{ujianId}/gambar/{gid}`, ganti dengan `[gambar:gid]`. Gambar `.emf`/`.wmf` tidak tampil di browser: beri peringatan agar guru mengonversinya di Word.
   - Rumus hasil MathType lama (objek OLE, bukan OMML) tidak bisa dikonversi; tampilkan peringatan per soal terkait.
   - Tabel `w:tbl` diubah ke `[tabel]...[/tabel]`.
2. **Excel**: baris `Mata Pelajaran: X` mengisi `mapel`. Abaikan baris kelas, tahun ajaran, semester. Tabel soal dikenali dari baris judul yang berisi `No`, `Pertanyaan Soal`, `Pilihan A`...`Pilihan D` (atau `E`), `Kunci`. Pakai SheetJS.
3. **JSON** (format `ke-nu-an.seed.json`): dipakai tombol "Muat data uji" dan boleh juga dipilih manual. Alurnya sama dengan impor lain (pratinjau dulu, baru simpan).
4. **Google Form (Tahap 4, opsional)**: guru menempel link Google Form di dasbor, hasilnya menjadi ujian baru bersumber `form` (`bidang: 'form'`, `mapelId` kosong) yang muncul di kelompok "Soal dari link Google Form" pada layar pilih soal. Callable `imporGoogleForm` memanggil Web App Apps Script milik guru (`APPS_SCRIPT_URL` dan `APPS_SCRIPT_TOKEN` di secrets). Tulis juga skrip `apps-script/FormExport.gs` dengan `doGet(e)` yang memeriksa token, membuka form lewat `FormApp.openByUrl`, dan mengembalikan JSON soal pilihan ganda dan kotak centang (teks, pilihan, kunci dari `isCorrectAnswer()`, gambar dalam base64). Hasilnya masuk ke alur pratinjau yang sama.

## 9. Data uji Ke-NU-an

File `src/seed/ke-nu-an.seed.json` berisi satu ujian dan 50 soal pilihan ganda A-D yang sudah memakai format teks soal (termasuk 13 tabel `[tabel]`). Strukturnya: `ujian` (isi dokumen `ujian/tsamaco-ke-nu-an`), `soal` (`no`, `teks`, `opsi`, `kunci`), dan metadata (`catatanKunci`, `kunciPerluDicek`, `catatanSoal`).

- Tombol **Muat data uji Ke-NU-an** di dasbor guru membaca file ini ke alur pratinjau (bagian 8, butir 3), lalu menulis `ujian/tsamaco-ke-nu-an`, `soal/*`, dan `kunci/tsamaco-ke-nu-an` bila disimpan. `aktif` tetap false sampai guru menekan Buka.
- Kunci di berkas ini **sementara dan belum terverifikasi** (`kunciTerverifikasi: false`). Tampilkan `catatanKunci` dan daftar `kunciPerluDicek` di pratinjau supaya guru mengecek ulang soal-soal itu.
- Judul berlabel **[UJI]**. Jangan menyalin, mengubah, atau menambahkan soal ke berkas ini.
- Skema penilaian bawaan berkas ini `poin` (benar 3, salah -1, kosong 0, maksimal 150), sesuai petunjuk di dokumen soal.

## 10. Tahap pembangunan

- **Tahap 1, fondasi dan alur siswa**: struktur proyek, tema, `DAFTAR_MAPEL`, masuk siswa dan guru, `functions/` (`masukSiswa`, `masukGuru`, `verifikasiKodeDarurat`, `mulaiUjian`, `selesaiUjian`, `rekapUjian`), layar pilih soal, halaman guru minimal (Siapkan 12 mapel, Muat data uji Ke-NU-an, Buka/Tutup ujian), halaman siswa lengkap dengan timer, simpan jawaban, pintasan, watermark, modul anti-curang, keypad kode darurat, layar hasil, parser teks soal dengan KaTeX. Akhiri dengan daftar langkah manual: buat Firestore dan Storage di `asia-southeast2`, deploy `firestore.rules` dan `storage.rules`, beri peran Service Account Token Creator, set secret `KODE_GURU` dan `KODE_DARURAT`, deploy functions.
- **Tahap 2, dasbor guru realtime** (bagian 7).
- **Tahap 3, impor Word dan Excel** (bagian 8, butir 1 dan 2).
- **Tahap 4, impor Google Form** (opsional).

## 11. Larangan

- Kunci jawaban tidak pernah dikirim ke browser siswa, tidak ada di bundel klien, dan tidak ditulis di log.
- Kode guru dan kode darurat tidak pernah ada di kode klien, file `.env`, repositori, atau log.
- Jangan menilai di klien. Jangan menghitung sisa waktu hanya dari jam perangkat.
- Jangan mengubah isi `tsamaco-guard.js`, `tsamaco-firebase.js`, `firebase-config.js`, `firestore.rules`, `storage.rules`, `ke-nu-an.seed.json`.
- Jangan memakai gradien, glow, emoji, atau data contoh selain berkas seed.
- Jangan mengklaim sesuatu "sudah berjalan" bila belum diuji; sebutkan apa yang belum bisa diuji (misalnya deploy functions yang harus dijalankan pengguna).
