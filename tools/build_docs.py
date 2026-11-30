# -*- coding: utf-8 -*-
"""สร้างเอกสารในแอป app/src/main/assets/docs/*.html จาก policy/*.md (.md ไม่ขึ้น git — แก้ที่ .md แล้วรันใหม่)
ใช้: python3 tools/build_docs.py
"""
import importlib.util
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
spec = importlib.util.spec_from_file_location("bp", ROOT / "webapp" / "build_policy.py")
src = (ROOT / "webapp" / "build_policy.py").read_text(encoding="utf-8")
# ใช้แค่ฟังก์ชัน md()/inline() จาก build_policy.py (ไม่รันส่วนเขียนไฟล์)
ns = {"__file__": str(ROOT / "webapp" / "build_policy.py")}
exec(src.split("body = []")[0], ns)
md = ns["md"]

CSS = """body{font-family:sans-serif;margin:0;padding:16px;line-height:1.65;font-size:17px;color:#16212c;background:#fff}
@media (prefers-color-scheme:dark){body{background:#121212;color:#eee}th{background:#263445!important}td,th{border-color:#3a4654!important}}
h1{font-size:22px;color:#1565c0}h2{font-size:19px;color:#1565c0;margin-top:28px}h3{font-size:17px}
table{border-collapse:collapse;width:100%;font-size:14px;margin:10px 0;display:block;overflow-x:auto}
th,td{border:1px solid #c9d3dc;padding:6px 8px;vertical-align:top;text-align:left;min-width:90px}th{background:#dce6f0}
.note{color:#6b7885;font-size:14px;margin:2px 0}code{background:rgba(127,127,127,.15);padding:0 4px;border-radius:4px}"""

def page(body):
    return f'<!doctype html><html lang="th"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><style>{CSS}</style></head><body>{body}</body></html>'

DOCS = {"privacy": "privacy-policy.md", "terms": "terms-of-use.md", "rescuer_terms": "rescuer-terms.md", "archive": "archive-procedure.md"}
out = ROOT / "app/src/main/assets/docs"
out.mkdir(parents=True, exist_ok=True)
for name, f in DOCS.items():
    (out / f"{name}.html").write_text(page(md((ROOT / "policy" / f).read_text(encoding="utf-8"))), encoding="utf-8")

LIBS = [
    ("AndroidX / Jetpack Compose / Navigation / DataStore", "Google", "Apache License 2.0"),
    ("Kotlin, kotlinx.coroutines", "JetBrains", "Apache License 2.0"),
    ("Tink (การเข้ารหัส HPKE / AEAD)", "Google", "Apache License 2.0"),
    ("Firebase Android SDK (Realtime Database, Auth)", "Google", "Apache License 2.0"),
    ("ZXing core (สร้าง QR)", "ZXing authors", "Apache License 2.0"),
    ("zxing-android-embedded (สแกน QR)", "JourneyApps", "Apache License 2.0"),
    ("Material Icons", "Google", "Apache License 2.0"),
]
rows = "".join(f"<tr><td>{a}</td><td>{b}</td><td>{c}</td></tr>" for a, b, c in LIBS)
(out / "licenses.html").write_text(page(f"""<h1>Open-source licenses</h1>
<p>FloodRescue AI ใช้ซอฟต์แวร์โอเพนซอร์สต่อไปนี้ ขอบคุณผู้พัฒนาทุกท่าน</p>
<table><tr><th>ซอฟต์แวร์</th><th>ผู้พัฒนา</th><th>สัญญาอนุญาต</th></tr>{rows}</table>
<p class="note">ข้อความเต็มของ Apache License 2.0: https://www.apache.org/licenses/LICENSE-2.0</p>
<p class="note">แผนที่และการนำทางเปิดผ่านแอป Google Maps ของเครื่อง (อยู่ภายใต้ข้อกำหนดของ Google) — แอปนี้ไม่ได้ฝังแผนที่หรือใช้ API key</p>"""), encoding="utf-8")
print("wrote", sorted(p.name for p in out.iterdir()))
