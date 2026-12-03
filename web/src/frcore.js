/* FloodRescue AI — แกนกลางฝั่งเว็บ v0.2.1 (ใช้ได้ทั้งเบราว์เซอร์และ Node สำหรับบอท)
 * ผลลัพธ์ต้องเข้ากันได้กับแอป Android (data/Models.kt Json + data/crypto/CryptoBox.kt):
 * - ซองเวอร์ชัน 2: HPKE มาตรฐาน RFC 9180 (X25519 / HKDF-SHA256 / AES-256-GCM) · กุญแจสาธารณะดิบ 32 ไบต์
 * - ห่อ DEK = enc ‖ ct · info = keyId ของผู้รับ · payload = AES-256-GCM (IV 12 ไบต์) ด้วย DEK
 * - ชื่อฟิลด์ JSON ตรงกับ Kotlin ทุกตัว
 */
import { CipherSuite, Aes256Gcm, HkdfSha256 } from "@hpke/core";
import { DhkemX25519HkdfSha256 } from "@hpke/dhkem-x25519";

const cryptoObj = globalThis.crypto;
const subtle = cryptoObj.subtle;
export const SUITE = "hpke-rfc9180-x25519-sha256-aes256gcm-raw";
export const ENV_VERSION = 2;
export const CASE_TTL_MS = 24 * 3600e3;
/** เคสยังไม่จบเหลือเวลาน้อยกว่านี้ → เจ้าของเคสต่ออายุอีก 24 ชม. (ตรงกับ EXTEND_WHEN_LEFT_MS ใน Kotlin) */
export const EXTEND_WHEN_LEFT_MS = 12 * 3600e3;
export const ARCHIVE_KEY_ID = "archive-v1";
const hpke = new CipherSuite({ kem: new DhkemX25519HkdfSha256(), kdf: new HkdfSha256(), aead: new Aes256Gcm() });
const te = new TextEncoder(), td = new TextDecoder();

// ---------------- base64 ----------------
export function b64(buf) {
  const a = buf instanceof Uint8Array ? buf : new Uint8Array(buf);
  let s = ""; for (let i = 0; i < a.length; i += 0x8000) s += String.fromCharCode(...a.subarray(i, i + 0x8000));
  return btoa(s);
}
export const unb64 = (s) => Uint8Array.from(atob(s), (c) => c.charCodeAt(0));

/** keyId = base64(SHA-256(pub)) เฉพาะตัวอักษร/ตัวเลข 10 ตัวแรก (ตรงกับ CryptoBox.keyIdOf) */
export async function keyIdOf(raw) {
  const h = b64(new Uint8Array(await subtle.digest("SHA-256", raw)));
  return h.replace(/[^A-Za-z0-9]/g, "").slice(0, 10);
}

// ---------------- กุญแจ ----------------
/** สร้างคู่กุญแจ · คืน { keyId, pub(b64), privRaw(b64) } — privRaw เก็บในเครื่องเท่านั้น */
export async function newIdentity() {
  const kp = await hpke.kem.generateKeyPair();
  const pub = new Uint8Array(await hpke.kem.serializePublicKey(kp.publicKey));
  const priv = new Uint8Array(await hpke.kem.serializePrivateKey(kp.privateKey));
  return { keyId: await keyIdOf(pub), pub: b64(pub), privRaw: b64(priv) };
}
export const publicOf = (id) => ({ keyId: id.keyId, pub: id.pub });
export async function isValidKey(k) {
  try { const raw = unb64(k.pub); return raw.length === 32 && (await keyIdOf(raw)) === k.keyId; } catch { return false; }
}

async function wrapFor(dek, key) {
  const pk = await hpke.kem.deserializePublicKey(unb64(key.pub));
  const sender = await hpke.createSenderContext({ recipientPublicKey: pk, info: te.encode(key.keyId) });
  const ct = new Uint8Array(await sender.seal(dek));
  const enc = new Uint8Array(sender.enc);
  const out = new Uint8Array(enc.length + ct.length); out.set(enc); out.set(ct, enc.length);
  return b64(out);
}

