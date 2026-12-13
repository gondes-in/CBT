/**
 * firebase-shim.js - menjalankan halaman index/pantau/impor di atas Firebase (Auth email+password, Firestore).
 * Menyediakan google.script.run dengan nama fungsi yang sama, jadi halaman tidak perlu ditulis ulang.
 */
import { initializeApp } from 'https://www.gstatic.com/firebasejs/10.12.2/firebase-app.js';
import { getAuth, setPersistence, browserSessionPersistence, signInWithEmailAndPassword, createUserWithEmailAndPassword, signOut } from 'https://www.gstatic.com/firebasejs/10.12.2/firebase-auth.js';
import { getFirestore, doc, getDoc, getDocs, setDoc, updateDoc, addDoc, collection, query, limit, writeBatch, serverTimestamp, increment, Timestamp } from 'https://www.gstatic.com/firebasejs/10.12.2/firebase-firestore.js';
import { firebaseConfig } from './firebase-config.js';

const app = initializeApp(firebaseConfig), auth = getAuth(app), db = getFirestore(app);
const siap = setPersistence(auth, browserSessionPersistence).catch(() => {});
const CFG = doc(db, 'app', 'config'), STALE = 90000, GRACE = 90, GURU = 'guru@tsamaco.local';
const EM = n => String(n).trim().toLowerCase() + '@tsamaco.local', PW = p => 'ts_' + String(p).trim();
const KUNCI = { ok: false, kunci: true, pesan: 'Akun ini sedang aktif di perangkat lain. Tunggu 1-2 menit atau minta guru mereset sesi kamu.' };
const DEF = { judul: 'CBT TSAMACO', durasi: 60, acakSoal: true, acakOpsi: true, tampilNilai: true, aktif: false, antiCurang: true, batas: 3 };
window.GAMBAR = {};

/* ---------- Pembantu ---------- */
const getCfg = async () => { const s = await getDoc(CFG); return s.exists() ? Object.assign({}, DEF, s.data()) : null; };
const sisaMs = (d, c) => c.durasi * 60000 - (Date.now() - d.mulai.toMillis());
const shuffle = a => { a = a.slice(); for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; };
const bersihJawab = o => { const r = {}; Object.keys(o || {}).forEach(k => { const v = String(o[k]).toUpperCase(); if (/^\d+$/.test(k) && /^[A-E](,[A-E])*$/.test(v)) r[k] = v; }); return r; };
const bersihRagu = o => { const r = {}; Object.keys(o || {}).forEach(k => { if (/^\d+$/.test(k)) r[k] = true; }); return r; };
const idDoc = n => String(n).padStart(4, '0');
const dn = e => e && e.code === 'permission-denied';
const ambilBank = async () => (await getDocs(collection(db, 'soal'))).docs.map(x => x.data()).sort((a, b) => a.id - b.id);
const ambilKunci = async () => { const m = {}; (await getDocs(collection(db, 'kunci'))).docs.forEach(x => { m[x.data().id] = x.data().k; }); return m; };
const nilaiKlien = (d, c) => (c.tampilNilai && d.nilai !== undefined) ? { nilai: d.nilai, benar: d.benar, sebagian: d.sebagian, salah: d.salah, kosong: d.kosong } : {};
async function kosongkan(nama) {
  const s = await getDocs(collection(db, nama));
  for (let i = 0; i < s.docs.length; i += 400) { const b = writeBatch(db); s.docs.slice(i, i + 400).forEach(x => b.delete(x.ref)); await b.commit(); }
}
function hitung(bank, kunci, jw) {
  const c = { benar: 0, sebagian: 0, salah: 0, kosong: 0 }; let tot = 0;
  bank.forEach(q => {
    const k = kunci[q.id] || [], p = String(jw[q.id] || '').split(',').filter(Boolean);
    if (!p.length) { c.kosong++; return; }
    let b = 0, s = 0; p.forEach(x => { if (k.indexOf(x) !== -1) b++; else s++; });
    const sk = k.length ? Math.max(0, Math.min(1, (b - s) / k.length)) : 0; tot += sk;
    c[(b === k.length && s === 0) ? 'benar' : (sk > 0 ? 'sebagian' : 'salah')]++;
  });
  return Object.assign({ nilai: bank.length ? Math.round(tot / bank.length * 10000) / 100 : 0 }, c);
}
async function pesertaRef() { const u = auth.currentUser; if (!u) throw new Error('Sesi habis. Masuk lagi.'); return doc(db, 'peserta', u.uid); }
async function tolak(ref, sesi) {
  const d = (await getDoc(ref)).data() || {};
  if (d.status === 'Selesai') return { ok: true, selesai: true };
  if (d.deviceId && d.deviceId !== sesi) return KUNCI;
  return { ok: false, telat: true, pesan: 'Waktu ujian sudah habis.' };
}
let kodeOk = '';
async function guruMasuk(kode) {
  await siap;
  if (auth.currentUser && auth.currentUser.email === GURU && kodeOk === kode) return;
  try { await signInWithEmailAndPassword(auth, GURU, PW(kode)); }
  catch (e) {
    try { const c = await createUserWithEmailAndPassword(auth, GURU, PW(kode)); await setDoc(CFG, Object.assign({}, DEF, { guruUid: c.user.uid })); }
    catch (e2) { throw new Error('Kode guru salah.'); }
  }
  kodeOk = kode;
}
const G = async kode => { try { await guruMasuk(kode); return null; } catch (e) { return { ok: false, pesan: e.message }; } };

