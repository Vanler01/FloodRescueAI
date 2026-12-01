/* FloodRescue AI — เว็บ v0.3.0-beta.1 (ต่อ Firebase ตัวเดียวกับแอป Android)
 * หน้าจอหลักเหมือนแอป: ยินยอม → เลือกโหมด (แดง ผู้ใช้ / ฟ้า ผู้ช่วยเหลือ) → SOS / สถานะ · พร้อมช่วยเหลือ / เคส / นำทาง
 * ทุกปุ่มมี data-testid ให้บอทกดได้ (ดู BOT-GUIDE)
 */
import * as fr from "./frcore.js";
import { createBackend } from "./backend.js";
import qrcode from "qrcode-generator";

const VERSION = "0.3.0-beta.1";
const POLICY_VERSION = 2;
const cfg = window.FR_CONFIG || {};
const be = createBackend({ config: cfg.firebase, emulator: cfg.emulator ? { host: cfg.emulatorHost || "127.0.0.1" } : null });
const $ = (s) => document.querySelector(s);
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const store = {
  get: (k, d = null) => { try { return JSON.parse(localStorage.getItem("fr:" + k)) ?? d; } catch { return d; } },
  set: (k, v) => localStorage.setItem("fr:" + k, JSON.stringify(v)),
  del: (k) => localStorage.removeItem("fr:" + k),
};
const PROFILE_LABEL = { name: "ชื่อ", phone: "เบอร์โทร", address: "ที่อยู่", landmark: "จุดสังเกต", diseases: "โรคประจำตัว", bloodType: "กรุ๊ปเลือด", medications: "ยาที่ใช้" };
/** ช่องที่แนบไปกับ SOS (คีย์เดียวกับ ConsentGate.shareableProfile ใน Kotlin) — เฉพาะที่เปิดแชร์และไม่ว่าง */
function shareableProfile() {
  const p = store.get("profile", {}), out = {};
  const put = (k) => { const v = String(p[k] || "").trim(); if (v) out[k] = v.slice(0, 120); };
  if (p.share_name) put("name");
  if (p.share_phone) put("phone");
  if (p.share_address) { put("address"); put("landmark"); }
  if (p.share_health) { put("diseases"); put("bloodType"); put("medications"); }
  return out;
}
const TH_PRI = { CRITICAL: ["วิกฤตสีแดง (ด่วนที่สุด)", "#D32F2F"], HIGH: ["เร่งด่วนสีส้ม", "#F57C00"], MEDIUM: ["เฝ้าระวังสีเหลือง", "#F9A825"], NORMAL: ["ทั่วไปสีเขียว", "#388E3C"] };
const S = { mode: "user", update: null, fb: { category: "", rating: 0, message: "", contact: "", done: false }, screen: "", sos: { text: "", shortcuts: new Set() }, prepared: null, timer: null, statuses: [], cases: [], offCases: null, offStatus: null, busy: false, msg: "" };

// ---------------- ธีม ----------------
function applyTheme() {
  const t = store.get("theme", "system");
  document.documentElement.dataset.theme = ["light", "dark"].includes(t) ? t : "system";
}

// ---------------- สิทธิ์ (GPS / กล้อง / ไมค์) ----------------
async function readPerms() {
  const out = {};
  for (const k of ["geolocation"]) {
    try { out[k] = navigator.permissions ? (await navigator.permissions.query({ name: k })).state : "unsupported"; }
    catch { out[k] = k === "geolocation" && navigator.geolocation ? "prompt" : "unsupported"; }
  }
  S.perms = out;
}
async function askPerm(k) {
  try {
    if (k === "geolocation") await new Promise((res, rej) => navigator.geolocation.getCurrentPosition(res, rej, { timeout: 10000 }));
    else { const st = await navigator.mediaDevices.getUserMedia(k === "camera" ? { video: true } : { audio: true }); st.getTracks().forEach((t) => t.stop()); }
  } catch { /* ผู้ใช้ปฏิเสธ → แสดงวิธีเปิด */ }
  await readPerms();
  if (S.perms[k] === "denied") showPermHelp(k);
}
function showPermHelp(k) {
  const name = { geolocation: "ตำแหน่ง", camera: "กล้อง", microphone: "ไมโครโฟน" }[k];
  const ua = navigator.userAgent;
  const how = /iPhone|iPad/.test(ua) ? `iPhone: แอปตั้งค่า → Safari → ${name} → อนุญาต (หรือแตะ "aA" ที่ช่องที่อยู่ → การตั้งค่าเว็บไซต์)`
    : /Android/.test(ua) ? `Android (Chrome): แตะไอคอนแม่กุญแจหน้าที่อยู่เว็บ → สิทธิ์ → ${name} → อนุญาต`
    : `คอมพิวเตอร์: คลิกไอคอนแม่กุญแจ/การตั้งค่าเว็บไซต์ข้างที่อยู่เว็บ → ${name} → อนุญาต แล้วโหลดหน้าใหม่`;
  S.permHelp = `เบราว์เซอร์ไม่อนุญาตให้เว็บเปิดหน้าตั้งค่าสิทธิ์ให้เองได้ — ${how}`;
}

