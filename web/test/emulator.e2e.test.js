// test กับ Firebase Emulator ในเครื่อง: FR_EMU=1 node --test test/emulator.e2e.test.js
// ต้องเปิด: npx firebase-tools emulators:start --project demo-floodrescue --only auth,database
import { test, after } from "node:test";
import assert from "node:assert/strict";
import * as fr from "../src/frcore.js";
import { createBackend } from "../src/backend.js";

const RUN = process.env.FR_EMU === "1";
// Firebase SDK (auth token refresh) ค้าง event loop ใน node แม้ deleteApp แล้ว → จบโปรเซสเองหลังเทสต์ครบ
// process.exit() ไม่ใส่ค่า = ใช้ exitCode ที่ test runner ตั้งไว้ (มีเทสต์ fail ก็ยังออกเป็น fail)
after(() => { if (RUN) setTimeout(() => process.exit(), 200); });
const config = { apiKey: "demo-key", projectId: "demo-floodrescue", appId: "demo", databaseURL: "https://demo-floodrescue-default-rtdb.firebaseio.com" };
const mk = (n) => createBackend({ config, name: n + Math.random(), emulator: { host: "127.0.0.1" } });
const HATYAI = [7.00862, 100.47471];

test("ผู้ใช้ส่ง → ผู้ช่วยเหลือเห็นและถอดได้ → สถานะกลับ → ปิดเคส", { skip: !RUN }, async () => {
  const resc = mk("r"), user = mk("u");
  await resc.selfRegisterRescuer();
  const rid = await fr.newIdentity();
  const cell = fr.geohash(...HATYAI);
  await resc.setRescuerPresence(cell, fr.publicOf(rid), true);
  const rescuers = await user.findRescuers(cell);
  assert.ok(rescuers.some((x) => x.keyId === rid.keyId));
  const { env, caseKey, payload } = await fr.buildIncident({ draft: fr.keywordExtract("ยายติดเตียง น้ำถึงเอว"), lat: HATYAI[0], lng: HATYAI[1], rescuers });
  const t0 = Date.now();
  const seen = new Promise((res) => { const off = resc.observeIncidents(fr.neighbors9(cell), (list) => { if (list.some((e) => e.id === env.id)) { off(); res(Date.now() - t0); } }); });
  await user.publishIncident(env);
  const ms = await seen;
  const got = (await new Promise((res) => { const off = resc.observeIncidents([cell], (l) => { off(); res(l); }); })).find((e) => e.id === env.id);
  const pt = JSON.parse(await fr.open(got.sealed, rid));
  assert.equal(pt.lat, HATYAI[0]);
  assert.ok(!JSON.stringify(got).includes("7.00862"), "ซองบน server ต้องไม่มีพิกัดอ่านออก");
  await resc.postStatus(env.id, await fr.seal(JSON.stringify({ status: "ACCEPTED", at: Date.now(), by: rid.keyId, note: "" }), payload.reply));
  const st = await new Promise((res) => { const off = user.observeStatus(env.id, (l) => { if (l.length) { off(); res(l); } }); });
  assert.equal(JSON.parse(await fr.open(st[0], caseKey)).status, "ACCEPTED");
  await user.closeIncident(cell, env.id);   // เจ้าของปิดเคสได้โดยไม่ต้องอ่าน (C2)
  console.log(`  เวลาจากส่งถึงผู้ช่วยเหลือเห็น: ${ms} ms`);
  await resc.setRescuerPresence(cell, fr.publicOf(rid), false);
  await resc.close(); await user.close();
});

test("กฎ: ผู้ใช้ทั่วไปอ่านเคสคนอื่นไม่ได้ · ลบเคสคนอื่นไม่ได้ · ปลอมเป็นผู้ช่วยเหลือไม่ได้ถ้าไม่ลงทะเบียน", { skip: !RUN }, async () => {
  const owner = mk("o"), stranger = mk("s");
  const cell = fr.geohash(...HATYAI);
  const { env } = await fr.buildIncident({ draft: {}, lat: HATYAI[0], lng: HATYAI[1] });
  await owner.publishIncident(env);
  let readDenied = false;
  await new Promise((res) => { const off = stranger.observeIncidents([cell], (l) => { readDenied = l.length === 0; off(); res(); }); });
  assert.ok(readDenied, "คนแปลกหน้าต้องอ่าน /incidents ไม่ได้");
  await assert.rejects(stranger.closeIncident(cell, env.id), "คนแปลกหน้าต้องลบเคสคนอื่นไม่ได้");
  const fake = await fr.newIdentity();
  await assert.rejects(stranger.setRescuerPresence(cell, fr.publicOf(fake), true), "ไม่ลงทะเบียนต้องรายงานตัวไม่ได้");
  await owner.closeIncident(cell, env.id);
  await owner.close(); await stranger.close();
});

test("กฎ: feedback ฟิลด์เกิน/ข้อความยาวเกินถูกปฏิเสธ", { skip: !RUN }, async () => {
  const u = mk("f");
  assert.ok(await u.submitFeedback({ category: "อื่น ๆ", rating: 5, message: "ดี", contact: "", appVersion: "0.2.1", mode: "user" }));
  await assert.rejects(u.submitFeedback({ category: "x", rating: 5, message: "x".repeat(1001), contact: "", appVersion: "0.2.1", mode: "user" }));
  await assert.rejects(u.submitFeedback({ category: "x", rating: 5, message: "x", contact: "", appVersion: "0.2.1", mode: "user", junk: "y" }));
  await u.close();
});