/* ---------- API siswa ---------- */
const API = {
  async login(nis, pw, sesi) {
    await siap; nis = String(nis).trim();
    if (!sesi) return { ok: false, pesan: 'Perangkat tidak dikenali. Muat ulang halaman.' };
    try { await signInWithEmailAndPassword(auth, EM(nis), PW(pw)); } catch (e) { return { ok: false, pesan: 'NIS atau password salah.' }; }
    const uid = auth.currentUser.uid, cfg = await getCfg();
    if (!cfg || !cfg.aktif) { await signOut(auth); return { ok: false, pesan: 'Ujian belum dibuka.' }; }
    const sd = (await getDoc(doc(db, 'siswa', nis))).data();
    if (!sd) { await signOut(auth); return { ok: false, pesan: 'Data siswa tidak ditemukan. Hubungi guru.' }; }
    const pRef = doc(db, 'peserta', uid); let d = (await getDoc(pRef)).data();
    if (d && d.status === 'Selesai') return Object.assign({ ok: true, selesai: true, nama: sd.nama }, nilaiKlien(d, cfg));
    if (d && sisaMs(d, cfg) < -GRACE * 1000) return { ok: true, selesai: true, nama: sd.nama };

    const bank = await ambilBank();
    if (!d) {
      if (!bank.length) return { ok: false, pesan: 'Soal belum tersedia.' };
      let ids = bank.map(q => q.id); if (cfg.acakSoal) ids = shuffle(ids);
      const opsi = {}; bank.forEach(q => { let k = Object.keys(q.opsi); if (cfg.acakOpsi) k = shuffle(k); opsi[q.id] = k; });
      await setDoc(pRef, { nis, nama: sd.nama, kelas: sd.kelas || '', mulai: serverTimestamp(), urutan: { ids, opsi }, jawaban: {}, ragu: {}, status: 'Mengerjakan', deviceId: sesi, lastSeen: serverTimestamp(), pelanggaran: 0, darurat: 0 });
      d = (await getDoc(pRef)).data();
    } else {
      const ls = d.lastSeen ? d.lastSeen.toMillis() : 0;
      if (d.deviceId && d.deviceId !== sesi && Date.now() - ls < STALE) return KUNCI;
      try { await updateDoc(pRef, { deviceId: sesi, lastSeen: serverTimestamp() }); } catch (e) { if (dn(e)) return KUNCI; throw e; }
    }
    const wM = {}; (await getDocs(collection(db, 'wacana'))).docs.forEach(x => { wM[x.id] = x.data().isi; });
    const byId = {}; bank.forEach(q => { byId[q.id] = q; });
    const soal = [];
    d.urutan.ids.forEach(id => {
      const q = byId[id]; if (!q) return;
      const ks = (d.urutan.opsi[id] || Object.keys(q.opsi)).filter(k => q.opsi[k] !== undefined);
      soal.push({ id, wacana: q.w ? (wM[q.w] || '') : '', multi: !!q.multi, teks: q.teks, opsi: ks.map(k => ({ key: k, teks: q.opsi[k] })) });
    });
    const ids = new Set(); (JSON.stringify(soal).match(/\[gambar:[^\]]+\]/g) || []).forEach(t => ids.add(t.slice(8, -1).trim()));
    await Promise.all([...ids].filter(i => !GAMBAR[i]).map(async i => { const s = await getDoc(doc(db, 'gambar', i)); if (s.exists()) GAMBAR[i] = s.data().data; }));
    return { ok: true, judul: cfg.judul, nama: sd.nama, sisaDetik: Math.max(0, Math.round(sisaMs(d, cfg) / 1000)), soal, jawaban: d.jawaban || {}, ragu: d.ragu || {}, mulai: d.mulai.toMillis(),
      batasPelanggaran: cfg.antiCurang ? cfg.batas : 0, antiCurang: cfg.antiCurang, pelanggaran: d.pelanggaran || 0 };
  },
  async simpan(nis, pw, jawaban, ragu, sesi) {
    const r = await pesertaRef();
    try { await updateDoc(r, { jawaban: bersihJawab(jawaban), ragu: bersihRagu(ragu), deviceId: sesi, lastSeen: serverTimestamp() }); return { ok: true }; }
    catch (e) { if (dn(e)) return tolak(r, sesi); throw e; }
  },
  async selesai(nis, pw, jawaban, ragu, sesi) {
    const r = await pesertaRef();
    try { await updateDoc(r, { jawaban: bersihJawab(jawaban), ragu: bersihRagu(ragu), status: 'Selesai', deviceId: sesi, lastSeen: serverTimestamp() }); return { ok: true }; }
    catch (e) { if (!dn(e)) throw e; const t = await tolak(r, sesi); return t.kunci ? t : { ok: true }; }
  },
  async catatPelanggaran(nis, pw, jenis, detik, waktu, sesi) {
    const r = await pesertaRef();
    try {
      await addDoc(collection(r, 'pelanggaran'), { jenis: String(jenis).slice(0, 80), detik: Math.max(0, Math.min(86400, Math.round(Number(detik) || 0))), t: serverTimestamp() });
      await updateDoc(r, { pelanggaran: increment(1) }); return { ok: true };
    } catch (e) { if (dn(e)) return { ok: true }; throw e; }
  },
  async ping(nis, pw, sesi) {
    const r = await pesertaRef(), c = await getCfg(), d = (await getDoc(r)).data();
    if (!d) return { ok: false };
    if (d.deviceId !== sesi) return KUNCI;
    if (d.status !== 'Selesai') await updateDoc(r, { lastSeen: serverTimestamp() }).catch(() => {});
    return { ok: true, selesai: d.status === 'Selesai', sisa: Math.max(0, Math.round(sisaMs(d, c) / 1000)) };
  },

  /* ---------- API guru ---------- */
  async cekKodeImpor(kode) { const e = await G(kode); if (e) return e; const c = await getCfg(); return { ok: true, judul: c.judul, cfg: c }; },
  async simpanConfig(kode, c) {
    const e = await G(kode); if (e) return e;
    await updateDoc(CFG, { durasi: c.durasi, batas: c.batas, aktif: !!c.aktif, acakSoal: !!c.acakSoal, acakOpsi: !!c.acakOpsi, tampilNilai: !!c.tampilNilai, antiCurang: !!c.antiCurang });
    return { ok: true };
  },
  async imporGambar(kode, arr) {
    const e = await G(kode); if (e) return e;
    const ids = [];
    for (const g of arr) {
      const data = 'data:' + (g.mime || 'image/jpeg') + ';base64,' + g.b64;
      if (data.length > 900000) return { ok: false, pesan: 'Ada gambar terlalu besar (maks ±650 KB). Kecilkan gambar di Word lalu coba lagi.' };
      const r = doc(collection(db, 'gambar')); await setDoc(r, { data }); ids.push(r.id);
    }
    return { ok: true, ids };
  },
  async imporForm() { return { ok: false, pesan: 'Impor Google Form belum tersedia di versi Firebase. Ekspor soal ke Word/Excel dulu, atau gunakan jembatan Apps Script.' }; },
  async imporSoal(kode, mapel, mode, soal) {
    const e = await G(kode); if (e) return e;
    if (!soal || !soal.length) return { ok: false, pesan: 'Tidak ada soal untuk disimpan.' };
    if ((await getDocs(query(collection(db, 'peserta'), limit(1)))).size) return { ok: false, pesan: 'Sudah ada peserta yang mengerjakan. Reset semua siswa di halaman Pantau sebelum mengubah soal.' };
    if (mode === 'ganti') { await kosongkan('soal'); await kosongkan('kunci'); await kosongkan('wacana'); }
    let no = (await getDocs(collection(db, 'soal'))).size; const kodeW = {};
    for (let i = 0; i < soal.length; i += 200) {
      const b = writeBatch(db);
      soal.slice(i, i + 200).forEach(q => {
        let kw = ''; const w = String(q.w || '').trim();
        if (w) { if (!kodeW[w]) { kodeW[w] = 'W' + Date.now().toString(36) + Object.keys(kodeW).length; b.set(doc(db, 'wacana', kodeW[w]), { isi: w }); } kw = kodeW[w]; }
        no++; const opsi = {};
        ['A', 'B', 'C', 'D', 'E'].forEach((h, j) => { const t = String((q.o || [])[j] || '').trim(); if (t) opsi[h] = t; });
        const k = String(q.k || '').toUpperCase().match(/[A-E]/g) || [];
        b.set(doc(db, 'soal', idDoc(no)), { id: no, w: kw, teks: String(q.t || '').trim(), opsi, multi: k.length > 1 });
        b.set(doc(db, 'kunci', idDoc(no)), { id: no, k: k.filter((x, j) => k.indexOf(x) === j).sort() });
      });
      await b.commit();
    }
    if (mapel) await updateDoc(CFG, { judul: mapel });
    return { ok: true, jumlah: soal.length };
  },
  async imporSiswa(kode, list) {
    const e = await G(kode); if (e) return e;
    const sa = getAuth(initializeApp(firebaseConfig, 'sec' + Date.now()));
    let baru = 0, lama = 0; const gagal = [];
    for (const r of list) {
      const nis = String(r.nis || '').trim(), pw = String(r.password || '').trim(); let uid;
      if (!nis || !pw) { gagal.push(nis || '(NIS kosong)'); continue; }
      try { uid = (await createUserWithEmailAndPassword(sa, EM(nis), PW(pw))).user.uid; baru++; }
      catch (x) {
        try { uid = (await signInWithEmailAndPassword(sa, EM(nis), PW(pw))).user.uid; lama++; }
        catch (y) { gagal.push(nis + ' (akun sudah ada dengan password lain)'); continue; }
      }
      await signOut(sa);
      await setDoc(doc(db, 'siswa', nis), { nama: String(r.nama || ''), kelas: String(r.kelas || ''), uid });
    }
    return { ok: true, baru, lama, gagal };
  },
  async dataPantau(kode) {
    const e = await G(kode); if (e) return e;
    const cfg = await getCfg(), [ss, ps] = await Promise.all([getDocs(collection(db, 'siswa')), getDocs(collection(db, 'peserta'))]);
    const P = {}; ps.docs.forEach(x => { P[x.data().nis] = { ref: x.ref, d: x.data() }; });
    let bank = null, kunci = null;
    // Penilaian dilakukan di sini (browser guru), karena kunci tidak boleh sampai ke siswa
    for (const nis of Object.keys(P)) {
      const { ref, d } = P[nis], habis = d.status === 'Mengerjakan' && sisaMs(d, cfg) < -GRACE * 1000;
      if ((d.status === 'Selesai' && d.nilai === undefined) || habis) {
        if (!bank) { bank = await ambilBank(); kunci = await ambilKunci(); }
        const h = hitung(bank, kunci, d.jawaban || {});
        await updateDoc(ref, Object.assign({ status: 'Selesai' }, h)); Object.assign(d, h, { status: 'Selesai' });
      }
    }
    const rows = ss.docs.map(x => {
      const s = x.data(), p = P[x.id] && P[x.id].d;
      const o = { nis: x.id, nama: s.nama, kelas: s.kelas || '', status: 'Belum masuk', terjawab: 0, total: 0, sisa: null, nilai: '', pelanggaran: 0 };
      if (p) {
        o.status = p.status === 'Selesai' ? 'Selesai' : 'Mengerjakan'; o.total = ((p.urutan || {}).ids || []).length;
        o.terjawab = Object.keys(p.jawaban || {}).length; o.pelanggaran = p.pelanggaran || 0;
        if (o.status === 'Mengerjakan') o.sisa = Math.max(0, Math.round(sisaMs(p, cfg) / 1000)); else o.nilai = p.nilai === undefined ? '' : p.nilai;
      }
      return o;
    });
    return { ok: true, judul: cfg.judul, aktif: cfg.aktif, batas: cfg.antiCurang ? cfg.batas : 0, waktu: new Date().toTimeString().slice(0, 8), rows };
  },
  async tambahWaktu(kode, nis, menit) {
    const e = await G(kode); if (e) return e;
    const sd = (await getDoc(doc(db, 'siswa', String(nis)))).data(); if (!sd) return { ok: false, pesan: 'Siswa tidak ditemukan.' };
    const r = doc(db, 'peserta', sd.uid), p = (await getDoc(r)).data();
    if (!p) return { ok: false, pesan: 'Siswa belum masuk ujian.' };
    if (p.status === 'Selesai') return { ok: false, pesan: 'Siswa sudah selesai.' };
    const m = Math.max(1, Math.min(180, Math.round(Number(menit)) || 0));
    await updateDoc(r, { mulai: Timestamp.fromMillis(p.mulai.toMillis() + m * 60000) });
    return { ok: true, pesan: 'Ditambah ' + m + ' menit.' };
  },
  async resetSiswa(kode, nis) {
    const e = await G(kode); if (e) return e;
    const sd = (await getDoc(doc(db, 'siswa', String(nis)))).data(); if (!sd) return { ok: false, pesan: 'Siswa tidak ditemukan.' };
    const r = doc(db, 'peserta', sd.uid);
    for (const x of (await getDocs(collection(r, 'pelanggaran'))).docs) await x.ref.constructor && (await import('https://www.gstatic.com/firebasejs/10.12.2/firebase-firestore.js')).deleteDoc(x.ref);
    await (await import('https://www.gstatic.com/firebasejs/10.12.2/firebase-firestore.js')).deleteDoc(r);
    return { ok: true };
  }
};

