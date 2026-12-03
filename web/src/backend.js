/* ชั้นเชื่อม Firebase ฝั่งเว็บ/บอท — ผังข้อมูลเดียวกับ app/.../data/backend/FirebaseBackend.kt
 * /rescuers/{cell}/{keyId} · /incidents/{cell}/{id} · /status/{id}/{push} · /familyInbox/{keyId}/{id}
 * /appConfig/android · /config/selfRegister (โปรเจกต์ทดสอบเท่านั้น) · /feedback · /consentReceipts
 */
import { initializeApp, deleteApp } from "firebase/app";
import { getAuth, signInAnonymously, connectAuthEmulator } from "firebase/auth";
import {
  getDatabase, ref, get, set, update, push, remove, onValue, onDisconnect, serverTimestamp, connectDatabaseEmulator, goOffline
} from "firebase/database";
import { neighbors9 } from "./frcore.js";

const withTimeout = (p, ms = 10000, what = "timeout") =>
  Promise.race([p, new Promise((_, rej) => setTimeout(() => rej(new Error(what)), ms))]);

/** v0.3.0 สถิติออนไลน์แบบไม่ระบุตัวตน — /online/{sid}: เฉพาะ p,v,l,z(geohash 3 ตัว),t · ไม่มี uid/IP/device id */
export function newSid(rand = globalThis.crypto) {
  return Array.from(rand.getRandomValues(new Uint8Array(10)), (b) => b.toString(16).padStart(2, "0")).join("");   // 20 hex
}
export function presencePayload({ platform = "web", version, lang, zone = null, t }) {
  const o = { p: platform, v: String(version).slice(0, 20), l: String(lang).slice(0, 8) };
  const z = typeof zone === "string" ? zone.slice(0, 3) : "";
  if (/^[0-9b-hjkmnp-z]{3}$/.test(z)) o.z = z;
  o.t = t;
  return o;
}

/**
 * @param config  firebaseConfig ของเว็บ (จาก Firebase console) — ไม่ใช่ความลับ แต่ใส่ไว้ใน config.js เท่านั้น
 * @param name    ชื่อ app instance (บอทแต่ละตัวต้องไม่ซ้ำ)
 * @param emulator { host } ถ้าทดสอบกับ Firebase Emulator ในเครื่อง
 */
