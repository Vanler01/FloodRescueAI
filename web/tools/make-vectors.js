// สร้างไฟล์ตัวอย่างสำหรับ test ข้ามแพลตฟอร์ม (กุญแจทดสอบ ไม่ใช่ของจริง) — รันครั้งเดียว: node test/make-vectors.js
import { writeFileSync } from "node:fs";
import * as fr from "../src/frcore.js";
const id = await fr.newIdentity();
const sealed = await fr.seal(JSON.stringify({ hello: "จากเว็บ", lat: 7.00862 }), [fr.publicOf(id)]);
writeFileSync(new URL("../test/vectors/test_identity.json", import.meta.url), JSON.stringify({ note: "TEST KEY ONLY — not a real key", ...id }, null, 1));
writeFileSync(new URL("../test/vectors/node_sealed.json", import.meta.url), JSON.stringify(sealed, null, 1));
console.log("vectors written for", id.keyId);
