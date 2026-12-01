/* ฟังก์ชันล้วน (ไม่แตะ DOM) ของ v0.3.0 ข้อ e/k/f/m — แยกไว้ให้เทสต์ใน node ได้ */
import { roadKm, etaMin, progress } from "./frcore.js";

export const STALE_MS = 90_000;
export const AVAILABLE_MS = 30 * 60e3;
const LEVEL = { CRITICAL: 4, HIGH: 3, MEDIUM: 2, NORMAL: 1 };

export const fmtKm = (km) => (km < 10 ? km.toFixed(1) : String(Math.round(km)));

/** มุมมองการติดตามผู้ช่วยเหลือ: pos = {lat,lng} ล่าสุดที่ถอดได้ · at = เวลา (ms) ของ track · me = [lat,lng] ของเคส (หรือ null)
 *  คืน { km, eta, progress, staleMin } — km/eta/progress เป็น null ถ้าไม่รู้พิกัดเคส · staleMin เป็น null ถ้ายังสด */
export function trackView({ pos, at, me, firstKm, now = Date.now() }) {
  const out = { km: null, eta: null, progress: null, staleMin: null, firstKm: firstKm ?? null };
  if (pos && me && me[0] != null && me[1] != null) {
    const km = roadKm(pos.lat, pos.lng, me[0], me[1]);
    const first = firstKm ?? km;
    Object.assign(out, { km, eta: etaMin(km), progress: progress(first, km), firstKm: first });
  }
  if (at != null && now - at > STALE_MS) out.staleMin = Math.max(1, Math.floor((now - at) / 60_000));
  return out;
}

/** ข้อความแชร์ (ข้อ m): ลำดับบรรทัดคงที่ · lines = ข้อความที่แปลแล้ว */
export function buildShareText({ intro, people, mapsUrl, footer }) {
  return [intro, people, mapsUrl, footer].filter(Boolean).join("\n");
}
export const mapsLink = (lat, lng) => `https://www.google.com/maps/search/?api=1&query=${lat},${lng}`;
export const lineShareUrl = (text) => `https://line.me/R/share?text=${encodeURIComponent(text)}`;

/** เรียงเคสของผู้ประสานงาน: ความเร่งด่วนสูงก่อน แล้วเก่าก่อน · เคสที่ถอดไม่ได้ (p = null) ไว้ท้าย */
export function sortCoordCases(list) {
  const lv = (c) => (c.p ? LEVEL[c.p.priority] || 0 : -1);
  return [...list].sort((a, b) => lv(b) - lv(a) || (a.env.createdAt || 0) - (b.env.createdAt || 0));
}

/** จำนวนผู้ช่วยเหลือที่พร้อม (seenAt ≤ 30 นาที, ไม่ใช่ผู้ประสานงาน) ต่อ cell */
export function availableByCell(rows, now = Date.now()) {
  const out = {};
  for (const r of rows) if (r.role !== "coordinator" && now - r.seenAt <= AVAILABLE_MS) out[r.cell] = (out[r.cell] || 0) + 1;
  return out;
}

/** กรองรายการแจกงาน: ผู้ช่วยเหลือที่ออนไลน์จริง (ไม่ใช่ผู้ประสานงาน) จาก findRescuers + rescuerCounts */
export function pickableRescuers(found, rows, now = Date.now()) {
  const ok = new Set(rows.filter((r) => r.role !== "coordinator" && now - r.seenAt <= AVAILABLE_MS).map((r) => r.keyId));
  return found.filter((f) => ok.has(f.keyId));
}
