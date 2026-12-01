import { test } from "node:test";
import assert from "node:assert/strict";
import { plan, summarize, applyDeletes, deleteEnabled } from "../retention.js";

const NOW = 1_800_000_000_000, H = 3600_000;
const env = (id, expiresAt, extra = {}) => ({ id, cell: "c1", createdAt: 1, expiresAt, casePub: "P", sealed: { ct: "SECRET-CT" }, owner: "UID-SECRET", ...extra });
const paths = (r) => r.deletions.map((d) => d.path).sort();

test("open case past expiry is NOT deleted, counted separately", () => {
  const r = plan({ incidents: { c1: { a: env("a", NOW - H) } } }, NOW);
  assert.deepEqual(r.deletions, []);
  assert.deepEqual(r.openPastExpiry, ["a"]);
});
test("closed=false is still open", () => {
  assert.deepEqual(plan({ incidents: { c1: { a: env("a", NOW - H, { closed: false }) } } }, NOW).deletions, []);
});
test("closed + expired deleted; closed + not expired kept", () => {
  const r = plan({ incidents: { c1: { a: env("a", NOW - H, { closed: true }), b: env("b", NOW + H, { closed: true }) } } }, NOW);
  assert.deepEqual(paths(r), ["incidents/c1/a"]);
});
test("status: closed _meta expired deleted, not expired kept, _meta without closedAt kept", () => {
  const r = plan({ status: {
    s1: { _meta: { owner: "U", closedAt: NOW - 2 * H, expiresAt: NOW - H }, p1: { iv: 1 } },
    s2: { _meta: { owner: "U", closedAt: NOW - 2 * H, expiresAt: NOW + H } },
    s3: { _meta: { owner: "U", expiresAt: NOW - H } },
  } }, NOW);
  assert.deepEqual(paths(r), ["status/s1"]);
  assert.deepEqual(r.legacyOrphan, []);
});
test("status without _meta and without incident = legacyOrphan, counted never deleted", () => {
  const r = plan({ status: { old: { p: { iv: 1 } }, live: { p: { iv: 1 } } }, incidents: { c1: { live: env("live", NOW + H) } } }, NOW);
  assert.deepEqual(r.deletions, []);
  assert.deepEqual(r.legacyOrphan, ["old"]);
});
test("familyInbox expired deleted, fresh kept", () => {
  const r = plan({ familyInbox: { k: { x: { id: "x", expiresAt: NOW - 1 }, y: { id: "y", expiresAt: NOW + H } } } }, NOW);
  assert.deepEqual(paths(r), ["familyInbox/k/x"]);
});
test("archive: kept before deleteAt, deleted after", () => {
  const r = plan({ archive: { a: { deleteAt: NOW + 1 }, b: { deleteAt: NOW - 1 }, c: {} } }, NOW);
  assert.deepEqual(paths(r), ["archive/b"]);
});
test("rescuers: stale seenAt deleted, fresh kept, missing timestamp skipped and reported", () => {
  const r = plan({ rescuers: { c1: { old: { seenAt: NOW - 25 * H }, fresh: { seenAt: NOW - H }, none: { keyId: "n" } } } }, NOW);
  assert.deepEqual(paths(r), ["rescuers/c1/old"]);
  assert.equal(r.rescuersNoTimestamp, 1);
});
test("config / appConfig / rescuerAllowlist / feedback / consentReceipts untouched", () => {
  const old = { expiresAt: 1, deleteAt: 1, seenAt: 1, closed: true };
  const r = plan({ config: { a: old }, appConfig: { a: old }, rescuerAllowlist: { u: true }, feedback: { f: old }, consentReceipts: { i: { r: old } } }, NOW);
  assert.deepEqual(r.deletions, []);
});
test("empty / null snapshot is safe", () => {
  assert.deepEqual(plan(null, NOW).deletions, []);
  assert.deepEqual(plan({}, NOW).deletions, []);
});
test("delete mode refuses without both switches", async () => {
  const db = { ref: () => { throw new Error("must not be called"); } };
  const d = [{ path: "archive/b" }];
  await assert.rejects(applyDeletes(db, d, {}, ["--delete"]));
  await assert.rejects(applyDeletes(db, d, { RETENTION_DELETE: "1" }, []));
  await assert.rejects(applyDeletes(db, d, { RETENTION_DELETE: "true" }, ["--delete"]));
  assert.equal(deleteEnabled({ RETENTION_DELETE: "1" }, ["--delete"]), true);
});
test("delete mode batches <= 500 and refuses out-of-scope paths", async () => {
  const calls = [];
  const db = { ref: () => ({ update: async (u) => calls.push(u) }) };
  const d = Array.from({ length: 1201 }, (_, i) => ({ path: `archive/id${i}` }));
  const n = await applyDeletes(db, d, { RETENTION_DELETE: "1" }, ["--delete"]);
  assert.equal(n, 1201);
  assert.deepEqual(calls.map((c) => Object.keys(c).length), [500, 500, 201]);
  assert.ok(Object.values(calls[0]).every((v) => v === null));
  await assert.rejects(applyDeletes(db, [{ path: "config/x" }], { RETENTION_DELETE: "1" }, ["--delete"]), /outside/);
  await assert.rejects(applyDeletes(db, [{ path: "incidents" }], { RETENTION_DELETE: "1" }, ["--delete"]), /outside/);
});
test("printed summary has no secrets, uids or keys", () => {
  const snap = {
    incidents: { c1: { a: env("a", NOW - H, { closed: true }), o: env("o", NOW - H) } },
    status: { s1: { _meta: { owner: "UID-SECRET", closedAt: 1, expiresAt: 2 }, p: { ct: "SECRET-CT" } } },
    familyInbox: { "FAMILY-KEY": { x: { id: "x", expiresAt: 1, owner: "UID-SECRET", sealed: { ct: "SECRET-CT" } } } },
    archive: { z: { deleteAt: 1, sealed: { ct: "SECRET-CT" } } },
    rescuers: { c1: { "RESCUER-KEYID": { seenAt: 1, pub: "PUBKEY", uid: "UID-SECRET" } } },
  };
  const out = JSON.stringify(summarize(plan(snap, NOW), "dry-run", NOW));
  for (const bad of ["UID-SECRET", "SECRET-CT", "FAMILY-KEY", "RESCUER-KEYID", "PUBKEY", "incidents/", "casePub"]) assert.ok(!out.includes(bad), bad);
  const s = JSON.parse(out);
  assert.equal(s.mode, "dry-run");
  assert.equal(s.counts.rescuers, 1);
  assert.equal(s.counts.openPastExpiry, 1);
  assert.equal(s.counts.legacyOrphan, 0);
});
test("sampleIds capped at 5", () => {
  const archive = Object.fromEntries(Array.from({ length: 9 }, (_, i) => [`i${i}`, { deleteAt: 1 }]));
  const s = summarize(plan({ archive }, NOW), "dry-run", NOW);
  assert.equal(s.counts.archive, 9);
  assert.equal(s.sampleIds.archive.length, 5);
});

test("v0.3.0: stale rescuer position (>2h) and orphan assignment (>24h, case gone) are deleted; fresh/open ones kept", () => {
  const now = 10 * 24 * 3600_000;
  const r = plan({
    incidents: { w1: { copen: { expiresAt: now + 1000 } } },
    track: { told: { at: now - 3 * 3600_000 }, tnew: { at: now - 60_000 } },
    assign: { copen: { by: "k", at: now - 30 * 3600_000 }, cgone: { by: "k", at: now - 30 * 3600_000 }, cgonenew: { by: "k", at: now - 3600_000 } },
  }, now);
  const paths = r.deletions.map((d) => d.path).sort();
  assert.deepEqual(paths, ["assign/cgone", "track/told"]);
});

test("online: sessions older than 24h deleted, fresh kept, no timestamp skipped", () => {
  const r = plan({ online: { old: { t: NOW - 25 * H }, fresh: { t: NOW - H }, none: { p: "web" } } }, NOW);
  assert.deepEqual(paths(r), ["online/old"]);
  assert.equal(summarize(r, "dry-run", NOW).counts.online, 1);
});
