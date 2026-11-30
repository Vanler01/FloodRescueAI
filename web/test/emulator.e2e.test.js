// test กับ Firebase Emulator ในเครื่อง: FR_EMU=1 node --test test/emulator.e2e.test.js
// ต้องเปิด: npx firebase-tools emulators:start --project demo-floodrescue --only auth,database
import { test } from "node:test";
import assert from "node:assert/strict";
import * as fr from "../src/frcore.js";
import { createBackend } from "../src/backend.js";

const RUN = process.env.FR_EMU === "1";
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
