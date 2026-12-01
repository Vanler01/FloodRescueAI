// ระบบภาษาเว็บ (v0.3.0) — แคตตาล็อกเดียวกับ Android อยู่ที่ i18n/<lang>/*.json · ไทยฝังในไฟล์ ภาษาอื่นโหลด /i18n/<code>.json (สร้างด้วย tools/i18n_build.py)
// t("key", { name: value }) · ไม่มีคำแปล → อังกฤษ → ไทย → ชื่อ key (ไม่มีวันขึ้นว่าง)
import thCommon from "../../i18n/th/common.json";
import thWeb from "../../i18n/th/web.json";

export const LANGS = [
  ["th", "ไทย"], ["en", "English"], ["zh-Hans", "简体中文"], ["ja", "日本語"], ["ko", "한국어"], ["lo", "ລາວ"],
  ["my", "မြန်မာ"], ["vi", "Tiếng Việt"], ["km", "ខ្មែរ"], ["id", "Bahasa Indonesia"], ["fil", "Filipino"], ["ms", "Bahasa Melayu"],
];
const TH = { ...thCommon, ...thWeb };
let cur = "th", dict = TH;

/** ภาษาเริ่มต้น: ที่เลือกไว้ → ภาษาเครื่อง → ไทย */
export function detectLang(saved, navLangs = (typeof navigator !== "undefined" ? navigator.languages : []) || []) {
  const codes = LANGS.map(([c]) => c);
  if (saved && codes.includes(saved)) return saved;
  for (const n of navLangs) {
    const l = String(n).toLowerCase();
    if (l.startsWith("zh")) return "zh-Hans";
    if (l.startsWith("tl") || l.startsWith("fil")) return "fil";
    if (l.startsWith("in") || l.startsWith("id")) return "id";
    const hit = codes.find((c) => l === c.toLowerCase() || l.startsWith(c.toLowerCase() + "-"));
    if (hit) return hit;
  }
  return "th";
}

/** โหลดภาษา (ไทยไม่ต้องโหลด) · โหลดไม่ได้ (ออฟไลน์) → คงภาษาเดิม คืน false */
export async function setLang(code, fetchFn = (u) => fetch(u)) {
  if (code === "th") { cur = "th"; dict = TH; applyDocLang(); return true; }
  try {
    const r = await fetchFn(`i18n/${code}.json`);
    if (!r.ok) return false;
    dict = { ...TH, ...(await r.json()) }; cur = code; applyDocLang(); return true;
  } catch { return false; }
}
function applyDocLang() { if (typeof document !== "undefined") document.documentElement.lang = cur; }
export const lang = () => cur;

export function t(key, vars) {
  let s = dict[key] ?? TH[key] ?? key;
  if (vars) s = s.replace(/\{([a-zA-Z_][a-zA-Z0-9_]*)\}/g, (m, k) => (vars[k] ?? m));
  return s;
}
/** สำหรับเทสต์: ใส่แคตตาล็อกตรง ๆ */
export function _useDict(code, d) { cur = code; dict = { ...TH, ...d }; }
