// สร้าง web/public/try.html — หน้าเดียวมี QR สำหรับลองใช้ (เว็บ + ดาวน์โหลด APK) · รัน: node web/tools/make-try-page.mjs <version>
import { writeFileSync, readdirSync } from "node:fs";
import qrcode from "qrcode-generator";
const BASE = "https://floodrescue-ai-c98b5.web.app";
const ver = process.argv[2] || "0.3.0";
// --no-apk: Firebase แบบฟรี (Spark) ไม่รับไฟล์ APK บน Hosting → หน้าเหลือแค่ QR เว็บ (APK แจกโดยตรง)
const noApk = process.argv.includes("--no-apk");
const apk = `download/FloodRescueAI-${ver}.apk`;
const qr = (text) => { const q = qrcode(0, "M"); q.addData(text); q.make(); return q.createSvgTag({ cellSize: 6, margin: 2, scalable: true }); };
const allItems = [
  ["เว็บแอป (iPhone / Android / คอม)", "Web app", BASE + "/", "เปิดในเบราว์เซอร์ได้เลย ไม่ต้องติดตั้ง · ระบบทดสอบ อย่าใส่ข้อมูลจริง"],
  [`แอป Android ${ver} (APK)`, "Android app", `${BASE}/${apk}`, "ดาวน์โหลดแล้วกดติดตั้ง (อนุญาต “ติดตั้งแอปที่ไม่รู้จัก” ครั้งแรก) · ถ้าเคยลงรุ่น 0.2.x ต้องลบแอปเดิมก่อน 1 ครั้ง (เปลี่ยนกุญแจเซ็นแอป)"],
];
const items = noApk ? allItems.slice(0, 1) : allItems;
const html = `<!doctype html><html lang="th"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>ลองใช้ FloodRescue AI ${ver}</title><link rel="stylesheet" href="style.css">
<style>main{max-width:960px;margin:auto;padding:16px}.grid{display:grid;gap:16px;grid-template-columns:repeat(auto-fit,minmax(280px,1fr))}
.qr{background:#fff;border-radius:12px;padding:8px;max-width:260px;margin:8px auto}.qr svg{width:100%;height:auto}.c{text-align:center}</style></head>
<body><main><h1>ลองใช้ FloodRescue AI ${ver}</h1>
<p class="small">สแกนด้วยกล้องมือถือ · ระบบทดสอบ — ห้ามใส่ข้อมูลส่วนตัวจริง · อันตรายถึงชีวิตจริงโทร 1669</p>
<div class="grid">${items.map(([th, en, url, note]) => `<div class="card c"><b>${th}</b><br><span class="small">${en}</span>
<div class="qr">${qr(url)}</div><a href="${url}">${url.replace("https://", "")}</a><p class="small">${note}</p></div>`).join("")}</div>
${noApk ? `<p class="small">แอป Android ${ver} (APK): ขอไฟล์จากทีมโดยตรง — Firebase แบบฟรีไม่ให้วางไฟล์ติดตั้งบนเว็บ</p>` : ""}
<p class="small">iOS: ยังเป็นแอปทดสอบบน Simulator เท่านั้น — บน iPhone ใช้เว็บแอปแทน (เพิ่มลงหน้าจอโฮมได้จากปุ่มแชร์ → "เพิ่มไปยังหน้าจอโฮม")</p>
</main></body></html>
`;
writeFileSync(new URL("../public/try.html", import.meta.url), html);
console.log("wrote web/public/try.html for", ver, noApk ? "(no APK)" : `→ ${BASE}/${apk}`);