// ---------------- ครอบครัว ----------------
const b64url = (b) => b.replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const unb64url = (u) => { const t = u.replace(/-/g, "+").replace(/_/g, "/"); return t + "=".repeat((4 - (t.length % 4)) % 4); };
function pairLink(k) { return `${location.origin}/#pair=${k.keyId}.${b64url(k.pub)}`; }
async function ensureFamilyKey() {
  let k = store.get("familyKey");
  if (!k) { k = await fr.newIdentity(); store.set("familyKey", k); }
  S.familyKey = k;
  return k;
}
async function handlePairHash() {
  const m = location.hash.match(/#pair=([^.&]+)\.([^&]+)/);
  if (!m) return false;
  history.replaceState(null, "", location.pathname + location.search);
  const key = { keyId: m[1], pub: unb64url(m[2]) };
  if (!(await fr.isValidKey(key))) { toast("QR นี้ไม่ใช่ QR ครอบครัวของ FloodRescue"); return false; }
  const mine = await ensureFamilyKey();
  if (key.keyId === mine.keyId) { toast("นี่คือ QR ของคุณเอง"); return false; }
  const label = (prompt("ตั้งชื่อญาติคนนี้ (เช่น แม่ ลูก)", "ญาติ") || "ญาติ").slice(0, 30);
  const list = store.get("familyContacts", []).filter((c) => c.keyId !== key.keyId);
  list.push({ label, ...key }); store.set("familyContacts", list);
  toast(`เชื่อมกับ "${label}" แล้ว — เมื่อคุณกด SOS ${label} จะได้รับแจ้ง`);
  S.justPaired = true;
  return true;
}
function watchFamily() {
  if (!S.familyKey || S.offFamily) return;
  const offs = new Map();
  S.offFamily = be.observeFamilyInbox(S.familyKey.keyId, async (envs) => {
    const now = Date.now(); const items = [];
    for (const e of envs) {
      if (!e || now > e.expiresAt) continue;
      const pt = await fr.open(e.sealed, S.familyKey); if (!pt) continue;
      try { items.push({ id: e.id, p: JSON.parse(pt), statuses: (S.familyAlerts || []).find((x) => x.id === e.id)?.statuses || [] }); } catch {}
      if (!offs.has(e.id)) offs.set(e.id, be.observeStatus(e.id, async (list) => {
        const sts = []; for (const s of list) { const t = await fr.open(s, S.familyKey); if (t) try { sts.push(JSON.parse(t)); } catch {} }
        const a = (S.familyAlerts || []).find((x) => x.id === e.id); if (a) { a.statuses = sts.sort((x, y) => x.at - y.at); if (S.screen === "family") render(); }
      }));
    }
    S.familyAlerts = items.sort((a, b) => b.p.createdAt - a.p.createdAt);
    if (S.screen === "family") render();
  });
}

// ---------------- เริ่ม ----------------
async function start() {
  applyTheme();
  const consent = store.get("consent");
  await ensureFamilyKey();
  // ลิงก์เชื่อมญาติ (#pair=) ทำทันทีในเครื่อง ไม่ต้องรอเซิร์ฟเวอร์
  const paired = await handlePairHash();
  go(consent && consent.v === POLICY_VERSION ? (paired ? "family" : "mode") : "consent");
  if (paired) S.mode = "user";
  window.addEventListener("hashchange", async () => { if (await handlePairHash()) go("family"); });
  watchFamily();
  if (store.get("activeCase")) watchStatus();
  // ตรวจเวอร์ชันเบื้องหลัง (เน็ตช้าไม่ทำให้หน้าค้าง)
  be.fetchAppConfig().then((upd) => {
    if (upd && upd.minSupportedWeb && upd.minSupportedWeb > 21 && /^https:\/\//.test(upd.webUrl || "")) go("force");
  }).catch(() => {});
}

// หน้ายืนยัน: ส่งเองหลังนับถอยหลัง (ตั้งค่า 3–30 วิ ค่าเริ่ม 10) · ไปหน้าอื่น/แก้ไข/ยกเลิก/หยุดนับ = ไม่ส่ง
const { AUTO_SEND, clampAutoSend } = fr;
const autoSendSec = () => clampAutoSend(store.get("autoSendSec", AUTO_SEND.def));
const sendLabel = () => (S.busy ? "กำลังส่ง..." : S.left != null ? `ยืนยันส่งเลย (${S.left})` : "ยืนยันส่ง");
function startAutoSend() {
  if (S.sendError) { S.left = null; S.paused = true; return; }   // เพิ่งส่งไม่สำเร็จ: ไม่นับส่งซ้ำเอง ให้ผู้ใช้กดเอง
  S.paused = false; S.left = autoSendSec();
  S.timer = setInterval(() => {
    if (S.screen !== "confirm" || S.busy || S.left == null) { clearInterval(S.timer); return; }
    S.left -= 1;
    if (S.left <= 0) { clearInterval(S.timer); S.left = null; send(); return; }
    // อัปเดตเฉพาะตัวเลข ไม่วาดทั้งหน้าใหม่ (ไม่เลื่อนจอที่ผู้ใช้กำลังอ่าน)
    const b = $("[data-testid=sos-confirm-send]"); if (b) b.textContent = sendLabel();
    const t = $("[data-testid=auto-send-left]"); if (t) t.textContent = S.left;
  }, 1000);
}
// มีข้อมูลให้ตรวจไหม (ข้อความที่พิมพ์ หรือปุ่มลัดอย่างน้อย 1) — ไม่มี = ใช้ได้แค่ "ส่ง SOS เลย"
const hasInfo = () => !!(S.sos.text.trim() || S.sos.shortcuts.size);
const netPill = () => `<p class="small" data-testid="net-status">${S.online === true ? "🟢 ต่อเซิร์ฟเวอร์แล้ว" : S.online === false ? "🔴 ยังต่อเซิร์ฟเวอร์ไม่ได้ — ตรวจเน็ต (ส่งแล้วจะรอให้ต่อได้)" : "⚪ กำลังต่อเซิร์ฟเวอร์…"}</p>`;
function watchNet() {   // ต่อเมื่อเข้าหน้า SOS เท่านั้น (Spark จำกัด 100 การเชื่อมต่อพร้อมกัน — ไม่เปิดค้างทุกหน้า)
  if (S.offNet || !be.onConnected) return;
  S.offNet = be.onConnected((v) => { S.online = v; const el = $("[data-testid=net-status]"); if (el) el.outerHTML = netPill(); });
}
function go(screen) { if (screen === "sos" || screen === "confirm") watchNet(); S.screen = screen; clearInterval(S.timer); S.left = null; if (screen === "confirm") startAutoSend(); render(); window.scrollTo(0, 0); }
function toast(m) { S.msg = m; render(); setTimeout(() => { if (S.msg === m) { S.msg = ""; render(); } }, 3500); }

// ---------------- หน้าจอ ----------------
const header = (title, sub, color, back = true) => `<header class="hd" style="background:${color}">
  ${back ? `<button class="back" data-act="back" data-testid="back" aria-label="กลับ">←</button>` : ""}<div><h1>${title}</h1>${sub ? `<p>${sub}</p>` : ""}</div></header>`;
const call1669 = `<a class="btn outline-red" href="tel:1669" data-testid="call-1669">📞 โทร 1669 (การแพทย์ฉุกเฉิน)</a>`;

const screens = {
  consent() {
    const c = store.get("draftConsent", {});
    const items = [["POLICY", "ยอมรับนโยบายความเป็นส่วนตัว", true], ["TERMS", "ยอมรับข้อตกลงการใช้งาน (ไม่แทนสายด่วน)", true], ["LOCATION_SOS", "ใช้ตำแหน่งตอนกดขอความช่วยเหลือ", true], ["ARCHIVE_90D", "เก็บบันทึกปิดผนึก 90 วัน (เลือกได้)", false], ["FEEDBACK_CONTACT", "ให้ติดต่อกลับเรื่องข้อเสนอแนะได้ (เลือกได้)", false]];
    const ok = items.filter((x) => x[2]).every((x) => c[x[0]]);
    return header("ความยินยอมของคุณ", "อ่านสรุปแล้วติ๊กทีละข้อ", "#1565C0", false) + `<main>
      <div class="card warn">อันตรายถึงชีวิต? โทรได้เลยโดยไม่ต้องยินยอม ${call1669}</div>
      <div class="card"><b>สรุป</b><ol class="small"><li>แอปนี้ไม่แทนสายด่วน</li><li>พิกัดและข้อมูลถูกเข้ารหัสในเครื่อง ส่งถึงผู้ช่วยเหลือใกล้คุณเท่านั้น</li><li>เคสจบ (ช่วยสำเร็จ/ยกเลิก) ลบทันที · ยังไม่ได้รับความช่วยเหลือ = เคสยังอยู่จนกว่าจะจบ</li><li>เว็บทดสอบ: อย่าใส่ข้อมูลส่วนตัวจริง</li></ol>
      <a href="policy.html" target="_blank">อ่านนโยบายฉบับเต็ม</a></div>
      ${items.map(([k, t, req]) => `<label class="row card"><input type="checkbox" data-consent="${k}" data-testid="consent-${k}" ${c[k] ? "checked" : ""}> <span>${t}${req ? ' <em class="req">จำเป็น</em>' : ""}</span></label>`).join("")}
      <button class="btn blue" data-act="consentDone" data-testid="consent-confirm" ${ok ? "" : "disabled"}>ยืนยัน</button></main>`;
  },
  mode() {
    return `<header class="brand"><div class="logo">🛡️</div><div><h1>FloodRescue AI</h1><p>เลือกว่าคุณมาในฐานะอะไร</p></div></header><main>
      <div class="modecard red" data-act="userMenu" data-testid="mode-user"><h2>👤 ผู้ใช้ทั่วไป</h2><p>ขอความช่วยเหลือ / ดูสถานะเคส</p>
        <button class="btn white big" data-act="sos" data-testid="sos-quick">✱ SOS ขอความช่วยเหลือทันที</button></div>
      <div class="modecard blue" data-act="rescuer" data-testid="mode-rescuer"><h2>🤝 ผู้ช่วยเหลือ</h2><p>รับเคส นำทาง อัปเดตสถานะ</p></div>
      <p class="foot">เว็บ ${VERSION} · ${cfg.emulator ? "Firebase Emulator (ทดสอบในเครื่อง)" : "Firebase: " + esc(cfg.firebase?.projectId)} · <a href="#" data-act="about" data-testid="about">เกี่ยวกับ</a></p></main>`;
  },
  userMenu() {
    const active = store.get("activeCase");
    return header("โหมดผู้ใช้ทั่วไป", "ขอความช่วยเหลือ · ดูสถานะ", "#D32F2F") + `<main>
      <button class="btn red big" data-act="sos" data-testid="sos">SOS ขอความช่วยเหลือ</button>
      ${active ? `<button class="card link" data-act="status" data-testid="open-status">เคสของคุณกำลังดำเนินการ — แตะเพื่อดูสถานะ</button>` : ""}
      <button class="card link" data-act="status" data-testid="menu-status">สถานะเคสของฉัน</button>
      <button class="card link" data-act="profile" data-testid="menu-profile">🪪 ข้อมูลของฉัน<br><span class="small">ชื่อ เบอร์ ที่อยู่ สุขภาพ — เก็บในเครื่องนี้ แนบไปตอน SOS เฉพาะช่องที่เปิดแชร์</span></button>
      <button class="card link" data-act="family" data-testid="menu-family">👪 ครอบครัว & ผู้ติดต่อฉุกเฉิน<br><span class="small">เชื่อมกับญาติด้วย QR · ญาติใช้ Android หรือ iPhone ก็ได้</span></button>
      <a class="card link" href="tel:1669">เบอร์ฉุกเฉิน: 1669 · 1784 · 191 · 199</a>
      <button class="card link" data-act="settings" data-testid="menu-settings">⚙️ ตั้งค่า<br><span class="small">สิทธิ์ GPS/กล้อง/ไมค์ · ความยินยอม · ธีม · แนะนำการปรับปรุง</span></button>
      <button class="linkbtn" data-act="mode">สลับเป็นโหมดผู้ช่วยเหลือ</button></main>`;
  },
  sos() {
    const chips = [["elders", "ผู้สูงอายุ"], ["bedridden", "ติดเตียง"], ["children", "เด็ก"], ["disease", "โรคประจำตัว"], ...Object.entries(fr.HAZARDS), ["none", "ไม่มีผู้สูงอายุ/เด็ก/ผู้ป่วย"]];
    return header("ขอความช่วยเหลือ", "ขั้นที่ 1 จาก 3", "#D32F2F") + `<main>
      <h2>เกิดอะไรขึ้น?</h2>
      <textarea id="sosText" data-testid="sos-text" placeholder="เช่น ยายติดเตียง น้ำถึงเอว">${esc(S.sos.text)}</textarea>
      <p class="small">🎤 แตะปุ่มไมค์บนคีย์บอร์ดเพื่อพูดแทนพิมพ์</p>
      <div class="chips">${chips.map(([k, t]) => `<button class="chip ${S.sos.shortcuts.has(k) ? "on" : ""}" data-act="chip" data-k="${k}" data-testid="chip-${k}">${t}</button>`).join("")}</div>
      <button class="btn red" data-act="sendNoInfo" data-testid="sos-send-now" ${S.busy ? "disabled" : ""}>ส่ง SOS เลย (ไม่ต้องใส่ข้อมูล)</button>
      <button class="btn outline" data-act="prepare" data-testid="sos-next" ${S.busy || !hasInfo() ? "disabled" : ""}>ตรวจข้อมูลก่อนส่ง →</button>
      <p class="small" data-testid="sos-next-hint" ${hasInfo() ? "hidden" : ""}>พิมพ์เล่าเหตุการณ์หรือแตะปุ่มลัดก่อน จึงจะตรวจข้อมูลได้ · ไม่มีเวลา กด "ส่ง SOS เลย"</p>
      ${call1669}</main>`;
  },
  confirm() {
    // ป๊อปอัปตรวจข้อมูลก่อนส่ง (ทับหน้า SOS): แสดงแค่สิ่งที่ต้องตรวจ · ปุ่มอยู่ล่างป๊อปอัปเสมอ ไม่ต้องเลื่อนหา
    // ส่งเองหลังนับถอยหลังตามตั้งค่า (3–30 วิ) · หยุดนับ/แก้ไข/ยกเลิก = ไม่ส่ง
    const p = S.prepared; const [lab, col] = TH_PRI[p.triage.priority];
    const d = p.draft;
    const tags = [["elders", "ผู้สูงอายุ"], ["bedridden", "ติดเตียง"], ["children", "เด็ก"], ["disease", "โรคประจำตัว"]]
      .filter(([k]) => S.sos.shortcuts.has(k)).map(([, t]) => t);
    const hz = d.hazards.map((h) => fr.hazardLabel(h));
    const prof = Object.entries(p.profile || {});
    return screens.sos() + `<div class="modal-back" data-testid="confirm-modal"><div class="modal" role="dialog" aria-modal="true" aria-labelledby="cfTitle">
      <div class="modal-body">
        <h2 id="cfTitle">ตรวจข้อมูลก่อนส่ง</h2>
        ${S.left != null ? `<p class="autosend" data-testid="auto-send">ส่งอัตโนมัติใน <b data-testid="auto-send-left">${S.left}</b> วินาที <button class="linkbtn" data-act="pauseAuto" data-testid="auto-send-pause">หยุดนับ</button></p>`
          : `<p class="small">${S.paused ? "หยุดนับแล้ว — " : ""}ถูกต้องแล้วกด <b>ยืนยันส่ง</b></p>`}
        ${S.sendError ? `<div class="card warn" data-testid="send-error">${esc(S.sendError)}<br><span class="small">กด "ยืนยันส่ง" เพื่อลองใหม่ (ไม่เกิดเคสซ้ำ) หรือโทร 1669</span></div>` : ""}
        <div class="cf" data-testid="confirm-situation">
          <span class="pill" style="background:${col}">${lab}</span>
          <p class="cf-text">${p.note.trim() ? esc(p.note.trim()) : `<span class="small">ไม่ได้พิมพ์ข้อความ</span>`}</p>
          ${tags.length ? `<p>${tags.join(" · ")}</p>` : ""}
          ${hz.length ? `<p class="cf-hz">${hz.join(" · ")}</p>` : ""}
          <p class="small">${p.lat != null ? "📍 ได้ตำแหน่ง GPS แล้ว" : `⚠️ ไม่พบตำแหน่ง — ผู้ช่วยเหลือจะหาคุณไม่เจอ <button class="linkbtn" data-act="settings" data-testid="go-perm-settings">เปิดสิทธิ์ตำแหน่ง</button>`}</p>
        </div>
        <p class="small" data-testid="confirm-sender">ผู้ส่ง: ${prof.length ? prof.map(([, v]) => esc(v)).join(" · ")
          : `ไม่ได้แชร์ข้อมูล <button class="linkbtn" data-act="profile" data-testid="confirm-go-profile">กรอก/เปิดแชร์</button>`}</p>
        ${netPill()}
      </div>
      <div class="modal-foot">
        <button class="btn red big" data-act="send" data-testid="sos-confirm-send" ${S.busy ? "disabled" : ""}>${sendLabel()}</button>
        <div class="row2"><button class="btn outline" data-act="sos" data-testid="sos-edit">แก้ไข</button><button class="btn outline" data-act="cancelPrep" data-testid="sos-cancel">ยกเลิก</button></div>
      </div></div></div>`;
  },
  profile() {
    const pr = store.get("profile", {});
    const f = (k, label, ph = "", type = "text") => `<label class="fld">${label}<input data-prof="${k}" data-testid="profile-${k}" type="${type}" maxlength="120" value="${esc(pr[k] || "")}" placeholder="${ph}"></label>`;
    const sh = (k, label) => `<label class="row"><input type="checkbox" data-prof-share="${k}" data-testid="profile-share-${k}" ${pr["share_" + k] ? "checked" : ""}> แชร์${label}กับผู้ช่วยเหลือตอน SOS</label>`;
    return header("ข้อมูลของฉัน", "เก็บในเบราว์เซอร์เครื่องนี้เท่านั้น", "#D32F2F") + `<main>
      <div class="card warn small">เว็บนี้เป็นเวอร์ชันทดสอบ — อย่าใส่ข้อมูลจริงของใคร</div>
      <div class="card">${f("name", "ชื่อ")}${sh("name", "ชื่อ")}</div>
      <div class="card">${f("phone", "เบอร์โทร", "08x-xxx-xxxx", "tel")}${sh("phone", "เบอร์")}</div>
      <div class="card">${f("address", "ที่อยู่")}${f("landmark", "จุดสังเกต", "เช่น บ้านสีฟ้าตรงข้ามวัด")}${sh("address", "ที่อยู่/จุดสังเกต")}</div>
      <div class="card">${f("diseases", "โรคประจำตัว")}${f("bloodType", "กรุ๊ปเลือด")}${f("medications", "ยาที่ใช้")}${sh("health", "ข้อมูลสุขภาพ")}</div>
      <button class="btn red" data-act="saveProfile" data-testid="profile-save">บันทึก</button>
      <button class="btn outline" data-act="clearProfile" data-testid="profile-clear">ลบข้อมูลของฉันทั้งหมด</button></main>`;
  },
  status() {
    const a = store.get("activeCase");
    if (!a) return header("สถานะเคสของฉัน", "", "#D32F2F") + `<main><div class="card">ตอนนี้ไม่มีเคสที่กำลังดำเนินการ</div><button class="btn red" data-act="sos" data-testid="sos">SOS</button></main>`;
    const last = S.statuses[S.statuses.length - 1];
    const rescued = last?.status === "RESCUED";
    return header("สถานะเคสของฉัน", "", "#D32F2F") + `<main>
      <div class="card pri" style="background:${rescued ? "#2E7D32" : "#D32F2F"}" data-testid="case-status"><b>${fr.STATUS_TH[last?.status || "SENT"]}</b><br>ส่งเมื่อ ${new Date(a.createdAt).toLocaleTimeString("th-TH")}</div>
      <div class="card small" data-testid="case-saved">✅ เซิร์ฟเวอร์ยืนยันรับเคสแล้ว${a.savedAt ? ` ${new Date(a.savedAt).toLocaleTimeString("th-TH")}` : ""} · รหัสเคส <code>${esc(a.id)}</code><br>ส่งถึง: ผู้ช่วยเหลือ ${a.rescuerCount} คน · ญาติ ${a.familyCount || 0} คน</div>
      ${a.rescuerCount === 0 && !last ? `<div class="card warn">ยังไม่มีผู้ช่วยเหลือในพื้นที่ — หน้านี้จะหาเพิ่มทุก 30 วินาที ${call1669}</div>` : ""}
      <div class="card"><b>ความคืบหน้า</b><ul>${[["SENT", a.createdAt], ...S.statuses.map((s) => [s.status, s.at])].map(([s, t]) => `<li>${new Date(t).toLocaleTimeString("th-TH")} ${fr.STATUS_TH[s]}</li>`).join("")}</ul></div>
      ${rescued ? `<button class="btn green" data-act="finish" data-testid="case-finish">ปิดเคส (ลบข้อมูลในเครื่อง)</button>` : `<button class="btn outline" data-act="cancelCase" data-testid="case-cancel">ยกเลิกเคส</button>`}
      ${call1669}</main>`;
  },
  rescuer() {
    const online = store.get("rescuerOnline");
    return header("โหมดผู้ช่วยเหลือ", online ? `ออนไลน์ · โซน ${online.cell}` : "ออฟไลน์", "#1565C0") + `<main>
      ${!store.get("rescuerTerms") ? `<div class="card"><b>ข้อตกลงผู้ช่วยเหลือ</b><ol class="small"><li>ใช้ข้อมูลเพื่อช่วยเหลือเท่านั้น ห้ามแคป/ส่งต่อ</li><li>ส่งแค่โซนหยาบ ~5 กม. ลบเมื่อออฟไลน์</li><li>Google Maps ไม่รู้ว่าถนนไหนน้ำท่วม</li></ol>
        <button class="btn blue" data-act="acceptTerms" data-testid="rescuer-accept-terms">ยอมรับข้อตกลง</button></div>` : `
      <button class="btn ${online ? "outline" : "blue"} big" data-act="toggleOnline" data-testid="rescuer-toggle-online" ${S.busy ? "disabled" : ""}>${online ? "ออฟไลน์" : "พร้อมช่วยเหลือ (ออนไลน์)"}</button>
      <h2>เคสใกล้ฉัน (${S.cases.length})</h2>
      ${S.cases.length ? "" : `<p class="small">${online ? "ยังไม่มีเคส หน้านี้อัปเดตเอง" : "ออนไลน์ก่อนจึงจะเห็นเคส"}</p>`}
      ${S.cases.map((c, i) => { const [lab, col] = TH_PRI[c.p.priority] || TH_PRI.HIGH; return `<button class="card case" style="border-left:8px solid ${col}" data-act="openCase" data-i="${i}" data-testid="case-${i}"><b style="color:${col}">${lab}</b> · คะแนน ${c.p.score}<br><span class="small">${fr.STATUS_TH[c.my] || ""} ${c.p.lat == null ? "· ตำแหน่งโดยประมาณ" : ""}</span></button>`; }).join("")}`}
      <button class="card link" data-act="settings" data-testid="menu-settings">⚙️ ตั้งค่า<br><span class="small">สิทธิ์ GPS · ความยินยอม · ธีม · แนะนำการปรับปรุง</span></button>
      <button class="linkbtn" data-act="mode">สลับเป็นโหมดผู้ใช้</button></main>`;
  },
  caseDetail() {
    const c = S.cases[S.caseIdx]; if (!c) return screens.rescuer();
    const [lab, col] = TH_PRI[c.p.priority] || TH_PRI.HIGH; const d = c.p.draft; const u = (v) => (v == null ? "ไม่ทราบ" : v);
    const lat = (c.p.lat ?? c.p.approxLat).toFixed(5), lng = (c.p.lng ?? c.p.approxLng).toFixed(5);
    const nxt = fr.nextStatus(c.my);
    return header("รายละเอียดเคส", "", "#1565C0") + `<main>
      <div class="card pri" style="background:${col}"><b>${lab}</b><br>คะแนน ${c.p.score} · ผู้สูงอายุ ${u(d.elders)} · ติดเตียง ${u(d.bedridden)} · เด็ก ${u(d.children)}</div>
      ${nxt ? `<button class="btn green" data-act="nextStatus" data-testid="rescuer-next-status" ${S.busy ? "disabled" : ""}>${fr.ACTION_TH[nxt]}</button>` : ""}
      <a class="btn blue" target="_blank" rel="noopener" data-testid="rescuer-navigate" href="https://www.google.com/maps/dir/?api=1&destination=${lat},${lng}" data-act="navWarn">นำทาง (Google Maps)</a>
      ${(d.hazards || []).length ? `<div class="card warn" data-testid="case-hazards"><b>แจ้งเพิ่ม: ${d.hazards.map((h) => esc(fr.hazardLabel(h))).join(" · ")}</b></div>` : ""}
      <div class="card" data-testid="case-sender"><b>ผู้ขอความช่วยเหลือ</b><br>${Object.entries(c.p.profile || {}).length
        ? Object.entries(c.p.profile).map(([k, v]) => k === "phone" ? `เบอร์: <a href="tel:${esc(String(v).replace(/[^0-9+]/g, ""))}">${esc(v)}</a>` : `${PROFILE_LABEL[k] || esc(k)}: ${esc(v)}`).join("<br>")
        : "ผู้ขอไม่ได้แชร์ชื่อ/เบอร์"}<br>ข้อความ: ${esc(c.p.note || "ไม่มี")}</div>
      <div class="card small">พิกัด ${lat}, ${lng} ${c.p.lat == null ? "(ตำแหน่งโดยประมาณ ≈5 กม.)" : ""}<br>อุปกรณ์: ${esc(c.p.equipment.join(" · "))}<br>ส่งมาเมื่อ ${new Date(c.p.createdAt).toLocaleString("th-TH")}</div>
      <p class="small">Google จะรู้พิกัดปลายทาง และไม่รู้ว่าถนนไหนน้ำท่วม — ประเมินเส้นทางเอง</p></main>`;
  },
  family() {
    const me = S.familyKey; const contacts = store.get("familyContacts", []);
    const link = me ? pairLink(me) : "";
    const qr = me ? (() => { const q = qrcode(0, "M"); q.addData(link); q.make(); return q.createSvgTag({ cellSize: 4, margin: 2, scalable: true }); })() : "";
    const acked = new Set(store.get("familyAcked", []));
    const alerts = (S.familyAlerts || []).filter((a) => !acked.has(a.id));
    return header("ครอบครัว & ผู้ติดต่อฉุกเฉิน", "เชื่อมกันครั้งเดียว ใช้ได้ทุกครั้งที่ขอความช่วยเหลือ", "#D32F2F") + `<main>
      <div class="card"><b>QR ของฉัน</b><p class="small">ให้ญาติสแกนด้วยกล้องมือถือ (iPhone/iPad/Android) → เปิดเว็บนี้แล้วเชื่อมกันอัตโนมัติ · ญาติที่ใช้แอป Android สแกนจากเมนูครอบครัวในแอปได้เลย<br>เมื่อญาติกด SOS คุณจะได้รับแจ้งที่หน้านี้ (ข้อความเข้ารหัส อ่านได้เฉพาะเครื่องคุณ)</p>
        <div class="qrbox" data-testid="family-qr">${qr}</div>
        <button class="btn outline" data-act="copyPair" data-testid="family-copy-link">คัดลอกลิงก์เชื่อมกับญาติ</button></div>
      <div class="card"><b>ญาติที่จะได้รับแจ้งเมื่อฉันกด SOS (${contacts.length})</b>
        ${contacts.length ? contacts.map((c, i) => `<div class="other"><span>${esc(c.label)} <span class="small">· ${esc(c.keyId)}</span></span><button class="btn tonal" data-act="rmContact" data-i="${i}" data-testid="family-remove-${i}">ลบ</button></div>`).join("")
          : `<p class="small">ยังไม่มี — สแกน QR ของญาติด้วยกล้องมือถือ หรือเปิดลิงก์ที่ญาติส่งมา</p>`}</div>
      <div class="card"><b>แจ้งเตือนจากญาติ (${alerts.length})</b>
        ${alerts.length ? alerts.map((a) => { const [lab, col] = TH_PRI[a.p.priority] || TH_PRI.HIGH; const last = a.statuses[a.statuses.length - 1];
          const done = last && (last.status === "RESCUED" || last.status === "CANCELLED");   // v0.3.0 ข้อ a: เห็นสถานะสุดท้ายหลังญาติปิดเคส
          return `<div class="case" style="border-left:6px solid ${col};padding-left:10px;margin:8px 0" data-testid="family-alert"><b style="color:${col}">ญาติขอความช่วยเหลือ · ${lab}</b>${done ? ` <span class="badge" data-testid="family-done">✅ จบแล้ว</span>` : ""}<br>
            <span class="small">${new Date(a.p.createdAt).toLocaleString("th-TH")} · ${fr.STATUS_TH[last?.status || "SENT"]}${last ? ` (${new Date(last.at).toLocaleTimeString("th-TH")})` : ""}</span><br>
            ${done ? `<button class="btn tonal" data-act="ackAlert" data-id="${esc(a.id)}" data-testid="family-ack">รับทราบ (ซ่อน)</button><br>` : ""}
            ${a.p.lat != null ? `<a target="_blank" rel="noopener" href="https://www.google.com/maps/search/?api=1&query=${a.p.lat},${a.p.lng}">ดูบนแผนที่</a>` : `<span class="small">ไม่มีพิกัด GPS</span>`}</div>`; }).join("")
          : `<p class="small">ยังไม่มีแจ้งเตือน</p>`}</div>
      <p class="small">การเชื่อมทำต่อหน้ากัน (สแกน QR) เพื่อกันคนแอบอ้าง · ลบญาติออกได้ทุกเมื่อ</p></main>`;
  },
  settings() {
    const col = S.mode === "rescuer" ? "#1565C0" : "#D32F2F";
    const theme = store.get("theme", "system");
    const c = store.get("consent", {});
    const u = S.update; const P = S.perms || {};
    const TH = { granted: ["อนุญาตแล้ว", "#2E7D32"], denied: ["ถูกปฏิเสธ", "#C62828"], prompt: ["ยังไม่ได้ขอ", "#8a6d00"], unsupported: ["เบราว์เซอร์ไม่รองรับ", "#777"] };
    const perm = (key, title, use) => { const [t, cc] = TH[P[key] || "prompt"] || TH.prompt; return `<div class="perm" data-testid="perm-${key}">
        <div><b>${title}</b> <span class="pill" style="background:${cc}">${t}</span><br><span class="small">${use}</span></div>
        ${P[key] === "denied" ? `<button class="btn tonal" data-act="permHelp" data-k="${key}" data-testid="perm-${key}-settings">วิธีเปิด</button>` : P[key] === "granted" || P[key] === "unsupported" ? "" : `<button class="btn tonal" data-act="permAsk" data-k="${key}" data-testid="perm-${key}-ask">ขอสิทธิ์</button>`}</div>`; };
    const opt = [["ARCHIVE_90D", "เก็บบันทึกปิดผนึก 90 วัน"], ["FEEDBACK_CONTACT", "ให้ติดต่อกลับเรื่องข้อเสนอแนะ"]];
    return header("ตั้งค่า", "สิทธิ์ ความเป็นส่วนตัว การแสดงผล", col) + `<main>
      <h2>สิทธิ์ของเว็บ</h2><div class="card">
        ${perm("geolocation", "📍 ตำแหน่ง (GPS)", "ใช้ตอนกด SOS และตอนผู้ช่วยเหลือออนไลน์เท่านั้น ไม่ติดตามตลอดเวลา")}
        <p class="small">🎤 พูดแทนพิมพ์: แตะปุ่มไมค์บนคีย์บอร์ดของเครื่อง (เว็บไม่ขอสิทธิ์ไมค์ เพื่อไม่ส่งเสียงขึ้นเซิร์ฟเวอร์)<br>📷 เชื่อมกับญาติ: สแกน QR ด้วยแอปกล้องของเครื่อง (เว็บไม่ขอสิทธิ์กล้อง)</p>
        ${S.permHelp ? `<div class="card warn small" data-testid="perm-help">${S.permHelp}</div>` : ""}</div>
      <h2>ความยินยอมของฉัน</h2><div class="card">
        <p class="small">จำเป็น (ยินยอมแล้ว): นโยบาย · ข้อตกลง · ใช้ตำแหน่งตอน SOS<br>บันทึกเมื่อ ${c.at ? new Date(c.at).toLocaleString("th-TH") : "-"} · นโยบายเวอร์ชัน ${c.v ?? "-"}</p>
        ${opt.map(([k, t]) => `<label class="row"><input type="checkbox" data-consent-live="${k}" data-testid="settings-consent-${k}" ${c[k] ? "checked" : ""}> ${t}</label>`).join("")}
        <p class="small">ข้อมูลที่ออกจากเครื่อง: ตอน SOS ส่งพิกัด + สถานการณ์แบบเข้ารหัสเท่านั้น · เว็บนี้ไม่ใช้ AI บนคลาวด์</p>
        <button class="btn outline" data-act="withdraw" data-testid="consent-withdraw">ถอนความยินยอมทั้งหมด</button></div>
      ${S.mode !== "rescuer" ? `<h2>ส่ง SOS อัตโนมัติ</h2><div class="card">
        <label class="fld">หน้ายืนยันจะส่งเองหลัง <b data-testid="auto-send-value">${autoSendSec()}</b> วินาที
          <input type="range" min="${AUTO_SEND.min}" max="${AUTO_SEND.max}" step="1" value="${autoSendSec()}" data-auto-send data-testid="auto-send-range"></label>
        <p class="small">${AUTO_SEND.min}–${AUTO_SEND.max} วินาที · ค่าเริ่ม ${AUTO_SEND.def} · กด "หยุดนับ" ในหน้ายืนยันได้ทุกครั้ง</p></div>` : ""}
      <h2>การแสดงผล</h2><div class="card">${[["system", "ตามอุปกรณ์"], ["light", "สว่าง"], ["dark", "มืด"]].map(([k, t]) => `<label class="row"><input type="radio" name="theme" data-theme-pick="${k}" data-testid="theme-${k}" ${theme === k ? "checked" : ""}> ${t}</label>`).join("")}</div>
      <h2>อัปเดต</h2><div class="card">
        <p>เว็บเวอร์ชัน ${VERSION} · แอป Android ล่าสุด ${u ? esc(u.latestVersionName || "-") : "…"}</p>
        <p class="small">เว็บอัปเดตเองทุกครั้งที่โหลดหน้าใหม่</p>
        <button class="btn outline" data-act="checkUpdate" data-testid="check-update">ตรวจหาอัปเดต</button></div>
      <h2>Other</h2><div class="card">
        <div class="other"><span>💬 แนะนำการปรับปรุงแอป</span><button class="btn tonal" data-act="feedback" data-testid="open-feedback">เปิด</button></div>
        ${[["About FloodRescueAI", "#about"], ["Privacy Policy", "docs/privacy.html"], ["Terms of Use", "docs/terms.html"], ["ข้อตกลงผู้ช่วยเหลือ", "docs/rescuer_terms.html"], ["Open-source licenses", "docs/licenses.html"]]
          .map(([t, h]) => `<div class="other"><span>${t}</span>${h === "#about" ? `<button class="btn tonal" data-act="about" data-testid="open-about">เปิด</button>` : `<a class="btn tonal" href="${h}" target="_blank" data-testid="open-${t.split(" ")[0].toLowerCase()}">เปิด</a>`}</div>`).join("")}
        <p class="small">FloodRescue AI เว็บ ${VERSION}</p></div></main>`;
  },
  feedback() {
    const col = S.mode === "rescuer" ? "#1565C0" : "#D32F2F";
    const f = S.fb; const canContact = !!store.get("consent", {}).FEEDBACK_CONTACT;
    if (f.done) return header("แนะนำการปรับปรุงแอป", "", col) + `<main><div class="card">ขอบคุณครับ ข้อเสนอแนะถึงทีมพัฒนาแล้ว 🙏</div><button class="btn outline" data-act="feedbackAgain" data-testid="feedback-again">ส่งอีกเรื่อง</button></main>`;
    const cats = ["ใช้งานยาก", "พบปัญหา/บั๊ก", "อยากให้เพิ่ม", "อื่น ๆ"];
    const ok = f.category && f.rating && f.message.trim();
    return header("แนะนำการปรับปรุงแอป", "ความเห็นของคุณช่วยให้แอปดีขึ้น", col) + `<main>
      <h2>เรื่องอะไร</h2><div class="chips">${cats.map((c) => `<button class="chip ${f.category === c ? "on" : ""}" data-act="fbCat" data-v="${c}" data-testid="fb-cat-${cats.indexOf(c)}">${c}</button>`).join("")}</div>
      <h2>ให้คะแนน</h2><div class="stars">${[1, 2, 3, 4, 5].map((n) => `<button class="star ${f.rating >= n ? "on" : ""}" data-act="fbStar" data-v="${n}" data-testid="fb-star-${n}" aria-label="${n} ดาว">★</button>`).join("")}</div>
      <textarea id="fbMsg" maxlength="1000" data-testid="fb-message" placeholder="เล่าสั้น ๆ ว่าตรงไหนใช้ยาก หรืออยากให้มีอะไร (จำเป็น)">${esc(f.message)}</textarea>
      <p class="small">${f.message.length}/1000 · อย่าใส่ข้อมูลส่วนตัวของคนอื่น</p>
      ${canContact ? `<input id="fbContact" maxlength="100" data-testid="fb-contact" class="input" placeholder="ช่องทางติดต่อกลับ (ไม่บังคับ)" value="${esc(f.contact)}">`
                   : `<p class="small">คุณยังไม่อนุญาตให้ติดต่อกลับ จึงไม่แนบช่องทางติดต่อ — เปิดได้ที่ ตั้งค่า → ความยินยอมของฉัน</p>`}
      <button class="btn ${col === "#1565C0" ? "blue" : "red"}" data-act="fbSend" data-testid="fb-send" ${ok && !S.busy ? "" : "disabled"}>${S.busy ? "กำลังส่ง…" : "ส่งข้อเสนอแนะ"}</button></main>`;
  },
  about() {
    return header("เกี่ยวกับ FloodRescue AI", "", "#1565C0") + `<main><div class="card">
      <p>แอปขอความช่วยเหลือช่วงน้ำท่วม มี 2 โหมดในแอปเดียว: ผู้ใช้ทั่วไป (แดง) และผู้ช่วยเหลือ (ฟ้า)</p>
      <ol class="small"><li>กด SOS</li><li>ตัวจับคำในเครื่องช่วยกรอก (ไม่ส่งข้อความให้ AI คลาวด์ในเว็บนี้)</li><li>เข้ารหัส HPKE ในเครื่อง</li><li>ถึงผู้ช่วยเหลือใกล้คุณ</li><li>ลบเมื่อเคสจบ</li></ol>
      <p class="small">เว็บ ${VERSION} · โครงการต่อยอดจากงาน 15.1a วิชา [course] · <a href="policy.html" target="_blank">นโยบาย</a></p></div></main>`;
  },
  force() {
    return header("ต้องอัปเดตก่อนใช้งาน", "", "#D32F2F", false) + `<main><div class="card">เวอร์ชันนี้เก่าเกินไป กรุณาโหลดหน้าใหม่</div>${call1669}</main>`;
  },
};

function render() {
  $("#app").innerHTML = (screens[S.screen] || screens.mode)() + (S.msg ? `<div class="toast" data-testid="toast">${esc(S.msg)}</div>` : "");
}

// ---------------- การกระทำ ----------------
async function prepare(withText) {
  const text = withText ? S.sos.text : "";
  let d = fr.validateDraft(fr.keywordExtract(text));
  if (S.sos.shortcuts.has("none")) d = fr.applyNoVulnerable(d);   // v3: ผู้ใช้บอกเองว่าไม่มีกลุ่มเปราะบาง
  if (S.sos.shortcuts.has("elders")) d.elders = Math.max(d.elders || 0, 1);
  if (S.sos.shortcuts.has("bedridden")) d.bedridden = Math.max(d.bedridden || 0, 1);
  if (S.sos.shortcuts.has("children")) d.children = Math.max(d.children || 0, 1);
  if (S.sos.shortcuts.has("disease") && !d.diseases.length) d.diseases = ["โรคประจำตัว (ไม่ระบุ)"];
  d = fr.validateDraft({ ...d, hazards: [...d.hazards, ...[...S.sos.shortcuts].filter((k) => k in fr.HAZARDS)] });
  const pos = await locate();
  S.prepared = { draft: d, triage: fr.triage(d), lat: pos?.[0] ?? null, lng: pos?.[1] ?? null, note: text, profile: shareableProfile() };
}

function locate() {
  if (cfg.fixedLocation) return Promise.resolve(cfg.fixedLocation);          // ทดสอบ/บอท
  if (cfg.allowLocationParam) {   // โปรเจกต์ทดสอบเท่านั้น: บอทกำหนดพิกัดผ่าน ?lat=&lng=
    const q = new URLSearchParams(location.search), la = parseFloat(q.get("lat")), ln = parseFloat(q.get("lng"));
    if (Number.isFinite(la) && Number.isFinite(ln)) return Promise.resolve([la, ln]);
  }
  return new Promise((res) => {
    if (!navigator.geolocation) return res(null);
    setTimeout(() => res(null), 10000);   // timeout ของ geolocation เริ่มนับหลังผู้ใช้ตอบสิทธิ์ — ถ้าไม่ตอบหน้าต่างขอสิทธิ์ จะค้างตลอด
    navigator.geolocation.getCurrentPosition((p) => res([p.coords.latitude, p.coords.longitude]), () => res(null), { timeout: 8000, maximumAge: 120000 });
  });
}

const STAGE_TH = { start: "เริ่มส่ง", findRescuers: "หาผู้ช่วยเหลือ", family: "เตรียมส่งญาติ", publish: "บันทึกลงเซิร์ฟเวอร์", published: "หลังบันทึก" };
async function send() {
  if (S.busy) return; S.busy = true; clearInterval(S.timer); render();
  const stage = (x) => { S.stage = x; };
  try {
    S.sendError = ""; const p = S.prepared; stage("start");
    if (p.lat == null) throw new Error("ไม่มีตำแหน่ง — โทร 1669");
    const cell = fr.geohash(p.lat, p.lng);
    stage("findRescuers"); const rescuers = await be.findRescuers(cell);
    const archiveKey = store.get("consent")?.ARCHIVE_90D ? await be.archivePublicKey() : null;
    stage("family"); const family = [];
    for (const c of store.get("familyContacts", [])) if (await fr.isValidKey(c)) family.push({ keyId: c.keyId, pub: c.pub });
    const { env, caseKey, dek } = await fr.buildIncident({ draft: p.draft, lat: p.lat, lng: p.lng, note: p.note, profile: p.profile || {}, rescuers, family, archiveKey });
    stage("publish"); await be.publishIncident(env, family.map((f) => f.keyId)); stage("published");
    store.set("activeCase", { id: env.id, cell, createdAt: env.createdAt, caseKey, dek: fr.b64(dek), recipientIds: Object.keys(env.sealed.recipients), savedAt: Date.now(), rescuerCount: rescuers.length, familyCount: family.length, familyIds: family.map((f) => f.keyId), env });
    be.markStatus(env.id, [], null, env.expiresAt).catch(() => {});   // v0.3.0 (ข้อ d): จองความเป็นเจ้าของสถานะ · ไม่รอ ไม่อยู่ในเส้นทางส่ง
    S.statuses = []; S.sos = { text: "", shortcuts: new Set() };
    watchStatus(); go("status");
  } catch (e) {
    S.sendError = `ส่งไม่สำเร็จ ตอน${STAGE_TH[S.stage] || S.stage}: ${e.message || e}`;
    toast(S.sendError);
  }
  finally { S.busy = false; render(); }
}

function watchStatus() {
  const a = store.get("activeCase"); if (!a) return;
  S.offStatus?.();
  S.offStatus = be.observeStatus(a.id, async (list) => {
    const out = [];
    for (const s of list) { const pt = await fr.open(s, a.caseKey); if (pt) out.push(JSON.parse(pt)); }
    const merged = [...S.statuses, ...out].filter((x, i, arr) => arr.findIndex((y) => y.status === x.status && y.at === x.at) === i).sort((x, y) => x.at - y.at);
    S.statuses = merged; if (S.screen === "status") render();
  });
  // P15: หาผู้ช่วยเหลือที่เข้ามาใหม่ทุก 30 วินาที แล้วห่อกุญแจเพิ่ม
  clearInterval(S.refresh);
  S.refresh = setInterval(async () => {
    const c = store.get("activeCase"); if (!c) return;
    // ช่วยยังไม่สำเร็จ → เคสไม่หมดอายุ: เหลือ < 12 ชม. ต่ออีก 24 ชม.
    const exp = c.env?.expiresAt || 0;
    if (exp - Date.now() < fr.EXTEND_WHEN_LEFT_MS) {
      const ne = Date.now() + fr.CASE_TTL_MS;
      try { await be.extendIncident(c.cell, c.id, c.familyIds || [], ne); c.env.expiresAt = ne; store.set("activeCase", c); } catch { /* ลองใหม่รอบหน้า */ }
    }
    if (!c.cell) return;
    const fresh = (await be.findRescuers(c.cell).catch(() => [])).filter((r) => !c.recipientIds.includes(r.keyId));
    if (!fresh.length) return;
    const wrapped = {}; for (const r of fresh) wrapped[r.keyId] = await fr.wrapDek(fr.unb64(c.dek), r);
    await be.addRecipients(c.cell, c.id, wrapped).catch(() => {});
    c.recipientIds.push(...Object.keys(wrapped)); c.rescuerCount += fresh.length; store.set("activeCase", c);
    toast(`เพิ่มผู้ช่วยเหลือแล้ว ${fresh.length} คน`);
  }, 30000);
}

async function finishCase(cancel) {
  const a = store.get("activeCase"); if (!a) return;
  try {
    if (cancel) {
      // ญาติที่ได้รับเคสต้องเปิดสถานะ "ยกเลิก" ได้ด้วย (เดิมส่งถึงกุญแจเคสอย่างเดียว ญาติเห็นค้าง "ส่งคำขอแล้ว") — ตรงกับ Android (payload.reply)
      const fam = store.get("familyContacts", []).filter((c) => (a.familyIds || []).includes(c.keyId)).map((c) => ({ keyId: c.keyId, pub: c.pub }));
      await be.postStatus(a.id, await fr.seal(JSON.stringify({ status: "CANCELLED", at: Date.now(), by: "user", note: "" }), [fr.publicOf(a.caseKey), ...fam]));
      await be.closeIncident(a.cell, a.id);
    }
    const now = Date.now();
    await be.markStatus(a.id, a.familyIds || [], now, now + 24 * 3600_000);   // v0.3.0: ครอบครัวยังเห็นสถานะสุดท้าย 24 ชม.
  } catch { toast("ปิดเคสในเครื่องแล้ว แต่ยังแจ้งเซิร์ฟเวอร์ไม่ได้"); }
  S.offStatus?.(); clearInterval(S.refresh); store.del("activeCase"); S.statuses = []; go("status");
}

async function rescuerIdentity() {
  let id = store.get("rescuerKey");
  if (!id) { id = await fr.newIdentity(); store.set("rescuerKey", id); }
  return id;
}

async function toggleOnline() {
  if (S.busy) return; S.busy = true; render();
  try {
    const id = await rescuerIdentity();
    const on = store.get("rescuerOnline");
    if (on) {
      S.offCases?.(); S.cases = [];
      await be.setRescuerPresence(on.cell, fr.publicOf(id), false); store.del("rescuerOnline");
    } else {
      const pos = await locate(); if (!pos) { S.busy = false; await readPerms(); if (S.perms.geolocation === "denied") showPermHelp("geolocation"); toast("ไม่พบตำแหน่ง — เปิดสิทธิ์ตำแหน่งในหน้าตั้งค่า"); return go("settings"); }
      await be.selfRegisterRescuer().catch(() => {});   // โปรเจกต์ทดสอบเท่านั้น (จริง: ผู้ดูแลเพิ่ม allowlist)
      const cell = fr.geohash(pos[0], pos[1]);
      await be.setRescuerPresence(cell, fr.publicOf(id), true);
      store.set("rescuerOnline", { cell });
      listenCases(cell, id);
    }
  } catch (e) { toast("ทำไม่สำเร็จ: " + (e.message || e)); }
  finally { S.busy = false; render(); }
}

function listenCases(cell, id) {
  S.offCases?.();
  const mine = store.get("rescuerStatus", {});
  S.offCases = be.observeIncidents(fr.neighbors9(cell), async (list) => {
    const out = [];
    for (const env of list) {
      const pt = await fr.open(env.sealed, id); if (!pt) continue;
      try { out.push({ env, p: JSON.parse(pt), my: mine[env.id] || "SENT" }); } catch { /* ซองเสีย = ข้าม */ }
    }
    S.cases = out.sort((a, b) => b.p.score - a.p.score);
    if (S.screen === "rescuer" || S.screen === "caseDetail") render();
  });
}

async function nextStatus() {
  const c = S.cases[S.caseIdx]; if (!c || S.busy) return;
  const nxt = fr.nextStatus(c.my); if (!nxt) return;
  S.busy = true; render();
  try {
    const id = await rescuerIdentity();
    await be.postStatus(c.env.id, await fr.seal(JSON.stringify({ status: nxt, at: Date.now(), by: id.keyId, note: "" }), c.p.reply));
    const mine = store.get("rescuerStatus", {}); mine[c.env.id] = nxt; store.set("rescuerStatus", mine); c.my = nxt;
    if (nxt === "RESCUED") { await be.closeIncident(c.env.cell, c.env.id); toast("ปิดเคสแล้ว — ลบข้อมูลเคสออกจากเครื่อง"); go("rescuer"); }
  } catch (e) { toast("ส่งไม่สำเร็จ ตรวจเน็ตแล้วลองใหม่"); }
  finally { S.busy = false; render(); }
}

document.addEventListener("click", async (e) => {
  const b = e.target.closest("[data-act]"); if (!b) return;
  const act = b.dataset.act;
  if (b.tagName === "A" && act === "navWarn") { if (!store.get("navWarned")) { if (!confirm("Google จะรู้พิกัดปลายทาง และไม่รู้ว่าถนนไหนน้ำท่วม\nไปต่อ?")) e.preventDefault(); else store.set("navWarned", true); } return; }
  if (b.tagName === "A") return;
  e.preventDefault(); e.stopPropagation();
  switch (act) {
    case "back": if (S.screen === "family") return go("userMenu");
      if (S.screen === "profile") return go(S.profileFrom === "confirm" && S.prepared ? "confirm" : "userMenu"); return go(S.screen === "caseDetail" ? "rescuer" : S.screen === "confirm" ? "sos" : S.screen === "feedback" ? "settings" : S.screen === "settings" || S.screen === "about" ? (S.mode === "rescuer" ? "rescuer" : "userMenu") : "mode");
    case "consentDone": { const c = store.get("draftConsent", {}); store.set("consent", { ...c, v: POLICY_VERSION, at: Date.now() }); return go(S.justPaired ? "family" : "mode"); }
    case "mode": return go("mode");
    case "userMenu": S.mode = "user"; return go("userMenu");
    case "settings": S.permHelp = ""; await readPerms(); S.update = await be.fetchAppConfig().catch(() => null); return go("settings");
    case "permAsk": await askPerm(b.dataset.k); return render();
    case "permHelp": showPermHelp(b.dataset.k); return render();
    case "checkUpdate": S.update = await be.fetchAppConfig().catch(() => null); toast(S.update ? "เว็บเป็นเวอร์ชันล่าสุด (โหลดหน้าใหม่ = อัปเดต)" : "ตรวจไม่ได้ ตรวจเน็ตแล้วลองใหม่"); return render();
    case "withdraw": if (confirm("ถอนความยินยอมทั้งหมด? จะใช้ SOS ไม่ได้จนกว่าจะยินยอมใหม่")) { store.del("consent"); store.del("draftConsent"); return go("consent"); } return;
    case "feedback": return go("feedback");
    case "family": await ensureFamilyKey(); watchFamily(); return go("family");
    case "copyPair": try { await navigator.clipboard.writeText(pairLink(S.familyKey)); toast("คัดลอกลิงก์แล้ว — ส่งให้ญาติเปิด"); } catch { prompt("คัดลอกลิงก์นี้:", pairLink(S.familyKey)); } return;
    case "ackAlert": { store.set("familyAcked", [...new Set([...store.get("familyAcked", []), b.dataset.id])].slice(-200)); return render(); }
    case "rmContact": { const l = store.get("familyContacts", []); const [x] = l.splice(Number(b.dataset.i), 1); store.set("familyContacts", l); toast(`ลบ "${x?.label}" แล้ว`); return render(); }
    case "feedbackAgain": S.fb = { category: "", rating: 0, message: "", contact: "", done: false }; return render();
    case "fbCat": S.fb.message = $("#fbMsg")?.value ?? S.fb.message; S.fb.category = b.dataset.v; return render();
    case "fbStar": S.fb.message = $("#fbMsg")?.value ?? S.fb.message; S.fb.rating = Number(b.dataset.v); return render();
    case "fbSend": {
      if (S.busy) return;
      S.fb.message = $("#fbMsg")?.value ?? S.fb.message; S.fb.contact = $("#fbContact")?.value ?? "";
      const canContact = !!store.get("consent", {}).FEEDBACK_CONTACT;
      S.busy = true; render();
      try {
        await be.submitFeedback({ category: S.fb.category, rating: S.fb.rating, message: S.fb.message.trim().slice(0, 1000),
          contact: canContact ? S.fb.contact.trim().slice(0, 100) : "", appVersion: "web-" + VERSION, mode: S.mode });
        S.fb.done = true;
      } catch { toast("ส่งไม่สำเร็จ ลองใหม่ภายหลัง (ข้อความยังอยู่)"); }
      finally { S.busy = false; render(); }
      return;
    }
    case "rescuer": { S.mode = "rescuer"; const on = store.get("rescuerOnline"); if (on && !S.offCases) listenCases(on.cell, await rescuerIdentity()); return go("rescuer"); }
    case "about": return go("about");
    case "status": return go("status");
    case "sos": return go("sos");
    case "chip": { S.sos.text = $("#sosText")?.value || S.sos.text; const k = b.dataset.k; S.sos.shortcuts.has(k) ? S.sos.shortcuts.delete(k) : S.sos.shortcuts.add(k); return render(); }
    case "sendNoInfo": S.busy = true; render(); await prepare(false); S.busy = false; return send();
    case "prepare": if (!hasInfo()) return; S.sendError = ""; S.busy = true; render(); await prepare(true); S.busy = false; return go("confirm");   // ไม่ส่งเอง ต้องกดยืนยัน
    case "profile": S.sos.text = $("#sosText")?.value ?? S.sos.text; S.profileFrom = S.screen; return go("profile");
    case "saveProfile": {
      const pr = {};
      document.querySelectorAll("[data-prof]").forEach((i) => { pr[i.dataset.prof] = i.value.trim().slice(0, 120); });
      document.querySelectorAll("[data-prof-share]").forEach((i) => { pr["share_" + i.dataset.profShare] = i.checked; });
      store.set("profile", pr); toast("บันทึกแล้ว");
      if (S.profileFrom === "confirm" && S.prepared) { S.prepared.profile = shareableProfile(); return go("confirm"); }
      return go("userMenu");
    }
    case "clearProfile": if (confirm("ลบข้อมูลของฉันทั้งหมดในเครื่องนี้?")) { store.del("profile"); toast("ลบแล้ว"); return render(); } return;
    case "pauseAuto": clearInterval(S.timer); S.left = null; S.paused = true; return render();
    case "send": return send();
    case "cancelPrep": return go("userMenu");
    case "cancelCase": if (confirm("ยกเลิกเคสนี้?")) return finishCase(true); return;
    case "finish": return finishCase(false);
    case "acceptTerms": store.set("rescuerTerms", true); return render();
    case "toggleOnline": return toggleOnline();
    case "openCase": S.caseIdx = Number(b.dataset.i); return go("caseDetail");
    case "nextStatus": return nextStatus();
  }
});
document.addEventListener("input", (e) => {   // นับตัวอักษร feedback / ค่าส่งอัตโนมัติ / ข้อความ SOS โดยไม่วาดใหม่ทั้งหน้า
  if (e.target.id === "sosText") {   // เก็บทุกครั้งที่พิมพ์ — กดปุ่มไหนแล้ววาดหน้าใหม่ ข้อความก็ไม่หาย
    S.sos.text = e.target.value;
    const b = $("[data-testid=sos-next]"); if (b) b.disabled = S.busy || !hasInfo();
    const h = $("[data-testid=sos-next-hint]"); if (h) h.hidden = hasInfo();
    return;
  }
  if (e.target.dataset.autoSend !== undefined) { const v = clampAutoSend(e.target.value); store.set("autoSendSec", v); const o = $("[data-testid=auto-send-value]"); if (o) o.textContent = v; return; }
  if (e.target.id === "fbMsg") { S.fb.message = e.target.value; const n = e.target.nextElementSibling; if (n) n.textContent = `${S.fb.message.length}/1000 · อย่าใส่ข้อมูลส่วนตัวของคนอื่น`;
    const btn = document.querySelector("[data-testid=fb-send]"); if (btn) btn.disabled = !(S.fb.category && S.fb.rating && S.fb.message.trim()); }
});
document.addEventListener("change", (e) => {
  if (e.target.dataset.themePick) { store.set("theme", e.target.dataset.themePick); applyTheme(); return; }
  if (e.target.dataset.consentLive) { const c = store.get("consent", {}); c[e.target.dataset.consentLive] = e.target.checked; c.at = Date.now(); store.set("consent", c); toast("บันทึกแล้ว"); return; }
  const k = e.target.dataset.consent; if (!k) return;
  const c = store.get("draftConsent", {}); c[k] = e.target.checked; store.set("draftConsent", c); render();
});
window.addEventListener("beforeunload", () => {   // ปิดแท็บ = ออฟไลน์ (onDisconnect ลบตำแหน่งอีกชั้น)
  const on = store.get("rescuerOnline"); if (on) store.del("rescuerOnline");
});

if (cfg.emulator) window.__S = S;   // ทดสอบในเครื่องเท่านั้น
start();