async function unwrap(wrappedB64, id) {
  const all = unb64(wrappedB64);
  const enc = all.slice(0, 32), ct = all.slice(32);   // X25519 enc = 32 ไบต์
  const sk = await hpke.kem.deserializePrivateKey(unb64(id.privRaw));
  const rcp = await hpke.createRecipientContext({ recipientKey: sk, enc, info: te.encode(id.keyId) });
  return new Uint8Array(await rcp.open(ct));
}

export function newDek() { return cryptoObj.getRandomValues(new Uint8Array(32)); }

/** seal: ผู้รับที่กุญแจเสียถูกข้าม (เหมือน Android) */
export async function sealWithDek(plaintext, dek, recipients) {
  const iv = cryptoObj.getRandomValues(new Uint8Array(12));
  const key = await subtle.importKey("raw", dek, "AES-GCM", false, ["encrypt"]);
  const ct = new Uint8Array(await subtle.encrypt({ name: "AES-GCM", iv }, key, typeof plaintext === "string" ? te.encode(plaintext) : plaintext));
  const map = {};
  for (const r of recipients) { try { map[r.keyId] = await wrapFor(dek, r); } catch { /* ข้าม */ } }
  return { recipients: map, iv: b64(iv), ct: b64(ct) };
}
export async function seal(plaintext, recipients) { return sealWithDek(plaintext, newDek(), recipients); }
export async function wrapDek(dek, key) { return wrapFor(dek, key); }

/** unwrapDek: ถอดเฉพาะ DEK (ห่อต่อให้ผู้ช่วยเหลือคนใหม่) · null = ไม่ใช่ผู้รับ */
export async function unwrapDek(sealed, id) {
  const w = sealed?.recipients?.[id.keyId];
  if (!w) return null;
  try { return await unwrap(w, id); } catch { return null; }
}

/** open: คืน string หรือ null ถ้าไม่ใช่ผู้รับ/ซองถูกแก้ */
export async function open(sealed, id) {
  const w = sealed?.recipients?.[id.keyId];
  if (!w) return null;
  try {
    const dek = await unwrap(w, id);
    const key = await subtle.importKey("raw", dek, "AES-GCM", false, ["decrypt"]);
    return td.decode(await subtle.decrypt({ name: "AES-GCM", iv: unb64(sealed.iv) }, key, unb64(sealed.ct)));
  } catch { return null; }
}

