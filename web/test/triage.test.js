// TriagePolicy v3: ชุดเคสเดียวกับ Android (app/src/test/.../TriageV3Test.kt) — ผลต้องตรงกันทุกเคส
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import * as fr from "../src/frcore.js";
const { cases } = JSON.parse(readFileSync(new URL("./vectors/triage_v3.json", import.meta.url)));

// ข้อความ → ตัวจับคำ แล้วทับด้วยช่องที่กดปุ่ม (form) — ตรงกับ draftFor() ใน Kotlin
function draftFor(c) {
  const d = fr.validateDraft(fr.keywordExtract(c.text));
  const f = c.form || {};
  if (f.noVulnerable) Object.assign(d, fr.applyNoVulnerable(d));
  for (const k of ["elders", "children", "bedridden", "cannotSelfHelp", "totalPeople", "diseases"]) if (k in f) d[k] = f[k];
  if (f.hazards) d.hazards = [...new Set([...d.hazards, ...f.hazards])];
  return fr.validateDraft(d);
}

test("triage v3: shared cases (same file as Android)", () => {
  assert.ok(cases.length >= 20);
  const fails = [];
  for (const c of cases) {
    const d = draftFor(c), t = fr.triage(d), e = c.expect;
    const got = { priority: t.priority, score: t.score, incomplete: t.incomplete, elders: d.elders, children: d.children,
      totalPeople: d.totalPeople, water: d.water, situations: d.hazards.filter((h) => h in fr.SITUATIONS) };
    for (const k of Object.keys(e)) if (JSON.stringify(got[k]) !== JSON.stringify(e[k])) fails.push(`${c.id}: ${k}=${JSON.stringify(got[k])} want ${JSON.stringify(e[k])}`);
  }
  assert.equal(fails.join("\n"), "");
});

test("triage v3: policy label + old envelope without situations reads the same", () => {
  assert.equal(fr.triage(fr.validateDraft({})).policy, "triage-v3");
  assert.deepEqual(fr.validateDraft({ hazards: ["vehicle", "bogus", "safe"] }).hazards, ["vehicle", "safe"]);
  assert.equal(fr.hazardLabel("vehicle"), "ติดอยู่ในรถ");
  assert.equal(fr.hazardLabel("medical"), "ต้องการการรักษาด่วน");
});