test("ต่ออายุเคสที่ยังไม่จบ: เจ้าของต่อได้ (incident + familyInbox) · คนแปลกหน้าต่อไม่ได้ · ต่อเกิน 25 ชม. ถูกปฏิเสธ", { skip: !RUN }, async () => {
  const owner = mk("x"), stranger = mk("y"), resc = mk("z");
  await resc.selfRegisterRescuer();
  const cell = fr.geohash(...HATYAI);
  const fam = await fr.newIdentity();
  const { env } = await fr.buildIncident({ draft: { hazards: ["snake"] }, lat: HATYAI[0], lng: HATYAI[1], family: [fr.publicOf(fam)] });
  await owner.publishIncident(env, [fam.keyId]);
  const ne = Date.now() + fr.CASE_TTL_MS;
  await owner.extendIncident(cell, env.id, [fam.keyId], ne);
  const got = (await new Promise((res) => { const off = resc.observeIncidents([cell], (l) => { off(); res(l); }); })).find((e) => e.id === env.id);
  assert.equal(got.expiresAt, ne);
  const inbox = await new Promise((res) => { const off = owner.observeFamilyInbox(fam.keyId, (l) => { off(); res(l); }); });
  assert.equal(inbox.find((e) => e.id === env.id).expiresAt, ne);
  await assert.rejects(stranger.extendIncident(cell, env.id, [], ne), "คนแปลกหน้าต้องต่ออายุเคสคนอื่นไม่ได้");
  await assert.rejects(owner.extendIncident(cell, env.id, [], Date.now() + 30 * 3600e3), "ต่อเกิน 25 ชม. ต้องถูกปฏิเสธ");
  await owner.closeIncident(cell, env.id);
  await owner.close(); await stranger.close(); await resc.close();
});

test("v0.3.0 ข้อ a/d: ปิดเคสแล้วสถานะยังอยู่ให้ครอบครัว · คนอื่นลบไม่ได้ · เจ้าของลบได้", { skip: !RUN }, async () => {
  const user = mk("u"), stranger = mk("s");
  const fam = await fr.newIdentity();
  const { env, caseKey } = await fr.buildIncident({ draft: fr.keywordExtract("ติดอยู่ในรถ"), lat: HATYAI[0], lng: HATYAI[1], rescuers: [], family: [fr.publicOf(fam)] });
  await user.publishIncident(env, [fam.keyId]);   // _meta ถูกเขียนพร้อมเคสในครั้งเดียว (ข้อ d)
  await assert.rejects(stranger.markStatus(env.id, [], null, env.expiresAt), "คนอื่นต้องแย่งจอง _meta ไม่ได้หลังส่งเคส");
  await user.postStatus(env.id, await fr.seal(JSON.stringify({ status: "CANCELLED", at: Date.now(), by: "user", note: "" }), [fr.publicOf(caseKey), fr.publicOf(fam)]));
  const now = Date.now();
  await user.markStatus(env.id, [fam.keyId], now, now + 24 * 3600_000);
  await assert.rejects(stranger.clearStatusStrict(env.id), "คนอื่นต้องลบสถานะไม่ได้");
  const famSees = await new Promise((res) => { const off = stranger.observeStatus(env.id, (l) => { off(); res(l); }); });
  assert.ok(famSees.length >= 1, "สถานะต้องยังอยู่หลังปิดเคส");
  await user.clearStatusStrict(env.id);   // เจ้าของลบได้
  await user.close(); await stranger.close();
});


test("v0.3.0 ข้อ e/k: ตำแหน่งผู้ช่วยเหลือ + มอบเคส — เฉพาะผู้ช่วยเหลือ allowlist เขียนได้ · ผู้ใช้ทั่วไปเขียนไม่ได้", { skip: !RUN }, async () => {
  const resc = mk("r"), user = mk("u");
  await resc.selfRegisterRescuer();
  const caseKey = await fr.newIdentity();
  const sealed = await fr.seal(JSON.stringify({ lat: 7.01, lng: 100.47, at: Date.now() }), [fr.publicOf(caseKey)]);
  await resc.postTrack("c0123456789", sealed);
  const got = await new Promise((res) => { const off = user.observeTrack("c0123456789", (v) => { if (v) { off(); res(v); } }); });
  assert.equal(JSON.parse(await fr.open(got, caseKey)).lat, 7.01);
  await assert.rejects(user.postTrack("c0123456789", sealed), "ผู้ใช้ทั่วไปต้องเขียนตำแหน่งไม่ได้");
  await resc.setAssign("c0123456789", { by: "k1", dupOf: "cabcdef0123" });
  await assert.rejects(user.setAssign("c0123456789", { by: "k1" }), "ผู้ใช้ทั่วไปต้องมอบเคสไม่ได้");
  await assert.rejects(resc.setAssign("c0123456789", { by: "k1", dupOf: "not-a-case" }), "dupOf ผิดรูปแบบต้องถูกปฏิเสธ");
  await resc.clearTrack("c0123456789");
  await resc.close(); await user.close();
});
