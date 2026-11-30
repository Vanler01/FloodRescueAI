#!/usr/bin/env node
/* บอททดสอบโหลด FloodRescue AI — ใช้โปรโตคอลเดียวกับแอปจริง (เข้ารหัสจริง, Firebase จริง/Emulator)
 *
 *   node bots/run-bots.js --emulator --bots 80 --minutes 3
 *   node bots/run-bots.js --config bots/firebase-config.json --bots 40 --minutes 5   (โปรเจกต์ทดสอบที่เปิด selfRegister)
 *
 * บอทผู้ใช้: ส่ง SOS ไม่ถี่กว่า 1 ครั้ง/นาที/ตัว (ค่าเริ่มต้น) · รอสถานะ · ยกเลิก/ปิดเคสเมื่อจบ
 * บอทผู้ช่วยเหลือ: ลงทะเบียนตัวเอง (selfRegister) → ออนไลน์ → รับเคส → ไล่สถานะจนช่วยสำเร็จ
 * ข้อมูลทั้งหมดเป็นข้อมูลปลอม — ห้ามใส่ข้อมูลส่วนตัวจริง
 * Spark (ฟรี) รองรับเชื่อมต่อพร้อมกัน 100 → บอทพร้อมกันไม่เกิน 80 (เหลือที่ให้มือถือจริง)
 */
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import * as fr from "../src/frcore.js";
import { createBackend } from "../src/backend.js";

const args = Object.fromEntries(process.argv.slice(2).reduce((a, x, i, all) => {
  if (x.startsWith("--")) a.push([x.slice(2), all[i + 1] && !all[i + 1].startsWith("--") ? all[i + 1] : true]);
  return a;
}, []));
const N = Math.min(Number(args.bots ?? 20), Number(args.max ?? 80));
const RESCUERS = Number(args.rescuers ?? Math.max(1, Math.round(N * 0.2)));
const MINUTES = Number(args.minutes ?? 2);
const SOS_EVERY_MS = Number(args.sosEverySec ?? 60) * 1000;
const STEP_MS = Number(args.stepSec ?? 3) * 1000;
const emulator = args.emulator ? { host: "127.0.0.1" } : null;
const config = emulator
  ? { apiKey: "demo-key", projectId: "demo-floodrescue", appId: "demo", databaseURL: "https://demo-floodrescue-default-rtdb.firebaseio.com" }
  : args.config ? JSON.parse(readFileSync(args.config, "utf8")) : configFromWeb();

/** อ่าน firebaseConfig จาก public/config.js (ไฟล์เดียวกับเว็บ) */
function configFromWeb() {
  const src = readFileSync(new URL("../public/config.js", import.meta.url), "utf8");
  const m = src.match(/^const firebaseConfig\s*=\s*(\{[\s\S]*?\});/m);
  if (!m) throw new Error("ไม่พบ firebaseConfig ใน web/public/config.js");
  const cfg = Function(`"use strict"; return (${m[1]});`)();
  if (Object.values(cfg).some((v) => v === "PASTE_HERE")) throw new Error("ยังไม่ได้วาง firebaseConfig ใน web/public/config.js");
  return cfg;
}

// จุดทดสอบ (หาดใหญ่ + สุ่มไม่เกิน ~3 กม.) — ผู้ช่วยเหลืออยู่ในโซนใกล้เคียง
const BASE = [7.00862, 100.47471];
const jitter = () => [BASE[0] + (Math.random() - 0.5) * 0.05, BASE[1] + (Math.random() - 0.5) * 0.05];
const SENTENCES = ["ยายติดเตียง น้ำถึงเอว", "มีเด็ก 2 คน ผู้สูงอายุ 1 คน", "ปู่เดินไม่ได้ น้ำถึงอก", "อยู่ทั้งหมด 3 คน น้ำถึงเข่า", "ตาเป็นเบาหวาน ต้องฟอกไต", "ลูกเล็ก 1 คน น้ำขึ้นเร็ว", ""];

