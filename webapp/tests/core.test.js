// node webapp/tests/core.test.js — test ตรรกะของ web ต้นแบบ (ไม่ต้องใช้เน็ต)
const FR = require('../core.js');
let pass = 0, fail = 0;
const ok = (cond, name, extra = '') => { if (cond) pass++; else { fail++; console.log('  ✗', name, extra); } };

// ---------- 1) KeywordExtractor: ประโยคทดสอบ (คาดหวังเฉพาะช่องที่ระบุ) ----------
const S = [
  ['ยายติดเตียง น้ำถึงเอว', { elders: 1, bedridden: 1, water: 3 }],
  ['มีเด็ก 2 คน กับผู้สูงอายุ 1 คน', { children: 2, elders: 1 }],
  ['ลูกสามคน น้ำถึงอกแล้ว', { children: 3, water: 4 }],
  ['ตาเป็นเบาหวาน ต้องฟอกไต', { elders: 1, diseases: ['เบาหวาน', 'ฟอกไต'] }],
  ['อยู่ทั้งหมด 5 คน น้ำถึงหลังคา', { totalPeople: 5, water: 5 }],
  ['ปู่กับย่าเดินไม่ได้', { elders: 2, cannotSelfHelp: 1 }],
  ['มีทารก 1 คน แม่ลูกอ่อน', { children: 2 }],
  ['คนแก่ 2 คน เป็นความดันกับหัวใจ', { elders: 2, diseases: ['ความดัน', 'โรคหัวใจ'] }],
  ['น้ำถึงเข่า ไม่มีคนป่วย', { water: 2, bedridden: 0 }],
  ['หลาน 4 คน กับยาย', { children: 4, elders: 1 }],
  ['ผู้ป่วยอัมพาตหนึ่งคน', { bedridden: 1 }],
  ['มีคนท้องแก่ ใกล้คลอด', { diseases: ['ตั้งครรภ์'] }],
  ['พ่อขาหักเดินไม่ไหว', { cannotSelfHelp: 1 }],
  ['ลูก 2 ขวบ หนึ่งคน', { children: 1 }],
  ['อยู่บ้านสีฟ้า ตรงข้ามวัดใหม่', { landmark: /บ้านสีฟ้า/ }],
  ['น้ำขึ้นถึงชั้นสองแล้ว มี 3 คน', { water: 4, totalPeople: 3 }],
  ['ยายใช้ออกซิเจนตลอด', { elders: 1, diseases: ['ต้องใช้ออกซิเจน'] }],
  ['มีเด็กเล็กสองคน หอบหืด', { children: 2, diseases: ['หอบหืด'] }],
  ['ตามหาคนช่วย น้ำถึงข้อเท้า', { elders: null, water: 1 }],
  ['คนตาบอด 1 คน', { cannotSelfHelp: 1 }],
  ['ย่าติดเตียง ปู่เป็นเบาหวาน หลานสองคน', { elders: 2, bedridden: 1, children: 2, diseases: ['เบาหวาน'] }],
  ['รวม 7 คน มีผู้สูงอายุ 3 คน', { totalPeople: 7, elders: 3 }],
  ['๒ คน น้ำถึงเอว', { water: 3 }],
  ['เด็ก ๓ คน', { children: 3 }],
  ['มีคนหมดสติ', { cannotSelfHelp: 1 }],
  ['น้ำถึงคอแล้ว ช่วยด้วย', { water: 4 }],
  ['ลูกเล็ก 1 คน กับคนชรา 1 คน', { children: 1, elders: 1 }],
  ['มีคนเป็นลมชัก', { diseases: ['ลมชัก'] }],
  ['อยู่คนเดียว', { elders: null, children: null }],
  ['ใช้รถเข็น น้ำถึงเอว', { cannotSelfHelp: 1, water: 3 }],
  ['ตายายสองคนอยู่บ้าน', { elders: 2 }],
  ['บ้านอยู่ใกล้โรงเรียน มีมะเร็ง', { diseases: ['มะเร็ง'], landmark: /ใกล้โรงเรียน/ }],
  ['เด็กสี่คน ผู้ใหญ่สองคน รวม 6 คน', { children: 4, totalPeople: 6 }],
  ['ผู้สูงอายุสองคนเดินไม่ได้', { elders: 2, cannotSelfHelp: 1 }],
  ['ลูกอ่อน 1 คน น้ำถึงอก', { children: 1, water: 4 }],
  ['คุณยายป่วยติดเตียง เป็นโรคไต', { elders: 1, bedridden: 1, diseases: ['โรคไต'] }],
  ['หลานสาม ยายหนึ่ง', { children: 3, elders: 1 }],
  ['ตาของฉันมองไม่เห็น', { elders: 1 }],
  ['ไม่มีใครป่วย น้ำถึงเข่า อยู่ 2 คน', { water: 2, totalPeople: 2 }],
  ['มีเด็กทารกและแม่ น้ำท่วมถึงเอว', { water: 3 }],
];
let fieldTotal = 0, fieldOk = 0;
for (const [txt, exp] of S) {
  const d = FR.validate(FR.keywordExtract(txt));
  for (const [k, v] of Object.entries(exp)) {
    fieldTotal++;
    let good;
    if (v instanceof RegExp) good = v.test(d[k]);
    else if (Array.isArray(v)) good = v.every(x => d.diseases.includes(x));
    else good = d[k] === v;
    if (good) fieldOk++; else console.log(`  · "${txt}" ${k}: ได้ ${JSON.stringify(d[k])} คาด ${JSON.stringify(v)}`);
  }
}
const acc = fieldOk / fieldTotal;
console.log(`KeywordExtractor: ${S.length} ประโยค · ช่องถูก ${fieldOk}/${fieldTotal} = ${(acc * 100).toFixed(1)}%`);
ok(S.length >= 40, 'ชุดทดสอบ ≥ 40 ประโยค');
ok(acc >= 0.85, 'ความแม่น ≥ 85%');
// ไม่เคยให้ค่าผิด schema
for (const [txt] of S) { const d = FR.validate(FR.keywordExtract(txt)); ok(['elders', 'children', 'bedridden', 'cannotSelfHelp', 'totalPeople', 'water'].every(k => d[k] === null || Number.isInteger(d[k])), 'schema ' + txt); }
ok(FR.validate({ elders: -3, children: 'สอง', water: 99 }).elders === null, 'validate: ค่าติดลบ → UNKNOWN');

