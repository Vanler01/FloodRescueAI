import { test } from "node:test";
import assert from "node:assert/strict";
import { presencePayload, newSid } from "../src/backend.js";

test("presencePayload: only p,v,l,z,t; zone cut to 3 chars", () => {
  const o = presencePayload({ platform: "web", version: "0.3.0", lang: "th", zone: "w2c8k", t: 7 });
  assert.deepEqual(o, { p: "web", v: "0.3.0", l: "th", z: "w2c", t: 7 });
});
test("presencePayload: no zone -> no z key; junk zone dropped; extra inputs never leak", () => {
  assert.deepEqual(presencePayload({ version: "0.3.0", lang: "en", t: 1 }), { p: "web", v: "0.3.0", l: "en", t: 1 });
  assert.ok(!("z" in presencePayload({ version: "1", lang: "en", zone: "aaa", t: 1 })));   // 'a' is not a geohash char
  const o = presencePayload({ version: "1", lang: "en", zone: "w2", t: 1, uid: "U", lat: 7, deviceId: "D" });
  assert.deepEqual(Object.keys(o).sort(), ["l", "p", "t", "v"]);
});
test("newSid: 20 lowercase hex, different each time", () => {
  const a = newSid(), b = newSid();
  assert.match(a, /^[0-9a-f]{20}$/);
  assert.notEqual(a, b);
});