// ---------------- ตัวจับคำ + สูตรคัดกรอง (พอร์ตจาก v0.1.0 / ตรงกับ Kotlin) ----------------
  // ---------------- ตัวเลขไทย ----------------
  const THAI_NUM = { 'หนึ่ง': 1, 'สอง': 2, 'สาม': 3, 'สี่': 4, 'ห้า': 5, 'หก': 6, 'เจ็ด': 7, 'แปด': 8, 'เก้า': 9, 'สิบ': 10 };
  const NUM_RE = '([0-9๐-๙]+|หนึ่ง|สอง|สาม|สี่|ห้า|หก|เจ็ด|แปด|เก้า|สิบ)';
  export function toNum(s) {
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
  const CANNOT_SELF_HELP = /เดินไม่ได้|เดินไม่ไหว|ช่วยตัวเองไม่ได้|รถเข็น|พิการ|ขาหัก|บาดเจ็บ|ตาบอด|หมดสติ|ไม่รู้สึกตัว|หายใจไม่ออก|(?<!ปลั๊ก|ไฟ|รถ|บ้าน|ของ|ถนน|นา|สวน)จมน้ำ/;
  const DISEASES = [
    ['เบาหวาน', 'เบาหวาน'], ['ความดัน', 'ความดัน'], ['หัวใจ', 'โรคหัวใจ'], ['ฟอกไต', 'ฟอกไต'],
    ['หอบหืด|หอบ', 'หอบหืด'], ['มะเร็ง', 'มะเร็ง'], ['ลมชัก', 'ลมชัก'], ['ตั้งครรภ์|ท้องแก่|คนท้อง', 'ตั้งครรภ์'],
    ['ออกซิเจน', 'ต้องใช้ออกซิเจน'], ['ไตวาย|โรคไต', 'โรคไต'],
  ];
  const WATER = [
    [/หลังคา/, 5, 'ถึงหลังคา'], [/ชั้น\s*(2|สอง)|ชั้นบน/, 4, 'ท่วมชั้นล่างมิด'], [/ถึงคอ|ระดับคอ/, 4, 'ถึงคอ'],
    [/ถึงอก|ระดับอก|(?<![ก-ฮ])อก/, 4, 'ถึงอก'], [/เอว/, 3, 'ถึงเอว'], [/เข่า/, 2, 'ถึงเข่า'], [/ข้อเท้า|ตาตุ่ม/, 1, 'ถึงข้อเท้า'],
  ];

  // v3: คำคู่ = 2 คนเมื่อไม่มีตัวเลข ("ตายายสองคน" = 2 ไม่ใช่ 3) — ตรงกับ ELDER_PAIRS ใน Kotlin
  const ELDER_PAIRS = ['ตายาย', 'ยายตา', 'ปู่ย่า', 'ย่าปู่'];
  // v3: สถานการณ์จากข้อความ — ลำดับ = ลำดับในผลลัพธ์ · ตรงกับ SITUATION_RE ใน Kotlin
  const SITUATION_RE = [
    ['vehicle', /ในรถ|รถจม|รถติดน้ำ|รถลอย|ออกจากรถ/],
    ['trapped', /ติดอยู่|ติดค้าง|ติดในรถ|ออกไม่ได้|ออกจากบ้านไม่ได้|ออกจากรถไม่ได้|หนีไม่ได้|หนีไม่ทัน/],
    ['rising', /น้ำขึ้นเร็ว|น้ำขึ้นเรื่อย|น้ำยังขึ้น|น้ำขึ้นสูงขึ้น|น้ำไหลแรง|กระแสน้ำแรง|น้ำเชี่ยว/],
    ['unsafe', /ไม่ปลอดภัย|อยู่ไม่ได้|อยู่ไม่ไหว/],
    ['safe', /(?<!ไม่)ปลอดภัย|ยังอยู่ได้|ยังไหว|ไม่ด่วน|รอได้/],
  ];
  // สัตว์ติดอยู่ ไม่ใช่คนติดค้าง → ตัดวลีออกก่อนจับสถานการณ์/ระดับน้ำ (ตรงกับ Kotlin)
  const ANIMAL_TRAP = /(หมา|แมว|สุนัข|วัว|ควาย|ไก่|เป็ด|สัตว์เลี้ยง)[^\s]{0,15}(ติดอยู่|ติดค้าง)[^\s]*/g;
  const withoutAnimalTrap = (t) => t.replace(ANIMAL_TRAP, (m) => ' '.repeat(m.length));
  export function situations(t) {
    const found = SITUATION_RE.filter(([, re]) => re.test(t)).map(([id]) => id);
    return found.includes('unsafe') ? found.filter((x) => x !== 'safe') : found;
  }

  function countGroup(text, words, unit = 1) {
    // คืน {count, matched} — ตัวเลขที่อยู่ติดคำ (ก่อน/หลัง) ใช้เป็นจำนวน ถ้าไม่มีนับ unit ต่อคำที่เจอ
    let count = 0, matched = false, used = text;
    for (const w of words) {
      const after = new RegExp(`(${w})\\s*${NUM_RE}\\s*(คน)?(?!\\s*(ขวบ|ปี|เดือน))`, 'g');
      const before = new RegExp(`${NUM_RE}\\s*(คน)?\\s*(${w})`, 'g');
      used = used.replace(after, (m, word, n) => { count += toNum(n) || 1; matched = true; return ' '.repeat(m.length); });
      used = used.replace(before, (m, n) => { count += toNum(n) || 1; matched = true; return ' '.repeat(m.length); });
      used = used.replace(new RegExp(w, 'g'), m => { count += unit; matched = true; return ' '.repeat(m.length); });
    }
    return { count, matched };
  }
  function countElders(text) {
    const pairs = countGroup(text, ELDER_PAIRS, 2);
    let rest = text;
    for (const w of ELDER_PAIRS) rest = rest.replace(new RegExp(`${w}(\\s*${NUM_RE}\\s*(คน)?)?`, 'g'), m => ' '.repeat(m.length));
    const singles = countGroup(rest, GROUPS.elders);
    return { count: pairs.count + singles.count, matched: pairs.matched || singles.matched };
  }

  const UNKNOWN = null;
  export function emptyDraft(source) {
    return { elders: UNKNOWN, children: UNKNOWN, bedridden: UNKNOWN, cannotSelfHelp: UNKNOWN,
             diseases: [], totalPeople: UNKNOWN, totalIsEstimate: false, water: UNKNOWN, waterLabel: '',
             landmark: '', source };
  }

  export function keywordExtract(text) {
    const t = (text || '').trim();
    const d = emptyDraft('keyword');
    if (!t) return d;
    const e = countElders(t); if (e.matched) d.elders = e.count;
    const c = countGroup(t, GROUPS.children); if (c.matched) d.children = c.count;
    if (BEDRIDDEN.test(t)) d.bedridden = Math.max(1, (t.match(new RegExp(NUM_RE + '\\s*คน\\s*(ติดเตียง)')) || [])[1] ? toNum(t.match(new RegExp(NUM_RE + '\\s*คน\\s*ติดเตียง'))[1]) : 1);
    else d.bedridden = 0;
    d.cannotSelfHelp = CANNOT_SELF_HELP.test(t) ? 1 : 0;
    for (const [re, label] of DISEASES) if (new RegExp(re).test(t) && !d.diseases.includes(label)) d.diseases.push(label);
    const tp = withoutAnimalTrap(t);
    for (const [re, lvl, label] of WATER) if (re.test(tp)) { d.water = lvl; d.waterLabel = label; break; }
    const tot = t.match(new RegExp(`(ทั้งหมด|รวม|อยู่|มี)\\s*${NUM_RE}\\s*คน`));
    const identified = (d.elders || 0) + (d.children || 0);
    // v3: "ออกไม่ได้ 3 คน" / "สามคน" — ใช้ค่ามากสุด (ตรงกับ Kotlin)
    const loose = [...t.matchAll(new RegExp(`${NUM_RE}\\s*คน`, 'g'))].map((m) => toNum(m[1])).filter((x) => x != null);
    if (tot) d.totalPeople = toNum(tot[2]);
    else if (loose.length) { d.totalPeople = Math.max(...loose, identified); d.totalIsEstimate = true; }
    else if (identified > 0) { d.totalPeople = identified + 1; d.totalIsEstimate = true; } // + ผู้พูด
    const lm = t.match(/(ตรงข้าม|ข้างๆ|ข้าง|ใกล้|หน้า|หลัง|ติดกับ)\s*([^\s,.]{2,30})/);
    const house = t.match(/บ้าน(สี[^\s,.]{1,10}|[^\s,.]*ชั้น[^\s,.]{0,6})/);
    d.landmark = [house && house[0], lm && lm[0]].filter(Boolean).join(' · ');
    d.hazards = situations(tp);
    return d;
  }

  // ---------------- TriagePolicy v1 = สูตร 15.1a + กฎ UNKNOWN ----------------
  export const PRIORITY = {
    CRITICAL: { level: 4, label: 'วิกฤตสีแดง (ด่วนที่สุด)', color: '#D32F2F' },
    HIGH: { level: 3, label: 'เร่งด่วนสีส้ม', color: '#F57C00' },
    MEDIUM: { level: 2, label: 'เฝ้าระวังสีเหลือง', color: '#FBC02D' },
    NORMAL: { level: 1, label: 'ทั่วไปสีเขียว', color: '#388E3C' },
  };
  // v2 (1 ธ.ค. 2569): + ปุ่มลัดอันตราย · ไม่มี hazards = เท่า v1 ทุกกรณี · ต้องตรงกับ TriagePolicy.kt
  // v3 (2 ธ.ค. 2569): + สถานการณ์จากข้อความ (ดูคอมเมนต์ใน TriagePolicy.kt) · เทสต์ร่วม test/vectors/triage_v3.json
  const DANGER = new Set(['electric', 'snake', 'vehicle', 'trapped', 'rising', 'unsafe']);
  export function triage(d) {
    const n = v => (v == null ? 0 : v);
    const hz = new Set(d.hazards || []);
    const bed = n(d.bedridden), cant = n(d.cannotSelfHelp), chronic = d.diseases.length;
    const vulnerable = n(d.elders) + n(d.children);
    const total = Math.max(n(d.totalPeople), bed, vulnerable, 1);
    const roof = n(d.water) >= 5;
    // สูตรเดิมของ TriageCalculator.evaluateLocation (15.1a) แต่ใช้จำนวนแทนรายชื่อ
    const score = bed * 100 + cant * 70 + chronic * 40 + vulnerable * 25 + total * 5 +
      (hz.has('medical') ? 90 : 0) + (hz.has('electric') ? 60 : 0) + (hz.has('snake') ? 50 : 0) + (hz.has('pet') ? 10 : 0) +
      (hz.has('vehicle') ? 80 : 0) + (hz.has('trapped') ? 60 : 0) + (hz.has('rising') ? 30 : 0) +
      (hz.has('unsafe') ? 30 : 0) + (roof ? 60 : 0);
    const trappedDeep = hz.has('trapped') && (hz.has('rising') || hz.has('electric') || n(d.water) >= 4);
    let p = bed >= 1 || cant >= 1 || hz.has('medical') ? 'CRITICAL'
      : hz.has('vehicle') || trappedDeep || roof ? 'CRITICAL'
      : hz.has('electric') || hz.has('snake') ? 'HIGH'
      : hz.has('trapped') || hz.has('rising') || hz.has('unsafe') ? 'HIGH'
      : chronic >= 1 || vulnerable >= 2 ? 'HIGH'
      : vulnerable === 1 || total >= 4 ? 'MEDIUM' : 'NORMAL';
    const keyUnknown = ['bedridden', 'cannotSelfHelp', 'elders', 'children'].filter(k => d[k] == null);
    const incomplete = keyUnknown.length > 0;
    const danger = p === 'CRITICAL' || [...hz].some((h) => DANGER.has(h)) || chronic >= 1 || vulnerable >= 2;
    if (hz.has('safe') && !incomplete && !danger) p = 'NORMAL'; // v3: "ยังอยู่ได้" + ข้อมูลครบ → เขียว
    if (incomplete && PRIORITY[p].level < PRIORITY.HIGH.level) p = 'HIGH'; // กฎ UNKNOWN: ขั้นต่ำ "เร่งด่วน"
    // v0.3.0: key ภาษาคู่กับข้อความไทย (ตรงกับ EqItem ใน Kotlin)
    const eq = [], eqKeys = [];
    const add = (th, k, v = {}) => { eq.push(th); eqKeys.push({ k, v }); };
    add(`เสื้อชูชีพ ${total} ตัว`, 'eq.lifejackets', { n: String(total) });
    add('น้ำดื่มและอาหารยังชีพ', 'eq.water_food');
    if (bed >= 1) { add(`เปลสนามเคลื่อนย้ายผู้ป่วยติดเตียง (${bed} เตียง)`, 'eq.stretcher', { n: String(bed) }); add('ทีมแพทย์ฉุกเฉิน / เรือท้องแบนขนาดใหญ่', 'eq.medic_boat'); }
    else if (cant >= 1) add(`อุปกรณ์พยุงตัวและเจ้าหน้าที่ช่วยพยุง (${cant} คน)`, 'eq.support', { n: String(cant) });
    if (chronic >= 1) add(`เวชภัณฑ์/ยาประจำตัว (${d.diseases.join(', ')})`, 'eq.meds', { list: d.diseases.join(', ') });
    if (n(d.children) >= 1) add('ชูชีพเด็กเล็กและนม/อาหารเด็ก', 'eq.child');
    if (hz.has('medical')) add('ทีมแพทย์ฉุกเฉิน / ชุดปฐมพยาบาล', 'eq.medic');
    if (hz.has('electric')) add('ประสานการไฟฟ้าตัดไฟก่อนลงน้ำ · ถุงมือ/รองเท้ากันไฟฟ้า', 'eq.electric');
    if (hz.has('snake')) add('ไม้หนีบงู/ทีมจับสัตว์เลื้อยคลาน · รองเท้าบูทสูง', 'eq.snake');
    if (hz.has('pet')) add('กรงหรือสายจูงสัตว์เลี้ยง', 'eq.pet');
    if (hz.has('vehicle')) add('ทีมกู้ภัยทางน้ำ/เชือกโยน · ค้อนทุบกระจกรถ', 'eq.vehicle');
    else if (hz.has('trapped') || roof) add('เรือ + เชือกโยน/ห่วงชูชีพ (ผู้ติดค้าง)', 'eq.trapped');
    return { priority: p, ...PRIORITY[p], score, total, incomplete, equipment: eq, equipmentKeys: eqKeys, policy: 'triage-v3' };
  }

  // ---------------- geohash ----------------
  const B32 = '0123456789bcdefghjkmnpqrstuvwxyz';
  export function geohash(lat, lng, prec = 5) {
    let latR = [-90, 90], lngR = [-180, 180], hash = '', bit = 0, ch = 0, even = true;
    while (hash.length < prec) {
      const r = even ? lngR : latR, v = even ? lng : lat, mid = (r[0] + r[1]) / 2;
      if (v >= mid) { ch = (ch << 1) | 1; r[0] = mid; } else { ch = ch << 1; r[1] = mid; }
      even = !even;
      if (++bit === 5) { hash += B32[ch]; bit = 0; ch = 0; }
    }
    return hash;
  }
  export function decodeCenter(hash) {
    let latR = [-90, 90], lngR = [-180, 180], even = true;
    for (const c of hash) { const v = B32.indexOf(c); for (let b = 4; b >= 0; b--) { const r = even ? lngR : latR; const mid = (r[0] + r[1]) / 2; if ((v >> b) & 1) r[0] = mid; else r[1] = mid; even = !even; } }
    return { lat: (latR[0] + latR[1]) / 2, lng: (lngR[0] + lngR[1]) / 2, dLat: latR[1] - latR[0], dLng: lngR[1] - lngR[0] };
  }
  export function neighbors9(hash) {
    const c = decodeCenter(hash), out = new Set();
    for (const a of [-1, 0, 1]) for (const b of [-1, 0, 1]) out.add(geohash(c.lat + a * c.dLat, c.lng + b * c.dLng, hash.length));
    return [...out];
  }


// ---------------- PiiScrubber (ตรงกับ Kotlin v0.2.0) ----------------
const D = "[0-9๐-๙]";
export function scrubPII(text) {
  return (text || "")
    .replace(new RegExp(`${D}[\\s-]?${D}{4}[\\s-]?${D}{5}[\\s-]?${D}{2}[\\s-]?${D}`, "g"), "[เลขบัตร]")
    .replace(new RegExp(`(\\+66|0|๐)[\\s-]?${D}{1,2}[\\s-]?${D}{3}[\\s-]?${D}{3,4}`, "g"), "[เบอร์]")
    .replace(new RegExp(`${D}{9,}`, "g"), "[ตัวเลข]")
    .replace(/(ถนน|ถ\.|ตำบล|ต\.|แขวง|อำเภอ|อ\.|เขต|หมู่บ้าน|ซอย|ซ\.)\s*[^\s,]+/g, "[ที่อยู่]")
    .replace(new RegExp(`บ้าน\\s*${D}+(/${D}+)?`, "g"), "[บ้านเลขที่]")
    .replace(/(บ้านเลขที่|เลขที่)\s*[0-9๐-๙\/-]+/g, "[บ้านเลขที่]")
    .replace(/(หมู่|ม\.)\s*[0-9๐-๙]+/g, "[หมู่]")
    .replace(/(ชื่อ|นางสาว|นาง|นาย|ด\.ช\.|ด\.ญ\.|คุณ)\s*[ก-๙A-Za-z]+/g, "[ชื่อ]");
}

/** ปุ่มลัดอันตราย/ความต้องการพิเศษ — id ต้องตรงกับ HAZARDS ใน Kotlin (domain/Extraction.kt) */
export const HAZARDS = { medical: "ต้องการการรักษาด่วน", electric: "มีไฟฟ้ารั่ว", snake: "งู/สัตว์เลื้อยคลานอันตราย", pet: "สุนัข/แมว/สัตว์เลี้ยงหายหรือติดอยู่" };
/** v3: สถานการณ์จากข้อความ (ไม่ใช่ปุ่ม) — ส่งในช่อง hazards เดียวกัน · ตรงกับ SITUATIONS ใน Kotlin */
export const SITUATIONS = { vehicle: "ติดอยู่ในรถ", trapped: "ติดอยู่ ออกไม่ได้", rising: "น้ำขึ้นเร็ว", unsafe: "แจ้งว่าไม่ปลอดภัย", safe: "แจ้งว่ายังปลอดภัย/รอได้" };
export const hazardLabel = (id) => HAZARDS[id] || SITUATIONS[id] || id;
/** v3: ปุ่ม "ไม่มีผู้สูงอายุ/เด็ก/ผู้ป่วย" — ช่องที่ยังไม่ทราบเป็น 0 · ตรงกับ IncidentDraft.withNoVulnerable() ใน Kotlin */
export const applyNoVulnerable = (d) => ({ ...d, elders: d.elders ?? 0, children: d.children ?? 0, bedridden: d.bedridden ?? 0, cannotSelfHelp: d.cannotSelfHelp ?? 0 });
export function validateDraft(d) {
  const ok = (v) => (Number.isInteger(v) && v >= 0 && v <= 50 ? v : null);
  return { elders: ok(d.elders), children: ok(d.children), bedridden: ok(d.bedridden), cannotSelfHelp: ok(d.cannotSelfHelp),
    diseases: Array.isArray(d.diseases) ? d.diseases.slice(0, 10) : [], totalPeople: ok(d.totalPeople), totalIsEstimate: !!d.totalIsEstimate,
    water: Number.isInteger(d.water) && d.water >= 1 && d.water <= 5 ? d.water : null, waterLabel: d.waterLabel || "",
    landmark: (d.landmark || "").slice(0, 120), source: d.source || "manual",
    hazards: Array.isArray(d.hazards) ? [...new Set(d.hazards.filter((h) => h in HAZARDS || h in SITUATIONS))] : [] };
}
// ---------------- สถานะ ----------------
export const CASE_STATUS = ["SENT", "ACCEPTED", "EN_ROUTE", "ARRIVED", "RESCUED", "CANCELLED"];
export const STATUS_TH = { SENT: "ส่งคำขอแล้ว", ACCEPTED: "ผู้ช่วยเหลือรับเคสแล้ว", EN_ROUTE: "กำลังเดินทาง", ARRIVED: "ถึงจุดเกิดเหตุ", RESCUED: "ช่วยเหลือสำเร็จ", CANCELLED: "ยกเลิกแล้ว" };
export const ACTION_TH = { ACCEPTED: "รับเคส", EN_ROUTE: "กำลังเดินทาง", ARRIVED: "ถึงจุดเกิดเหตุ", RESCUED: "ช่วยเหลือสำเร็จ" };
export const nextStatus = (s) => ({ SENT: "ACCEPTED", ACCEPTED: "EN_ROUTE", EN_ROUTE: "ARRIVED", ARRIVED: "RESCUED" }[s] || null);

/** สร้างซองเคส (ฟิลด์เดียวกับ Kotlin Envelope / IncidentPayload) */
export async function buildIncident({ draft, lat, lng, profile = {}, note = "", rescuers = [], family = [], archiveKey = null, now = Date.now() }) {
  const d = validateDraft(draft);
  const t = triage(d);
  const cell = lat != null && lng != null ? geohash(lat, lng, 5) : "";
  const approx = cell ? decodeCenter(cell) : { lat: 0, lng: 0 };
  const caseKey = await newIdentity();
  const reply = [publicOf(caseKey), ...family, ...(archiveKey ? [archiveKey] : [])];
  const payload = { draft: d, priority: t.priority, score: t.score, incomplete: t.incomplete, equipment: t.equipment,
    lat: lat ?? null, lng: lng ?? null, approxLat: approx.lat, approxLng: approx.lng, profile, note, createdAt: now, reply };
  const recipients = [...rescuers, ...family, ...(archiveKey ? [archiveKey] : [])].filter((r, i, a) => a.findIndex((x) => x.keyId === r.keyId) === i);
  const dek = newDek();
  const sealed = await sealWithDek(JSON.stringify(payload), dek, recipients);
  const id = "c" + Array.from(cryptoObj.getRandomValues(new Uint8Array(5)), (x) => x.toString(16).padStart(2, "0")).join("");
  const env = { id, cell, createdAt: now, expiresAt: now + CASE_TTL_MS, casePub: publicOf(caseKey), sealed, closed: false,
    env: ENV_VERSION, schema: "incident/1", suite: SUITE };
  return { env, caseKey, dek, payload, triage: t };
}

// หน้ายืนยันก่อนส่ง SOS: ส่งเองหลังนับถอยหลังกี่วินาที (ตรงกับแอป Android: 3–30 · ค่าเริ่ม 10)
export const AUTO_SEND = Object.freeze({ min: 3, max: 60, def: 60 });   // = Android AUTO_SEND_* (1 นาที, 4 ธ.ค. 2569)
export function clampAutoSend(v) {
  if (v == null || v === "") return AUTO_SEND.def;
  const n = Math.round(Number(v));
  return Number.isFinite(n) ? Math.min(AUTO_SEND.max, Math.max(AUTO_SEND.min, n)) : AUTO_SEND.def;
}

// ---------------- v0.3.0 ข้อ e: ระยะทาง/เวลาถึงของผู้ช่วยเหลือ (ตรงกับ domain/Eta.kt · เทสต์ร่วม test/vectors/eta.json) ----------------
/** ระยะทางถนนโดยประมาณ = เส้นตรง × 1.3 (กม. ปัด 3 ตำแหน่ง) — ไม่ใช้ API แผนที่เสียเงิน */
export function roadKm(lat1, lng1, lat2, lng2) {
  const R = 6371.0088, rad = (x) => (x * Math.PI) / 180;
  const dp = rad(lat2 - lat1), dl = rad(lng2 - lng1);
  const h = Math.sin(dp / 2) ** 2 + Math.cos(rad(lat1)) * Math.cos(rad(lat2)) * Math.sin(dl / 2) ** 2;
  return Math.round(2 * R * Math.asin(Math.sqrt(h)) * 1.3 * 1000) / 1000;
}
/** นาทีที่จะถึง (ความเร็วช่วงน้ำท่วม ~20 กม./ชม.) · ≤ 50 ม. = 0 (ถึงแล้ว) */
export const etaMin = (km) => (km <= 0.05 ? 0 : Math.max(1, Math.ceil((km / 20) * 60)));
/** ความคืบหน้า 0–1 เทียบระยะครั้งแรก */
export const progress = (firstKm, nowKm) => (firstKm <= 0 ? 1 : Math.min(1, Math.max(0, 1 - nowKm / firstKm)));
