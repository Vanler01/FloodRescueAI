// test ข้ามแพลตฟอร์ม: เว็บ ↔ Android (ต้องรัน ./gradlew testDebugUnitTest ก่อน เพื่อให้มี jvm_sealed.json)
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync, existsSync } from "node:fs";
import * as fr from "../src/frcore.js";
const id = JSON.parse(readFileSync(new URL("./vectors/test_identity.json", import.meta.url)));

test("เว็บเปิดซองของตัวเองได้ และคนอื่นเปิดไม่ได้", async () => {
  const s = JSON.parse(readFileSync(new URL("./vectors/node_sealed.json", import.meta.url)));
  assert.equal(JSON.parse(await fr.open(s, id)).hello, "จากเว็บ");
  const other = await fr.newIdentity();
  assert.equal(await fr.open(s, other), null);
});

test("เว็บเปิดซองที่ Android (Tink) เข้ารหัสได้", async () => {
  const p = new URL("../../app/build/interop/jvm_sealed.json", import.meta.url);
  assert.ok(existsSync(p), "ยังไม่มี jvm_sealed.json — รัน ./gradlew testDebugUnitTest ก่อน");
  const s = JSON.parse(readFileSync(p));
  assert.equal(JSON.parse(await fr.open(s, id)).hello, "จาก Android");
});

test("ย้ายกุญแจที่ห่อไปชื่ออื่นแล้วเปิดไม่ได้", async () => {
  const a = await fr.newIdentity(), b = await fr.newIdentity();
  const s = await fr.seal("x", [fr.publicOf(a)]);
  const forged = { ...s, recipients: { [b.keyId]: s.recipients[a.keyId] } };
  assert.equal(await fr.open(forged, b), null);
});

test("ตัวจับคำ + สูตรคัดกรองตรงกับ Android (เคส 205)", () => {
  const t = fr.triage(fr.validateDraft({ elders: 1, children: 1, bedridden: 1, cannotSelfHelp: 0, diseases: ["เบาหวาน"], totalPeople: 3 }));
  assert.equal(t.score, 205); assert.equal(t.priority, "CRITICAL");
});
