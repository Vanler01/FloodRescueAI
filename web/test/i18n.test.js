// i18n เว็บ (v0.3.0): คีย์ที่ใช้ใน app.js ต้องมีจริง · th/en คีย์และ placeholder ตรงกัน · detectLang เลือกภาษาถูก
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const rd = (p) => readFileSync(new URL(p, import.meta.url), "utf8");
const th = JSON.parse(rd("../../i18n/th/web.json"));
const en = JSON.parse(rd("../../i18n/en/web.json"));
const thAll = { ...JSON.parse(rd("../../i18n/th/common.json")), ...th };
const app = rd("../src/app.js");
// i18n.js นำเข้า JSON ตรง ๆ (esbuild รองรับ แต่ node ต้องมี import attribute) → แทนด้วยค่าจริงแล้วโหลดผ่าน data: URL
const src = rd("../src/i18n.js")
  .replace(/import thCommon from ".*";/, "const thCommon = " + JSON.stringify(JSON.parse(rd("../../i18n/th/common.json"))) + ";")
  .replace(/import thWeb from ".*";/, "const thWeb = " + JSON.stringify(th) + ";");
const { detectLang, LANGS } = await import("data:text/javascript;base64," + Buffer.from(src).toString("base64"));
const ph = (s) => [...new Set([...s.matchAll(/\{([a-zA-Z_][a-zA-Z0-9_]*)\}/g)].map((m) => m[1]))].sort();

test("every literal t(\"w.…\") key used in app.js exists in th/web.json", () => {
  const used = [...new Set([...app.matchAll(/\bt\(\s*"(w\.[A-Za-z0-9_.]+)"\s*[,)]/g)].map((m) => m[1]))];
  assert.ok(used.length > 100, "found " + used.length);
  assert.deepEqual(used.filter((k) => !(k in th)), []);
});

test("dynamic t(\"w.prefix\" + x) prefixes match at least one key", () => {
  const pre = [...new Set([...app.matchAll(/\bt\(\s*"(w\.[A-Za-z0-9_.]*)"\s*\+/g)].map((m) => m[1]))];
  assert.ok(pre.length >= 5);
  assert.deepEqual(pre.filter((p) => !Object.keys(th).some((k) => k.startsWith(p))), []);
});

test("other keys used by app.js (common.*, prio.*, lang.* …) exist in th", () => {
  const used = [...new Set([...app.matchAll(/\bt\(\s*"((?:common|lang)\.[A-Za-z0-9_.]+)"/g)].map((m) => m[1]))];
  assert.deepEqual(used.filter((k) => !(k in thAll)), []);
});

test("th and en web.json: identical keys and identical placeholders", () => {
  assert.deepEqual(Object.keys(th).sort(), Object.keys(en).sort());
  const bad = Object.keys(th).filter((k) => ph(th[k]).join() !== ph(en[k]).join());
  assert.deepEqual(bad, []);
  assert.deepEqual(Object.keys(en).filter((k) => !k.startsWith("w.")), []);
  assert.deepEqual(Object.keys(en).filter((k) => !String(en[k]).trim()), []);
});

test("no Thai script left in rendered (non-comment) code of app.js", () => {
  const code = app.split("\n").map((l) => l.replace(/\/\/.*$/, "").replace(/\/\*.*?\*\//g, "")).filter((l) => !/^\s*\*|^\/\*/.test(l)).join("\n");
  assert.deepEqual(code.match(/.*[฀-๿].*/g) || [], []);
});

test("detectLang: saved choice wins, then device languages, else th", () => {
  assert.equal(detectLang("en", ["th-TH"]), "en");
  assert.equal(detectLang(null, ["th-TH", "en"]), "th");
  assert.equal(detectLang(null, ["en-US", "th"]), "en");
  assert.equal(detectLang(null, ["my-MM"]), "my");
  assert.equal(detectLang(null, ["zh-CN"]), "zh-Hans");
  assert.equal(detectLang(null, ["zh-Hans-CN"]), "zh-Hans");
  assert.equal(detectLang(null, ["fil-PH"]), "fil");
  assert.equal(detectLang(null, ["tl"]), "fil");
  assert.equal(detectLang(null, ["id-ID"]), "id");
  assert.equal(detectLang(null, ["in"]), "id");
  assert.equal(detectLang(null, ["fr-FR"]), "th");
  assert.equal(detectLang("xx", []), "th");
  assert.ok(LANGS.length >= 12);
});
