/* FloodRescue AI — เว็บ v0.3.0 (ต่อ Firebase ตัวเดียวกับแอป Android)
 * หน้าจอหลักเหมือนแอป: ยินยอม → เลือกโหมด (แดง ผู้ใช้ / ฟ้า ผู้ช่วยเหลือ) → SOS / สถานะ · พร้อมช่วยเหลือ / เคส / นำทาง
 * ทุกปุ่มมี data-testid ให้บอทกดได้ (ดู BOT-GUIDE)
 */
import * as fr from "./frcore.js";
import * as ft from "./features.js";
import { createBackend } from "./backend.js";
import qrcode from "qrcode-generator";
import { t, setLang, detectLang, lang, LANGS } from "./i18n.js";
import thWeb from "../../i18n/th/web.json";   // ค่าที่ส่งขึ้นเซิร์ฟเวอร์ (หมวดข้อเสนอแนะ) ใช้ภาษาไทยเสมอ เหมือน Android

const VERSION = "0.3.1";
const POLICY_VERSION = 3;
const cfg = window.FR_CONFIG || {};
const be = createBackend({ config: cfg.firebase, emulator: cfg.emulator ? { host: cfg.emulatorHost || "127.0.0.1" } : null });
const $ = (s) => document.querySelector(s);
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const store = {
  get: (k, d = null) => { try { return JSON.parse(localStorage.getItem("fr:" + k)) ?? d; } catch { return d; } },
  set: (k, v) => localStorage.setItem("fr:" + k, JSON.stringify(v)),
  del: (k) => localStorage.removeItem("fr:" + k),
};
const FB_CATS = ["hard", "bug", "idea", "other"];
const PROFILE_KEYS = ["name", "phone", "address", "landmark", "diseases", "bloodType", "medications"];
const profLabel = (k) => (PROFILE_KEYS.includes(k) ? t("w.profile.f_" + k) : esc(k));
const loc = () => (lang() === "th" ? "th-TH" : lang());   // รูปแบบวันเวลาตามภาษา
const hzLabel = (id) => (id in fr.HAZARDS ? t("hazard." + id) : id in fr.SITUATIONS ? t("situation." + id) : id);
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
const PRI_COL = { CRITICAL: "#D32F2F", HIGH: "#F57C00", MEDIUM: "#F9A825", NORMAL: "#388E3C" };
const priOf = (p) => { const k = PRI_COL[p] ? p : "HIGH"; return [t("prio." + k), PRI_COL[k]]; };   // [ป้าย, สี]
const S = { mode: "user", update: null, fb: { category: "", rating: 0, message: "", contact: "", done: false }, screen: "", sos: { text: "", shortcuts: new Set() }, prepared: null, timer: null, statuses: [], cases: [], allCases: [], assignInfo: {}, tracks: {}, firstKm: {}, myPos: null, coord: { cases: [], counts: [], assign: {}, pick: null }, offCases: null, offStatus: null, busy: false, msg: "" };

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
  const name = t("w.perm.n_" + k);
  const ua = navigator.userAgent;
  const how = /iPhone|iPad/.test(ua) ? t("w.perm.help_ios", { name })
    : /Android/.test(ua) ? t("w.perm.help_android", { name })
    : t("w.perm.help_desktop", { name });
  S.permHelp = t("w.perm.help_wrap", { how });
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
  if (!(await fr.isValidKey(key))) { toast(t("w.family.bad_qr")); return false; }
  const mine = await ensureFamilyKey();
  if (key.keyId === mine.keyId) { toast(t("w.family.own_qr")); return false; }
  const label = (prompt(t("w.family.name_prompt"), t("w.family.default_label")) || t("w.family.default_label")).slice(0, 30);
  const list = store.get("familyContacts", []).filter((c) => c.keyId !== key.keyId);
  list.push({ label, ...key }); store.set("familyContacts", list);
  toast(t("w.family.paired", { label }));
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
      if (!offs.has(e.id + "#t")) offs.set(e.id + "#t", watchTrack(e.id, S.familyKey));
      if (!offs.has(e.id)) offs.set(e.id, be.observeStatus(e.id, async (list) => {
        const sts = []; for (const s of list) { const t = await fr.open(s, S.familyKey); if (t) try { sts.push(JSON.parse(t)); } catch {} }
        const a = (S.familyAlerts || []).find((x) => x.id === e.id); if (a) { a.statuses = sts.sort((x, y) => x.at - y.at); if (S.screen === "family") render(); }
      }));
    }
    if (S.famSeen) for (const it of items) if (!S.famSeen.has(it.id)) notify(t("w.notify.family", { prio: priOf(it.p.priority)[0] }));   // ข้อ f: รอบแรกไม่แจ้ง (ของเก่า)
    S.famSeen = new Set(items.map((x) => x.id));
    S.familyAlerts = items.sort((a, b) => b.p.createdAt - a.p.createdAt);
    if (S.screen === "family") render();
  });
}

