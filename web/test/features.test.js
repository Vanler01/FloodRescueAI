import { test } from "node:test";
import assert from "node:assert/strict";
import * as f from "../src/features.js";

test("trackView: distance, eta, progress from first value", () => {
  const me = [7.0, 100.5], now = 1_000_000;
  const far = f.trackView({ pos: { lat: 7.1, lng: 100.5 }, at: now, me, now });
  assert.ok(far.km > 14 && far.km < 15.2);
  assert.equal(far.progress, 0);
  assert.equal(far.staleMin, null);
  const near = f.trackView({ pos: { lat: 7.05, lng: 100.5 }, at: now, me, firstKm: far.firstKm, now });
  assert.ok(near.progress > 0.45 && near.progress < 0.55);
  assert.ok(near.eta >= 1);
});
test("trackView: stale after 90 s, no case position -> no numbers", () => {
  const now = 1_000_000;
  assert.equal(f.trackView({ pos: null, at: now - 90_000, me: null, now }).staleMin, null);
  assert.equal(f.trackView({ pos: null, at: now - 91_000, me: null, now }).staleMin, 1);
  assert.equal(f.trackView({ pos: null, at: now - 300_000, me: null, now }).staleMin, 5);
  const v = f.trackView({ pos: { lat: 1, lng: 1 }, at: now, me: [null, null], now });
  assert.equal(v.km, null);
});
test("fmtKm", () => { assert.equal(f.fmtKm(1.26), "1.3"); assert.equal(f.fmtKm(12.4), "12"); });
test("share text + links", () => {
  const txt = f.buildShareText({ intro: "SOS · High", people: "People: 3", mapsUrl: f.mapsLink(7.0086, 100.4747), footer: "Sent from FloodRescue AI" });
  assert.deepEqual(txt.split("\n"), ["SOS · High", "People: 3", "https://www.google.com/maps/search/?api=1&query=7.0086,100.4747", "Sent from FloodRescue AI"]);
  assert.ok(!f.buildShareText({ intro: "a", people: "", mapsUrl: null, footer: "b" }).includes("\n\n"));
  const u = f.lineShareUrl("a b\nc&d");
  assert.equal(u, "https://line.me/R/share?text=a%20b%0Ac%26d");
});
test("coordinator sorting: priority then age, unopened last", () => {
  const L = [
    { id: "a", env: { createdAt: 3 }, p: { priority: "NORMAL" } },
    { id: "b", env: { createdAt: 5 }, p: { priority: "CRITICAL" } },
    { id: "c", env: { createdAt: 1 }, p: null },
    { id: "d", env: { createdAt: 2 }, p: { priority: "CRITICAL" } },
    { id: "e", env: { createdAt: 4 }, p: { priority: "HIGH" } },
  ];
  assert.deepEqual(f.sortCoordCases(L).map((x) => x.id), ["d", "b", "e", "a", "c"]);
});
test("available rescuers per cell (≤30 min, no coordinators)", () => {
  const now = 10_000_000, m = 60e3;
  const rows = [
    { cell: "w2xyz", keyId: "1", role: "rescuer", seenAt: now - 5 * m },
    { cell: "w2xyz", keyId: "2", role: "rescuer", seenAt: now - 31 * m },
    { cell: "w2xyz", keyId: "3", role: "coordinator", seenAt: now },
    { cell: "w2xya", keyId: "4", role: "rescuer", seenAt: now - 30 * m },
  ];
  assert.deepEqual(f.availableByCell(rows, now), { w2xyz: 1, w2xya: 1 });
  assert.deepEqual(f.pickableRescuers([{ keyId: "1" }, { keyId: "2" }, { keyId: "3" }, { keyId: "9" }], rows, now).map((x) => x.keyId), ["1"]);
});
