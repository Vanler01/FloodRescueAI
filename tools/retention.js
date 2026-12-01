// Server-side retention (v0.3.0). Default = DRY-RUN: counts only, deletes nothing.
// Delete needs BOTH env RETENTION_DELETE=1 AND flag --delete.
// Never prints sealed data, owners/uids or keys: only counts and (max 5) incident ids per kind.
import { createHash } from "node:crypto";
import { pathToFileURL } from "node:url";

const HOUR = 3600_000;
export const PRESENCE_MAX_AGE = 24 * HOUR;
export const BATCH = 500;
const ALLOWED = /^(incidents\/[^/]+\/[^/]+|status\/[^/]+|familyInbox\/[^/]+\/[^/]+|archive\/[^/]+|rescuers\/[^/]+\/[^/]+|track\/[^/]+|assign\/[^/]+|online\/[^/]+)$/;
const isNum = (v) => typeof v === "number" && Number.isFinite(v);
const obj = (v) => (v && typeof v === "object" ? v : {});

// Pure decision function. snapshot = { incidents, status, familyInbox, archive, rescuers } (other roots ignored).
// Returns { deletions:[{path,reason,kind,id}], openPastExpiry:[id], legacyOrphan:[id], rescuersNoTimestamp:n }
const TRACK_MAX_AGE = 2 * 3600_000;
const ASSIGN_MAX_AGE = 24 * 3600_000;
export function plan(snapshot, now) {
  const s = obj(snapshot);
  const deletions = [], openPastExpiry = [], legacyOrphan = [];
  let rescuersNoTimestamp = 0;
  const add = (kind, path, id, reason) => deletions.push({ kind, path, id, reason });
  const incidentIds = new Set();
  for (const [cell, byId] of Object.entries(obj(s.incidents))) {
    for (const [id, e] of Object.entries(obj(byId))) {
      incidentIds.add(id);
      if (!isNum(obj(e).expiresAt) || e.expiresAt >= now) continue;
      if (e.closed === true) add("incidentsClosedExpired", `incidents/${cell}/${id}`, id, "closed and expired");
      else openPastExpiry.push(id);   // open cases never expire for rescuers: informational only
    }
  }
  for (const [id, node] of Object.entries(obj(s.status))) {
    const m = obj(node)._meta;
    if (m && typeof m === "object") {
      if (isNum(m.closedAt) && isNum(m.expiresAt) && m.expiresAt < now) add("status", `status/${id}`, id, "closed _meta expired");
    } else if (!incidentIds.has(id)) legacyOrphan.push(id);   // count only
  }
  for (const [key, byId] of Object.entries(obj(s.familyInbox))) {
    for (const [id, e] of Object.entries(obj(byId))) {
      if (isNum(obj(e).expiresAt) && e.expiresAt < now) add("familyInbox", `familyInbox/${key}/${id}`, id, "expired");
    }
  }
  for (const [id, e] of Object.entries(obj(s.archive))) {
    if (isNum(obj(e).deleteAt) && e.deleteAt < now) add("archive", `archive/${id}`, id, "past deleteAt");
  }
  for (const [cell, byKey] of Object.entries(obj(s.rescuers))) {
    for (const [key, e] of Object.entries(obj(byKey))) {
      const t = obj(e).seenAt;
      if (!isNum(t)) rescuersNoTimestamp++;
      else if (t < now - PRESENCE_MAX_AGE) add("rescuers", `rescuers/${cell}/${key}`, key, "presence older than 24h");
    }
  }
  // v0.3.0: ตำแหน่งผู้ช่วยเหลือ — ปกติผู้ช่วยเหลือลบเองเมื่อถึงจุด · ค้าง (แอปปิดกลางทาง) เกิน 2 ชม. = ลบ
  for (const [id, e] of Object.entries(obj(s.track))) {
    if (isNum(obj(e).at) && e.at < now - TRACK_MAX_AGE) add("track", `track/${id}`, id, "rescuer position older than 2h");
  }
  // การมอบเคส/เคสซ้ำ — เคสไม่อยู่แล้วและเก่ากว่า 24 ชม. = ลบ (เคสที่ยังเปิดอยู่ไม่แตะ)
  for (const [id, e] of Object.entries(obj(s.assign))) {
    if (!incidentIds.has(id) && isNum(obj(e).at) && e.at < now - ASSIGN_MAX_AGE) add("assign", `assign/${id}`, id, "case gone, older than 24h");
  }
  // v0.3.0: anonymous /online sessions — normally removed by onDisconnect; stale (t older than 24h) = delete
  for (const [sid, e] of Object.entries(obj(s.online))) {
    if (isNum(obj(e).t) && e.t < now - PRESENCE_MAX_AGE) add("online", `online/${sid}`, sid, "online session older than 24h");
  }
  return { deletions, openPastExpiry, legacyOrphan, rescuersNoTimestamp };
}

