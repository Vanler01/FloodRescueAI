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

test("triage v2: ปุ่มลัดอันตรายตรงกับ Android (TriagePolicy.kt)", () => {
  const base = { elders: 0, children: 0, bedridden: 0, cannotSelfHelp: 0, totalPeople: 1 };
  assert.equal(fr.triage(fr.validateDraft(base)).score, 5);
  const med = fr.triage(fr.validateDraft({ ...base, hazards: ["medical"] }));
  assert.equal(med.priority, "CRITICAL"); assert.equal(med.score, 95);
  assert.equal(fr.triage(fr.validateDraft({ ...base, hazards: ["electric"] })).priority, "HIGH");
  assert.equal(fr.triage(fr.validateDraft({ ...base, hazards: ["snake"] })).priority, "HIGH");
  const pet = fr.triage(fr.validateDraft({ ...base, hazards: ["pet"] }));
  assert.equal(pet.priority, "NORMAL"); assert.equal(pet.score, 15);
  assert.deepEqual(fr.validateDraft({ ...base, hazards: ["snake", "snake", "bogus"] }).hazards, ["snake"]);
  assert.deepEqual(fr.validateDraft(base).hazards, []);   // ซองเก่าไม่มีช่องนี้
});

test("auto-send seconds clamp to 3–30, default 10 (same as Android)", async () => {
  const fr = await import("../src/frcore.js");
  assert.equal(fr.clampAutoSend(undefined), 10);
  assert.equal(fr.clampAutoSend(null), 10);
  assert.equal(fr.clampAutoSend("abc"), 10);
  assert.equal(fr.clampAutoSend(1), 3);
  assert.equal(fr.clampAutoSend(99), 30);
  assert.equal(fr.clampAutoSend("15"), 15);
  assert.equal(fr.clampAutoSend(7.6), 8);
});

test("finding บอท 1: ผู้รับห่อ DEK ต่อให้คนใหม่ได้ · คนนอกได้ null", async () => {
  const a = await fr.newIdentity(), late = await fr.newIdentity(), other = await fr.newIdentity();
  const s = await fr.seal(JSON.stringify({ note: "ติดหลังคา" }), [fr.publicOf(a)]);
  assert.equal(await fr.open(s, late), null);
  assert.equal(await fr.unwrapDek(s, other), null);
  const dek = await fr.unwrapDek(s, a);
  s.recipients[late.keyId] = await fr.wrapDek(dek, fr.publicOf(late));
  assert.equal(JSON.parse(await fr.open(s, late)).note, "ติดหลังคา");
});
