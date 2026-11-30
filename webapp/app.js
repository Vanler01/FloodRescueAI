/* FloodRescue AI — web ต้นแบบ W0 · UI จำลอง 3 เครื่อง + มุมมองฐานข้อมูล
 * ข้อความหน้าจอยินยอมมาจาก policy/consent-screens.md (เวอร์ชัน 1)
 */
(() => {
'use strict';
const $ = (s, el = document) => el.querySelector(s);
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const fmtTime = t => new Date(t).toLocaleString('th-TH', { dateStyle: 'medium', timeStyle: 'short' });

// ---------- สถานที่จำลอง (ไม่ใช้ตำแหน่งจริงของเบราว์เซอร์) ----------
const PLACES = [
  { id: 'hatyai', name: 'หาดใหญ่ (มีกู้ภัยใกล้)', lat: 7.00862, lng: 100.47471 },
  { id: 'ayutthaya', name: 'อยุธยา (ไม่มีกู้ภัยในพื้นที่)', lat: 14.35321, lng: 100.56893 },
  { id: 'nogps', name: 'หาดใหญ่ — ไม่มี GPS', lat: null, lng: null, cellFrom: [7.00862, 100.47471] },
];
const RESCUER_POS = { lat: 7.01205, lng: 100.47002 }; // หน่วยกู้ภัยจำลองที่หาดใหญ่

const CARDS = [
  ['① ไม่แทนสายด่วน', 'แอปนี้ช่วยส่งคำขอถึงผู้ช่วยเหลือใกล้คุณ แต่ไม่ได้เชื่อมกับหน่วยงานรัฐ<br>อันตรายถึงชีวิต โทร <b>1669</b> ทันที', true],
  ['② ส่งอะไร ถึงใคร', 'พิกัด ระดับน้ำ และคนที่ต้องช่วย ถูกเข้ารหัสในเครื่องคุณ<br>ส่งถึงเฉพาะผู้ช่วยเหลือใกล้คุณ และครอบครัวที่คุณตั้งไว้ เซิร์ฟเวอร์อ่านไม่ออก'],
  ['③ เก็บนานแค่ไหน', 'ค่าเริ่มต้น: เคสจบหรือครบ 24 ชั่วโมง ลบหมด<br>ถ้าคุณเลือก "เก็บบันทึก" จะเก็บสำเนาปิดผนึก 90 วัน เปิดได้เฉพาะเมื่อรัฐขอโดยมีหนังสือ'],
  ['④ สิ่งที่เราสัญญาไม่ได้', 'SMS ไม่เข้ารหัส · ผู้ให้บริการฐานข้อมูลเห็น IP เวลา และพื้นที่คร่าว ๆ (~5 กม.) · ผู้ช่วยเหลือที่อ่านแล้วอาจถ่ายภาพหน้าจอได้'],
  ['⑤ AI บนคลาวด์', 'ค่าเริ่มต้นไม่ใช้ AI บนคลาวด์ ถ้าคุณเปิด ข้อความที่พูดจะถูกส่งให้ AI ช่วยกรอกฟอร์ม<br><b>ไม่ส่งพิกัดเด็ดขาด</b> · ผู้ให้บริการ AI ฟรีบางรายอาจนำข้อความไปพัฒนาโมเดล'],
  ['⑥ สิทธิ์ที่ขอ', 'ตำแหน่ง — หาผู้ช่วยเหลือใกล้คุณ (ขอเฉพาะตอนกดขอความช่วยเหลือ)<br>ไมโครโฟน — พูดแทนพิมพ์ ถอดเสียงในเครื่อง<br>SMS — แจ้งครอบครัวตอนไม่มีเน็ต · กล้อง — สแกน QR จับคู่ครอบครัว<br>ปฏิเสธได้ทุกข้อ'],
  ['⑦ สิทธิ์ของคุณ', 'เปลี่ยนตัวเลือกหรือถอนความยินยอมได้ตลอดในหน้าตั้งค่า · ลบข้อมูลในเครื่องได้ · ร้องเรียนได้ที่ สคส.<br><a href="policy.html" target="_blank">อ่านนโยบายฉบับเต็ม</a>'],
];
const RESCUER_TERMS = [
  'ใช้ข้อมูลเคสเพื่อช่วยเหลือเท่านั้น — ห้ามแคปหน้าจอ คัดลอก ส่งต่อ โพสต์ หรือเก็บไว้หลังปิดเคส',
  'ตำแหน่งของคุณ: ส่งแค่พื้นที่หยาบ (~5 กม.) ขณะเปิดโหมดพร้อมช่วยเหลือ ลบทันทีเมื่อออฟไลน์ ไม่เก็บประวัติเส้นทาง',
  'ปุ่มนำทางใช้ Google Maps — เมื่อกด Google จะรู้พิกัดปลายทาง (เลือกแอปแผนที่อื่นได้)',
  'Google Maps ไม่รู้ว่าถนนไหนน้ำท่วม — ใช้วิจารณญาณและข้อมูลภาคสนามเสมอ',
  'ปิดเคสให้เร็วที่สุด — ข้อมูลในเครื่องคุณจะถูกลบทันที',
  'ใช้ข้อมูลผิดวัตถุประสงค์ = ถูกถอดสิทธิ์ และอาจมีความรับผิดตามกฎหมาย',
];
const AI_LABEL = { local: 'ใช้แค่ในเครื่อง', cloudC: 'AI คลาวด์ แบบลบข้อมูลส่วนตัวก่อน', cloudA: 'AI คลาวด์ แบบเต็ม' };
const ARCH_LABEL = { none: 'ไม่เก็บ', sealed90: 'เก็บบันทึกปิดผนึก 90 วัน' };
const SAMPLES = ['ยายติดเตียง น้ำถึงเอว', 'มีเด็ก 2 คน ผู้สูงอายุ 1 คน ตาเป็นเบาหวาน', 'ชื่อสมชาย 081-234-5678 บ้านเลขที่ 12/3 ปู่เดินไม่ได้ น้ำถึงอก', 'อยู่ทั้งหมด 3 คน บ้านสีฟ้า ตรงข้ามวัด'];
const SHORTCUTS = [['elders', 'ผู้สูงอายุ'], ['bedridden', 'ติดเตียง'], ['children', 'เด็ก'], ['disease', 'โรคประจำตัว']];
const STATUS_STEPS = [['accepted', 'รับเคสแล้ว'], ['enroute', 'กำลังเดินทาง'], ['arrived', 'ถึงจุดเกิดเหตุ'], ['rescued', 'ช่วยเหลือสำเร็จ']];

// ---------- state ----------
let S;
async function init() {
  const saved = JSON.parse(localStorage.getItem('fr-consent') || 'null');
  S = {
    server: FR.newServer(),
    sim: { online: true, nano: false, cloudDown: false, place: 'hatyai' },
    archiveKey: null, workerLog: [], cronReport: null, toast: '',
    victim: { screen: saved && saved.version === FR.POLICY_VERSION ? 'home' : 'onboard', card: 0,
      consent: saved && saved.version === FR.POLICY_VERSION ? saved : { policy: false, ai: null, archive: null },
      familyPaired: null, sms: [], text: '', shortcuts: new Set(), result: null, caseId: null, caseKey: null, countdown: 0, timer: null,
      noRescuer: false, statuses: [], cell: null, cancelled: false },
    rescuer: { screen: 'login', accepted: false, online: false, key: null, cache: {}, navWarned: false },
    family: { key: null, inbox: {}, smsInbox: [] },
  };
  // กุญแจคลัง: ฝั่งสาธารณะขึ้น /config ส่วนกุญแจลับอยู่ "ออฟไลน์" (ตัวแปรนี้ = เครื่องผู้ถือกุญแจ)
  S.archiveKey = await FR.newKeyPair(); S.archiveKey.keyId = 'archive-v1'; // keyId ต้องตรงกับที่ห่อไว้ในซอง
  S.server.config.archivePub = { keyId: 'archive-v1', pub: S.archiveKey.pub };
  S.family.key = await FR.newKeyPair();
  render();
}
const saveConsent = () => localStorage.setItem('fr-consent', JSON.stringify({ version: FR.POLICY_VERSION, ...S.victim.consent, policy: true }));
const T = () => FR.now(S.server);
function toast(msg) { S.toast = msg; render(); setTimeout(() => { if (S.toast === msg) { S.toast = ''; render(); } }, 3500); }

// ---------- sim controls ----------
function bindSim() {
  const sel = $('#simPlace');
  sel.innerHTML = PLACES.map(p => `<option value="${p.id}">${esc(p.name)}</option>`).join('');
  $('#simOnline').onchange = e => { S.sim.online = e.target.checked; render(); };
  $('#simNano').onchange = e => { S.sim.nano = e.target.checked; };
  $('#simCloudDown').onchange = e => { S.sim.cloudDown = e.target.checked; };
  sel.onchange = e => { S.sim.place = e.target.value; };
  document.querySelectorAll('[data-time]').forEach(b => b.onclick = () => {
    S.server.clockOffset += Number(b.dataset.time);
    heartbeat(); clientSweep(); render();
  });
  $('#simCron').onclick = () => { S.cronReport = { at: T(), ...FR.runRetention(S.server) }; render(); };
  $('#simReset').onclick = () => { localStorage.removeItem('fr-consent'); clearInterval(S.victim.timer); init(); };
  document.querySelectorAll('#tabs button').forEach(b => b.onclick = () => {
    document.querySelectorAll('#tabs button').forEach(x => x.classList.toggle('on', x === b));
    document.querySelectorAll('[data-pane]').forEach(p => p.classList.toggle('show', p.dataset.pane === b.dataset.show));
  });
  document.querySelector('[data-pane="victim"]').classList.add('show');
}

// ---------- ผู้ช่วยเหลือรายงานตัว / หลุดเน็ต ----------
function rescuerCell() { return FR.geohash(RESCUER_POS.lat, RESCUER_POS.lng, 5); }
function heartbeat() {
  const r = S.rescuer;
  if (!r.online || !r.key) return;
  const cell = rescuerCell();
  (S.server.rescuers[cell] ||= {})[r.key.keyId] = { keyId: r.key.keyId, pub: r.key.pub, seenAt: T() };
}
function onDisconnect() {
  const cell = rescuerCell();
  if (S.server.rescuers[cell] && S.rescuer.key) { delete S.server.rescuers[cell][S.rescuer.key.keyId]; if (!Object.keys(S.server.rescuers[cell]).length) delete S.server.rescuers[cell]; }
}
// client sweep (สำรอง cron): ลบซองหมดอายุที่ไม่มีผู้รับคลัง · ซองที่มีผู้รับคลังรอ cron ย้ายก่อน
function clientSweep() {
  if (!S.rescuer.online) return;
  for (const c of FR.neighbors9(rescuerCell())) for (const [id, env] of Object.entries(S.server.incidents[c] || {}))
    if (T() > env.expiresAt && !env.recipients['archive-v1']) { delete S.server.incidents[c][id]; delete S.server.status[id]; delete S.rescuer.cache[id]; }
}

// ================= ผู้ประสบภัย =================
function vOnboard(v) {
  const [title, body, first] = CARDS[v.card];
  return `<h2>ก่อนเริ่มใช้งาน</h2>
  <div class="dots">${CARDS.map((_, i) => `<i class="${i === v.card ? 'on' : ''}"></i>`).join('')}</div>
  <div class="card consent-card ${first ? 'first' : ''}"><h3>${title}</h3><p>${body}</p>
  ${first ? '<a href="tel:1669"><button class="danger">โทร 1669</button></a>' : ''}</div>
  <div class="row end">${v.card ? '<button data-act="cardPrev">ย้อนกลับ</button>' : ''}
  <button class="primary" data-act="cardNext">${v.card < CARDS.length - 1 ? 'ถัดไป' : 'ไปเลือกความยินยอม'}</button></div>
  <p class="muted small">เรียงตามความสำคัญ · ข้อความจาก policy เวอร์ชัน ${FR.POLICY_VERSION}</p>`;
}
function consentForm(c, forSettings) {
  const radio = (name, val, label, hint) => `<label><input type="radio" name="${name}" value="${val}" ${c[name] === val ? 'checked' : ''}><span><b>${label}</b><br><span class="muted">${hint}</span></span></label>`;
  return `${forSettings ? '' : `<fieldset><legend>(ก) นโยบายความเป็นส่วนตัว — บังคับ</legend>
    <label><input type="checkbox" name="policy" ${c.policy ? 'checked' : ''}><span>ฉันอ่านและยอมรับ<a href="policy.html" target="_blank">นโยบายความเป็นส่วนตัว</a> เวอร์ชัน ${FR.POLICY_VERSION}</span></label></fieldset>`}
  <fieldset><legend>(ข) AI ช่วยกรอกข้อมูล — เลือก 1 ข้อ</legend>
    ${radio('ai', 'local', 'ใช้แค่ในเครื่อง', 'ข้อมูลไม่ออกจากเครื่อง ถ้าเครื่องไม่รองรับ คุณกดปุ่มเลือกเอง')}
    ${radio('ai', 'cloudC', 'AI คลาวด์ แบบลบข้อมูลส่วนตัวก่อน', 'ลบชื่อ เบอร์ บ้านเลขที่ ก่อนส่ง · ไม่ส่งพิกัด')}
    ${radio('ai', 'cloudA', 'AI คลาวด์ แบบเต็ม', 'ส่งข้อความทั้งหมดที่พูด (แม่นที่สุด) · ไม่ส่งพิกัด')}</fieldset>
  <fieldset><legend>(ค) บันทึกเหตุการณ์ — เลือก 1 ข้อ</legend>
    ${radio('archive', 'none', 'ไม่เก็บ', 'เคสจบ ข้อมูลหายหมด')}
    ${radio('archive', 'sealed90', 'เก็บบันทึกปิดผนึก 90 วัน', 'เปิดได้เฉพาะเมื่อหน่วยงานรัฐขอโดยมีหนังสือ แล้วลบอัตโนมัติ')}</fieldset>`;
}
function vConsent(v) {
  const c = v.consent, ready = c.policy && c.ai && c.archive;
  return `<h2>เลือกความยินยอม</h2><p class="muted">ไม่มีข้อไหนเลือกไว้ให้ก่อน — ต้องเลือกครบ 3 ข้อ</p>
  <form data-form="consent">${consentForm(c)}</form>
  <button class="primary" style="width:100%" data-act="consentDone" ${ready ? '' : 'disabled'}>ยืนยันและเริ่มใช้งาน</button>
  <p class="muted small">เปลี่ยนได้ทุกเมื่อใน ตั้งค่า → ความเป็นส่วนตัว</p>`;
}
function vHome(v) {
  const fam = v.familyPaired ? `จับคู่แล้ว <span class="keyfp">${esc(v.familyPaired.keyId)}</span>` : 'ยังไม่จับคู่';
  return `<div class="row"><span class="muted grow">AI: ${AI_LABEL[v.consent.ai]} · บันทึก: ${ARCH_LABEL[v.consent.archive]}</span><button class="ghost" data-act="toSettings">⚙︎ ตั้งค่า</button></div>
  <button class="big-sos" data-act="sos">SOS<small>ขอความช่วยเหลือ</small></button>
  <p class="muted" style="text-align:center">กดครั้งเดียว แล้วพูด/พิมพ์สั้น ๆ หรือกดปุ่มลัด</p>
  <div class="row" style="justify-content:center"><a href="tel:1669"><button class="danger">โทร 1669</button></a></div>
  <h3>ครอบครัว</h3>
  <div class="card"><div class="row"><span class="grow">ในแอป (QR): ${fam}</span><button data-act="pairFamily">${v.familyPaired ? 'จับคู่ใหม่' : 'สแกน QR ครอบครัว'}</button></div>
  <p class="muted small">ให้เครื่อง "ครอบครัว" เปิดโหมดครอบครัวแล้วโชว์ QR — ต้นแบบนี้กดแทนการสแกน</p></div>
  <div class="card"><div class="row"><input type="tel" id="smsNum" placeholder="เบอร์ SMS ครอบครัว เช่น 08x-xxx-xxxx" class="grow" style="width:auto"><button data-act="addSms">เพิ่ม</button></div>
  <p class="muted small">⚠️ SMS ไม่เข้ารหัส ค่ายมือถือเห็นข้อความ · เบอร์อยู่ในเครื่องนี้เท่านั้น</p>
  ${v.sms.map((n, i) => `<div class="row small"><span class="grow">📩 ${esc(n)}</span><button class="ghost" data-act="rmSms" data-i="${i}">ลบ</button></div>`).join('')}</div>`;
}
function vSettings(v) {
  return `<div class="row"><button class="ghost" data-act="toHome">← กลับ</button><h2 class="grow" style="margin:0">ตั้งค่า → ความเป็นส่วนตัว</h2></div>
  <form data-form="settings">${consentForm(v.consent, true)}</form>
  <p class="muted small">มีผลกับเคสถัดไป</p>
  <div class="row"><a href="policy.html" target="_blank"><button>อ่านนโยบายฉบับเต็ม</button></a>
  <button data-act="withdraw">ถอนความยินยอมทั้งหมด</button><button data-act="wipe">ลบข้อมูลในเครื่องทั้งหมด</button></div>`;
}
function vInput(v) {
  return `<div class="row"><button class="ghost" data-act="toHome">← ยกเลิก</button><h2 class="grow" style="margin:0">เกิดอะไรขึ้น?</h2></div>
  <p class="muted small">🎤 แอปจริงถอดเสียงในเครื่อง · เว็บต้นแบบใช้การพิมพ์แทน (การรู้จำเสียงของเบราว์เซอร์ส่งเสียงขึ้นคลาวด์ จึงไม่ใช้)</p>
  <textarea id="vText" placeholder="พิมพ์แทนการพูด เช่น ยายติดเตียง น้ำถึงเอว">${esc(v.text)}</textarea>
  <div class="chips">${SAMPLES.map((s, i) => `<button class="chip" data-act="sample" data-i="${i}">${esc(s)}</button>`).join('')}</div>
  <h3>ปุ่มลัด</h3><div class="chips">${SHORTCUTS.map(([k, l]) => `<button class="chip ${v.shortcuts.has(k) ? 'on' : ''}" data-act="shortcut" data-k="${k}">${l}</button>`).join('')}</div>
  <div class="row end" style="margin-top:12px"><button data-act="analyze" data-empty="1">ส่งเลย ไม่ใส่ข้อมูล</button><button class="primary" data-act="analyze">ต่อไป</button></div>`;
}
function draftRows(d) {
  const u = x => (x == null ? '<span class="muted">ไม่ทราบ</span>' : x);
  return `<div class="kv"><b>ผู้สูงอายุ</b><span>${u(d.elders)}</span><b>เด็ก</b><span>${u(d.children)}</span>
  <b>ติดเตียง</b><span>${u(d.bedridden)}</span><b>ช่วยตัวเองไม่ได้</b><span>${u(d.cannotSelfHelp)}</span>
  <b>โรคประจำตัว</b><span>${d.diseases.length ? esc(d.diseases.join(', ')) : '-'}</span>
  <b>จำนวนคน</b><span>${u(d.totalPeople)}${d.totalIsEstimate ? ' (ประมาณ)' : ''}</span>
  <b>ระดับน้ำ</b><span>${d.waterLabel ? esc(d.waterLabel) : u(null)}</span>
  <b>จุดสังเกต</b><span>${esc(d.landmark || '-')}</span></div>`;
}
function vConfirm(v) {
  const { draft, tri, trace, cloudRequest } = v.result;
  return `<h2>ตรวจก่อนส่ง</h2>
  <div class="count">${v.countdown}</div><p class="muted" style="text-align:center;margin-top:0">ไม่แตะ = ส่งอัตโนมัติ</p>
  <div class="card case" style="border-left-color:${tri.color}"><span class="pill" style="background:${tri.color}">${tri.label}</span> คะแนน ${tri.score}
  ${tri.incomplete ? '<div class="muted small">⚠️ ข้อมูลไม่ครบ → ระดับขั้นต่ำ "เร่งด่วน"</div>' : ''}${draftRows(draft)}</div>
  <div class="row"><button data-act="edit">แก้ไข</button><button data-act="toHome">ยกเลิก</button><button class="primary grow" data-act="sendNow">ส่งทันที</button></div>
  <details><summary class="muted small">AI ทำงานแบบไหน (${esc(draft.source)})</summary><ol class="trace">${trace.map(x => `<li>${esc(x)}</li>`).join('')}</ol>
  ${cloudRequest ? `<div class="muted small">ข้อความที่ส่งให้ AI คลาวด์ (ไม่มีพิกัด):</div><pre class="json">${esc(JSON.stringify(cloudRequest.body, null, 1))}</pre>` : ''}</details>`;
}
function vSent(v) {
  const latest = v.statuses[v.statuses.length - 1];
  const closed = latest && latest.status === 'rescued';
  return `<h2>${v.cancelled ? 'ยกเลิกเคสแล้ว' : closed ? '✅ ช่วยเหลือสำเร็จ' : 'ส่งคำขอแล้ว'}</h2>
  <p class="muted small">รหัสเคส <span class="keyfp">${esc(v.caseId)}</span> · พื้นที่ ${esc(v.cell)} · ${v.place.lat == null ? 'ไม่มีพิกัด GPS' : 'มีพิกัด GPS'}</p>
  ${v.noRescuer && !v.statuses.length ? `<div class="card warn"><b>ยังไม่มีผู้ช่วยเหลือในพื้นที่ของคุณ</b><br>แจ้งครอบครัวแล้ว · แอปจริงจะคอยหาผู้ช่วยเหลือที่เข้ามาใหม่ระหว่างเปิดแอปค้างไว้ (ต้นแบบนี้ยังไม่ทำส่วนนี้)
  <div class="row" style="margin-top:6px"><a href="tel:1669"><button class="danger">โทร 1669 ตอนนี้</button></a></div></div>` : ''}
  <h3>สถานะ</h3><ul class="timeline"><li>ส่งแล้ว ${fmtTime(v.sentAt)}</li>${v.statuses.map(s => `<li>${esc(STATUS_STEPS.find(x => x[0] === s.status)?.[1] || s.status)} · ${fmtTime(s.at)}</li>`).join('')}</ul>
  <div class="card small">ส่งถึง: ผู้ช่วยเหลือ ${v.sentTo.rescuers} คน · ครอบครัวในแอป ${v.sentTo.family} · SMS ${v.sentTo.sms} เบอร์${v.sentTo.archive ? ' · คลังบันทึก (ปิดผนึก)' : ''}</div>
  <div class="row"><button data-act="share">แชร์ให้คนอื่น</button>${!v.cancelled && !closed ? '<button data-act="cancelCase">ยกเลิกเคส</button>' : ''}<button class="ghost" data-act="toHome">กลับหน้าแรก</button></div>`;
}

// ================= ผู้ช่วยเหลือ =================
function rLogin(r) {
  if (!r.loggedIn) return `<h2>ผู้ช่วยเหลือ</h2><p class="muted">บัญชีต้องอยู่ใน allowlist ที่ผู้ดูแลตั้งไว้</p><button class="primary" data-act="rLogin">ล็อกอิน (จำลอง)</button>`;
  return `<h2>ข้อตกลงผู้ช่วยเหลือ</h2>${RESCUER_TERMS.map((t, i) => `<div class="card consent-card ${i === 0 ? 'first' : ''}">${i + 1}. ${esc(t)}</div>`).join('')}
  <label class="row"><input type="checkbox" id="rAccept"> ฉันยอมรับข้อตกลงผู้ช่วยเหลือ เวอร์ชัน 1</label>
  <button class="primary" style="width:100%;margin-top:8px" data-act="rAccept">เริ่มใช้งาน</button>`;
}
function rMain(r) {
  const cases = Object.entries(r.cache).filter(([, c]) => c && !c.gone).sort((a, b) => b[1].data.tri.score - a[1].data.tri.score);
  return `<div class="card ${r.online ? 'ok' : ''}"><label class="row"><input type="checkbox" data-act="rOnline" ${r.online ? 'checked' : ''}> <b>พร้อมช่วยเหลือ</b></label>
  <div class="muted small">${r.online ? `รายงานตัวในพื้นที่ ${rescuerCell()} (~5 กม.) · ปิด = ลบตำแหน่งทันที (onDisconnect)` : 'ออฟไลน์ — ไม่มีตำแหน่งของคุณในระบบ'}</div></div>
  <h3>เคสใกล้คุณ (${cases.length})</h3>${cases.length ? '' : '<p class="muted">ยังไม่มีเคส</p>'}
  ${cases.map(([id, c]) => rCase(id, c)).join('')}`;
}
function rCase(id, c) {
  const d = c.data, p = d.place, hasGps = p.lat != null;
  const dest = hasGps ? `${p.lat},${p.lng}` : `${p.approx.lat.toFixed(5)},${p.approx.lng.toFixed(5)}`;
  const next = STATUS_STEPS[STATUS_STEPS.findIndex(s => s[0] === c.status) + 1];
  return `<div class="card case" style="border-left-color:${d.tri.color}">
  <div class="row"><span class="pill" style="background:${d.tri.color}">${d.tri.label}</span><span class="grow">คะแนน ${d.tri.score}</span><span class="muted small">${fmtTime(d.createdAt)}</span></div>
  ${d.tri.incomplete ? '<div class="muted small">⚠️ ข้อมูลไม่ครบ</div>' : ''}
  ${draftRows(d.draft)}
  <div class="small" style="margin-top:6px"><b>เตรียม:</b> ${esc(d.tri.equipment.join(' · '))}</div>
  <div class="small"><b>พิกัด:</b> ${hasGps ? `<span class="keyfp">${dest}</span>` : `<span class="keyfp">${dest}</span> <span class="pill" style="background:#7a8691">ตำแหน่งโดยประมาณ ≈5 กม.</span>`}</div>
  <div class="row" style="margin-top:6px"><button class="primary" data-act="nav" data-dest="${dest}">นำทาง</button>
  <a href="geo:${dest}?q=${dest}"><button>เปิดด้วยแอปอื่น</button></a><button data-act="copy" data-dest="${dest}">คัดลอกพิกัด</button></div>
  <div class="row" style="margin-top:6px">${next ? `<button class="${next[0] === 'rescued' ? 'primary' : ''}" data-act="rStatus" data-id="${id}" data-s="${next[0]}">${next[1]}</button>` : ''}
  <span class="muted small">${c.status ? 'สถานะ: ' + esc(STATUS_STEPS.find(s => s[0] === c.status)[1]) : ''}</span></div></div>`;
}

// ================= ครอบครัว =================
function fakeQR(seed) {
  let h = 0; const cells = [];
  for (let i = 0; i < 441; i++) { h = (h * 31 + seed.charCodeAt(i % seed.length) + i) >>> 0; const x = i % 21, y = (i / 21) | 0;
    const finder = (x < 7 && y < 7) || (x > 13 && y < 7) || (x < 7 && y > 13);
    const on = finder ? !((x % 6 && y % 6 && !(x > 1 && x < 5 && y > 1 && y < 5)) || (x > 13 && (x - 14) % 6 && y % 6 && !(x > 15 && x < 19 && y > 1 && y < 5)) || (y > 13 && x % 6 && (y - 14) % 6 && !(x > 1 && x < 5 && y > 15 && y < 19))) : (h % 3 === 0);
    cells.push(`<i class="${on ? '' : 'w'}"></i>`); }
  return `<div class="qr">${cells.join('')}</div>`;
}
function fMain(f) {
  const items = Object.entries(f.inbox).sort((a, b) => b[1].data.createdAt - a[1].data.createdAt);
  return `<h2>โหมดครอบครัว</h2>
  <div class="card" style="text-align:center">${fakeQR(f.key.keyId)}<div class="small">QR นี้มีกุญแจสาธารณะ <span class="keyfp">${esc(f.key.keyId)}</span><br>ให้คนในครอบครัวสแกนต่อหน้า (กันคนอื่นปลอมตัว)</div>
  ${S.victim.familyPaired ? '<div class="small" style="color:var(--green)">✓ จับคู่กับผู้ประสบภัยแล้ว</div>' : ''}</div>
  <h3>แจ้งเตือนในแอป (เข้ารหัส)</h3>${items.length ? '' : '<p class="muted">ยังไม่มี</p>'}
  ${items.map(([id, it]) => `<div class="card case" style="border-left-color:${it.data.tri.color}"><b>คนในครอบครัวขอความช่วยเหลือ</b><br>
   <span class="pill" style="background:${it.data.tri.color}">${it.data.tri.label}</span> ${fmtTime(it.data.createdAt)}
   ${it.data.place.lat != null ? `<div class="small"><a href="https://www.google.com/maps/search/?api=1&query=${it.data.place.lat},${it.data.place.lng}" target="_blank">ดูบนแผนที่</a></div>` : '<div class="small muted">ไม่มีพิกัด GPS</div>'}
   <ul class="timeline">${(it.statuses || []).map(s => `<li>${esc(STATUS_STEPS.find(x => x[0] === s.status)?.[1])} · ${fmtTime(s.at)}</li>`).join('') || '<li>รอผู้ช่วยเหลือรับเคส</li>'}</ul></div>`).join('')}
  <h3>SMS ที่ได้รับ</h3>${f.smsInbox.length ? '' : '<p class="muted">ยังไม่มี</p>'}
  ${f.smsInbox.map(m => `<div class="card warn small"><b>SMS ถึง ${esc(m.to)}</b> <span class="muted">(ไม่เข้ารหัส — ค่ายมือถือเห็น)</span><br>${esc(m.text)}</div>`).join('')}`;
}

// ================= มุมมองฐานข้อมูล =================
function serverView() {
  const s = S.server;
  const short = env => ({ ...env, ct: env.ct.slice(0, 40) + '…', recipients: Object.fromEntries(Object.entries(env.recipients).map(([k, v]) => [k, { enc: v.enc.slice(0, 16) + '…', w: v.w.slice(0, 16) + '…' }])) });
  const rtdb = { incidents: Object.fromEntries(Object.entries(s.incidents).map(([c, m]) => [c, Object.fromEntries(Object.entries(m).map(([id, e]) => [id, short(e)]))])), rescuers: s.rescuers, status: Object.fromEntries(Object.entries(s.status).map(([k, a]) => [k, `${a.length} ซองสถานะ (เข้ารหัส)`])), familyInbox: Object.fromEntries(Object.entries(s.familyInbox).map(([k, m]) => [k, Object.keys(m)])), config: { archivePub: { keyId: 'archive-v1', pub: s.config.archivePub?.pub.slice(0, 20) + '…' } } };
  const raw = JSON.stringify({ incidents: s.incidents, status: s.status, familyInbox: s.familyInbox });
  const leak = /ยาย|ติดเตียง|เบาหวาน|7\.00|14\.35|100\.4|100\.5/.test(raw);
  const arch = Object.entries(s.archive);
  return `<div class="card ${leak ? 'warn' : 'ok'}"><b>ค้นหาพิกัด/ข้อความใน Realtime Database:</b> ${leak ? '❌ พบ' : '✓ ไม่พบ — มีแต่ซองเข้ารหัส + พื้นที่หยาบ'}</div>
  <div class="small muted">เวลาในระบบ ${fmtTime(T())} · cron ทุก 1 ชม. (กด "รัน cron" ด้านบน) ${S.cronReport ? `· ล่าสุด: ลบ ${S.cronReport.deleted} · ย้ายเข้าคลัง ${S.cronReport.archived} · ลบตำแหน่งกู้ภัย ${S.cronReport.rescuersRemoved} · ลบจากคลัง ${S.cronReport.archivePurged}` : ''}</div>
  <h3>Firebase Realtime Database</h3><pre class="json">${esc(JSON.stringify(rtdb, null, 1))}</pre>
  <h3>Firestore /archive (คลังบันทึก · rules ปิดทุกทาง)</h3>
  ${arch.length ? arch.map(([id, a]) => `<div class="card small"><span class="keyfp">${esc(id)}</span> พื้นที่ ${a.cell} · ลบเมื่อ ${fmtTime(a.deleteAt)} · ผู้รับ: ${Object.keys(a.recipients).join(', ')} · สถานะ ${a.statusCt.length} ซอง</div>`).join('') : '<p class="muted small">ว่าง</p>'}
  <div class="card"><b>เครื่องมือ archivist (เครื่องผู้ถือกุญแจ · ออฟไลน์)</b>
   <div class="row" style="margin-top:6px"><select id="arcId" class="grow">${arch.map(([id]) => `<option>${esc(id)}</option>`).join('') || '<option value="">— ไม่มีซอง —</option>'}</select></div>
   <input type="text" id="arcRef" placeholder="เลขหนังสือขอจากหน่วยงาน (บังคับ)" style="margin-top:6px">
   <input type="text" id="arcWhy" placeholder="เหตุผล / อำนาจตามกฎหมายที่อ้าง (บังคับ)" style="margin-top:6px">
   <button data-act="arcOpen" style="margin-top:6px">บันทึกการเปิด แล้วถอดรหัส</button>
   <div id="arcOut"></div></div>
  <h3>/archiveAccessLog (เพิ่มได้อย่างเดียว)</h3>${s.archiveAccessLog.length ? `<pre class="json">${esc(JSON.stringify(s.archiveAccessLog, null, 1))}</pre>` : '<p class="muted small">ยังไม่เคยเปิด</p>'}
  <h3>ข้อความที่ AI คลาวด์ (mock Worker) ได้รับ</h3>${S.workerLog.length ? S.workerLog.map(w => `<pre class="json">${esc(JSON.stringify(w))}</pre>`).join('') : '<p class="muted small">ยังไม่มี — จะมีเฉพาะเมื่อผู้ใช้ยินยอม AI คลาวด์</p>'}`;
}

// ================= render =================
let renderSeq = 0;
async function render() {
  const seq = ++renderSeq;
  await syncRescuer(); await syncFamily(); await syncVictimStatus();
  if (seq !== renderSeq) return;
  const v = S.victim, r = S.rescuer;
  $('#simClock').textContent = '🕒 ' + fmtTime(T());
  const vScreens = { onboard: vOnboard, consent: vConsent, home: vHome, settings: vSettings, input: vInput, confirm: vConfirm, sent: vSent };
  $('#victim').innerHTML = (vScreens[v.screen] || vHome)(v) + (S.toast ? `<div class="toast">${esc(S.toast)}</div>` : '');
  $('#rescuer').innerHTML = r.accepted ? rMain(r) : rLogin(r);
  $('#family').innerHTML = fMain(S.family);
  const keepArc = { id: $('#arcId')?.value, ref: $('#arcRef')?.value, why: $('#arcWhy')?.value, out: $('#arcOut')?.innerHTML };
  $('#server').innerHTML = serverView();
  if (keepArc.ref) $('#arcRef').value = keepArc.ref; if (keepArc.why) $('#arcWhy').value = keepArc.why; if (keepArc.out) $('#arcOut').innerHTML = keepArc.out;
}
async function syncRescuer() {
  const r = S.rescuer; if (!r.accepted || !r.key) return;
  for (const id of Object.keys(r.cache)) { if (!Object.values(S.server.incidents).some(m => m[id])) delete r.cache[id]; } // เคสหาย = ลบจากเครื่อง (Room)
  if (!r.online) return;
  for (const c of FR.neighbors9(rescuerCell())) for (const [id, env] of Object.entries(S.server.incidents[c] || {})) {
    if (r.cache[id] || env.closed || !env.recipients[r.key.keyId]) continue;
    try { r.cache[id] = { data: await FR.open(env, r.key), status: null }; } catch { r.cache[id] = { gone: true }; }
  }
}
async function syncFamily() {
  const f = S.family, box = S.server.familyInbox[f.key.keyId] || {};
  for (const id of Object.keys(f.inbox)) if (!box[id]) delete f.inbox[id];
  for (const [id, env] of Object.entries(box)) {
    if (!f.inbox[id]) { try { f.inbox[id] = { data: await FR.open(env, f.key), statuses: [] }; } catch { continue; } }
    const sts = []; for (const st of S.server.status[id] || []) { try { sts.push(await FR.open(st.msg, f.key)); } catch { } }
    f.inbox[id].statuses = sts;
  }
}
async function syncVictimStatus() {
  const v = S.victim; if (!v.caseId || !v.caseKey) return;
  const sts = []; for (const st of S.server.status[v.caseId] || []) { try { sts.push(await FR.open(st.msg, v.caseKey)); } catch { } }
  if (sts.length >= v.statuses.length) v.statuses = sts;
  if (sts.some(s => s.status === 'rescued')) { v.caseKey = null; } // เคสจบ → ทิ้งกุญแจชั่วคราว
}

// ================= การกระทำ =================
async function analyze(empty) {
  const v = S.victim;
  v.text = empty ? '' : ($('#vText')?.value || '');
  const r = await FR.runChain({ consent: v.consent.ai, online: S.sim.online, nanoSupported: S.sim.nano, cloudDown: S.sim.cloudDown, text: v.text });
  if (r.cloudRequest) S.workerLog.push({ at: fmtTime(T()), ...r.cloudRequest.body });
  const d = r.draft;
  if (v.shortcuts.has('elders')) d.elders = Math.max(d.elders || 0, 1);
  if (v.shortcuts.has('bedridden')) d.bedridden = Math.max(d.bedridden || 0, 1);
  if (v.shortcuts.has('children')) d.children = Math.max(d.children || 0, 1);
  if (v.shortcuts.has('disease') && !d.diseases.length) d.diseases.push('โรคประจำตัว (ไม่ระบุ)');
  if (v.shortcuts.size) r.trace.push('ปุ่มลัด: ' + [...v.shortcuts].map(k => SHORTCUTS.find(s => s[0] === k)[1]).join(', '));
  v.result = { draft: d, tri: FR.triage(d), trace: r.trace, cloudRequest: r.cloudRequest };
  v.screen = 'confirm'; v.countdown = 5;
  clearInterval(v.timer);
  v.timer = setInterval(() => { if (v.screen !== 'confirm') return clearInterval(v.timer); v.countdown--; if (v.countdown <= 0) { clearInterval(v.timer); send(); } else render(); }, 1000);
  render();
}
async function send() {
  const v = S.victim; clearInterval(v.timer);
  const place = PLACES.find(p => p.id === S.sim.place);
  const cellSrc = place.lat != null ? [place.lat, place.lng] : place.cellFrom;
  const cell = FR.geohash(cellSrc[0], cellSrc[1], 5);
  const approx = FR.decodeCenter(cell);
  v.caseKey = await FR.newKeyPair(); // กุญแจชั่วคราวของเคส (อยู่ในหน่วยความจำ)
  const id = 'c' + Math.random().toString(36).slice(2, 8);
  const rescuers = S.sim.online ? FR.findRescuers(S.server, cell) : [];
  const fam = v.familyPaired ? [v.familyPaired] : [];
  const arch = v.consent.archive === 'sealed90' ? [S.server.config.archivePub] : [];
  const payload = { draft: v.result.draft, tri: v.result.tri, createdAt: T(),
    place: { lat: place.lat, lng: place.lng, approx: { lat: approx.lat, lng: approx.lng } },
    reply: [{ keyId: v.caseKey.keyId, pub: v.caseKey.pub }, ...fam, ...arch] }; // ผู้รับซองสถานะ
  const sealed = await FR.seal(payload, [...rescuers, ...fam, ...arch]);
  const env = { env: 1, suite: FR.SUITE, schema: 'incident/1', cell, createdAt: T(), expiresAt: T() + FR.CASE_TTL_MS, ephPub: v.caseKey.pub, ...sealed };
  if (S.sim.online) {
    (S.server.incidents[cell] ||= {})[id] = env;
    for (const f of fam) (S.server.familyInbox[f.keyId] ||= {})[id] = env;
  }
  const mapLink = place.lat != null ? `maps.google.com/?q=${place.lat},${place.lng}` : 'ไม่มีพิกัด GPS';
  for (const n of v.sms) S.family.smsInbox.unshift({ to: n, text: `[FloodRescue] คนในครอบครัวขอความช่วยเหลือ ระดับ: ${v.result.tri.label} ${mapLink} ${new Date(T()).toLocaleTimeString('th-TH', { timeStyle: 'short' })}` });
  Object.assign(v, { screen: 'sent', caseId: id, cell, place, sentAt: T(), statuses: [], cancelled: false, noRescuer: rescuers.length === 0,
    sentTo: { rescuers: rescuers.length, family: fam.length, sms: v.sms.length, archive: arch.length > 0 }, text: '', shortcuts: new Set() });
  if (!S.sim.online) toast('ไม่มีเน็ต: ส่ง SMS แล้ว · เคสต่อคิวรอส่ง Firebase เมื่อเน็ตกลับมา (ต้นแบบนี้ไม่ได้ต่อคิว)');
  render();
}
async function rescuerStatus(id, status) {
  const r = S.rescuer, c = r.cache[id]; if (!c) return;
  c.status = status;
  const msg = await FR.seal({ status, at: T(), by: r.key.keyId }, c.data.reply);
  (S.server.status[id] ||= []).push({ msg, archive: c.data.reply.some(x => x.keyId === 'archive-v1') ? msg : null });
  if (status === 'rescued') {
    for (const m of Object.values(S.server.incidents)) if (m[id]) {
      if (m[id].recipients['archive-v1']) m[id].closed = true; // โหมดเก็บบันทึก: ให้ cron ย้ายเข้าคลังก่อนลบ
      else { delete m[id]; delete S.server.status[id]; for (const k of Object.keys(S.server.familyInbox)) delete S.server.familyInbox[k][id]; }
    }
    if (!S.server.status[id]) { /* ลบแล้ว */ }
    delete r.cache[id]; toast('ปิดเคสแล้ว — ลบข้อมูลเคสออกจากเครื่องผู้ช่วยเหลือ');
  }
  render();
}
async function archivistOpen() {
  const id = $('#arcId').value, ref = $('#arcRef').value.trim(), why = $('#arcWhy').value.trim(), out = $('#arcOut');
  if (!id) return; if (!ref || !why) { out.innerHTML = '<p class="small" style="color:var(--red)">ต้องกรอกเลขหนังสือขอและเหตุผลก่อน</p>'; return; }
  S.server.archiveAccessLog.push({ when: fmtTime(T()), incidentId: id, requestRef: ref, reason: why, by: 'ผู้ถือกุญแจคลัง (เดโม)' }); // บันทึกก่อนถอดรหัส
  const a = S.server.archive[id];
  const data = await FR.open(a, S.archiveKey);
  const sts = []; for (const sc of a.statusCt) { try { sts.push(await FR.open(sc, S.archiveKey)); } catch { } }
  const html = `<div class="card small ok"><b>ถอดรหัสแล้ว (ส่งมอบเฉพาะฟิลด์ที่ขอ)</b><br>${esc(data.tri.label)} · คะแนน ${data.tri.score} · ${fmtTime(data.createdAt)}<br>พิกัด: ${data.place.lat != null ? data.place.lat + ',' + data.place.lng : 'ไม่มี'}<br>${draftRows(data.draft)}<br>สถานะ: ${sts.map(s => esc(STATUS_STEPS.find(x => x[0] === s.status)?.[1]) + ' ' + fmtTime(s.at)).join(' → ') || '-'}</div>`;
  await render(); $('#arcOut').innerHTML = html;
}

document.addEventListener('click', async e => {
  const b = e.target.closest('[data-act]'); if (!b) return;
  const v = S.victim, r = S.rescuer, act = b.dataset.act;
  switch (act) {
    case 'cardNext': if (v.card < CARDS.length - 1) v.card++; else v.screen = 'consent'; break;
    case 'cardPrev': v.card--; break;
    case 'consentDone': saveConsent(); v.screen = 'home'; break;
    case 'toSettings': v.screen = 'settings'; break;
    case 'toHome': clearInterval(v.timer); v.screen = 'home'; break;
    case 'withdraw': localStorage.removeItem('fr-consent'); v.consent = { policy: false, ai: null, archive: null }; v.card = 0; v.screen = 'onboard'; break;
    case 'wipe': localStorage.removeItem('fr-consent'); Object.assign(v, { consent: { policy: false, ai: null, archive: null }, familyPaired: null, sms: [], card: 0, screen: 'onboard', caseId: null, caseKey: null }); toast('ลบข้อมูลในเครื่องแล้ว'); break;
    case 'sos': v.screen = 'input'; break;
    case 'sample': v.text = SAMPLES[b.dataset.i]; break;
    case 'shortcut': { v.text = $('#vText')?.value || v.text; const k = b.dataset.k; v.shortcuts.has(k) ? v.shortcuts.delete(k) : v.shortcuts.add(k); break; }
    case 'analyze': return analyze(!!b.dataset.empty);
    case 'edit': clearInterval(v.timer); v.screen = 'input'; break;
    case 'sendNow': return send();
    case 'pairFamily': v.familyPaired = { keyId: S.family.key.keyId, pub: S.family.key.pub }; toast('จับคู่แล้ว — เทียบรหัส ' + S.family.key.keyId + ' กับหน้าจอครอบครัว'); return;
    case 'addSms': { const n = ($('#smsNum')?.value || '').trim(); if (!/^[0-9+\-\s]{9,15}$/.test(n)) return toast('เบอร์ไม่ถูกต้อง'); v.sms.push(n); break; }
    case 'rmSms': v.sms.splice(Number(b.dataset.i), 1); break;
    case 'share': { const txt = `ฉันขอความช่วยเหลือผ่าน FloodRescue แล้ว ระดับ: ${v.result?.tri.label || ''}${v.place?.lat != null ? ` https://maps.google.com/?q=${v.place.lat},${v.place.lng}` : ''}`;
      if (navigator.share) { try { await navigator.share({ text: txt }); } catch { } } else { await navigator.clipboard?.writeText(txt).catch(() => {}); toast('คัดลอกข้อความแล้ว — วางใน LINE ได้'); } return; }
    case 'cancelCase': for (const m of Object.values(S.server.incidents)) if (m[v.caseId]) { if (m[v.caseId].recipients['archive-v1']) m[v.caseId].closed = true; else { delete m[v.caseId]; delete S.server.status[v.caseId]; for (const k of Object.keys(S.server.familyInbox)) delete S.server.familyInbox[k][v.caseId]; } }
      v.cancelled = true; v.caseKey = null; toast('ยกเลิกเคสแล้ว · ทิ้งกุญแจชั่วคราวของเคส'); return;
    case 'rLogin': r.loggedIn = true; break;
    case 'rAccept': if (!$('#rAccept').checked) return toast('ต้องยอมรับข้อตกลงก่อน'); r.accepted = true; r.key = await FR.newKeyPair(); break;
    case 'rOnline': r.online = b.checked; if (r.online) heartbeat(); else { onDisconnect(); r.cache = {}; } break;
    case 'nav': { if (!r.navWarned && !confirm('Google จะรู้พิกัดปลายทางเมื่อกดนำทาง\nและ Google Maps ไม่รู้ว่าถนนไหนน้ำท่วม — ใช้วิจารณญาณ\n\nไปต่อ?')) return; r.navWarned = true;
      window.open(`https://www.google.com/maps/dir/?api=1&destination=${b.dataset.dest}&travelmode=driving`, '_blank', 'noopener'); return; }
    case 'copy': await navigator.clipboard?.writeText(b.dataset.dest).catch(() => {}); toast('คัดลอกพิกัด ' + b.dataset.dest); return;
    case 'rStatus': return rescuerStatus(b.dataset.id, b.dataset.s);
    case 'arcOpen': return archivistOpen();
    default: return;
  }
  render();
});
document.addEventListener('change', e => {
  const form = e.target.closest('[data-form]'); if (!form) return;
  const c = S.victim.consent, el = e.target;
  if (el.name === 'policy') c.policy = el.checked; else c[el.name] = el.value;
  if (form.dataset.form === 'settings') { saveConsent(); toast('บันทึกแล้ว — มีผลกับเคสถัดไป'); } else render();
});

bindSim(); init();
})();