/* ---------- google.script.run ---------- */
function runner() {
  let ok = () => {}, ko = () => {};
  const p = new Proxy({}, { get(_, n) {
    if (n === 'withSuccessHandler') return f => { ok = f; return p; };
    if (n === 'withFailureHandler') return f => { ko = f; return p; };
    return (...a) => { Promise.resolve().then(() => API[n](...a)).then(r => { window.SYNC_OK = Date.now(); ok(r); }).catch(e => { console.error(e); ko(e); }); };
  } });
  return p;
}
window.google = { script: { run: new Proxy({}, { get(_, n) { return runner()[n]; } }) } };

/* Logout darurat: waktu tetap berjalan, jawaban tetap tersimpan. Dua kali pertama melepas kunci perangkat. */
window.logoutDarurat = async function () {
  try {
    const u = auth.currentUser;
    if (u) {
      const r = doc(db, 'peserta', u.uid), n = ((await getDoc(r)).data() || {}).darurat || 0;
      await updateDoc(r, n < 2 ? { darurat: increment(1), lastSeen: Timestamp.fromMillis(0) } : { darurat: increment(1) });
      await addDoc(collection(r, 'pelanggaran'), { jenis: 'Logout darurat', detik: 0, t: serverTimestamp() });
    }
  } catch (e) { /* tetap keluar walau jaringan mati */ }
  try { await signOut(auth); } finally { try { sessionStorage.clear(); } catch (e) {} location.reload(); }
};