export function createBackend({ config, name = "[DEFAULT]", emulator = null }) {
  const app = initializeApp(config, name);
  const auth = getAuth(app);
  const db = getDatabase(app);
  if (emulator) {
    connectAuthEmulator(auth, `http://${emulator.host}:9099`, { disableWarnings: true });
    connectDatabaseEmulator(db, emulator.host, 9000);
  }
  const r = (p) => ref(db, p);
  /** ฟังข้อมูลหลังล็อกอินแล้วเท่านั้น (กฎต้องการ auth) · คืนฟังก์ชันยกเลิก */
  function listen(path, onData, onFail) {
    let off = null, cancelled = false;
    uid().then(() => { if (!cancelled) off = onValue(r(path), onData, onFail); }).catch(() => onFail && onFail());
    return () => { cancelled = true; off && off(); };
  }
  let uidCache = null;
  async function uid() {
    if (auth.currentUser) return auth.currentUser.uid;
    const c = await withTimeout(signInAnonymously(auth), 10000, "sign-in timeout");
    uidCache = c.user.uid;
    return uidCache;
  }

  // ---- สถิติออนไลน์ไม่ระบุตัวตน: ล้มเหลวเงียบ ๆ ไม่กระทบ SOS ----
  const pres = { sid: null, info: null, active: false, off: null };
  const presRef = () => r(`online/${pres.sid}`);
  const presData = () => presencePayload({ ...pres.info, t: serverTimestamp() });

  return {
    mode: "firebase",
    /** info = { version, lang, zone? } — เรียกครั้งเดียวต่อการเปิดแอป · sid สุ่มใหม่ทุกครั้ง ไม่เก็บลงเครื่อง */
    startPresence(info) {
      try {
        if (pres.active) return; pres.active = true; pres.sid = newSid(); pres.info = { ...info };
        pres.off = onValue(ref(db, ".info/connected"), (s) => {
          if (s.val() !== true || !pres.active) return;
          uid().then(async () => { await onDisconnect(presRef()).remove(); await withTimeout(set(presRef(), presData())); }).catch(() => {});
        }, () => {});
      } catch {}
    },
    /** zone = geohash ยาว >= 3 (ตัดเหลือ 3) — เรียกเมื่อมีพิกัดอยู่แล้วเท่านั้น */
    updatePresence(patch) {
      try {
        if (!pres.active) return;
        pres.info = { ...pres.info, ...patch };
        // เขียนทั้งแถว: update บางช่องก่อน set แรกเสร็จ (แถวยังไม่มี) โดนกฎ validate ปฏิเสธ (permission_denied ในรอบบอท R0)
        withTimeout(set(presRef(), presData())).catch(() => {});
      } catch {}
    },
    stopPresence() {
      try { if (!pres.active) return; pres.active = false; pres.off && pres.off(); remove(presRef()).catch(() => {}); } catch {}
    },
    uid,
    async close() { try { goOffline(db); } catch {} await deleteApp(app); },   // node: ปิด socket ฐานข้อมูลก่อน ไม่งั้นโปรเซสค้าง

    // ---------- ผู้ช่วยเหลือ ----------
    async findRescuers(cell) {
      await uid();
      const now = Date.now();
      const snaps = await Promise.all(neighbors9(cell).map((c) => withTimeout(get(r(`rescuers/${c}`)), 6000).catch(() => null)));
      const out = [];
      for (const s of snaps) if (s && s.exists()) for (const v of Object.values(s.val())) {
        if (v && v.keyId && v.pub && now - (v.seenAt || 0) <= 30 * 60e3) out.push(v);
      }
      out.sort((a, b) => b.seenAt - a.seenAt);
      return out.filter((v, i, a) => a.findIndex((x) => x.keyId === v.keyId) === i).slice(0, 30).map((v) => ({ keyId: v.keyId, pub: v.pub }));
    },
    async selfRegisterRescuer() {   // โปรเจกต์ทดสอบที่เปิด /config/selfRegister เท่านั้น
      const me = await uid();
      await withTimeout(set(r(`rescuerAllowlist/${me}`), true));
    },
    /** role = "coordinator" สำหรับผู้ประสานงาน (ข้อ k) · ผู้ใช้ห่อกุญแจเคสถึงทุกคนในทะเบียนนี้อยู่แล้ว */
    async setRescuerPresence(cell, key, online, role = null) {
      const me = await uid();
      const p = r(`rescuers/${cell}/${key.keyId}`);
      if (online) {
        await onDisconnect(p).remove();
        await withTimeout(set(p, { keyId: key.keyId, pub: key.pub, uid: me, seenAt: serverTimestamp(), ...(role ? { role } : {}) }));
      } else await withTimeout(remove(p)).catch(() => {});
    },

    // ---------- เคส ----------
    async publishIncident(env, familyKeyIds = []) {
      const me = await uid();
      const data = { ...env, owner: me };
      const updates = {};
      if (env.cell) updates[`incidents/${env.cell}/${env.id}`] = data;
      for (const k of familyKeyIds) if (!/[.#$\[\]\/]/.test(k)) updates[`familyInbox/${k}/${env.id}`] = data;
      if (!Object.keys(updates).length) throw new Error("no destination");
      // ข้อ d: จองความเป็นเจ้าของสถานะในการเขียนครั้งเดียวกัน (แยกเขียนทีหลัง = คนอื่นแย่งจองก่อนได้ / เน็ตหลุดแล้วไม่มี _meta)
      updates[`status/${env.id}/_meta`] = { owner: me, closedAt: null, expiresAt: env.expiresAt };
      // มือถือเน็ตช้า: ต่อฐานข้อมูลครั้งแรก + เขียน อาจเกิน 10 วิ → รอ 25 วิ (id เดิม เขียนซ้ำได้ ไม่เกิดเคสซ้ำ)
      await withTimeout(update(ref(db), updates), 25000, "เซิร์ฟเวอร์ไม่ตอบใน 25 วินาที");
    },
    /** สถานะการเชื่อมต่อฐานข้อมูล (.info/connected) — ให้ผู้ใช้เห็นว่าต่อเซิร์ฟเวอร์ติดหรือยัง */
    onConnected(cb) { return onValue(ref(db, ".info/connected"), (s) => cb(s.val() === true), () => cb(false)); },
    async addRecipients(cell, id, wrapped) {
      await uid();
      const updates = {};
      for (const [k, v] of Object.entries(wrapped)) updates[`incidents/${cell}/${id}/sealed/recipients/${k}`] = v;
      await withTimeout(update(ref(db), updates));
    },
    /** เคสยังไม่จบ → เลื่อนเวลาหมดอายุ (เจ้าของเคส) · กฎยอมไม่เกิน now + 25 ชม. */
    async extendIncident(cell, id, familyKeyIds, expiresAt) {
      await uid();
      const updates = {};
      if (cell) updates[`incidents/${cell}/${id}/expiresAt`] = expiresAt;
      for (const k of familyKeyIds) if (!/[.#$\[\]\/]/.test(k)) updates[`familyInbox/${k}/${id}/expiresAt`] = expiresAt;
      if (Object.keys(updates).length) await withTimeout(update(ref(db), updates));
    },
    async closeIncident(cell, id, known = null) {
      await uid();
      if (!cell) return;
      await withTimeout(update(ref(db), { [`incidents/${cell}/${id}`]: null }));
    },
    observeIncidents(cells, cb) {   // คืนฟังก์ชันยกเลิก
      const latest = {};
      const offs = cells.map((c) => listen(`incidents/${c}`, (s) => { latest[c] = s.exists() ? Object.values(s.val()) : []; emit(); }, () => { latest[c] = []; emit(); }));
      function emit() {
        const now = Date.now();
        cb(Object.values(latest).flat().filter((e) => e && !e.closed).sort((a, b) => b.createdAt - a.createdAt));   // เคสที่ยังไม่จบไม่ซ่อนตามเวลา
      }
      return () => offs.forEach((off) => off());
    },
    async postStatus(id, sealed) {
      const me = await uid();
      await withTimeout(set(push(r(`status/${id}`)), { ...sealed, owner: me }));
    },
    observeStatus(id, cb) {
      return listen(`status/${id}`, (s) => cb(s.exists() ? Object.values(s.val()) : []), () => cb([]));
    },
    /** v0.3.0 (ข้อ a/d): ตรงกับ markStatus ใน Kotlin — ไม่ลบสถานะทันที ครอบครัวเห็นสถานะสุดท้าย 24 ชม. */
    async markStatus(id, familyKeyIds, closedAt, expiresAt) {
      const me = await uid();
      const updates = { [`status/${id}/_meta`]: { owner: me, closedAt: closedAt ?? null, expiresAt } };
      if (closedAt != null) for (const k of familyKeyIds) if (!/[.#$\[\]\/]/.test(k)) updates[`familyInbox/${k}/${id}/expiresAt`] = expiresAt;
      await withTimeout(update(ref(db), updates));
    },
    // ---------- v0.3.0 ข้อ e: ตำแหน่งผู้ช่วยเหลือระหว่างเดินทาง (เข้ารหัสถึงเจ้าของเคส + ญาติ) ----------
    async postTrack(id, sealed) { const me = await uid(); await withTimeout(set(r(`track/${id}`), { ...sealed, at: serverTimestamp(), uid: me })); },
    observeTrack(id, cb) { return listen(`track/${id}`, (s) => cb(s.exists() ? s.val() : null), () => cb(null)); },
    async clearTrack(id) { await uid(); await withTimeout(remove(r(`track/${id}`))).catch(() => {}); },
    // ---------- v0.3.0 ข้อ k: ผู้ประสานงานมอบเคส / รวมเคสซ้ำ ----------
    async setAssign(id, data) { await uid(); await withTimeout(set(r(`assign/${id}`), { ...data, at: serverTimestamp() })); },
    observeAssign(cb) { return listen(`assign`, (s) => cb(s.exists() ? s.val() : {}), () => cb({})); },
    /** ผู้ช่วยเหลือทั้งหมดใน 9 ช่องรอบ cell (รวมผู้ประสานงาน) สำหรับแดชบอร์ด: [{cell, keyId, role, seenAt}] — ไม่คืน uid/pub */
    async rescuerCounts(cell) {
      await uid();
      const out = [];
      for (const c of neighbors9(cell)) {
        const s = await withTimeout(get(r(`rescuers/${c}`)), 6000).catch(() => null);
        if (s && s.exists()) for (const v of Object.values(s.val())) if (v && v.keyId) out.push({ cell: c, keyId: v.keyId, role: v.role || "rescuer", seenAt: v.seenAt || 0 });
      }
      return out;
    },
    /** เหมือน clearStatus แต่ไม่กลืน error (ใช้ในเทสต์กฎ + ตัวลบฝั่งครอบครัว) */
    async clearStatusStrict(id) { await uid(); await withTimeout(remove(r(`status/${id}`))); },
    async clearStatus(id) { await uid(); await withTimeout(remove(r(`status/${id}`))).catch(() => {}); },
    observeFamilyInbox(keyId, cb) {
      return listen(`familyInbox/${keyId}`, (s) => cb(s.exists() ? Object.values(s.val()) : []), () => cb([]));
    },

    // ---------- ค่าตั้ง / feedback ----------
    async fetchAppConfig() { try { const s = await withTimeout(get(r("appConfig/android")), 6000); return s.exists() ? s.val() : null; } catch { return null; } },
    async archivePublicKey() { try { await uid(); const s = await withTimeout(get(r("config/archivePub")), 6000); return s.exists() ? { keyId: "archive-v1", pub: s.val().pub } : null; } catch { return null; } },
    async submitFeedback(fb) {
      await uid();
      await withTimeout(set(push(r("feedback")), { ...fb, at: serverTimestamp() }));
      return true;
    },
  };
}
