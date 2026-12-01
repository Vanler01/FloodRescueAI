// ข้อ e: ชุดเดียวกับ Android (EtaTest.kt)
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import * as fr from "../src/frcore.js";
const v = JSON.parse(readFileSync(new URL("./vectors/eta.json", import.meta.url)));
test("eta: shared vectors (same file as Android)", () => {
  for (const c of v.distance) {
    const km = fr.roadKm(...c.from, ...c.to);
    assert.ok(Math.abs(km - c.roadKm) < 0.0005, `${km} vs ${c.roadKm}`);
    assert.equal(fr.etaMin(km), c.etaMin);
  }
  for (const c of v.progress) assert.equal(fr.progress(c.first, c.now), c.p);
});
