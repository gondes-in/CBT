const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require('@firebase/rules-unit-testing');
const { test, before, after, beforeEach } = require('node:test');
const fs = require('node:fs');

const PROJECT_ID = process.env.GCP_PROJECT || 'demo-no-project';
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8085').split(':');
const emulatorPort = parseInt(emulatorPortStr, 10);

const GURU_EMAIL = 'mtstsamaco@gmail.com';
const SAMPLE_UID = 's_0123456789abcdef01234567';

let testEnv;

before(async () => {
  const rules = fs.readFileSync('./firestore.rules', 'utf8');
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test('Only verified mtstsamaco@gmail.com can manage ujian, soal, wacana, gambar, and kunci', async () => {
  const guruCtx = testEnv.authenticatedContext('guru_1', {
    email: GURU_EMAIL,
    email_verified: true,
  });
  const unverifiedGuruCtx = testEnv.authenticatedContext('guru_unverified', {
    email: GURU_EMAIL,
    email_verified: false,
  });
  const otherCtx = testEnv.authenticatedContext('other_1', {
    email: 'other@gmail.com',
    email_verified: true,
  });
  const studentCtx = testEnv.unauthenticatedContext();

  const validUjian = {
    judul: 'TSAMACO V 2026 - Ke-NU-an [UJI]',
    mapel: 'Ke-NU-an',
    mapelId: 'ke-nu-an',
    bidang: 'agama',
    sumber: 'tsamaco',
    folder: 'TSAMACO 2026',
    durasi: 120,
    jumlahSoal: 1,
    skema: 'poin',
    poin: { benar: 3, salah: -1, kosong: 0 },
    acakSoal: true,
    acakOpsi: true,
    aktif: true,
    antiCurang: true,
    batas: 3,
    tampilNilai: true,
    petunjuk: ['Berdoalah sebelum mengerjakan.'],
    kunciTerverifikasi: false,
    pinDaruratHash: '',
    formUrl: '',
  };

  // Unverified email spoof attempt must FAIL
  await assertFails(
    unverifiedGuruCtx.firestore().doc('ujian/tsamaco-ke-nu-an').set(validUjian)
  );

  // Oversized folder (> 80 chars) must FAIL
  await assertFails(
    guruCtx.firestore().doc('ujian/tsamaco-ke-nu-an').set({
      ...validUjian,
      folder: 'F'.repeat(81),
    })
  );

  // Shadow field injection on ujian must FAIL
  await assertFails(
    guruCtx.firestore().doc('ujian/tsamaco-ke-nu-an').set({
      ...validUjian,
      ghostAdmin: true,
    })
  );

  await assertSucceeds(
    guruCtx.firestore().doc('ujian/tsamaco-ke-nu-an').set(validUjian)
  );

  await assertSucceeds(
    guruCtx.firestore().doc('ujian/tsamaco-ke-nu-an/soal/0001').set({
      no: 1,
      teks: 'Soal contoh',
      opsi: { A: '1', B: '2', C: '3', D: '4' },
      wacanaId: '',
      multi: false,
    })
  );

  await assertSucceeds(
    guruCtx.firestore().doc('ujian/tsamaco-ke-nu-an/wacana/w_1').set({
      isi: 'Teks bacaan',
    })
  );

  await assertSucceeds(
    guruCtx.firestore().doc('ujian/tsamaco-ke-nu-an/gambar/img_1').set({
      data: 'data:image/png;base64,iVBORw0KGgo=',
    })
  );

  await assertSucceeds(
    guruCtx.firestore().doc('kunci/tsamaco-ke-nu-an').set({
      k: { '1': ['C'] },
    })
  );

  // Guru can list all ujian and write cloudStatus/pusat
  await assertSucceeds(guruCtx.firestore().collection('ujian').get());
  await assertSucceeds(
    guruCtx.firestore().doc('cloudStatus/pusat').set({
      cloudReady: true,
      adminEmail: GURU_EMAIL,
      updatedAtMs: Date.now(),
    })
  );

  // Code-only Pengawas/Pembimbing (unauthenticated) CAN read cloudStatus/pusat & ujian list
  await assertSucceeds(studentCtx.firestore().doc('cloudStatus/pusat').get());
  await assertSucceeds(studentCtx.firestore().collection('ujian').get());
  await assertSucceeds(studentCtx.firestore().collection('ujian').where('aktif', '==', true).get());

  // Non-admin CANNOT write cloudStatus/pusat, create/delete ujian, or tamper Admin fields
  await assertFails(
    otherCtx.firestore().doc('cloudStatus/pusat').set({
      cloudReady: false,
      adminEmail: 'other@gmail.com',
      updatedAtMs: Date.now(),
    })
  );
  await assertFails(studentCtx.firestore().doc('ujian/tsamaco-ke-nu-an').update({ kunciTerverifikasi: true }));
  await assertFails(studentCtx.firestore().doc('ujian/tsamaco-ke-nu-an').update({ staffMessageText: 'Spoof' }));
  await assertFails(studentCtx.firestore().doc('ujian/tsamaco-ke-nu-an').delete());

  // Pengawas (without Gmail) CAN toggle aktif and update bounded exam settings
  await assertSucceeds(studentCtx.firestore().doc('ujian/tsamaco-ke-nu-an').update({ aktif: false }));
  await assertSucceeds(studentCtx.firestore().doc('ujian/tsamaco-ke-nu-an').update({ aktif: true, durasi: 90 }));

  // Student & other accounts must NEVER read kunci or closed exam questions
  await assertFails(studentCtx.firestore().doc('kunci/tsamaco-ke-nu-an').get());
  await assertFails(otherCtx.firestore().doc('kunci/tsamaco-ke-nu-an').get());
  await assertFails(unverifiedGuruCtx.firestore().doc('kunci/tsamaco-ke-nu-an').get());
  await assertSucceeds(studentCtx.firestore().doc('ujian/tsamaco-ke-nu-an').update({ aktif: false }));
  await assertFails(studentCtx.firestore().collection('ujian/tsamaco-ke-nu-an/soal').get());
  await assertSucceeds(guruCtx.firestore().collection('ujian/tsamaco-ke-nu-an/soal').get());

  // Removed email (kelasdokumen7@gmail.com) must no longer have Admin key or deletion access
  const removedAdminCtx = testEnv.authenticatedContext('admin_removed', {
    email: 'kelasdokumen7@gmail.com',
    email_verified: true,
  });
  await assertFails(removedAdminCtx.firestore().doc('kunci/tsamaco-ke-nu-an').get());
  await assertFails(removedAdminCtx.firestore().doc('ujian/tsamaco-ke-nu-an').delete());
});

test('Passwordless student can list open exam questions, start session, and update answers without tampering score', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.doc('ujian/tsamaco-ke-nu-an').set({
      judul: 'Ke-NU-an',
      mapel: 'Ke-NU-an',
      mapelId: 'ke-nu-an',
      bidang: 'agama',
      sumber: 'tsamaco',
      durasi: 120,
      jumlahSoal: 1,
      skema: 'poin',
      poin: { benar: 3, salah: -1, kosong: 0 },
      acakSoal: true,
      acakOpsi: true,
      aktif: true,
      antiCurang: true,
      batas: 3,
      tampilNilai: true,
      petunjuk: ['Mulai'],
      kunciTerverifikasi: false,
    });
    await adminDb.doc('ujian/tsamaco-ke-nu-an/soal/0001').set({
      no: 1,
      teks: 'Soal contoh',
      opsi: { A: '1', B: '2', C: '3', D: '4' },
      wacanaId: '',
      multi: false,
    });
    await adminDb.doc('ujian/tsamaco-ke-nu-an/wacana/w1').set({
      isi: 'Teks bacaan',
    });
  });

  const studentDb = testEnv.unauthenticatedContext().firestore();
  const guruDb = testEnv.authenticatedContext('guru_1', {
    email: GURU_EMAIL,
    email_verified: true,
  }).firestore();
  const past = new Date(Date.now() - 2000);
  const future = new Date(Date.now() + 60000);

  // Student can list soal & wacana on an open exam, and read own non-existent peserta doc
  await assertSucceeds(studentDb.collection('ujian/tsamaco-ke-nu-an/soal').get());
  await assertSucceeds(studentDb.collection('ujian/tsamaco-ke-nu-an/wacana').get());
  await assertSucceeds(studentDb.doc(`ujian/tsamaco-ke-nu-an/peserta/${SAMPLE_UID}`).get());

  // Code-only Pengawas & Pembimbing can list peserta for realtime monitoring
  await assertSucceeds(studentDb.collection('ujian/tsamaco-ke-nu-an/peserta').get());

  // Tampered future mulai timestamp must FAIL
  await assertFails(
    studentDb.doc(`ujian/tsamaco-ke-nu-an/peserta/${SAMPLE_UID}`).set({
      nama: 'Ahmad Fauzi',
      asalMadrasah: 'MTs Amtsilati Bangsri',
      mapelLogin: 'Ke-NU-an',
      mapel: 'Ke-NU-an',
      mulai: future,
      tambahMenit: 0,
      urutan: { ids: [1], opsi: { '1': ['A', 'B', 'C', 'D'] } },
      jawaban: {},
      ragu: {},
      deviceId: 'dev-1',
      lastSeenMs: Date.now(),
      pelanggaran: 0,
      darurat: 0,
      selesai: false,
    })
  );

  // Oversized asalMadrasah (> 80 chars) must FAIL
  await assertFails(
    studentDb.doc(`ujian/tsamaco-ke-nu-an/peserta/${SAMPLE_UID}`).set({
      nama: 'Ahmad Fauzi',
      asalMadrasah: 'M'.repeat(81),
      mapelLogin: 'Ke-NU-an',
      mapel: 'Ke-NU-an',
      mulai: past,
      tambahMenit: 0,
      urutan: { ids: [1], opsi: { '1': ['A', 'B', 'C', 'D'] } },
      jawaban: {},
      ragu: {},
      deviceId: 'dev-1',
      lastSeenMs: Date.now(),
      pelanggaran: 0,
      darurat: 0,
      selesai: false,
    })
  );

  await assertSucceeds(
    studentDb.doc(`ujian/tsamaco-ke-nu-an/peserta/${SAMPLE_UID}`).set({
      nama: 'Ahmad Fauzi',
      asalMadrasah: 'MTs Amtsilati Bangsri',
      mapelLogin: 'Ke-NU-an',
      mapel: 'Ke-NU-an',
      mulai: past,
      tambahMenit: 0,
      urutan: { ids: [1], opsi: { '1': ['A', 'B', 'C', 'D'] } },
      jawaban: {},
      ragu: {},
      deviceId: 'dev-1',
      lastSeenMs: Date.now(),
      pelanggaran: 0,
      darurat: 0,
      selesai: false,
    })
  );

  // Tampering with nilai must fail
  await assertFails(
    studentDb.doc(`ujian/tsamaco-ke-nu-an/peserta/${SAMPLE_UID}`).update({
      nilai: 150,
    })
  );

  // Valid answer update succeeds
  await assertSucceeds(
    studentDb.doc(`ujian/tsamaco-ke-nu-an/peserta/${SAMPLE_UID}`).update({
      jawaban: { '1': 'C' },
      deviceId: 'dev-1',
      lastSeenMs: Date.now(),
    })
  );

  // Code-only Pengawas can add extra time and release device lock, but cannot tamper scores or delete peserta
  await assertSucceeds(
    studentDb.doc(`ujian/tsamaco-ke-nu-an/peserta/${SAMPLE_UID}`).update({
      tambahMenit: 10,
    })
  );
  await assertSucceeds(
    studentDb.doc(`ujian/tsamaco-ke-nu-an/peserta/${SAMPLE_UID}`).update({
      deviceId: null,
      lastSeenMs: 0,
    })
  );
  await assertFails(
    studentDb.doc(`ujian/tsamaco-ke-nu-an/peserta/${SAMPLE_UID}`).delete()
  );

  // Admin can grade and finalize participant, plus release device lock
  await assertSucceeds(
    guruDb.doc(`ujian/tsamaco-ke-nu-an/peserta/${SAMPLE_UID}`).update({
      selesai: true,
      nilai: 3,
      maks: 3,
      persen: 100,
      benar: 1,
      sebagian: 0,
      salah: 0,
      kosong: 0,
      selesaiPada: past,
    })
  );

  // After selesai == true, student cannot overwrite answers anymore
  await assertFails(
    studentDb.doc(`ujian/tsamaco-ke-nu-an/peserta/${SAMPLE_UID}`).update({
      jawaban: { '1': 'A' },
    })
  );

  // Violation create & list succeed for monitoring; delete only for Admin
  await assertSucceeds(
    studentDb.collection(`ujian/tsamaco-ke-nu-an/peserta/${SAMPLE_UID}/pelanggaran`).add({
      jenis: 'Meninggalkan aplikasi ujian',
      detik: 4,
      t: past,
    })
  );
  await assertSucceeds(studentDb.collection(`ujian/tsamaco-ke-nu-an/peserta/${SAMPLE_UID}/pelanggaran`).get());
  await assertSucceeds(guruDb.collection(`ujian/tsamaco-ke-nu-an/peserta/${SAMPLE_UID}/pelanggaran`).get());
});