const hash8 = (s) => createHash("sha256").update(s).digest("hex").slice(0, 8);

export function summarize(result, mode, now) {
  const kinds = ["incidentsClosedExpired", "status", "familyInbox", "archive", "rescuers", "track", "assign", "online"];
  const counts = Object.fromEntries(kinds.map((k) => [k, 0]));
  const sampleIds = Object.fromEntries([...kinds, "openPastExpiry", "legacyOrphan"].map((k) => [k, []]));
  for (const d of result.deletions) {
    counts[d.kind]++;
    // rescuer ids are key ids -> print only a short hash
    if (sampleIds[d.kind].length < 5) sampleIds[d.kind].push(d.kind === "rescuers" ? hash8(d.id) : d.id);
  }
  counts.openPastExpiry = result.openPastExpiry.length;
  counts.legacyOrphan = result.legacyOrphan.length;
  sampleIds.openPastExpiry = result.openPastExpiry.slice(0, 5);
  sampleIds.legacyOrphan = result.legacyOrphan.slice(0, 5);
  return { mode, now, counts, rescuersSkippedNoTimestamp: result.rescuersNoTimestamp, sampleIds };
}

export function deleteEnabled(env, argv) {
  return env.RETENTION_DELETE === "1" && argv.includes("--delete");
}

// Multi-path updates (value null), <= BATCH paths each. Refuses unless both switches are present.
export async function applyDeletes(db, deletions, env, argv) {
  if (!deleteEnabled(env, argv)) throw new Error("delete mode needs RETENTION_DELETE=1 and --delete");
  const paths = deletions.map((d) => d.path);
  for (const p of paths) if (!ALLOWED.test(p)) throw new Error("refusing path outside retention scope");
  for (let i = 0; i < paths.length; i += BATCH) {
    await db.ref().update(Object.fromEntries(paths.slice(i, i + BATCH).map((p) => [p, null])));
  }
  return paths.length;
}

async function connect(env, argv) {
  const { initializeApp, cert, applicationDefault } = await import("firebase-admin/app");
  const { getDatabase } = await import("firebase-admin/database");
  if (argv.includes("--emulator")) {
    const host = env.FIREBASE_DATABASE_EMULATOR_HOST || "127.0.0.1:9000";
    env.FIREBASE_DATABASE_EMULATOR_HOST = host;
    const app = initializeApp({ projectId: "demo-floodrescue", databaseURL: `http://${host}/?ns=demo-floodrescue-default-rtdb` });
    return getDatabase(app);
  }
  if (!env.FIREBASE_DATABASE_URL) throw new Error("FIREBASE_DATABASE_URL missing");
  let credential;
  if (env.FIREBASE_SERVICE_ACCOUNT) credential = cert(JSON.parse(env.FIREBASE_SERVICE_ACCOUNT));
  else if (env.GOOGLE_APPLICATION_CREDENTIALS) credential = applicationDefault();
  else throw new Error("no credentials: set FIREBASE_SERVICE_ACCOUNT or GOOGLE_APPLICATION_CREDENTIALS");
  return getDatabase(initializeApp({ credential, databaseURL: env.FIREBASE_DATABASE_URL }));
}

export async function main(env = process.env, argv = process.argv.slice(2)) {
  const db = await connect(env, argv);
  const now = Date.now();
  const snapshot = {};
  for (const k of ["incidents", "status", "familyInbox", "archive", "rescuers", "track", "assign", "online"]) snapshot[k] = (await db.ref(k).get()).val();
  const result = plan(snapshot, now);
  const del = deleteEnabled(env, argv);
  const out = summarize(result, del ? "delete" : "dry-run", now);
  if (del) out.deleted = await applyDeletes(db, result.deletions, env, argv);
  console.log(JSON.stringify(out, null, 2));
  return out;
}

if (import.meta.url === pathToFileURL(process.argv[1] || "").href) {
  main().then(() => process.exit(0), (e) => { console.error("retention failed:", e.message); process.exit(1); });
}
