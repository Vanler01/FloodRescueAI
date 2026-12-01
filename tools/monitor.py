#!/usr/bin/env python3
"""เฝ้าดูระบบที่ deploy แล้ว (นับอย่างเดียว — ไม่อ่านเนื้อหาเคส ไม่บันทึกรหัสเคส/uid)

ใช้บัญชี Firebase CLI ที่ล็อกอินอยู่ในเครื่อง (ไม่ต้องมี service account)
  python3 tools/monitor.py            ดูต่อเนื่องทุก 60 วิ (Ctrl+C หยุด)
  python3 tools/monitor.py --once     ดูครั้งเดียว
  python3 tools/monitor.py --every 30
บันทึกตัวเลขลง monitor/YYYY-MM-DD.jsonl (ไม่ขึ้น git) ไว้ดูย้อนหลัง/ทำกราฟ

สิ่งที่สคริปต์ดูไม่ได้ (ต้องเปิด Firebase console — ลิงก์พิมพ์ตอนเริ่ม):
จำนวนการเชื่อมต่อพร้อมกัน · ปริมาณดาวน์โหลด/โอนข้อมูล · จำนวนบัญชีไม่ระบุตัวตน
"""
import json
import re
import subprocess
import sys
import time
import urllib.request
from datetime import datetime
from pathlib import Path

PROJECT = "floodrescue-ai-c98b5"
INSTANCE = "floodrescue-ai-c98b5-default-rtdb"
SITE = f"https://{PROJECT}.web.app"
ROOT = Path(__file__).resolve().parent.parent
LOG_DIR = ROOT / "monitor"
CONSOLE = f"https://console.firebase.google.com/project/{PROJECT}"
LINKS = {
    "ฐานข้อมูล: การเชื่อมต่อพร้อมกัน / ดาวน์โหลด / พื้นที่": f"{CONSOLE}/database/{INSTANCE}/usage",
    "เว็บ (Hosting): โอนข้อมูลต่อวัน + ประวัติ deploy": f"{CONSOLE}/hosting/sites/{PROJECT}",
    "บัญชีผู้ใช้ (ไม่ระบุตัวตน)": f"{CONSOLE}/authentication/users",
    "สรุปการใช้งาน/เพดานแผนฟรีทั้งโปรเจกต์": f"{CONSOLE}/usage",
}
LIMITS = {"connections": 100, "hosting_mb_day": 360, "db_download_gb_month": 10}


def fb_get(path: str, shallow: bool = True):
    args = ["firebase", "database:get", path, "--project", PROJECT, "--instance", INSTANCE]
    if shallow:
        args.append("--shallow")
    r = subprocess.run(args, capture_output=True, text=True, timeout=60, cwd=ROOT)
    if r.returncode != 0:
        raise RuntimeError(r.stderr.strip()[:200] or "firebase CLI error")
    out = r.stdout.strip()
    return json.loads(out) if out else None


def count(path: str) -> int:
    v = fb_get(path)
    return len(v) if isinstance(v, dict) else 0


def nested_count(path: str) -> int:
    """จำนวนลูก 2 ชั้น (เช่น /incidents/{cell}/{id})"""
    top = fb_get(path) or {}
    return sum(count(f"{path}/{k}") for k in top)


def live_version() -> str:
    try:
        with urllib.request.urlopen(f"{SITE}/assets/app.js?m={int(time.time())}", timeout=15) as r:
            m = re.search(rb'"(0\.[2-9]\.\d+(?:-beta\.\d+)?)"', r.read())
            return m.group(1).decode() if m else "?"
    except Exception as e:  # noqa: BLE001
        return f"DOWN ({type(e).__name__})"


def snapshot() -> dict:
    now = int(time.time() * 1000)
    s = {"at": datetime.now().isoformat(timespec="seconds"), "web": live_version()}
    for k, p, nested in [("incidents", "/incidents", True), ("status", "/status", False), ("familyInbox", "/familyInbox", True),
                         ("track", "/track", False), ("assign", "/assign", False), ("archive", "/archive", False),
                         ("feedback", "/feedback", False), ("consentReceipts", "/consentReceipts", False),
                         ("rescuerAllowlist", "/rescuerAllowlist", False)]:
        try:
            s[k] = nested_count(p) if nested else count(p)
        except Exception as e:  # noqa: BLE001
            s[k] = f"ERR {e}"[:60]
    # ผู้ช่วยเหลือออนไลน์: ต้องอ่าน seenAt/role (ไม่เก็บ uid/กุญแจ — นับแล้วทิ้ง)
    try:
        resc = fb_get("/rescuers", shallow=False) or {}
        entries = [v for cell in resc.values() if isinstance(cell, dict) for v in cell.values() if isinstance(v, dict)]
        fresh = [v for v in entries if now - int(v.get("seenAt") or 0) <= 30 * 60_000]
        s["rescuersOnline"] = sum(1 for v in fresh if v.get("role") != "coordinator")
        s["coordinatorsOnline"] = sum(1 for v in fresh if v.get("role") == "coordinator")
        s["rescuerCells"] = len(resc)
    except Exception as e:  # noqa: BLE001
        s["rescuersOnline"] = f"ERR {e}"[:60]
    return s


KEYS = ["web", "incidents", "status", "familyInbox", "track", "assign", "rescuersOnline", "coordinatorsOnline", "feedback", "consentReceipts", "archive"]


def show(s: dict, prev: dict | None) -> None:
    parts = []
    for k in KEYS:
        v = s.get(k, "-")
        d = ""
        if prev and isinstance(v, int) and isinstance(prev.get(k), int) and v != prev[k]:
            d = f"({v - prev[k]:+d})"
        parts.append(f"{k}={v}{d}")
    print(s["at"], " · ".join(parts), flush=True)
    if isinstance(s.get("web"), str) and s["web"].startswith("DOWN"):
        print("  ⚠️  เว็บจริงเข้าไม่ได้", flush=True)


def main() -> int:
    every = 60
    if "--every" in sys.argv:
        every = max(15, int(sys.argv[sys.argv.index("--every") + 1]))
    once = "--once" in sys.argv
    print("ดูเพิ่มใน Firebase console (ตัวเลขที่สคริปต์ดูไม่ได้):")
    for t, u in LINKS.items():
        print(f"  - {t}: {u}")
    print(f"เพดานแผนฟรี: เชื่อมต่อพร้อมกัน {LIMITS['connections']} · Hosting {LIMITS['hosting_mb_day']} MB/วัน · DB ดาวน์โหลด {LIMITS['db_download_gb_month']} GB/เดือน\n")
    LOG_DIR.mkdir(exist_ok=True)
    prev = None
    while True:
        s = snapshot()
        show(s, prev)
        with (LOG_DIR / f"{datetime.now():%Y-%m-%d}.jsonl").open("a", encoding="utf-8") as f:
            f.write(json.dumps(s, ensure_ascii=False) + "\n")
        prev = s
        if once:
            return 0
        time.sleep(every)


if __name__ == "__main__":
    try:
        sys.exit(main())
    except KeyboardInterrupt:
        print("\nหยุดแล้ว")