test('Students can create immutable link-/qr- stubs and log participants while Admin retains edit/delete control', async () => {
  const studentDb = testEnv.unauthenticatedContext().firestore();
  const guruDb = testEnv.authenticatedContext('guru_1', {
    email: GURU_EMAIL,
    email_verified: true,
  }).firestore();

  const stubId = 'link-0123456789';
  const qrId = 'qr-abcdef0123';
  const validStub = {
    judul: 'Google Form (docs.google.com)',
    mapel: 'Soal Link',
    mapelId: 'form',
    bidang: 'form',
    sumber: 'form',
    folder: 'Soal Link',
    durasi: 90,
    jumlahSoal: 0,
    skema: 'persen',
    poin: { benar: 3, salah: -1, kosong: 0 },
    acakSoal: true,
    acakOpsi: true,
    aktif: true,
    antiCurang: true,
    batas: 3,
    tampilNilai: true,
    petunjuk: ['Berdoalah sebelum mengerjakan.'],
    kunciTerverifikasi: true,
    pinDaruratHash: '',
    formUrl: 'https://docs.google.com/forms/d/e/sample123/viewform',
  };

  // Reading non-existent link-/qr- stub is allowed so client can check before creating
  await assertSucceeds(studentDb.doc(`ujian/${stubId}`).get());

  // Creating invalid non-stub ID or non-form stub or empty URL must FAIL
  await assertFails(studentDb.doc('ujian/fake-exam').set(validStub));
  await assertFails(studentDb.doc(`ujian/${stubId}`).set({ ...validStub, bidang: 'agama' }));
  await assertFails(studentDb.doc(`ujian/${stubId}`).set({ ...validStub, jumlahSoal: 10 }));
  await assertFails(studentDb.doc(`ujian/${stubId}`).set({ ...validStub, aktif: false }));
  await assertFails(studentDb.doc(`ujian/${stubId}`).set({ ...validStub, formUrl: 'javascript:alert(1)' }));

  // Valid link- and qr- stub creation succeeds for unauthenticated students
  await assertSucceeds(studentDb.doc(`ujian/${stubId}`).set(validStub));
  await assertSucceeds(studentDb.doc(`ujian/${qrId}`).set({ ...validStub, folder: 'QR Ujian', mapel: 'Ujian QR' }));

  // Students cannot update or delete the stub after creation
  await assertFails(studentDb.doc(`ujian/${stubId}`).update({ aktif: false }));
  await assertFails(studentDb.doc(`ujian/${stubId}`).delete());

  // Student can register participant under the stub; Admin can list, update, and delete
  const past = new Date(Date.now() - 10_000);
  await assertSucceeds(
    studentDb.doc(`ujian/${stubId}/peserta/${SAMPLE_UID}`).set({
      nama: 'Ahmad Fauzi',
      asalMadrasah: 'MTs TSAMACO',
      mapelLogin: 'Link',
      mapel: 'Soal Link',
      mulai: past,
      tambahMenit: 0,
      urutan: { ids: [], opsi: {} },
      jawaban: {},
      ragu: {},
      deviceId: 'dev-1',
      lastSeenMs: Date.now(),
      pelanggaran: 0,
      darurat: 0,
      selesai: false,
    })
  );
  await assertSucceeds(guruDb.collection(`ujian/${stubId}/peserta`).get());
  await assertSucceeds(guruDb.doc(`ujian/${stubId}`).update({ aktif: false }));
  await assertSucceeds(guruDb.doc(`ujian/${stubId}`).delete());
});