// ---------- 2) PiiScrubber ----------
const P = [
  ['ชื่อสมชาย เบอร์ 081-234-5678 บ้านเลขที่ 12/3 ซอยวัดใหม่ ยายติดเตียง', ['สมชาย', '081', '12/3', 'วัดใหม่']],
  ['โทร 0812345678 นายสมศักดิ์อยู่หมู่ 4', ['0812345678', 'สมศักดิ์', 'หมู่ 4']],
  ['+66 81 234 5678 คุณมาลี', ['234 5678', 'มาลี']],
];
for (const [txt, gone] of P) { const s = FR.scrubPII(txt); ok(gone.every(g => !s.includes(g)), 'PII ' + txt, s); }
ok(FR.scrubPII('ยายติดเตียง น้ำถึงเอว').includes('ติดเตียง'), 'PII: ไม่ลบข้อมูลที่จำเป็น');

// ---------- 3) TriagePolicy v1 ----------
const t1 = FR.triage({ elders: 1, children: 0, bedridden: 1, cannotSelfHelp: 0, diseases: ['เบาหวาน'], totalPeople: 2, water: 3 });
ok(t1.priority === 'CRITICAL' && t1.score === 100 + 40 + 25 + 10, 'triage ติดเตียง = วิกฤต + คะแนนตามสูตร', JSON.stringify(t1));
// เคสตัวอย่าง 15.1a 205 คะแนน: ติดเตียงสูงอายุ 1 + เบาหวาน 1 + เด็ก 1 (รวม 3 คน) = 100+40+50+15 = 205
const t205 = FR.triage({ elders: 1, children: 1, bedridden: 1, cannotSelfHelp: 0, diseases: ['เบาหวาน'], totalPeople: 3, water: 3 });
ok(t205.score === 205 && t205.priority === 'CRITICAL', 'เคส 205 คะแนน = วิกฤต', t205.score);
const tU = FR.triage(FR.emptyDraft('manual'));
ok(tU.priority === 'HIGH' && tU.incomplete, 'ทุกช่อง UNKNOWN ⇒ อย่างน้อยเร่งด่วน');
const tN = FR.triage({ elders: 0, children: 0, bedridden: 0, cannotSelfHelp: 0, diseases: [], totalPeople: 1, water: 1 });
ok(tN.priority === 'NORMAL' && tN.score === 5, 'ไม่มีกลุ่มเสี่ยง = ทั่วไป');

// ---------- 4) geohash ----------
ok(FR.geohash(57.64911, 10.40744, 5) === 'u4pru', 'geohash ค่ามาตรฐาน');
ok(FR.neighbors9('w4rq8').length === 9, 'neighbors9 = 9 ช่อง');