const M = { sent: 0, sendFail: 0, delivered: 0, deliveryMs: [], accepted: 0, rescued: 0, statusRoundMs: [], decryptFail: 0, errors: {}, peakBots: 0, live: 0 };
const err = (e) => { const k = String(e?.message || e).slice(0, 80); M.errors[k] = (M.errors[k] || 0) + 1; };
const sentAt = new Map();           // id → เวลาส่ง (วัดเวลาถึงผู้ช่วยเหลือ)
const acceptedAt = new Map();
const end = Date.now() + MINUTES * 60e3;
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function rescuerBot(i) {
  const be = createBackend({ config, name: `resc-${i}`, emulator });
  M.live++; M.peakBots = Math.max(M.peakBots, M.live);
  try {
    await be.selfRegisterRescuer();
    const id = await fr.newIdentity();
    const [lat, lng] = jitter();
    const cell = fr.geohash(lat, lng);
    await be.setRescuerPresence(cell, fr.publicOf(id), true);
    const handled = new Set();
    const off = be.observeIncidents(fr.neighbors9(cell), async (list) => {
      for (const env of list) {
        if (handled.has(env.id) || !env.sealed?.recipients?.[id.keyId]) continue;
        handled.add(env.id);
        if (sentAt.has(env.id) && !M._seen?.has(env.id)) { (M._seen ??= new Set()).add(env.id); M.delivered++; M.deliveryMs.push(Date.now() - sentAt.get(env.id)); }
        const pt = await fr.open(env.sealed, id);
        if (!pt) { M.decryptFail++; continue; }
        const p = JSON.parse(pt);
        // ผู้ช่วยเหลือ 1 คนต่อเคส: คนแรกที่ส่ง ACCEPTED ได้เคส (บอทอื่นแค่ดู)
        if (acceptedAt.has(env.id)) continue;
        acceptedAt.set(env.id, Date.now());
        (async () => {
          for (const s of ["ACCEPTED", "EN_ROUTE", "ARRIVED", "RESCUED"]) {
            await sleep(STEP_MS);
            try { await be.postStatus(env.id, await fr.seal(JSON.stringify({ status: s, at: Date.now(), by: id.keyId, note: "" }), p.reply)); }
            catch (e) { err(e); return; }
            if (s === "ACCEPTED") M.accepted++;
          }
          try { await be.closeIncident(env.cell, env.id); M.rescued++; } catch (e) { err(e); }
        })();
      }
    });
    while (Date.now() < end) { await sleep(5000); }
    off();
    await be.setRescuerPresence(cell, fr.publicOf(id), false);
  } catch (e) { err(e); }
  finally { M.live--; await be.close().catch(() => {}); }
}

async function userBot(i) {
  const be = createBackend({ config, name: `user-${i}`, emulator });
  M.live++; M.peakBots = Math.max(M.peakBots, M.live);
  try {
    await sleep(Math.random() * Math.min(SOS_EVERY_MS, 20000));   // ไม่ส่งพร้อมกันทั้งหมด
    while (Date.now() < end - 15000) {
      const [lat, lng] = jitter();
      const cell = fr.geohash(lat, lng);
      try {
        const rescuers = await be.findRescuers(cell);
        const { env, caseKey } = await fr.buildIncident({ draft: fr.keywordExtract(SENTENCES[i % SENTENCES.length]), lat, lng, rescuers, note: "[บอททดสอบ]" });
        const t0 = Date.now();
        sentAt.set(env.id, t0);
        await be.publishIncident(env);
        M.sent++;
        // รอสถานะจนช่วยสำเร็จ (หรือหมดเวลา) แล้วลบสถานะ
        await new Promise((res) => {
          let firstStatus = false;
          const off = be.observeStatus(env.id, async (list) => {
            for (const s of list) {
              const st = await fr.open(s, caseKey);
              if (!st) continue;
              const j = JSON.parse(st);
              if (!firstStatus && j.status === "ACCEPTED") { firstStatus = true; M.statusRoundMs.push(Date.now() - t0); }
              if (j.status === "RESCUED") { off(); res(); return; }
            }
          });
          setTimeout(() => { off(); res(); }, Math.max(5000, STEP_MS * 6));
        });
        await be.clearStatus(env.id);
        await be.closeIncident(env.cell, env.id).catch(() => {});
      } catch (e) { M.sendFail++; err(e); }
      await sleep(SOS_EVERY_MS);
    }
  } catch (e) { err(e); }
  finally { M.live--; await be.close().catch(() => {}); }
}

const pct = (a, p) => (a.length ? [...a].sort((x, y) => x - y)[Math.min(a.length - 1, Math.floor(a.length * p))] : null);
console.log(`เริ่ม: บอท ${N} ตัว (ผู้ช่วยเหลือ ${RESCUERS} · ผู้ใช้ ${N - RESCUERS}) · ${MINUTES} นาที · ${emulator ? "Emulator ในเครื่อง" : "Firebase " + config.projectId}`);
const tick = setInterval(() => console.log(`  ออนไลน์ ${M.live} · ส่ง ${M.sent} · ถึงผู้ช่วยเหลือ ${M.delivered} · รับเคส ${M.accepted} · ช่วยสำเร็จ ${M.rescued} · ผิดพลาด ${M.sendFail}`), 15000);
await Promise.all([
  ...Array.from({ length: RESCUERS }, (_, i) => rescuerBot(i)),
  ...Array.from({ length: N - RESCUERS }, (_, i) => sleep(2000).then(() => userBot(i))),
]);
clearInterval(tick);
const report = {
  bots: N, rescuers: RESCUERS, minutes: MINUTES, target: emulator ? "emulator" : config.projectId, peakConcurrentBots: M.peakBots,
  sosSent: M.sent, sosFailed: M.sendFail, deliveredToRescuer: M.delivered,
  deliveryMs: { p50: pct(M.deliveryMs, 0.5), p95: pct(M.deliveryMs, 0.95), max: pct(M.deliveryMs, 1) },
  acceptedRoundTripMs: { p50: pct(M.statusRoundMs, 0.5), p95: pct(M.statusRoundMs, 0.95) },
  accepted: M.accepted, rescued: M.rescued, decryptFailures: M.decryptFail, errors: M.errors,
};
mkdirSync("bots/results", { recursive: true });
const out = `bots/results/run-${new Date().toISOString().replace(/[:.]/g, "-")}.json`;
writeFileSync(out, JSON.stringify(report, null, 2));
console.log(JSON.stringify(report, null, 2));
console.log("บันทึกผลที่", out);
process.exit(0);
