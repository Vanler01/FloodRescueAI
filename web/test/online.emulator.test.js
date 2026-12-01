// /online กับ Firebase Emulator: FR_EMU=1 node --test test/online.emulator.test.js
import { test, after } from "node:test";
import assert from "node:assert/strict";
import { initializeApp, deleteApp } from "firebase/app";
import { getAuth, signInAnonymously, connectAuthEmulator } from "firebase/auth";
import { getDatabase, ref, set, get, connectDatabaseEmulator, goOffline, serverTimestamp } from "firebase/database";
import { createBackend, newSid } from "../src/backend.js";

const RUN = process.env.FR_EMU === "1";
after(() => { if (RUN) setTimeout(() => process.exit(), 200); });
const config = { apiKey: "demo-key", projectId: "demo-floodrescue", appId: "demo", databaseURL: "https://demo-floodrescue-default-rtdb.firebaseio.com" };
const admin = async (path) => (await fetch(`http://127.0.0.1:9000/${path}.json?ns=demo-floodrescue-default-rtdb&access_token=owner`)).json();
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
async function client() {
  const app = initializeApp(config, "o" + Math.random());
  const auth = getAuth(app), db = getDatabase(app);
  connectAuthEmulator(auth, "http://127.0.0.1:9099", { disableWarnings: true });
  connectDatabaseEmulator(db, "127.0.0.1", 9000);
  await signInAnonymously(auth);
  return { db, close: async () => { goOffline(db); await deleteApp(app); } };
}
const good = () => ({ p: "android", v: "0.3.0", l: "th", z: "w2c", t: serverTimestamp() });

test("online rules: valid write ok; bad sid / uid field / bad fields rejected; read denied", { skip: !RUN }, async () => {
  const c = await client();
  const sid = newSid();
  await set(ref(c.db, `online/${sid}`), good());
  assert.equal((await admin(`online/${sid}`)).p, "android");
  await assert.rejects(set(ref(c.db, "online/NOT-HEX"), good()), "bad sid");
  await assert.rejects(set(ref(c.db, `online/${newSid().slice(0, 19)}`), good()), "short sid");
  await assert.rejects(set(ref(c.db, `online/${newSid()}`), { ...good(), uid: "x" }), "uid field");
  await assert.rejects(set(ref(c.db, `online/${newSid()}`), { ...good(), p: "windows" }), "bad platform");
  await assert.rejects(set(ref(c.db, `online/${newSid()}`), { ...good(), z: "w2c8k" }), "5-char zone");
  await assert.rejects(set(ref(c.db, `online/${newSid()}`), { p: "web", v: "1", l: "th" }), "no t");
  await assert.rejects(get(ref(c.db, "online")), "read /online");
  await assert.rejects(get(ref(c.db, `online/${sid}`)), "read one");
  await set(ref(c.db, `online/${sid}`), null);
  assert.equal(await admin(`online/${sid}`), null);
  await c.close();
});

test("web backend presence: writes on connect with allowed fields only, zone update, removed on stop", { skip: !RUN }, async () => {
  const before = (await admin("online")) || {};
  const be = createBackend({ config, name: "p" + Math.random(), emulator: { host: "127.0.0.1" } });
  be.startPresence({ version: "0.3.0", lang: "en" });
  let mine = null;
  for (let i = 0; i < 40 && !mine; i++) { await sleep(150); const now = (await admin("online")) || {}; mine = Object.entries(now).find(([k]) => !(k in before)); }
  assert.ok(mine, "presence node appeared");
  assert.match(mine[0], /^[0-9a-f]{20}$/);
  assert.deepEqual(Object.keys(mine[1]).sort(), ["l", "p", "t", "v"]);
  be.updatePresence({ zone: "w2c8k7" });
  await sleep(500);
  assert.equal((await admin(`online/${mine[0]}`)).z, "w2c");
  be.stopPresence();
  await sleep(500);
  assert.equal(await admin(`online/${mine[0]}`), null);
  await be.close();
});
