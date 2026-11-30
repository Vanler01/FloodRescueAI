/* FloodRescue AI — web prototype (W0) · core logic
 * ใช้ได้ทั้งในเบราว์เซอร์ (window.FR) และ node (require) เพื่อเขียน test
 * ไม่มีการส่งข้อมูลออกนอกเครื่อง: "เซิร์ฟเวอร์" เป็นอ็อบเจ็กต์จำลองในหน่วยความจำ
 */
(function (root) {
  'use strict';
  const subtle = (root.crypto || globalThis.crypto).subtle;
  const cryptoObj = root.crypto || globalThis.crypto;

  // ---------------- ค่าคงที่ ----------------
  const POLICY_VERSION = 1;
  const CASE_TTL_MS = 24 * 3600e3;                 // ซองในฐานข้อมูลช่วงเกิดเหตุ
  const ARCHIVE_RETENTION_DAYS = 90;               // ต้องตรวจกฎหมายก่อนใช้จริง
  const RESCUER_STALE_MS = 30 * 60e3;
  const CLOUD_TIMEOUT_MS = 4000;
  const MAX_RECIPIENTS = 30;

  // ---------------- ตัวเลขไทย ----------------
  const THAI_NUM = { 'หนึ่ง': 1, 'สอง': 2, 'สาม': 3, 'สี่': 4, 'ห้า': 5, 'หก': 6, 'เจ็ด': 7, 'แปด': 8, 'เก้า': 9, 'สิบ': 10 };
  const NUM_RE = '([0-9๐-๙]+|หนึ่ง|สอง|สาม|สี่|ห้า|หก|เจ็ด|แปด|เก้า|สิบ)';
  function toNum(s) {
    if (s == null) return null;
    if (THAI_NUM[s] != null) return THAI_NUM[s];
    const d = s.replace(/[๐-๙]/g, c => String(c.charCodeAt(0) - 0x0E50));
    const n = parseInt(d, 10);
    return Number.isFinite(n) ? n : null;
  }

  // ---------------- KeywordExtractor (บนเครื่อง ใช้ได้ทุกเครื่อง) ----------------
  const GROUPS = {
    elders: ['ผู้สูงอายุ', 'คนแก่', 'คนชรา', 'ผู้เฒ่า', 'ยาย', 'ย่า', 'ปู่', 'ทวด', 'ตา(?![มยกงนบดลวหสค])'],
    children: ['ทารก', 'เด็กอ่อน', 'เด็กเล็ก', 'ลูกอ่อน', 'ลูกเล็ก', 'เด็ก', 'ลูก', 'หลาน'],
  };
  const BEDRIDDEN = /ติดเตียง|อัมพาต|ลุกไม่ได้|ลุกไม่ไหว/;
  const CANNOT_SELF_HELP = /เดินไม่ได้|เดินไม่ไหว|ช่วยตัวเองไม่ได้|รถเข็น|พิการ|ขาหัก|บาดเจ็บ|ตาบอด|หมดสติ|ไม่รู้สึกตัว|หายใจไม่ออก|จมน้ำ/;
  const DISEASES = [
    ['เบาหวาน', 'เบาหวาน'], ['ความดัน', 'ความดัน'], ['หัวใจ', 'โรคหัวใจ'], ['ฟอกไต', 'ฟอกไต'],
    ['หอบหืด|หอบ', 'หอบหืด'], ['มะเร็ง', 'มะเร็ง'], ['ลมชัก', 'ลมชัก'], ['ตั้งครรภ์|ท้องแก่|คนท้อง', 'ตั้งครรภ์'],
    ['ออกซิเจน', 'ต้องใช้ออกซิเจน'], ['ไตวาย|โรคไต', 'โรคไต'],
  ];
  const WATER = [
    [/หลังคา/, 5, 'ถึงหลังคา'], [/ชั้น\s*(2|สอง)|ชั้นบน/, 4, 'ท่วมชั้นล่างมิด'], [/ถึงคอ|ระดับคอ/, 4, 'ถึงคอ'],
    [/ถึงอก|ระดับอก|อก/, 4, 'ถึงอก'], [/เอว/, 3, 'ถึงเอว'], [/เข่า/, 2, 'ถึงเข่า'], [/ข้อเท้า|ตาตุ่ม/, 1, 'ถึงข้อเท้า'],
  ];

  function countGroup(text, words) {
    // คืน {count, matched} — ตัวเลขที่อยู่ติดคำ (ก่อน/หลัง) ใช้เป็นจำนวน ถ้าไม่มีนับ 1 ต่อคำที่เจอ
    let count = 0, matched = false, used = text;
    for (const w of words) {
      const after = new RegExp(`(${w})\\s*${NUM_RE}\\s*(คน)?(?!\\s*(ขวบ|ปี|เดือน))`, 'g');
      const before = new RegExp(`${NUM_RE}\\s*(คน)?\\s*(${w})`, 'g');
      used = used.replace(after, (m, word, n) => { count += toNum(n) || 1; matched = true; return ' '.repeat(m.length); });
      used = used.replace(before, (m, n) => { count += toNum(n) || 1; matched = true; return ' '.repeat(m.length); });
      used = used.replace(new RegExp(w, 'g'), m => { count += 1; matched = true; return ' '.repeat(m.length); });
    }
    return { count, matched };
  }

  const UNKNOWN = null;
  function emptyDraft(source) {
    return { elders: UNKNOWN, children: UNKNOWN, bedridden: UNKNOWN, cannotSelfHelp: UNKNOWN,
             diseases: [], totalPeople: UNKNOWN, totalIsEstimate: false, water: UNKNOWN, waterLabel: '',
             landmark: '', source };
  }

  function keywordExtract(text) {
    const t = (text || '').trim();
    const d = emptyDraft('keyword');
    if (!t) return d;
    const e = countGroup(t, GROUPS.elders); if (e.matched) d.elders = e.count;
    const c = countGroup(t, GROUPS.children); if (c.matched) d.children = c.count;
    if (BEDRIDDEN.test(t)) d.bedridden = Math.max(1, (t.match(new RegExp(NUM_RE + '\\s*คน\\s*(ติดเตียง)')) || [])[1] ? toNum(t.match(new RegExp(NUM_RE + '\\s*คน\\s*ติดเตียง'))[1]) : 1);
    else d.bedridden = 0;
    d.cannotSelfHelp = CANNOT_SELF_HELP.test(t) ? 1 : 0;
    for (const [re, label] of DISEASES) if (new RegExp(re).test(t) && !d.diseases.includes(label)) d.diseases.push(label);
    for (const [re, lvl, label] of WATER) if (re.test(t)) { d.water = lvl; d.waterLabel = label; break; }
    const tot = t.match(new RegExp(`(ทั้งหมด|รวม|อยู่|มี)\\s*${NUM_RE}\\s*คน`));
    const identified = (d.elders || 0) + (d.children || 0);
    if (tot) d.totalPeople = toNum(tot[2]);
    else if (identified > 0) { d.totalPeople = identified + 1; d.totalIsEstimate = true; } // + ผู้พูด
    const lm = t.match(/(ตรงข้าม|ข้างๆ|ข้าง|ใกล้|หน้า|หลัง|ติดกับ)\s*([^\s,.]{2,30})/);
    const house = t.match(/บ้าน(สี[^\s,.]{1,10}|[^\s,.]*ชั้น[^\s,.]{0,6})/);
    d.landmark = [house && house[0], lm && lm[0]].filter(Boolean).join(' · ');
    return d;
  }

  // ---------------- PiiScrubber (ระดับ C) ----------------
  function scrubPII(text) {
    return (text || '')
      .replace(/(\+66|0)[\s-]?\d{1,2}[\s-]?\d{3}[\s-]?\d{3,4}/g, '[เบอร์]')
      .replace(/(บ้านเลขที่|เลขที่)\s*[0-9๐-๙\/-]+/g, '[บ้านเลขที่]')
      .replace(/(ซอย|ซ\.)\s*[^\s,]+/g, '[ซอย]')
      .replace(/(หมู่|ม\.)\s*[0-9๐-๙]+/g, '[หมู่]')
      .replace(/(ชื่อ|นางสาว|นาง|นาย|ด\.ช\.|ด\.ญ\.|คุณ)\s*[ก-๙A-Za-z]+/g, '[ชื่อ]');
  }

  // ---------------- ExtractorChain ----------------
  // ctx: {consent:'local'|'cloudC'|'cloudA', online, nanoSupported, cloudDown, text}
  // คืน {draft, trace[], cloudRequest|null}
  async function runChain(ctx, opts = {}) {
    const trace = [];
    const text = (ctx.text || '').trim();
    let cloudRequest = null;
    if (!text) {
      trace.push('ไม่มีข้อความ → ใช้ปุ่มลัด/กรอกเอง (NoAi: ช่องที่ไม่รู้ = UNKNOWN)');
      return { draft: emptyDraft('manual'), trace, cloudRequest };
    }
    if (ctx.consent !== 'local' && ctx.online) {
      const payload = ctx.consent === 'cloudC' ? scrubPII(text) : text;
      cloudRequest = { url: 'worker.example/extract (mock)', body: { text: payload, schema: 'incident/1' } };
      trace.push(`ผู้ใช้ยินยอม AI คลาวด์ (${ctx.consent === 'cloudC' ? 'C ลบข้อมูลส่วนตัว' : 'A เต็ม'}) + มีเน็ต → เรียก CloudLlmExtractor (mock)`);
      try {
        const draft = await withTimeout(mockCloud(payload, ctx.cloudDown, opts.cloudDelayMs ?? 900), opts.timeoutMs ?? CLOUD_TIMEOUT_MS);
        trace.push('คลาวด์ตอบทันเวลา → ใช้ผลนี้ (ผ่าน schema validation)');
        return { draft: validate(draft), trace, cloudRequest };
      } catch (err) {
        trace.push(`คลาวด์${err.message === 'timeout' ? 'ช้าเกิน 4 วิ' : 'ล่ม'} → ตกไปทางบนเครื่อง`);
      }
    } else if (ctx.consent !== 'local') {
      trace.push('ยินยอมคลาวด์ แต่ไม่มีเน็ต → ทางบนเครื่อง');
    } else {
      trace.push('ผู้ใช้เลือก "ใช้แค่ในเครื่อง" → ทางบนเครื่อง');
    }
    if (ctx.nanoSupported) {
      trace.push('เครื่องรองรับ Gemini Nano → ใช้ Nano (จำลอง)');
      const d = keywordExtract(text); d.source = 'nano (จำลอง)';
      return { draft: validate(d), trace, cloudRequest };
    }
    trace.push('เครื่องไม่รองรับ Nano → KeywordExtractor (พจนานุกรมไทย)');
    return { draft: validate(keywordExtract(text)), trace, cloudRequest };
  }
  function withTimeout(p, ms) {
    return new Promise((res, rej) => { const t = setTimeout(() => rej(new Error('timeout')), ms); p.then(v => { clearTimeout(t); res(v); }, e => { clearTimeout(t); rej(e); }); });
  }
  function mockCloud(text, down, delay) {
    return new Promise((res, rej) => setTimeout(() => {
      if (down) return rej(new Error('down'));
      const d = keywordExtract(text); d.source = 'cloud (mock)'; res(d);
    }, delay));
  }
  // schema validation: ค่าผิดรูปแบบ → UNKNOWN
  function validate(d) {
    const out = emptyDraft(d && d.source || 'unknown');
    if (!d || typeof d !== 'object') return out;
    for (const k of ['elders', 'children', 'bedridden', 'cannotSelfHelp', 'totalPeople', 'water']) {
      const v = d[k];
      out[k] = (Number.isInteger(v) && v >= 0 && v <= 50) ? v : UNKNOWN;
    }
    out.diseases = Array.isArray(d.diseases) ? d.diseases.filter(x => typeof x === 'string').slice(0, 10) : [];
    out.totalIsEstimate = !!d.totalIsEstimate;
    out.waterLabel = typeof d.waterLabel === 'string' ? d.waterLabel : '';
    out.landmark = typeof d.landmark === 'string' ? d.landmark.slice(0, 120) : '';
    return out;
  }

  // ---------------- TriagePolicy v1 = สูตร 15.1a + กฎ UNKNOWN ----------------
  const PRIORITY = {
    CRITICAL: { level: 4, label: 'วิกฤตสีแดง (ด่วนที่สุด)', color: '#D32F2F' },
    HIGH: { level: 3, label: 'เร่งด่วนสีส้ม', color: '#F57C00' },
    MEDIUM: { level: 2, label: 'เฝ้าระวังสีเหลือง', color: '#FBC02D' },
    NORMAL: { level: 1, label: 'ทั่วไปสีเขียว', color: '#388E3C' },
  };
  function triage(d) {
    const n = v => (v == null ? 0 : v);
    const bed = n(d.bedridden), cant = n(d.cannotSelfHelp), chronic = d.diseases.length;
    const vulnerable = n(d.elders) + n(d.children);
    const total = Math.max(n(d.totalPeople), bed, vulnerable, 1);
    // สูตรเดิมของ TriageCalculator.evaluateLocation (15.1a) แต่ใช้จำนวนแทนรายชื่อ
    const score = bed * 100 + cant * 70 + chronic * 40 + vulnerable * 25 + total * 5;
    let p = bed >= 1 || cant >= 1 ? 'CRITICAL'
      : chronic >= 1 || vulnerable >= 2 ? 'HIGH'
      : vulnerable === 1 || total >= 4 ? 'MEDIUM' : 'NORMAL';
    const keyUnknown = ['bedridden', 'cannotSelfHelp', 'elders', 'children'].filter(k => d[k] == null);
    const incomplete = keyUnknown.length > 0;
    if (incomplete && PRIORITY[p].level < PRIORITY.HIGH.level) p = 'HIGH'; // กฎ UNKNOWN: ขั้นต่ำ "เร่งด่วน"
    const eq = [`เสื้อชูชีพ ${total} ตัว`, 'น้ำดื่มและอาหารยังชีพ'];
    if (bed >= 1) { eq.push(`เปลสนามเคลื่อนย้ายผู้ป่วยติดเตียง (${bed} เตียง)`); eq.push('ทีมแพทย์ฉุกเฉิน / เรือท้องแบนขนาดใหญ่'); }
    else if (cant >= 1) eq.push(`อุปกรณ์พยุงตัวและเจ้าหน้าที่ช่วยพยุง (${cant} คน)`);
    if (chronic >= 1) eq.push(`เวชภัณฑ์/ยาประจำตัว (${d.diseases.join(', ')})`);
    if (n(d.children) >= 1) eq.push('ชูชีพเด็กเล็กและนม/อาหารเด็ก');
    return { priority: p, ...PRIORITY[p], score, total, incomplete, equipment: eq, policy: 'triage-v1' };
  }

  // ---------------- geohash ----------------
  const B32 = '0123456789bcdefghjkmnpqrstuvwxyz';
  function geohash(lat, lng, prec = 5) {
    let latR = [-90, 90], lngR = [-180, 180], hash = '', bit = 0, ch = 0, even = true;
    while (hash.length < prec) {
      const r = even ? lngR : latR, v = even ? lng : lat, mid = (r[0] + r[1]) / 2;
      if (v >= mid) { ch = (ch << 1) | 1; r[0] = mid; } else { ch = ch << 1; r[1] = mid; }
      even = !even;
      if (++bit === 5) { hash += B32[ch]; bit = 0; ch = 0; }
    }
    return hash;
  }
  function decodeCenter(hash) {
    let latR = [-90, 90], lngR = [-180, 180], even = true;
    for (const c of hash) { const v = B32.indexOf(c); for (let b = 4; b >= 0; b--) { const r = even ? lngR : latR; const mid = (r[0] + r[1]) / 2; if ((v >> b) & 1) r[0] = mid; else r[1] = mid; even = !even; } }
    return { lat: (latR[0] + latR[1]) / 2, lng: (lngR[0] + lngR[1]) / 2, dLat: latR[1] - latR[0], dLng: lngR[1] - lngR[0] };
  }
  function neighbors9(hash) {
    const c = decodeCenter(hash), out = new Set();
    for (const a of [-1, 0, 1]) for (const b of [-1, 0, 1]) out.add(geohash(c.lat + a * c.dLat, c.lng + b * c.dLng, hash.length));
    return [...out];
  }

  // ---------------- การเข้ารหัส (แบบ HPKE: ECDH P-256 + HKDF-SHA256 + AES-256-GCM) ----------------
  // แอปจริงใช้ Tink HPKE (X25519) · เว็บต้นแบบใช้ P-256 เพราะเบราว์เซอร์รองรับทุกตัว
  const SUITE = 'demo-ecdh-p256-hkdfsha256-aes256gcm';
  const enc = new TextEncoder(), dec = new TextDecoder();
  const b64 = buf => { const a = new Uint8Array(buf); let s = ''; for (const x of a) s += String.fromCharCode(x); return (root.btoa || (x => Buffer.from(x, 'binary').toString('base64')))(s); };
  const unb64 = s => Uint8Array.from((root.atob || (x => Buffer.from(x, 'base64').toString('binary')))(s), c => c.charCodeAt(0));
  async function newKeyPair() {
    const kp = await subtle.generateKey({ name: 'ECDH', namedCurve: 'P-256' }, false, ['deriveBits']);
    const pubRaw = await subtle.exportKey('raw', kp.publicKey);
    const fp = b64(await subtle.digest('SHA-256', pubRaw)).replace(/[^A-Za-z0-9]/g, '').slice(0, 8);
    return { privateKey: kp.privateKey, pub: b64(pubRaw), keyId: fp };
  }
  async function wrapKeyFor(pubB64, keyId, rawDek) {
    const recip = await subtle.importKey('raw', unb64(pubB64), { name: 'ECDH', namedCurve: 'P-256' }, false, []);
    const eph = await subtle.generateKey({ name: 'ECDH', namedCurve: 'P-256' }, true, ['deriveBits']);
    const shared = await subtle.deriveBits({ name: 'ECDH', public: recip }, eph.privateKey, 256);
    const hk = await subtle.importKey('raw', shared, 'HKDF', false, ['deriveKey']);
    const kek = await subtle.deriveKey({ name: 'HKDF', hash: 'SHA-256', salt: new Uint8Array(32), info: enc.encode('FR-wrap-v1|' + keyId) }, hk, { name: 'AES-GCM', length: 256 }, false, ['encrypt']);
    const iv = cryptoObj.getRandomValues(new Uint8Array(12));
    const w = await subtle.encrypt({ name: 'AES-GCM', iv }, kek, rawDek);
    return { enc: b64(await subtle.exportKey('raw', eph.publicKey)), iv: b64(iv), w: b64(w) };
  }
  async function unwrapKey(entry, keyPair) {
    const ephPub = await subtle.importKey('raw', unb64(entry.enc), { name: 'ECDH', namedCurve: 'P-256' }, false, []);
    const shared = await subtle.deriveBits({ name: 'ECDH', public: ephPub }, keyPair.privateKey, 256);
    const hk = await subtle.importKey('raw', shared, 'HKDF', false, ['deriveKey']);
    const kek = await subtle.deriveKey({ name: 'HKDF', hash: 'SHA-256', salt: new Uint8Array(32), info: enc.encode('FR-wrap-v1|' + keyPair.keyId) }, hk, { name: 'AES-GCM', length: 256 }, false, ['decrypt']);
    return new Uint8Array(await subtle.decrypt({ name: 'AES-GCM', iv: unb64(entry.iv) }, kek, unb64(entry.w)));
  }
  // recipients: [{keyId, pub}]
  async function seal(obj, recipients) {
    const dek = cryptoObj.getRandomValues(new Uint8Array(32));
    const key = await subtle.importKey('raw', dek, 'AES-GCM', false, ['encrypt']);
    const iv = cryptoObj.getRandomValues(new Uint8Array(12));
    const ct = await subtle.encrypt({ name: 'AES-GCM', iv }, key, enc.encode(JSON.stringify(obj)));
    const r = {};
    for (const x of recipients.slice(0, MAX_RECIPIENTS + 2)) r[x.keyId] = await wrapKeyFor(x.pub, x.keyId, dek);
    dek.fill(0);
    return { recipients: r, iv: b64(iv), ct: b64(ct) };
  }
  async function open(sealed, keyPair) {
    const entry = sealed.recipients && sealed.recipients[keyPair.keyId];
    if (!entry) throw new Error('not-a-recipient');
    const dek = await unwrapKey(entry, keyPair);
    const key = await subtle.importKey('raw', dek, 'AES-GCM', false, ['decrypt']);
    dek.fill(0);
    const pt = await subtle.decrypt({ name: 'AES-GCM', iv: unb64(sealed.iv) }, key, unb64(sealed.ct));
    return JSON.parse(dec.decode(pt));
  }

  // ---------------- ฐานข้อมูลจำลอง (แทน Firebase RTDB + Firestore) ----------------
  function newServer() {
    return { incidents: {}, rescuers: {}, status: {}, familyInbox: {}, config: {}, archive: {}, archiveAccessLog: [], clockOffset: 0, log: [] };
  }
  const now = s => Date.now() + s.clockOffset;

  // cron: ทำแบบเดียวกับ tools/retention_cron.py ในแผน
  function runRetention(s) {
    const t = now(s), report = { archived: 0, deleted: 0, rescuersRemoved: 0, archivePurged: 0 };
    for (const cell of Object.keys(s.incidents)) {
      for (const [id, env] of Object.entries(s.incidents[cell])) {
        if (env.closed || t > env.expiresAt) {
          if (env.recipients['archive-v1']) {
            s.archive[id] = { env: env.env, suite: env.suite, cell: env.cell, createdAt: env.createdAt,
              deleteAt: env.createdAt + ARCHIVE_RETENTION_DAYS * 864e5,
              recipients: { 'archive-v1': env.recipients['archive-v1'] }, iv: env.iv, ct: env.ct,
              statusCt: (s.status[id] || []).filter(x => x.archive).map(x => x.archive) };
            report.archived++;
          }
          delete s.incidents[cell][id]; delete s.status[id];
          for (const k of Object.keys(s.familyInbox)) delete s.familyInbox[k][id];
          report.deleted++;
        }
      }
      if (!Object.keys(s.incidents[cell]).length) delete s.incidents[cell];
    }
    for (const cell of Object.keys(s.rescuers)) {
      for (const [k, r] of Object.entries(s.rescuers[cell])) if (t - r.seenAt > RESCUER_STALE_MS) { delete s.rescuers[cell][k]; report.rescuersRemoved++; }
      if (!Object.keys(s.rescuers[cell]).length) delete s.rescuers[cell];
    }
    for (const [id, a] of Object.entries(s.archive)) if (t > a.deleteAt) { delete s.archive[id]; report.archivePurged++; }
    return report;
  }

  function findRescuers(s, cell) {
    const t = now(s), list = [];
    for (const c of neighbors9(cell)) for (const r of Object.values(s.rescuers[c] || {})) if (t - r.seenAt <= RESCUER_STALE_MS) list.push(r);
    return list.sort((a, b) => b.seenAt - a.seenAt).slice(0, MAX_RECIPIENTS);
  }

  const api = {
    POLICY_VERSION, CASE_TTL_MS, ARCHIVE_RETENTION_DAYS, RESCUER_STALE_MS, CLOUD_TIMEOUT_MS, MAX_RECIPIENTS, SUITE, PRIORITY,
    toNum, keywordExtract, scrubPII, runChain, validate, triage, emptyDraft,
    geohash, decodeCenter, neighbors9, newKeyPair, seal, open, newServer, now, runRetention, findRescuers,
  };
  if (typeof module !== 'undefined' && module.exports) module.exports = api; else root.FR = api;
})(typeof window !== 'undefined' ? window : globalThis);