(async () => {
  // ---------- 5) ExtractorChain 6 กรณี ----------
  const txt = 'ชื่อสมชาย 0812345678 ยายติดเตียง น้ำถึงเอว';
  const cases = [
    [{ consent: 'cloudA', online: true, nanoSupported: false }, 'cloud (mock)'],
    [{ consent: 'cloudC', online: true, nanoSupported: true }, 'cloud (mock)'],
    [{ consent: 'cloudA', online: false, nanoSupported: true }, 'nano (จำลอง)'],
    [{ consent: 'local', online: true, nanoSupported: true }, 'nano (จำลอง)'],
    [{ consent: 'local', online: true, nanoSupported: false }, 'keyword'],
    [{ consent: 'cloudA', online: true, nanoSupported: false, cloudDown: true }, 'keyword'],
  ];
  for (const [ctx, src] of cases) {
    const r = await FR.runChain({ ...ctx, text: txt }, { cloudDelayMs: 5 });
    ok(r.draft.source === src, `chain ${JSON.stringify(ctx)} → ${src}`, r.draft.source);
    if (r.cloudRequest) ok(!/\d+\.\d{3,}/.test(JSON.stringify(r.cloudRequest)), 'ไม่มีพิกัดใน request');
    if (ctx.consent === 'cloudC' && r.cloudRequest) ok(!r.cloudRequest.body.text.includes('สมชาย') && !r.cloudRequest.body.text.includes('0812345678'), 'ระดับ C ลบชื่อ/เบอร์');
  }
  const slow = await FR.runChain({ consent: 'cloudA', online: true, text: txt }, { cloudDelayMs: 200, timeoutMs: 50 });
  ok(slow.draft.source === 'keyword' && slow.trace.some(x => x.includes('ช้าเกิน')), 'คลาวด์ช้าเกิน timeout → ตกไปบนเครื่อง');
  const empty = await FR.runChain({ consent: 'cloudA', online: true, text: '' });
  ok(empty.draft.source === 'manual', 'ไม่มีข้อความ → กรอกเอง');

  // ---------- 6) การเข้ารหัส ----------
  const R1 = await FR.newKeyPair(), R2 = await FR.newKeyPair(), X = await FR.newKeyPair();
  const sealed = await FR.seal({ lat: 7.0086, lng: 100.4747, note: 'ยายติดเตียง' }, [R1, R2]);
  ok((await FR.open(sealed, R1)).lat === 7.0086, 'ผู้รับ 1 ถอดได้');
  ok((await FR.open(sealed, R2)).note === 'ยายติดเตียง', 'ผู้รับ 2 ถอดได้');
  let blocked = false; try { await FR.open(sealed, X); } catch { blocked = true; }
  ok(blocked, 'คนที่ไม่ใช่ผู้รับถอดไม่ได้');
  ok(!JSON.stringify(sealed).includes('7.0086') && !JSON.stringify(sealed).includes('ยาย'), 'ซองไม่มีพิกัด/ข้อความอ่านออก');
  // ปลอม keyId: ใส่กุญแจของ R1 ไว้ใต้ชื่อ X → ต้องถอดไม่ได้ (info ผูก keyId)
  const forged = { ...sealed, recipients: { [X.keyId]: sealed.recipients[R1.keyId] } };
  let forgedBlocked = false; try { await FR.open(forged, X); } catch { forgedBlocked = true; }
  ok(forgedBlocked, 'สลับ keyId แล้วถอดไม่ได้');

  // ---------- 7) cron: 24 ชม. / คลัง 90 วัน / ตำแหน่งกู้ภัยเก่า ----------
  const s = FR.newServer(); const A = await FR.newKeyPair(); A.keyId = 'archive-v1';
  const mk = async (id, archive) => {
    const sl = await FR.seal({ id }, archive ? [R1, A] : [R1]);
    (s.incidents.w4rq8 ||= {})[id] = { env: 1, suite: FR.SUITE, cell: 'w4rq8', createdAt: FR.now(s), expiresAt: FR.now(s) + FR.CASE_TTL_MS, ...sl };
  };
  await mk('keep', true); await mk('nokeep', false);
  s.rescuers.w4rq8 = { k1: { keyId: 'k1', pub: R1.pub, seenAt: FR.now(s) } };
  let rep = FR.runRetention(s);
  ok(rep.deleted === 0 && Object.keys(s.incidents.w4rq8).length === 2, 'ยังไม่หมดอายุ → ไม่ลบ');
  s.clockOffset += FR.CASE_TTL_MS + 60e3; rep = FR.runRetention(s);
  ok(rep.deleted === 2 && rep.archived === 1 && !s.incidents.w4rq8, 'ครบ 24 ชม. → ลบหมด · ย้ายเฉพาะเคสที่เลือกเก็บ');
  ok(Object.keys(s.archive.keep.recipients).join() === 'archive-v1', 'ซองในคลังเหลือแค่กุญแจคลัง');
  let rescuerBlocked = false; try { await FR.open(s.archive.keep, R1); } catch { rescuerBlocked = true; }
  ok(rescuerBlocked, 'กุญแจกู้ภัยเปิดซองในคลังไม่ได้');
  ok((await FR.open(s.archive.keep, A)).id === 'keep', 'กุญแจคลังเปิดได้');
  ok(!s.archive.nokeep, 'โหมดไม่เก็บ → ไม่มีในคลัง');
  ok(rep.rescuersRemoved === 1, 'ตำแหน่งกู้ภัยเก่ากว่า 30 นาทีถูกลบ');
  s.clockOffset += FR.ARCHIVE_RETENTION_DAYS * 864e5; rep = FR.runRetention(s);
  ok(rep.archivePurged === 1 && !Object.keys(s.archive).length, 'ครบ 90 วัน → ลบจากคลัง');

  console.log(`\nผลรวม: ผ่าน ${pass} · ไม่ผ่าน ${fail}`);
  process.exit(fail ? 1 : 0);
})();
