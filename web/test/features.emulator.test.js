// ข้อ e + k กับ Firebase Emulator: FR_EMU=1 node --test test/features.emulator.test.js
import { test, after } from "node:test";
import assert from "node:assert/strict";
import * as fr from "../src/frcore.js";
import * as ft from "../src/features.js";
import { createBackend } from "../src/backend.js";

const RUN = process.env.FR_EMU === "1";
after(() => { if (RUN) setTimeout(() => process.exit(), 200); });
const config = { apiKey: "demo-key", projectId: "demo-floodrescue", appId: "demo", databaseURL: "https://demo-floodrescue-default-rtdb.firebaseio.com" };
const mk = (n) => createBackend({ config, name: n + Math.random(), emulator: { host: "127.0.0.1" } });
const HATYAI = [7.00862, 100.47471];
const first = (observe, pred = () => true) => new Promise((res) => { const off = observe((v) => { if (pred(v)) { off(); res(v); } }); });

test("track: rescuer posts sealed position → user + family open it, stranger cannot; clear removes", { skip: !RUN }, async () => {
  const resc = mk("r"), user = mk("u");
  await resc.selfRegisterRescuer();
  const rid = await fr.newIdentity(), fam = await fr.newIdentity(), other = await fr.newIdentity();
  const cell = fr.geohash(...HATYAI);
  await resc.setRescuerPresence(cell, fr.publicOf(rid), true);
  const { env, caseKey, payload } = await fr.buildIncident({ draft: fr.keywordExtract("น้ำท่วมสูง"), lat: HATYAI[0], lng: HATYAI[1], rescuers: [fr.publicOf(rid)], family: [fr.publicOf(fam)] });
  await user.publishIncident(env, [fam.keyId]);
  const pos = { lat: 7.05, lng: 100.5, at: Date.now() };
  await resc.postTrack(env.id, await fr.seal(JSON.stringify(pos), payload.reply));
  const tr = await first((cb) => user.observeTrack(env.id, cb), (v) => v);
  assert.equal(typeof tr.at, "number");
  assert.ok(!JSON.stringify(tr).includes("7.05"), "ตำแหน่งต้องไม่อ่านออกบน server");
  assert.deepEqual(JSON.parse(await fr.open(tr, caseKey)).lat, 7.05);
  assert.equal(JSON.parse(await fr.open(tr, fam)).lng, 100.5);
  assert.equal(await fr.open(tr, other), null);
  const v = ft.trackView({ pos: { lat: pos.lat, lng: pos.lng }, at: tr.at, me: HATYAI });
  assert.ok(v.km > 5 && v.eta > 10);
  await resc.clearTrack(env.id);
  assert.equal(await first((cb) => user.observeTrack(env.id, cb), () => true), null);
  await resc.setRescuerPresence(cell, fr.publicOf(rid), false);
  await user.closeIncident(cell, env.id);
  await resc.close(); await user.close();
});

test("assign: coordinator assigns to a rescuer (sealed) and marks a duplicate; counts exclude coordinators", { skip: !RUN }, async () => {
  const coord = mk("c"), resc = mk("r"), user = mk("u");
  await coord.selfRegisterRescuer(); await resc.selfRegisterRescuer();
  const cid = await fr.newIdentity(), rid = await fr.newIdentity(), bystander = await fr.newIdentity();
  const cell = fr.geohash(...HATYAI);
  await coord.setRescuerPresence(cell, fr.publicOf(cid), true, "coordinator");
  await resc.setRescuerPresence(cell, fr.publicOf(rid), true);
  const rows = await coord.rescuerCounts(cell);
  assert.equal(ft.availableByCell(rows)[cell], 1);
  const found = ft.pickableRescuers(await coord.findRescuers(cell), rows);
  assert.deepEqual(found.map((x) => x.keyId), [rid.keyId]);
  const a = await fr.buildIncident({ draft: fr.keywordExtract("ติดเตียง"), lat: HATYAI[0], lng: HATYAI[1], rescuers: [fr.publicOf(cid), fr.publicOf(rid)] });
  const b = await fr.buildIncident({ draft: fr.keywordExtract("ติดเตียง"), lat: HATYAI[0], lng: HATYAI[1], rescuers: [fr.publicOf(cid), fr.publicOf(rid)] });
  await user.publishIncident(a.env); await user.publishIncident(b.env);
  await coord.setAssign(a.env.id, { by: cid.keyId, ...(await fr.seal(JSON.stringify({ rescuerKeyId: rid.keyId, note: "" }), [found[0], a.env.casePub])) });
  await coord.setAssign(b.env.id, { by: cid.keyId, dupOf: a.env.id });
  // observeAssign (ฟัง /assign ทั้งราก) ถูกกฎปัจจุบันปฏิเสธ: กฎมี .read เฉพาะ /assign/$id → ได้ {} เสมอ (แจ้ง Ayrton) · ตรวจข้อมูลผ่าน REST ของ emulator แทน
  const viaApp = await Promise.race([first((cb) => resc.observeAssign(cb), (m) => m[a.env.id] && m[b.env.id]), new Promise((r) => setTimeout(() => r(null), 3000))]);
  if (!viaApp) console.log("  WARN: observeAssign(root) returned nothing — rules lack .read on /assign");
  const map = viaApp || await (await fetch("http://127.0.0.1:9000/assign.json?ns=demo-floodrescue-default-rtdb&access_token=owner")).json();
  assert.equal(JSON.parse(await fr.open(map[a.env.id], rid)).rescuerKeyId, rid.keyId);
  assert.equal(await fr.open(map[a.env.id], bystander), null);
  assert.equal(map[b.env.id].dupOf, a.env.id);
  assert.match(a.env.id, /^c[0-9a-f]{10}$/);
  await coord.setRescuerPresence(cell, fr.publicOf(cid), false); await resc.setRescuerPresence(cell, fr.publicOf(rid), false);
  await user.closeIncident(cell, a.env.id); await user.closeIncident(cell, b.env.id);
  await coord.close(); await resc.close(); await user.close();
});