// ---------------- เริ่ม ----------------
async function start() {
  // เปิดหน้าใหม่ = ยังไม่ออนไลน์เสมอ: มือถือที่ปิดแท็บ/ฆ่าเบราว์เซอร์มักไม่ยิง beforeunload → ค่าค้างทำให้หน้าจอบอกออนไลน์
  // ทั้งที่ไม่ได้ลงทะเบียนตำแหน่งจริง แล้วพลาดเคส (บอทรอบ R0-202612040132 ข้อ 1) · ฝั่งเซิร์ฟเวอร์ onDisconnect ลบตำแหน่งให้แล้ว
  store.del("rescuerOnline"); store.del("coordOnline");
  applyTheme();
  await setLang(detectLang(store.get("lang")));   // ภาษาที่เลือกไว้ → ภาษาเครื่อง → ไทย
  be.startPresence?.({ version: VERSION, lang: lang() });
  window.addEventListener("pagehide", () => be.stopPresence?.());
  window.addEventListener("pageshow", (e) => { if (e.persisted) be.startPresence?.({ version: VERSION, lang: lang() }); });
  const consent = store.get("consent");
  await ensureFamilyKey();
  // ลิงก์เชื่อมญาติ (#pair=) ทำทันทีในเครื่อง ไม่ต้องรอเซิร์ฟเวอร์
  const paired = await handlePairHash();
  const first = consent && consent.v === POLICY_VERSION ? (paired ? "family" : "mode") : "consent";
  // ผู้ใช้ใหม่ (ยังไม่ยินยอม และยังไม่เคยเลือกภาษา) → หน้าเลือกภาษาก่อนหน้ายินยอม
  if (first === "consent" && !store.get("lang")) { S.langFrom = "consent"; S.langFirst = true; go("lang"); } else go(first);
  if (paired) S.mode = "user";
  window.addEventListener("hashchange", async () => { if (await handlePairHash()) go("family"); else if (location.hash === "#coord" && store.get("consent")) enterCoord(); });
  if (location.hash === "#coord" && first === "mode") enterCoord();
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
const sendLabel = () => (S.busy ? t("w.confirm.sending") : S.left != null ? t("w.confirm.send_left", { n: S.left }) : t("w.confirm.send"));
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
const netPill = () => `<p class="small" data-testid="net-status">${S.online === true ? "🟢 " + t("w.net.ok") : S.online === false ? "🔴 " + t("w.net.down") : "⚪ " + t("w.net.connecting")}</p>`;
function watchNet() {   // ต่อเมื่อเข้าหน้า SOS เท่านั้น (Spark จำกัด 100 การเชื่อมต่อพร้อมกัน — ไม่เปิดค้างทุกหน้า)
  if (S.offNet || !be.onConnected) return;
  S.offNet = be.onConnected((v) => { S.online = v; const el = $("[data-testid=net-status]"); if (el) el.outerHTML = netPill(); });
}
function go(screen) { if (S.trackFor && screen !== "caseDetail") stopTrack(); if (screen === "status") locate().then((p) => { if (p) S.lastPos = p; }); if (screen === "sos" || screen === "confirm") watchNet(); S.screen = screen; clearInterval(S.timer); S.left = null; if (screen === "confirm") startAutoSend(); render(); window.scrollTo(0, 0); }
function toast(m) { S.msg = m; render(); setTimeout(() => { if (S.msg === m) { S.msg = ""; render(); } }, 3500); }


// ---------------- v0.3.0 ข้อ f: แจ้งเตือนขณะเปิดแท็บ (ข้อความสั้น ไม่มีชื่อ/ข้อความ/ตำแหน่ง) ----------------
function notify(text) {
  try {
    if (!store.get("notify") || typeof Notification === "undefined" || Notification.permission !== "granted") return;
    new Notification(text, { tag: "fr-" + text, icon: "icon-192.png" });
  } catch { /* เบราว์เซอร์บางตัวห้าม new Notification — ข้าม */ }
}

// ---------------- v0.3.0 ข้อ e: ติดตามผู้ช่วยเหลือ ----------------
const TRACK_MS = 20000;
const distHtml = (c) => {   // "ห่าง X กม." จาก GPS ของผู้ช่วยเหลือเอง ถึงพิกัดที่ถอดรหัสแล้ว
  const la = c.p.lat ?? c.p.approxLat, ln = c.p.lng ?? c.p.approxLng;
  if (!S.myPos || la == null || ln == null) return "";
  return `<span data-testid="case-distance">${t("w.case.distance", { km: ft.fmtKm(fr.roadKm(S.myPos[0], S.myPos[1], la, ln)) })}</span>`;
};
const assignedBadge = (c) => (S.assignInfo[c.env.id]?.mine ? `<div class="badge" data-testid="case-assigned-badge">🧭 ${t("w.case.assigned_badge")}</div>` : "");
/** การ์ดติดตามฝั่งผู้ใช้/ญาติ: แสดงเมื่อสถานะล่าสุดเป็น EN_ROUTE เท่านั้น · me = [lat,lng] ของเคส */
function trackCard(id, me, status) {
  if (status !== "EN_ROUTE") return "";
  const tr = S.tracks[id];
  const v = tr?.pos ? ft.trackView({ pos: tr.pos, at: tr.at, me, firstKm: S.firstKm[id] }) : null;
  if (!v || v.km == null) return `<div class="card track" data-testid="track-animating"><b>${t("w.track.moving")}</b> <span class="dots" aria-hidden="true"><i></i><i></i><i></i></span></div>`;
  S.firstKm[id] ??= v.firstKm;
  const km = ft.fmtKm(v.km), pct = Math.round(v.progress * 100);
  return `<div class="card track"><b>${t("w.track.title")}</b>
    <p data-testid="track-eta">${v.eta === 0 ? t("w.track.eta_now", { km }) : t("w.track.eta", { km, min: v.eta })}</p>
    <div class="bar" role="progressbar" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${pct}" data-testid="track-progress"><span style="width:${pct}%"></span></div>
    ${v.staleMin != null ? `<p class="small" data-testid="track-stale">${t("w.track.stale", { min: v.staleMin })}</p>` : ""}</div>`;
}
/** ฟังตำแหน่งของผู้ช่วยเหลือ แล้วถอดด้วยกุญแจ (ผู้ใช้ = caseKey · ญาติ = familyKey) */
function watchTrack(id, key) {
  return be.observeTrack(id, async (tr) => {
    if (!tr) { delete S.tracks[id]; delete S.firstKm[id]; }
    else {
      let pos = null;
      try { const j = JSON.parse(await fr.open(tr, key)); if (Number.isFinite(j.lat) && Number.isFinite(j.lng)) pos = { lat: j.lat, lng: j.lng }; } catch { /* เปิดไม่ได้ = ไม่แสดงตัวเลข */ }
      S.tracks[id] = { pos, at: typeof tr.at === "number" ? tr.at : Date.now() };
    }
    if (S.screen === "status" || S.screen === "family") render();
  });
}
async function trackTick() {
  const c = S.allCases.find((x) => x.env.id === S.trackFor);
  if (S.screen !== "caseDetail" || !c || c.my !== "EN_ROUTE") return stopTrack();
  const pos = await locate(); if (!pos) return;   // ไม่มี GPS = ไม่ส่งอะไร
  if (S.trackFor !== c.env.id || c.my !== "EN_ROUTE") return;
  const to = (c.p.reply || []).filter((r) => r.keyId !== "archive-v1");   // คลังเก็บถาวรไม่ควรได้ตำแหน่งสด
  try { await be.postTrack(c.env.id, await fr.seal(JSON.stringify({ lat: pos[0], lng: pos[1], at: Date.now() }), to)); } catch { /* รอบหน้าลองใหม่ */ }
}
function startTrack(c) { stopTrack(false); S.trackFor = c.env.id; S.trackTimer = setInterval(trackTick, TRACK_MS); trackTick(); }
function stopTrack(clear = true) {
  clearInterval(S.trackTimer); S.trackTimer = null;
  const id = S.trackFor; S.trackFor = null;
  if (id && clear) be.clearTrack(id).catch(() => {});
}
setInterval(() => { if ((S.screen === "status" || S.screen === "family") && Object.keys(S.tracks).length) render(); }, 15000);   // ให้ "อัปเดตล่าสุด" เดินต่อ

// ---------------- v0.3.0 ข้อ m: แชร์ทาง LINE / Messenger ----------------
function shareMessage() {
  const a = store.get("activeCase"); if (!a) return "";
  const pos = S.lastPos || (a.lat != null ? [a.lat, a.lng] : null);
  return ft.buildShareText({
    intro: t("w.share.intro", { prio: t("prio." + (PRI_COL[a.priority] ? a.priority : "HIGH")) }),
    people: a.people ? t("w.share.people", { n: a.people }) : "",
    mapsUrl: pos ? ft.mapsLink(pos[0], pos[1]) : "", footer: t("w.share.footer") });
}
async function shareNative(text) {
  try { await navigator.share({ text }); } catch (e) { if (e?.name !== "AbortError") toast(t("w.share.failed")); }
}

// ---------------- หน้าจอ ----------------
const header = (title, sub, color, back = true, extra = "") => `<header class="hd" style="background:${color}">
  ${back ? `<button class="back" data-act="back" data-testid="back" aria-label="${t("common.back")}">←</button>` : ""}<div><h1>${title}</h1>${sub ? `<p>${sub}</p>` : ""}</div>${extra}</header>`;
const call1669 = () => `<a class="btn outline-red" href="tel:1669" data-testid="call-1669">📞 ${t("common.call1669")}</a>`;

const screens = {
  consent() {
    const c = store.get("draftConsent", {});
    const items = [["POLICY", t("w.consent.i_policy"), true], ["TERMS", t("w.consent.i_terms"), true], ["LOCATION_SOS", t("w.consent.i_location"), true], ["ARCHIVE_90D", t("w.consent.i_archive"), false], ["FEEDBACK_CONTACT", t("w.consent.i_feedback"), false]];
    const ok = items.filter((x) => x[2]).every((x) => c[x[0]]);
    const langBtn = `<button class="back" style="margin-left:auto" data-act="openLang" data-testid="open-lang" aria-label="${t("lang.title")}">🌐</button>`;
    return header(t("w.consent.title"), t("w.consent.sub"), "#1565C0", false, langBtn) + `<main>
      <div class="card warn">${t("w.consent.emergency")} ${call1669()}</div>
      <div class="card"><b>${t("w.consent.summary")}</b><ol class="small"><li>${t("w.consent.s1")}</li><li>${t("w.consent.s2")}</li><li>${t("w.consent.s3")}</li><li>${t("w.consent.s4")}</li></ol>
      <a href="policy.html" target="_blank">${t("w.consent.read_policy")}</a></div>
      ${items.map(([k, lbl, req]) => `<label class="row card"><input type="checkbox" data-consent="${k}" data-testid="consent-${k}" ${c[k] ? "checked" : ""}> <span>${lbl}${req ? ` <em class="req">${t("w.consent.required")}</em>` : ""}</span></label>`).join("")}
      <button class="btn blue" data-act="consentDone" data-testid="consent-confirm" ${ok ? "" : "disabled"}>${t("w.consent.confirm")}</button></main>`;
  },
  lang() {
    const cur = lang(), note = S.langNote && !["th", "en"].includes(cur);
    return header(t("lang.title"), t("lang.subtitle"), "#1565C0", !S.langFirst) + `<main>
      ${LANGS.map(([c, n]) => `<button class="btn ${c === cur ? "blue" : "outline"}" data-act="pickLang" data-k="${c}" data-testid="lang-${c}">${c === cur ? "✓ " : ""}${n}</button>`).join("")}
      ${note ? `<div class="card warn small" data-testid="lang-machine-note">${t("lang.machine_note")}</div><button class="btn blue" data-act="langDone" data-testid="lang-continue">${t("common.continue")}</button>` : ""}</main>`;
  },
  mode() {
    return `<header class="brand"><div class="logo">🛡️</div><div><h1>FloodRescue AI</h1><p>${t("w.mode.who")}</p></div></header><main>
      <div class="modecard red" data-act="userMenu" data-testid="mode-user"><h2>👤 ${t("w.mode.user")}</h2><p>${t("w.mode.user_sub")}</p>
        <button class="btn white big" data-act="sos" data-testid="sos-quick">✱ ${t("w.mode.sos_quick")}</button></div>
      ${helpBlocked() ? `<div class="card" style="border-left:8px solid #d32f2f" data-testid="help-blocked"><b style="color:#d32f2f">${t("w.mode.help_blocked_title")}</b><p class="small">${t("w.mode.help_blocked_text")}</p><button class="btn red" data-act="status" data-testid="help-blocked-status">${t("w.mode.help_blocked_btn")}</button></div>` : ""}
      <div class="modecard blue${helpBlocked() ? " dim" : ""}" data-act="rescuer" data-testid="mode-rescuer"><h2>🤝 ${t("w.mode.rescuer")}</h2><p>${t("w.mode.rescuer_sub")}</p></div>
      <div class="modecard violet${helpBlocked() ? " dim" : ""}" data-act="coordinator" data-testid="mode-coordinator"><h2>🧭 ${t("w.mode.coordinator")}</h2><p>${t("w.mode.coordinator_sub")}</p></div>
      <p class="foot">${cfg.emulator ? t("w.mode.foot_emu", { ver: VERSION }) : t("w.mode.foot", { ver: VERSION, project: esc(cfg.firebase?.projectId) })} · <a href="#" data-act="about" data-testid="about">${t("w.mode.about")}</a></p></main>`;
  },
  userMenu() {
    const active = store.get("activeCase");
    return header(t("w.menu.title"), t("w.menu.sub"), "#D32F2F") + `<main>
      <button class="btn red big" data-act="sos" data-testid="sos">${t("w.menu.sos")}</button>
      ${active ? `<button class="card link" data-act="status" data-testid="open-status">${t("w.menu.active_case")}</button>` : ""}
      <button class="card link" data-act="status" data-testid="menu-status">${t("w.menu.status")}</button>
      <button class="card link" data-act="profile" data-testid="menu-profile">🪪 ${t("w.menu.profile")}<br><span class="small">${t("w.menu.profile_sub")}</span></button>
      <button class="card link" data-act="family" data-testid="menu-family">👪 ${t("w.menu.family")}<br><span class="small">${t("w.menu.family_sub")}</span></button>
      <a class="card link" href="tel:1669">${t("w.menu.numbers")}</a>
      <button class="card link" data-act="settings" data-testid="menu-settings">⚙️ ${t("w.menu.settings")}<br><span class="small">${t("w.menu.settings_sub")}</span></button>
      <button class="linkbtn" data-act="mode">${t("w.menu.switch_rescuer")}</button></main>`;
  },
  sos() {
    const chips = [...["elders", "bedridden", "children", "disease"].map((k) => [k, t("chip." + k)]), ...Object.keys(fr.HAZARDS).map((k) => [k, t("hazard." + k)]), ["none", t("chip.none")]];
    return header(t("w.sos.title"), t("w.sos.step"), "#D32F2F") + `<main>
      <h2>${t("w.sos.what")}</h2>
      <textarea id="sosText" data-testid="sos-text" placeholder="${t("w.sos.placeholder")}">${esc(S.sos.text)}</textarea>
      <p class="small">🎤 ${t("w.sos.mic_hint")}</p>
      <div class="chips">${chips.map(([k, t]) => `<button class="chip ${S.sos.shortcuts.has(k) ? "on" : ""}" data-act="chip" data-k="${k}" data-testid="chip-${k}">${t}</button>`).join("")}</div>
      <button class="btn red" data-act="sendNoInfo" data-testid="sos-send-now" ${S.busy ? "disabled" : ""}>${t("w.sos.send_now")}</button>
      <button class="btn outline" data-act="prepare" data-testid="sos-next" ${S.busy || !hasInfo() ? "disabled" : ""}>${t("w.sos.review")} →</button>
      <p class="small" data-testid="sos-next-hint" ${hasInfo() ? "hidden" : ""}>${t("w.sos.next_hint", { now: t("w.sos.send_now_short") })}</p>
      ${call1669()}</main>`;
  },
  confirm() {
    // ป๊อปอัปตรวจข้อมูลก่อนส่ง (ทับหน้า SOS): แสดงแค่สิ่งที่ต้องตรวจ · ปุ่มอยู่ล่างป๊อปอัปเสมอ ไม่ต้องเลื่อนหา
    // ส่งเองหลังนับถอยหลังตามตั้งค่า (3–30 วิ) · หยุดนับ/แก้ไข/ยกเลิก = ไม่ส่ง
    const p = S.prepared; const [lab, col] = priOf(p.triage.priority);
    const d = p.draft;
    const tags = ["elders", "bedridden", "children", "disease"].filter((k) => S.sos.shortcuts.has(k)).map((k) => t("chip." + k));
    const hz = d.hazards.map((h) => hzLabel(h));
    const prof = Object.entries(p.profile || {});
    return screens.sos() + `<div class="modal-back" data-testid="confirm-modal"><div class="modal" role="dialog" aria-modal="true" aria-labelledby="cfTitle">
      <div class="modal-body">
        <h2 id="cfTitle">${t("w.sos.review")}</h2>
        ${S.left != null ? `<p class="autosend" data-testid="auto-send">${t("w.confirm.auto", { n: `<b data-testid="auto-send-left">${S.left}</b>` })} <button class="linkbtn" data-act="pauseAuto" data-testid="auto-send-pause">${t("w.confirm.pause")}</button></p>`
          : `<p class="small">${S.paused ? t("w.confirm.paused") + " — " : ""}${t("w.confirm.ready", { btn: `<b>${t("w.confirm.send")}</b>` })}</p>`}
        ${S.sendError ? `<div class="card warn" data-testid="send-error">${esc(S.sendError)}<br><span class="small">${t("w.confirm.retry", { btn: t("w.confirm.send") })}</span></div>` : ""}
        <div class="cf" data-testid="confirm-situation">
          <span class="pill" style="background:${col}">${lab}</span>
          <p class="cf-text">${p.note.trim() ? esc(p.note.trim()) : `<span class="small">${t("w.confirm.no_text")}</span>`}</p>
          ${tags.length ? `<p>${tags.join(" · ")}</p>` : ""}
          ${hz.length ? `<p class="cf-hz">${hz.join(" · ")}</p>` : ""}
          <p class="small">${p.lat != null ? "📍 " + t("w.confirm.gps_ok") : `⚠️ ${t("w.confirm.gps_none")} <button class="linkbtn" data-act="settings" data-testid="go-perm-settings">${t("w.confirm.gps_enable")}</button>`}</p>
        </div>
        <p class="small" data-testid="confirm-sender">${t("w.confirm.sender")} ${prof.length ? prof.map(([, v]) => esc(v)).join(" · ")
          : `${t("w.confirm.no_share")} <button class="linkbtn" data-act="profile" data-testid="confirm-go-profile">${t("w.confirm.fill")}</button>`}</p>
        ${netPill()}
      </div>
      <div class="modal-foot">
        <button class="btn red big" data-act="send" data-testid="sos-confirm-send" ${S.busy ? "disabled" : ""}>${sendLabel()}</button>
        <div class="row2"><button class="btn outline" data-act="sos" data-testid="sos-edit">${t("w.confirm.edit")}</button><button class="btn outline" data-act="cancelPrep" data-testid="sos-cancel">${t("common.cancel")}</button></div>
      </div></div></div>`;
  },
  profile() {
    const pr = store.get("profile", {});
    const f = (k, ph = "", type = "text") => { const label = t("w.profile.f_" + k); return `<label class="fld">${label}<input data-prof="${k}" data-testid="profile-${k}" type="${type}" maxlength="120" value="${esc(pr[k] || "")}" placeholder="${ph}"></label>`; };
    const sh = (k) => `<label class="row"><input type="checkbox" data-prof-share="${k}" data-testid="profile-share-${k}" ${pr["share_" + k] ? "checked" : ""}> ${t("w.profile.share", { what: t("w.profile.s_" + k) })}</label>`;
    return header(t("w.menu.profile"), t("w.profile.sub"), "#D32F2F") + `<main>
      <div class="card warn small">${t("w.profile.test_warn")}</div>
      <div class="card">${f("name")}${sh("name")}</div>
      <div class="card">${f("phone", "08x-xxx-xxxx", "tel")}${sh("phone")}</div>
      <div class="card">${f("address")}${f("landmark", t("w.profile.landmark_ph"))}${sh("address")}</div>
      <div class="card">${f("diseases")}${f("bloodType")}${f("medications")}${sh("health")}</div>
      <button class="btn red" data-act="saveProfile" data-testid="profile-save">${t("common.save")}</button>
      <button class="btn outline" data-act="clearProfile" data-testid="profile-clear">${t("w.profile.clear")}</button></main>`;
  },
  status() {
    const a = store.get("activeCase");
    if (!a) return header(t("w.menu.status"), "", "#D32F2F") + `<main><div class="card">${t("w.status.none")}</div><button class="btn red" data-act="sos" data-testid="sos">SOS</button></main>`;
    const last = S.statuses[S.statuses.length - 1];
    const rescued = last?.status === "RESCUED";
    return header(t("w.menu.status"), "", "#D32F2F") + `<main>
      <div class="card pri" style="background:${rescued ? "#2E7D32" : "#D32F2F"}" data-testid="case-status"><b>${t("status." + (last?.status || "SENT"))}</b><br>${t("w.status.sent_at", { time: new Date(a.createdAt).toLocaleTimeString(loc()) })}</div>
      <div class="card small" data-testid="case-saved">✅ ${t("w.status.saved")}${a.savedAt ? ` ${new Date(a.savedAt).toLocaleTimeString(loc())}` : ""} · ${t("w.status.case_id", { id: `<code>${esc(a.id)}</code>` })}<br>${t("w.status.sent_to", { r: a.rescuerCount, f: a.familyCount || 0 })}</div>
      ${trackCard(a.id, a.lat != null ? [a.lat, a.lng] : null, last?.status)}
      ${a.rescuerCount === 0 && !last ? `<div class="card warn">${t("w.status.no_rescuers")} ${call1669()}</div>` : ""}
      <div class="card"><b>${t("w.status.progress")}</b><ul>${[["SENT", a.createdAt], ...S.statuses.map((s) => [s.status, s.at])].map(([s, ts]) => `<li>${new Date(ts).toLocaleTimeString(loc())} ${t("status." + s)}</li>`).join("")}</ul></div>
      <div class="card"><b>${t("w.share.title")}</b>
        <button class="btn outline" data-act="shareLine" data-testid="share-line">${t("w.share.line")}</button>
        <button class="btn outline" data-act="shareMessenger" data-testid="share-messenger">${t("w.share.messenger")}</button>
        ${navigator.share ? `<button class="btn outline" data-act="shareSystem" data-testid="share-system">${t("w.share.system")}</button>` : ""}
        <p class="small">${t("w.share.note")}</p></div>
      ${rescued ? `<button class="btn green" data-act="finish" data-testid="case-finish">${t("w.status.finish")}</button>` : `<button class="btn outline" data-act="cancelCase" data-testid="case-cancel">${t("w.status.cancel")}</button>`}
      ${call1669()}</main>`;
  },
  rescuer() {
    const online = store.get("rescuerOnline");
    return header(t("w.rescuer.title"), online ? t("w.rescuer.online_zone", { cell: esc(online.cell) }) : t("w.rescuer.offline"), "#1565C0") + `<main>
      ${!store.get("rescuerTerms") ? `<div class="card"><b>${t("w.settings.rescuer_terms")}</b><ol class="small"><li>${t("w.rescuer.t1")}</li><li>${t("w.rescuer.t2")}</li><li>${t("w.rescuer.t3")}</li></ol>
        <button class="btn blue" data-act="acceptTerms" data-testid="rescuer-accept-terms">${t("w.rescuer.accept")}</button></div>` : `
      <button class="btn ${online ? "outline" : "blue"} big" data-act="toggleOnline" data-testid="rescuer-toggle-online" ${S.busy ? "disabled" : ""}>${online ? t("w.rescuer.offline") : t("w.rescuer.go_online")}</button>
      <h2>${t("w.rescuer.cases", { n: S.cases.length })}</h2>
      ${S.cases.length ? "" : `<p class="small">${online ? t("w.rescuer.no_cases") : t("w.rescuer.go_online_first")}</p>`}
      ${S.cases.map((c, i) => { const [lab, col] = priOf(c.p.priority); return `<button class="card case" style="border-left:8px solid ${col}" data-act="openCase" data-i="${i}" data-testid="case-${i}"><b style="color:${col}">${lab}</b> · ${t("w.case.score", { n: c.p.score })}<br><span class="small">${c.my ? t("status." + c.my) : ""} ${c.p.lat == null ? "· " + t("w.case.approx_short") : ""} ${distHtml(c)}</span>${assignedBadge(c)}</button>`; }).join("")}`}
      <button class="card link" data-act="settings" data-testid="menu-settings">⚙️ ${t("w.menu.settings")}<br><span class="small">${t("w.rescuer.settings_sub")}</span></button>
      <button class="linkbtn" data-act="mode">${t("w.rescuer.switch_user")}</button></main>`;
  },
  coord() {
    const on = store.get("coordOnline"), C = S.coord;
    const head = header(t("w.coord.title"), on ? t("w.coord.online_zone", { cell: esc(on.cell) }) : t("w.coord.offline"), "#4527A0");
    const toggle = `<button class="btn ${on ? "outline" : "blue"} big" data-act="coordToggle" data-testid="coord-toggle-online" ${S.busy ? "disabled" : ""}>${on ? t("w.coord.go_offline") : t("w.coord.go_online")}</button>`;
    const settingsBtn = `<button class="card link" data-act="settings" data-testid="menu-settings">⚙️ ${t("w.menu.settings")}</button>`;
    if (!on) return head + `<main class="coord">${toggle}<p class="small">${t("w.coord.need_online")}</p>${settingsBtn}</main>`;
    const sorted = ft.sortCoordCases(C.cases), avail = ft.availableByCell(C.counts), now = Date.now();
    const cell = (c) => {
      const rows = sorted.map((x, i) => [x, i]).filter(([x]) => x.env.cell === c);
      return `<section class="card coord-cell"><h3>${t("w.coord.cell", { cell: esc(c) })} · <span data-testid="coord-rescuers">${t("w.coord.rescuers", { n: avail[c] || 0 })}</span></h3>
        ${rows.length ? rows.map(([x, i]) => {
          if (!x.p) return `<div class="crow" data-testid="coord-case-${i}"><span class="small">${t("w.coord.no_key")}</span></div>`;
          const [lab, col] = priOf(x.p.priority), a = C.assign[x.env.id];
          const state = a?.dupOf ? t("w.coord.dup_of", { id: esc(a.dupOf) }) : a?.by ? t("w.coord.assigned_to") : "";
          return `<div class="crow ${a?.dupOf ? "dim" : ""}" style="border-left:6px solid ${col}" data-testid="coord-case-${i}">
            <div><b style="color:${col}">${lab}</b> · ${t("w.case.score", { n: x.p.score })} · <span class="small">${t("w.coord.age", { min: Math.max(0, Math.floor((now - x.env.createdAt) / 60000)) })}</span>${state ? `<br><span class="small">${state}</span>` : ""}</div>
            <div class="acts"><button class="btn tonal" data-act="coordAssign" data-i="${i}" data-testid="coord-assign-${i}">${t("w.coord.assign")}</button><button class="btn tonal" data-act="coordDup" data-i="${i}" data-testid="coord-dup-${i}">${t("w.coord.dup")}</button></div></div>`;
        }).join("") : `<p class="small">${t("w.coord.no_cases")}</p>`}</section>`;
    };
    const pk = C.pick;
    const pick = !pk ? "" : `<div class="modal-back" data-testid="coord-pick"><div class="modal" role="dialog" aria-modal="true"><div class="modal-body"><h2>${pk.kind === "assign" ? t("w.coord.pick_rescuer") : t("w.coord.pick_dup")}</h2>
      ${pk.list.length ? pk.list.map((x, j) => `<button class="btn outline" style="margin:6px 0" data-act="coordPick" data-j="${j}" data-testid="coord-pick-${j}">${pk.kind === "assign" ? "🤝 " + esc(x.keyId) : esc(x.label)}</button>`).join("")
        : `<p class="small">${pk.kind === "assign" ? t("w.coord.none_rescuers") : t("w.coord.none_dup")}</p>`}</div>
      <div class="modal-foot"><button class="btn outline" data-act="coordPickCancel" data-testid="coord-pick-cancel">${t("common.cancel")}</button></div></div></div>`;
    return head + `<main class="coord">${toggle}<div class="coord-grid" data-testid="coord-grid">${fr.neighbors9(on.cell).map(cell).join("")}</div>${settingsBtn}</main>${pick}`;
  },
  caseDetail() {
    const c = S.cases[S.caseIdx]; if (!c) return screens.rescuer();
    const [lab, col] = priOf(c.p.priority); const d = c.p.draft; const u = (v) => (v == null ? t("w.case.unknown") : v);
    // อุปกรณ์: คำนวณใหม่จากร่างของผู้ขอเพื่อแสดงเป็นภาษาของผู้ช่วยเหลือ · ถ้าไม่ได้ใช้ข้อความเดิมที่มากับเคส
    let eqList; try { eqList = fr.triage(fr.validateDraft(d)).equipmentKeys.map(({ k, v }) => t(k, v)); } catch { eqList = c.p.equipment || []; }
    const lat = (c.p.lat ?? c.p.approxLat).toFixed(5), lng = (c.p.lng ?? c.p.approxLng).toFixed(5);
    const nxt = fr.nextStatus(c.my);
    return header(t("w.case.title"), "", "#1565C0") + `<main>
      <div class="card pri" style="background:${col}"><b>${lab}</b><br>${t("w.case.summary", { score: c.p.score, elders: u(d.elders), bed: u(d.bedridden), children: u(d.children) })}<br>${distHtml(c)}</div>
      ${assignedBadge(c)}
      ${nxt ? `<button class="btn green" data-act="nextStatus" data-testid="rescuer-next-status" ${S.busy ? "disabled" : ""}>${t("action." + nxt)}</button>` : ""}
      <a class="btn blue" target="_blank" rel="noopener" data-testid="rescuer-navigate" href="https://www.google.com/maps/dir/?api=1&destination=${lat},${lng}" data-act="navWarn">${t("w.case.navigate")}</a>
      ${(d.hazards || []).length ? `<div class="card warn" data-testid="case-hazards"><b>${t("w.case.hazards")} ${d.hazards.map((h) => esc(hzLabel(h))).join(" · ")}</b></div>` : ""}
      <div class="card" data-testid="case-sender"><b>${t("w.case.requester")}</b><br>${Object.entries(c.p.profile || {}).length
        ? Object.entries(c.p.profile).map(([k, v]) => k === "phone" ? `${t("w.case.phone")}: <a href="tel:${esc(String(v).replace(/[^0-9+]/g, ""))}">${esc(v)}</a>` : `${profLabel(k)}: ${esc(v)}`).join("<br>")
        : t("w.case.no_share")}<br>${t("w.case.note", { note: esc(c.p.note || t("w.case.none")) })}</div>
      <div class="card small">${t("w.case.coords", { lat, lng })} ${c.p.lat == null ? "(" + t("w.case.approx_5km") + ")" : ""}<br>${t("w.case.equipment", { list: esc(eqList.join(" · ")) })}<br>${t("w.case.sent_at", { time: new Date(c.p.createdAt).toLocaleString(loc()) })}</div>
      <p class="small">${t("w.case.nav_warn_note")}</p></main>`;
  },
  family() {
    const me = S.familyKey; const contacts = store.get("familyContacts", []);
    const link = me ? pairLink(me) : "";
    const qr = me ? (() => { const q = qrcode(0, "M"); q.addData(link); q.make(); return q.createSvgTag({ cellSize: 4, margin: 2, scalable: true }); })() : "";
    const acked = new Set(store.get("familyAcked", []));
    const alerts = (S.familyAlerts || []).filter((a) => !acked.has(a.id));
    return header(t("w.menu.family"), t("w.family.sub"), "#D32F2F") + `<main>
      <div class="card"><b>${t("w.family.my_qr")}</b><p class="small">${t("w.family.qr_help1")}<br>${t("w.family.qr_help2")}</p>
        <div class="qrbox" data-testid="family-qr">${qr}</div>
        <button class="btn outline" data-act="copyPair" data-testid="family-copy-link">${t("w.family.copy_link")}</button></div>
      <div class="card"><b>${t("w.family.contacts", { n: contacts.length })}</b>
        ${contacts.length ? contacts.map((c, i) => `<div class="other"><span>${esc(c.label)} <span class="small">· ${esc(c.keyId)}</span></span><button class="btn tonal" data-act="rmContact" data-i="${i}" data-testid="family-remove-${i}">${t("w.family.remove")}</button></div>`).join("")
          : `<p class="small">${t("w.family.none")}</p>`}</div>
      <div class="card"><b>${t("w.family.alerts", { n: alerts.length })}</b>
        ${alerts.length ? alerts.map((a) => { const [lab, col] = priOf(a.p.priority); const last = a.statuses[a.statuses.length - 1];
          const done = last && (last.status === "RESCUED" || last.status === "CANCELLED");   // v0.3.0 ข้อ a: เห็นสถานะสุดท้ายหลังญาติปิดเคส
          return `<div class="case" style="border-left:6px solid ${col};padding-left:10px;margin:8px 0" data-testid="family-alert"><b style="color:${col}">${t("w.family.alert_title")} · ${lab}</b>${done ? ` <span class="badge" data-testid="family-done">✅ ${t("w.family.done")}</span>` : ""}<br>
            <span class="small">${new Date(a.p.createdAt).toLocaleString(loc())} · ${t("status." + (last?.status || "SENT"))}${last ? ` (${new Date(last.at).toLocaleTimeString(loc())})` : ""}</span><br>
            ${trackCard(a.id, a.p.lat != null ? [a.p.lat, a.p.lng] : null, last?.status)}
            ${done ? `<button class="btn tonal" data-act="ackAlert" data-id="${esc(a.id)}" data-testid="family-ack">${t("w.family.ack")}</button><br>` : ""}
            ${a.p.lat != null ? `<a target="_blank" rel="noopener" href="https://www.google.com/maps/search/?api=1&query=${a.p.lat},${a.p.lng}">${t("w.family.map")}</a>` : `<span class="small">${t("w.family.no_gps")}</span>`}</div>`; }).join("")
          : `<p class="small">${t("w.family.no_alerts")}</p>`}</div>
      <p class="small">${t("w.family.foot")}</p></main>`;
  },
  settings() {
    const col = S.mode !== "user" ? "#1565C0" : "#D32F2F";
    const theme = store.get("theme", "system");
    const c = store.get("consent", {});
    const u = S.update; const P = S.perms || {};
    const PCOL = { granted: "#2E7D32", denied: "#C62828", prompt: "#8a6d00", unsupported: "#777" };
    const perm = (key, title, use) => { const st = PCOL[P[key]] ? P[key] : "prompt", cc = PCOL[st]; return `<div class="perm" data-testid="perm-${key}">
        <div><b>${title}</b> <span class="pill" style="background:${cc}">${t("w.perm." + st)}</span><br><span class="small">${use}</span></div>
        ${P[key] === "denied" ? `<button class="btn tonal" data-act="permHelp" data-k="${key}" data-testid="perm-${key}-settings">${t("w.perm.how")}</button>` : P[key] === "granted" || P[key] === "unsupported" ? "" : `<button class="btn tonal" data-act="permAsk" data-k="${key}" data-testid="perm-${key}-ask">${t("w.perm.ask")}</button>`}</div>`; };
    const opt = [["ARCHIVE_90D", t("w.settings.o_archive")], ["FEEDBACK_CONTACT", t("w.settings.o_feedback")]];
    return header(t("w.menu.settings"), t("w.settings.sub"), col) + `<main>
      <h2>${t("w.settings.perms")}</h2><div class="card">
        ${perm("geolocation", "📍 " + t("w.settings.gps"), t("w.settings.gps_use"))}
        <p class="small">🎤 ${t("w.settings.mic_note")}<br>📷 ${t("w.settings.cam_note")}</p>
        ${S.permHelp ? `<div class="card warn small" data-testid="perm-help">${S.permHelp}</div>` : ""}</div>
      <h2>${t("w.settings.consent")}</h2><div class="card">
        <p class="small">${t("w.settings.consent_req")}<br>${t("w.settings.consent_at", { time: c.at ? new Date(c.at).toLocaleString(loc()) : "-", v: c.v ?? "-" })}</p>
        ${opt.map(([k, t]) => `<label class="row"><input type="checkbox" data-consent-live="${k}" data-testid="settings-consent-${k}" ${c[k] ? "checked" : ""}> ${t}</label>`).join("")}
        <p class="small">${t("w.settings.data_out")}</p>
        <button class="btn outline" data-act="withdraw" data-testid="consent-withdraw">${t("w.settings.withdraw")}</button></div>
      ${S.mode === "user" ? `<h2>${t("w.settings.auto")}</h2><div class="card">
        <label class="fld">${t("w.settings.auto_after", { n: `<b data-testid="auto-send-value">${autoSendSec()}</b>` })}
          <input type="range" min="${AUTO_SEND.min}" max="${AUTO_SEND.max}" step="1" value="${autoSendSec()}" data-auto-send data-testid="auto-send-range"></label>
        <p class="small">${t("w.settings.auto_hint", { min: AUTO_SEND.min, max: AUTO_SEND.max, def: AUTO_SEND.def, stop: t("w.confirm.pause") })}</p></div>` : ""}
      <div class="card">
        <label class="row"><input type="checkbox" data-notify data-testid="notify-toggle" ${store.get("notify") ? "checked" : ""}> ${t("w.notify.toggle")}</label>
        <p class="small">${t("w.notify.hint")}</p></div>
      <h2>${t("w.settings.language")}</h2><div class="card"><div class="other"><span>🌐 ${t("lang.title")}</span><button class="btn tonal" data-act="openLang" data-testid="open-lang">${esc((LANGS.find(([c]) => c === lang()) || [])[1] || lang())}</button></div></div>
      <h2>${t("w.settings.display")}</h2><div class="card">${[["system", t("w.settings.theme_system")], ["light", t("w.settings.theme_light")], ["dark", t("w.settings.theme_dark")]].map(([k, tx]) => `<label class="row"><input type="radio" name="theme" data-theme-pick="${k}" data-testid="theme-${k}" ${theme === k ? "checked" : ""}> ${tx}</label>`).join("")}</div>
      <h2>${t("w.settings.update")}</h2><div class="card">
        <p>${t("w.settings.version", { ver: VERSION, app: u ? esc(u.latestVersionName || "-") : "…" })}</p>
        <p class="small">${t("w.settings.auto_update")}</p>
        <button class="btn outline" data-act="checkUpdate" data-testid="check-update">${t("w.settings.check_update")}</button></div>
      <h2>${t("w.settings.other")}</h2><div class="card">
        <div class="other"><span>💬 ${t("w.menu.feedback")}</span><button class="btn tonal" data-act="feedback" data-testid="open-feedback">${t("w.settings.open")}</button></div>
        ${[["about", "#about"], ["privacy", "docs/privacy.html"], ["terms", "docs/terms.html"], ["rescuer_terms", "docs/rescuer_terms.html"], ["licenses", "docs/licenses.html"]]
          .map(([k, h]) => `<div class="other"><span>${t("w.settings." + k)}</span>${h === "#about" ? `<button class="btn tonal" data-act="about" data-testid="open-about">${t("w.settings.open")}</button>` : `<a class="btn tonal" href="${h}" target="_blank" data-testid="open-${thWeb["w.settings." + k].split(" ")[0].toLowerCase()}">${t("w.settings.open")}</a>`}</div>`).join("")}
        <p class="small">${t("w.settings.foot", { ver: VERSION })}</p></div></main>`;
  },
  feedback() {
    const col = S.mode !== "user" ? "#1565C0" : "#D32F2F";
    const f = S.fb; const canContact = !!store.get("consent", {}).FEEDBACK_CONTACT;
    if (f.done) return header(t("w.menu.feedback"), "", col) + `<main><div class="card">${t("w.fb.thanks")} 🙏</div><button class="btn outline" data-act="feedbackAgain" data-testid="feedback-again">${t("w.fb.again")}</button></main>`;
    const cats = FB_CATS.map((k) => thWeb["w.fb.cat_" + k]);   // ค่าที่เก็บ/ส่งเป็นไทยเสมอ (เหมือน Android) · ป้ายที่เห็นแปลตามภาษา
    const ok = f.category && f.rating && f.message.trim();
    return header(t("w.menu.feedback"), t("w.fb.sub"), col) + `<main>
      <h2>${t("w.fb.topic")}</h2><div class="chips">${cats.map((c) => `<button class="chip ${f.category === c ? "on" : ""}" data-act="fbCat" data-v="${c}" data-testid="fb-cat-${cats.indexOf(c)}">${t("w.fb.cat_" + FB_CATS[cats.indexOf(c)])}</button>`).join("")}</div>
      <h2>${t("w.fb.rate")}</h2><div class="stars">${[1, 2, 3, 4, 5].map((n) => `<button class="star ${f.rating >= n ? "on" : ""}" data-act="fbStar" data-v="${n}" data-testid="fb-star-${n}" aria-label="${t("w.fb.star_aria", { n })}">★</button>`).join("")}</div>
      <textarea id="fbMsg" maxlength="1000" data-testid="fb-message" placeholder="${t("w.fb.msg_ph")}">${esc(f.message)}</textarea>
      <p class="small">${t("w.fb.counter", { n: f.message.length })}</p>
      ${canContact ? `<input id="fbContact" maxlength="100" data-testid="fb-contact" class="input" placeholder="${t("w.fb.contact_ph")}" value="${esc(f.contact)}">`
                   : `<p class="small">${t("w.fb.no_contact")}</p>`}
      <button class="btn ${col === "#1565C0" ? "blue" : "red"}" data-act="fbSend" data-testid="fb-send" ${ok && !S.busy ? "" : "disabled"}>${S.busy ? t("w.fb.sending") : t("w.fb.send")}</button></main>`;
  },
  about() {
    return header(t("w.about.title"), "", "#1565C0") + `<main><div class="card">
      <p>${t("w.about.intro")}</p>
      <ol class="small"><li>${t("w.about.s1")}</li><li>${t("w.about.s2")}</li><li>${t("w.about.s3")}</li><li>${t("w.about.s4")}</li><li>${t("w.about.s5")}</li></ol>
      <p class="small">${t("w.about.foot", { ver: VERSION })} · <a href="policy.html" target="_blank">${t("w.about.policy")}</a></p></div></main>`;
  },
  force() {
    return header(t("w.force.title"), "", "#D32F2F", false) + `<main><div class="card">${t("w.force.body")}</div>${call1669()}</main>`;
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
  if (S.sos.shortcuts.has("disease") && !d.diseases.length) d.diseases = [thWeb["w.sos.disease_unspecified"]];   // ค่าข้อมูล (ไทยเสมอ เหมือน Android) ไม่ใช่ป้ายที่แสดงตรง ๆ
  d = fr.validateDraft({ ...d, hazards: [...d.hazards, ...[...S.sos.shortcuts].filter((k) => k in fr.HAZARDS)] });
  const pos = await locate();
  S.prepared = { draft: d, triage: fr.triage(d), lat: pos?.[0] ?? null, lng: pos?.[1] ?? null, note: text, profile: shareableProfile() };
}

/** สถิติออนไลน์: ส่งเขตหยาบ (geohash 3 ตัว ≈150 กม.) เฉพาะเมื่อแอปมีพิกัดอยู่แล้ว — ไม่ขอสิทธิ์เพิ่ม */
function locate() { return locateRaw().then((p) => { if (p) be.updatePresence?.({ zone: fr.geohash(p[0], p[1], 3) }); return p; }); }
function locateRaw() {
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

const STAGES = ["start", "findRescuers", "family", "publish", "published"];
async function send() {
  if (S.busy) return; S.busy = true; clearInterval(S.timer); render();
  const stage = (x) => { S.stage = x; };
  try {
    S.sendError = ""; const p = S.prepared; stage("start");
    if (p.lat == null) throw new Error(t("w.send.no_location"));
    const cell = fr.geohash(p.lat, p.lng);
    stage("findRescuers"); const rescuers = await be.findRescuers(cell);
    const archiveKey = store.get("consent")?.ARCHIVE_90D ? await be.archivePublicKey() : null;
    stage("family"); const family = [];
    for (const c of store.get("familyContacts", [])) if (await fr.isValidKey(c)) family.push({ keyId: c.keyId, pub: c.pub });
    const { env, caseKey, dek } = await fr.buildIncident({ draft: p.draft, lat: p.lat, lng: p.lng, note: p.note, profile: p.profile || {}, rescuers, family, archiveKey });
    stage("publish"); await be.publishIncident(env, family.map((f) => f.keyId)); stage("published");
    store.set("activeCase", { id: env.id, cell, createdAt: env.createdAt, caseKey, dek: fr.b64(dek), recipientIds: Object.keys(env.sealed.recipients), savedAt: Date.now(), lat: p.lat, lng: p.lng, priority: p.triage.priority, people: p.triage.total, rescuerCount: rescuers.length, familyCount: family.length, familyIds: family.map((f) => f.keyId), env });
    S.statuses = []; S.sos = { text: "", shortcuts: new Set() };
    await stopHelping();
    watchStatus(); go("status");
  } catch (e) {
    S.sendError = t("w.send.failed", { stage: STAGES.includes(S.stage) ? t("w.stage." + S.stage) : S.stage, err: e.message || e });
    toast(S.sendError);
  }
  finally { S.busy = false; render(); }
}

function watchStatus() {
  const a = store.get("activeCase"); if (!a) return;
  S.offStatus?.(); S.offTrack?.(); S.statusReady = false;
  S.offTrack = watchTrack(a.id, a.caseKey);
  S.offStatus = be.observeStatus(a.id, async (list) => {
    const out = [];
    for (const s of list) { const pt = await fr.open(s, a.caseKey); if (pt) out.push(JSON.parse(pt)); }
    const merged = [...S.statuses, ...out].filter((x, i, arr) => arr.findIndex((y) => y.status === x.status && y.at === x.at) === i).sort((x, y) => x.at - y.at);
    const grew = merged.length > S.statuses.length;
    S.statuses = merged; if (S.screen === "status") render();
    if (S.statusReady && grew) notify(t("status." + merged[merged.length - 1].status));   // ข้อ f: เฉพาะชื่อสถานะ
    S.statusReady = true;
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
    toast(t("w.status.added_rescuers", { n: fresh.length }));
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
  } catch { toast(t("w.status.close_offline")); }
  S.offStatus?.(); S.offTrack?.(); clearInterval(S.refresh); store.del("activeCase"); S.statuses = []; go("status");
}

async function rescuerIdentity() {
  let id = store.get("rescuerKey");
  if (!id) { id = await fr.newIdentity(); store.set("rescuerKey", id); }
  return id;
}

async function coordIdentity() {   // กุญแจแยกจากผู้ช่วยเหลือ: ทะเบียน /rescuers/{cell}/{keyId} ต้องไม่ชนกันเมื่อเปิดสองโหมดในเครื่องเดียว
  let id = store.get("coordKey");
  if (!id) { id = await fr.newIdentity(); store.set("coordKey", id); }
  return id;
}

// เครื่องที่ยังมีเคสขอความช่วยเหลือเปิดอยู่ = ห้ามรับเคส/ประสานงาน (ขัดกันเอง) · ปลดเมื่อปิดเคส (activeCase ถูกลบ) — Vanler 4 ธ.ค. 2569
const helpBlocked = () => !!store.get("activeCase");
/** ส่ง SOS แล้ว: เลิกออนไลน์ทั้งผู้ช่วยเหลือและผู้ประสานงาน (ล้มเหลวเงียบ ๆ ไม่ขวางการส่ง) */
async function stopHelping() {
  const r = store.get("rescuerOnline"), co = store.get("coordOnline"); if (!r && !co) return;
  S.offCases?.(); S.offAssign?.(); S.offCases = S.offAssign = null;
  clearInterval(S.posTimer); clearInterval(S.shareTimer); clearInterval(S.coordTimer); stopTrack(); S.cases = []; S.allCases = [];
  store.del("rescuerOnline"); store.del("coordOnline");
  try { if (r) await be.setRescuerPresence(r.cell, fr.publicOf(await rescuerIdentity()), false); } catch {}
  try { if (co) await be.setRescuerPresence(co.cell, fr.publicOf(await coordIdentity()), false); } catch {}
}
async function toggleOnline() {
  if (S.busy) return; S.busy = true; render();
  try {
    const id = await rescuerIdentity();
    const on = store.get("rescuerOnline");
    if (on) {
      S.offCases?.(); S.offAssign?.(); clearInterval(S.posTimer); clearInterval(S.shareTimer); S.cases = []; S.allCases = []; S.myPos = null; stopTrack();
      await be.setRescuerPresence(on.cell, fr.publicOf(id), false); store.del("rescuerOnline");
    } else {
      const pos = await locate(); if (!pos) { S.busy = false; await readPerms(); if (S.perms.geolocation === "denied") showPermHelp("geolocation"); toast(t("w.rescuer.no_location")); return go("settings"); }
      await be.selfRegisterRescuer().catch(() => {});   // โปรเจกต์ทดสอบเท่านั้น (จริง: ผู้ดูแลเพิ่ม allowlist)
      const cell = fr.geohash(pos[0], pos[1]);
      await be.setRescuerPresence(cell, fr.publicOf(id), true);
      store.set("rescuerOnline", { cell });
      S.myPos = pos; clearInterval(S.posTimer);
      S.posTimer = setInterval(async () => { const q = await locate(); if (q) { S.myPos = q; if (S.screen === "rescuer" || S.screen === "caseDetail") render(); } }, 60000);
      listenCases(cell, id);
    }
  } catch (e) { toast(t("w.rescuer.failed", { err: e.message || e })); }
  finally { S.busy = false; render(); }
}

function listenCases(cell, id) {
  S.offCases?.(); S.offAssign?.(); S.seenCases = null;
  // finding บอทรอบ 1 ข้อ 1: ห่อกุญแจต่อให้ผู้ช่วยเหลือที่เพิ่งออนไลน์ (ไม่ต้องรอเครื่องผู้ส่งเปิดค้าง)
  clearInterval(S.shareTimer); S.shareTimer = setInterval(() => shareNewRescuers(id).catch(() => {}), 60000 + Math.floor(Math.random() * 15000));
  S.offAssign = be.observeAssign(async (map) => {   // ข้อ k: เคสซ้ำถูกซ่อน · เคสที่มอบให้เรามีป้าย
    const info = {};
    for (const [cid, a] of Object.entries(map || {})) {
      if (!a) continue;
      const e = { dup: !!a.dupOf, mine: false };
      if (a.ct && a.recipients) { try { const pt = await fr.open(a, id); e.mine = !!pt && JSON.parse(pt).rescuerKeyId === id.keyId; } catch { /* ซองเสีย = ไม่ใช่ของเรา */ } }
      info[cid] = e;
    }
    S.assignInfo = info; applyCases();
    if (S.screen === "rescuer" || S.screen === "caseDetail") render();
  });
  S.offCases = be.observeIncidents(fr.neighbors9(cell), async (list) => {
    const mine = store.get("rescuerStatus", {});   // อ่านใหม่ทุกครั้ง: สถานะที่เพิ่งกดต้องไม่ย้อนกลับเมื่อรายการรีเฟรช
    const out = [];
    for (const env of list) {
      const pt = await fr.open(env.sealed, id); if (!pt) continue;
      try { out.push({ env, p: JSON.parse(pt), my: mine[env.id] || "SENT" }); } catch { /* ซองเสีย = ข้าม */ }
    }
    if (S.seenCases) for (const c of out) if (!S.seenCases.has(c.env.id) && c.my === "SENT") notify(t("w.notify.case", { prio: priOf(c.p.priority)[0] }));
    S.seenCases = new Set(out.map((c) => c.env.id));
    S.allCases = out.sort((a, b) => b.p.score - a.p.score);
    applyCases();
    if (S.screen === "rescuer" || S.screen === "caseDetail") render();
  });
}
/** ผู้ช่วยเหลือที่ถอดเคสได้อยู่แล้ว ห่อ DEK ต่อให้คนใน /rescuers ที่ยังไม่มีกุญแจ (เหมือน Android RescuerService.shareWithNewRescuers) */
async function shareNewRescuers(id) {
  const byCell = {}, now = Date.now();
  for (const { env } of S.allCases || []) {
    if (!env.cell || (env.expiresAt || 0) < now) continue;
    byCell[env.cell] ??= await be.findRescuers(env.cell).catch(() => []);
    const cand = byCell[env.cell].filter((r) => !env.sealed?.recipients?.[r.keyId]);
    const fresh = (await Promise.all(cand.map(async (r) => ((await fr.isValidKey(r)) ? r : null)))).filter(Boolean);
    if (!fresh.length) continue;
    const dek = await fr.unwrapDek(env.sealed, id); if (!dek) continue;
    const wrapped = {};
    for (const r of fresh) { try { wrapped[r.keyId] = await fr.wrapDek(dek, r); } catch { /* กุญแจเสีย = ข้าม */ } }
    dek.fill(0);
    if (Object.keys(wrapped).length) await be.addRecipients(env.cell, env.id, wrapped).catch(() => {});
  }
}
function applyCases() {
  S.cases = S.allCases.filter((c) => !S.assignInfo[c.env.id]?.dup);
  if (S.curCaseId) { const i = S.cases.findIndex((c) => c.env.id === S.curCaseId); if (i >= 0) S.caseIdx = i; }
}

// ---------------- v0.3.0 ข้อ k: ผู้ประสานงาน ----------------
async function enterCoord() {
  if (helpBlocked()) { toast(t("w.mode.help_blocked_title")); return go("mode"); }
  S.mode = "coordinator";
  if (!store.get("rescuerTerms")) { S.afterTerms = "coord"; return go("rescuer"); }   // ข้อตกลงเดียวกับผู้ช่วยเหลือ
  const on = store.get("coordOnline");
  if (on && !S.offCases) listenCoord(on.cell, await coordIdentity());
  return go("coord");
}
async function toggleCoord() {
  if (S.busy) return; S.busy = true; render();
  try {
    const id = await coordIdentity(), on = store.get("coordOnline");
    if (on) {
      S.offCases?.(); S.offAssign?.(); S.offCases = S.offAssign = null; clearInterval(S.coordTimer);
      S.coord.cases = []; S.coord.counts = []; S.coord.assign = {};
      await be.setRescuerPresence(on.cell, fr.publicOf(id), false); store.del("coordOnline");
    } else {
      const pos = await locate(); if (!pos) { S.busy = false; await readPerms(); if (S.perms.geolocation === "denied") showPermHelp("geolocation"); toast(t("w.rescuer.no_location")); return go("settings"); }
      await be.selfRegisterRescuer().catch(() => {});   // โปรเจกต์ทดสอบเท่านั้น
      const cell = fr.geohash(pos[0], pos[1]);
      await be.setRescuerPresence(cell, fr.publicOf(id), true, "coordinator");
      store.set("coordOnline", { cell });
      listenCoord(cell, id);
    }
  } catch (e) { toast(t("w.coord.failed", { err: e.message || e })); }
  finally { S.busy = false; render(); }
}
function listenCoord(cell, id) {
  S.offCases?.(); S.offAssign?.(); clearInterval(S.coordTimer); clearInterval(S.shareTimer);
  S.coordId = id;
  S.offCases = be.observeIncidents(fr.neighbors9(cell), async (list) => {
    const out = [];
    for (const env of list) {
      let p = null;
      try { const pt = await fr.open(env.sealed, id); if (pt) p = JSON.parse(pt); } catch { /* ซองเสีย = แสดงเป็นยังไม่ได้รับกุญแจ */ }
      out.push({ env, p });
    }
    S.coord.cases = out; if (S.screen === "coord") render();
  });
  S.offAssign = be.observeAssign((m) => { S.coord.assign = m || {}; if (S.screen === "coord") render(); });
  const refresh = async () => { try { S.coord.counts = await be.rescuerCounts(cell); if (S.screen === "coord") render(); } catch { /* รอบหน้า */ } };
  refresh(); S.coordTimer = setInterval(refresh, 30000);
}
async function coordOpenPick(kind, i) {
  const x = ft.sortCoordCases(S.coord.cases)[i]; if (!x?.p) return;
  if (kind === "assign") {
    let list = [];
    try { list = ft.pickableRescuers(await be.findRescuers(x.env.cell), S.coord.counts); } catch { /* ไม่มีรายชื่อ */ }
    S.coord.pick = { kind, id: x.env.id, env: x.env, list };
  } else {
    const others = ft.sortCoordCases(S.coord.cases).filter((o) => o.p && o.env.id !== x.env.id)
      .map((o) => ({ id: o.env.id, label: `${priOf(o.p.priority)[0]} · ${o.env.id}` }));
    S.coord.pick = { kind, id: x.env.id, env: x.env, list: others };
  }
  render();
}
async function coordPick(j) {
  const pk = S.coord.pick, tgt = pk?.list[j]; if (!tgt) return;
  S.coord.pick = null;
  try {
    const by = S.coordId.keyId;
    if (pk.kind === "assign") await be.setAssign(pk.id, { by, ...(await fr.seal(JSON.stringify({ rescuerKeyId: tgt.keyId, note: "" }), [tgt, pk.env.casePub])) });
    else await be.setAssign(pk.id, { by, dupOf: tgt.id });
    toast(pk.kind === "assign" ? t("w.coord.done_assign") : t("w.coord.done_dup"));
  } catch (e) { toast(t("w.coord.failed", { err: e.message || e })); }
}

async function nextStatus() {
  const c = S.cases[S.caseIdx]; if (!c || S.busy) return;
  const nxt = fr.nextStatus(c.my); if (!nxt) return;
  S.busy = true; render();
  try {
    const id = await rescuerIdentity();
    await be.postStatus(c.env.id, await fr.seal(JSON.stringify({ status: nxt, at: Date.now(), by: id.keyId, note: "" }), c.p.reply));
    const mine = store.get("rescuerStatus", {}); mine[c.env.id] = nxt; store.set("rescuerStatus", mine); c.my = nxt;
    if (nxt === "EN_ROUTE") startTrack(c); else if (nxt === "ARRIVED" || nxt === "RESCUED") stopTrack();   // ข้อ e
    if (nxt === "RESCUED") { await be.closeIncident(c.env.cell, c.env.id); toast(t("w.case.closed")); go("rescuer"); }
  } catch (e) { toast(t("w.case.send_failed")); }
  finally { S.busy = false; render(); }
}

document.addEventListener("click", async (e) => {
  const b = e.target.closest("[data-act]"); if (!b) return;
  const act = b.dataset.act;
  if (b.tagName === "A" && act === "navWarn") { if (!store.get("navWarned")) { if (!confirm(t("w.case.nav_confirm"))) e.preventDefault(); else store.set("navWarned", true); } return; }
  if (b.tagName === "A") return;
  e.preventDefault(); e.stopPropagation();
  switch (act) {
    case "back": if (S.screen === "lang") return go(S.langFrom || "mode");
      if (S.screen === "family") return go("userMenu");
      if (S.screen === "profile") return go(S.profileFrom === "confirm" && S.prepared ? "confirm" : "userMenu"); return go(S.screen === "caseDetail" ? "rescuer" : S.screen === "confirm" ? "sos" : S.screen === "feedback" ? "settings" : S.screen === "settings" || S.screen === "about" ? (S.mode === "rescuer" ? "rescuer" : S.mode === "coordinator" ? "coord" : "userMenu") : "mode");
    case "consentDone": { const c = store.get("draftConsent", {}); store.set("consent", { ...c, v: POLICY_VERSION, at: Date.now() }); return go(S.justPaired ? "family" : "mode"); }
    case "openLang": S.langFrom = S.screen; S.langFirst = false; S.langNote = false; return go("lang");
    case "pickLang": {
      const code = b.dataset.k;
      if (!(await setLang(code))) return toast(t("w.lang.offline"));   // โหลดไม่ได้ (ออฟไลน์) → คงภาษาเดิม
      store.set("lang", code); S.langNote = true; be.updatePresence?.({ lang: lang() });
      if (code === "th" || code === "en") { S.langNote = false; return go(S.langFrom || "mode"); }
      return render();   // ภาษาแปลด้วยเครื่อง → แสดงหมายเหตุหนึ่งครั้ง แล้วให้กด "ไปต่อ"
    }
    case "langDone": S.langNote = false; return go(S.langFrom || "mode");
    case "mode": return go("mode");
    case "userMenu": S.mode = "user"; return go("userMenu");
    case "settings": S.permHelp = ""; await readPerms(); S.update = await be.fetchAppConfig().catch(() => null); return go("settings");
    case "permAsk": await askPerm(b.dataset.k); return render();
    case "permHelp": showPermHelp(b.dataset.k); return render();
    case "checkUpdate": S.update = await be.fetchAppConfig().catch(() => null); toast(S.update ? t("w.settings.up_to_date") : t("w.settings.check_failed")); return render();
    case "withdraw": if (confirm(t("w.settings.withdraw_confirm"))) { store.del("consent"); store.del("draftConsent"); return go("consent"); } return;
    case "feedback": return go("feedback");
    case "family": await ensureFamilyKey(); watchFamily(); return go("family");
    case "copyPair": try { await navigator.clipboard.writeText(pairLink(S.familyKey)); toast(t("w.family.copied")); } catch { prompt(t("w.family.copy_prompt"), pairLink(S.familyKey)); } return;
    case "ackAlert": { store.set("familyAcked", [...new Set([...store.get("familyAcked", []), b.dataset.id])].slice(-200)); return render(); }
    case "rmContact": { const l = store.get("familyContacts", []); const [x] = l.splice(Number(b.dataset.i), 1); store.set("familyContacts", l); toast(t("w.family.removed", { label: x?.label })); return render(); }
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
          contact: canContact ? S.fb.contact.trim().slice(0, 100) : "", appVersion: "web-" + VERSION, mode: S.mode === "user" ? "user" : "rescuer" });
        S.fb.done = true;
      } catch { toast(t("w.fb.failed")); }
      finally { S.busy = false; render(); }
      return;
    }
    case "rescuer": { if (helpBlocked()) { toast(t("w.mode.help_blocked_title")); return render(); } S.mode = "rescuer"; const on = store.get("rescuerOnline"); if (on && !S.offCases) listenCases(on.cell, await rescuerIdentity()); return go("rescuer"); }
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
      store.set("profile", pr); toast(t("w.common.saved"));
      if (S.profileFrom === "confirm" && S.prepared) { S.prepared.profile = shareableProfile(); return go("confirm"); }
      return go("userMenu");
    }
    case "clearProfile": if (confirm(t("w.profile.clear_confirm"))) { store.del("profile"); toast(t("w.profile.cleared")); return render(); } return;
    case "pauseAuto": clearInterval(S.timer); S.left = null; S.paused = true; return render();
    case "send": return send();
    case "cancelPrep": return go("userMenu");
    case "cancelCase": if (confirm(t("w.status.cancel_confirm"))) return finishCase(true); return;
    case "finish": return finishCase(false);
    case "acceptTerms": store.set("rescuerTerms", true); if (S.afterTerms === "coord") { S.afterTerms = null; return enterCoord(); } return render();
    case "coordinator": return enterCoord();
    case "coordToggle": return toggleCoord();
    case "coordAssign": case "coordDup": return coordOpenPick(act === "coordAssign" ? "assign" : "dup", Number(b.dataset.i));
    case "coordPick": return coordPick(Number(b.dataset.j));
    case "coordPickCancel": S.coord.pick = null; return render();
    case "shareLine": { const tx = shareMessage(); if (tx) window.open(ft.lineShareUrl(tx), "_blank", "noopener"); return; }
    case "shareMessenger": {
      const tx = shareMessage(); if (!tx) return;
      if (navigator.share) return shareNative(tx);
      try { await navigator.clipboard.writeText(tx); toast(t("w.share.copied")); } catch { prompt(t("w.family.copy_prompt"), tx); }
      return;
    }
    case "shareSystem": { const tx = shareMessage(); if (tx) return shareNative(tx); return; }
    case "toggleOnline": return toggleOnline();
    case "openCase": { S.caseIdx = Number(b.dataset.i); const c = S.cases[S.caseIdx]; S.curCaseId = c?.env.id; go("caseDetail"); if (c?.my === "EN_ROUTE") startTrack(c); return; }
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
  if (e.target.id === "fbMsg") { S.fb.message = e.target.value; const n = e.target.nextElementSibling; if (n) n.textContent = t("w.fb.counter", { n: S.fb.message.length });
    const btn = document.querySelector("[data-testid=fb-send]"); if (btn) btn.disabled = !(S.fb.category && S.fb.rating && S.fb.message.trim()); }
});
document.addEventListener("change", async (e) => {
  if (e.target.dataset.notify !== undefined) {   // ข้อ f: ขอสิทธิ์เฉพาะตอนผู้ใช้แตะสวิตช์
    if (!e.target.checked) { store.set("notify", false); return render(); }
    if (typeof Notification === "undefined") { store.set("notify", false); toast(t("w.notify.unsupported")); return; }
    let perm = Notification.permission;
    if (perm === "default") { try { perm = await Notification.requestPermission(); } catch { perm = "denied"; } }
    store.set("notify", perm === "granted");
    if (perm !== "granted") toast(t("w.notify.denied")); else render();
    return;
  }
  if (e.target.dataset.themePick) { store.set("theme", e.target.dataset.themePick); applyTheme(); return; }
  if (e.target.dataset.consentLive) { const c = store.get("consent", {}); c[e.target.dataset.consentLive] = e.target.checked; c.at = Date.now(); store.set("consent", c); toast(t("w.common.saved")); return; }
  const k = e.target.dataset.consent; if (!k) return;
  const c = store.get("draftConsent", {}); c[k] = e.target.checked; store.set("draftConsent", c); render();
});
window.addEventListener("beforeunload", () => {   // ปิดแท็บ = ออฟไลน์ (onDisconnect ลบตำแหน่งอีกชั้น)
  const on = store.get("rescuerOnline"); if (on) store.del("rescuerOnline");
  if (store.get("coordOnline")) store.del("coordOnline");
  if (S.trackFor) be.clearTrack(S.trackFor);   // ปิดแท็บ = เลิกส่งตำแหน่ง (ลบเท่าที่ทัน)
});

if (cfg.emulator) window.__S = S;   // ทดสอบในเครื่องเท่านั้น
start();