test('Pengawas can send Pengawas-prefixed messages and log to pesanLog while only Admin can read or delete pesanLog', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.doc('ujian/tsamaco-matematika').set({
      judul: 'Matematika',
      mapel: 'Matematika',
      mapelId: 'matematika',
      bidang: 'sains',
      sumber: 'tsamaco',
      durasi: 90,
      jumlahSoal: 1,
      skema: 'poin',
      poin: { benar: 3, salah: -1, kosong: 0 },
      acakSoal: true,
      acakOpsi: true,
      aktif: true,
      antiCurang: true,
      batas: 3,
      tampilNilai: true,
      petunjuk: ['Mulai'],
      kunciTerverifikasi: true,
    });
    await adminDb.doc(`ujian/tsamaco-matematika/peserta/${SAMPLE_UID}`).set({
      nama: 'Siti Aisyah',
      asalMadrasah: 'MTs TSAMACO',
      mapelLogin: 'Matematika',
      mapel: 'Matematika',
      mulai: new Date(Date.now() - 5000),
      tambahMenit: 0,
      urutan: { ids: [1], opsi: { '1': ['A', 'B', 'C', 'D'] } },
      jawaban: {},
      ragu: {},
      deviceId: 'dev-1',
      lastSeenMs: Date.now(),
      pelanggaran: 0,
      darurat: 0,
      selesai: false,
      adminMessageNonce: 0,
    });
  });

  const pengawasDb = testEnv.unauthenticatedContext().firestore();
  const guruDb = testEnv.authenticatedContext('guru_1', {
    email: GURU_EMAIL,
    email_verified: true,
  }).firestore();
  const otherDb = testEnv.authenticatedContext('other_1', {
    email: 'other@gmail.com',
    email_verified: true,
  }).firestore();

  // Valid Pengawas message update succeeds
  await assertSucceeds(
    pengawasDb.doc(`ujian/tsamaco-matematika/peserta/${SAMPLE_UID}`).update({
      adminMessageText: 'Waktu tersisa 10 menit, silakan periksa jawaban.',
      adminMessageSender: 'Pengawas (Matematika)',
      adminMessageAtMs: Date.now(),
      adminMessageNonce: 1,
    })
  );

  // Spoofing Admin sender prefix or skipping nonce or tampering score MUST fail
  await assertFails(
    pengawasDb.doc(`ujian/tsamaco-matematika/peserta/${SAMPLE_UID}`).update({
      adminMessageText: 'Pesan palsu',
      adminMessageSender: 'Admin CBT',
      adminMessageAtMs: Date.now(),
      adminMessageNonce: 2,
    })
  );
  await assertFails(
    pengawasDb.doc(`ujian/tsamaco-matematika/peserta/${SAMPLE_UID}`).update({
      adminMessageText: 'Loncat nonce',
      adminMessageSender: 'Pengawas (Matematika)',
      adminMessageAtMs: Date.now(),
      adminMessageNonce: 5,
    })
  );
  await assertFails(
    pengawasDb.doc(`ujian/tsamaco-matematika/peserta/${SAMPLE_UID}`).update({
      adminMessageText: 'Bonus',
      adminMessageSender: 'Pengawas (Matematika)',
      adminMessageAtMs: Date.now(),
      adminMessageNonce: 2,
      nilai: 100,
    })
  );

  const validPengawasLog = {
    senderRole: 'Pengawas',
    senderLabel: 'Pengawas (A1B2) • Matematika',
    senderDeviceId: 'dev-pengawas-1',
    targetType: 'individu',
    targetUid: SAMPLE_UID,
    targetNama: 'Siti Aisyah',
    text: '1.A 2.B 3.C',
    sentAtMs: Date.now(),
    suspectedKeyLeak: true,
    leakReasons: ['Format kunci bernomor (1.A, 2.B, 3.C)'],
    blocked: true,
  };

  // Forged Admin role log creation by unauthenticated client MUST fail
  await assertFails(
    pengawasDb.doc('ujian/tsamaco-matematika/pesanLog/log_forged').set({
      ...validPengawasLog,
      senderRole: 'Admin',
    })
  );

  // Valid Pengawas audit log create succeeds
  await assertSucceeds(
    pengawasDb.doc('ujian/tsamaco-matematika/pesanLog/log_1').set(validPengawasLog)
  );

  // Pengawas and other users CANNOT read, list, update, or delete pesanLog
  await assertFails(pengawasDb.doc('ujian/tsamaco-matematika/pesanLog/log_1').get());
  await assertFails(pengawasDb.collection('ujian/tsamaco-matematika/pesanLog').get());
  await assertFails(otherDb.collection('ujian/tsamaco-matematika/pesanLog').get());
  await assertFails(
    pengawasDb.doc('ujian/tsamaco-matematika/pesanLog/log_1').update({ blocked: false })
  );
  await assertFails(pengawasDb.doc('ujian/tsamaco-matematika/pesanLog/log_1').delete());

  // Admin CAN read, list, and delete pesanLog (but audit entries remain immutable against update)
  await assertSucceeds(guruDb.doc('ujian/tsamaco-matematika/pesanLog/log_1').get());
  await assertSucceeds(guruDb.collection('ujian/tsamaco-matematika/pesanLog').get());
  await assertFails(
    guruDb.doc('ujian/tsamaco-matematika/pesanLog/log_1').update({ blocked: false })
  );
  await assertSucceeds(guruDb.doc('ujian/tsamaco-matematika/pesanLog/log_1').delete());
});


