# -*- coding: utf-8 -*-
"""สร้าง webapp/policy.html จาก policy/*.md (ไฟล์ .md ไม่ขึ้น git — แก้ที่ .md แล้วรันสคริปต์นี้ใหม่)
ใช้: python3 webapp/build_policy.py
"""
import html, re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FILES = [("privacy-policy.md", "นโยบายความเป็นส่วนตัว"), ("rescuer-terms.md", "ข้อตกลงผู้ช่วยเหลือ"),
         ("archive-procedure.md", "ขั้นตอนเปิดคลังบันทึก")]


def inline(s):
    s = html.escape(s)
    s = re.sub(r"\*\*(.+?)\*\*", r"<b>\1</b>", s)
    s = re.sub(r"`(.+?)`", r"<code>\1</code>", s)
    return s


def md(text):
    out, lines, i, in_list = [], text.splitlines(), 0, None
    def close():
        nonlocal in_list
        if in_list: out.append(f"</{in_list}>"); in_list = None
    while i < len(lines):
        ln = lines[i].rstrip()
        if not ln or ln.strip() == "---":
            close(); i += 1; continue
        m = re.match(r"^(#{1,3}) (.*)", ln)
        if m:
            close(); n = len(m.group(1)) + 1; out.append(f"<h{n}>{inline(m.group(2))}</h{n}>")
        elif ln.startswith("|"):
            close(); rows = []
            while i < len(lines) and lines[i].startswith("|"):
                cells = [c.strip() for c in lines[i].strip().strip("|").split("|")]
                if not all(re.fullmatch(r":?-+:?", c) for c in cells): rows.append(cells)
                i += 1
            out.append("<table>" + "".join("<tr>" + "".join(f"<{'th' if r == 0 else 'td'}>{inline(c)}</{'th' if r == 0 else 'td'}>" for c in row) + "</tr>" for r, row in enumerate(rows)) + "</table>")
            continue
        elif ln.startswith("> "):
            close(); out.append(f"<p class='note'>{inline(ln[2:])}</p>")
        elif re.match(r"^\s*(\d+\.|[-*]) ", ln):
            kind = "ol" if re.match(r"^\s*\d+\.", ln) else "ul"
            if in_list != kind: close(); out.append(f"<{kind}>"); in_list = kind
            out.append(f"<li>{inline(re.sub(r'^\s*(\d+\.|[-*]) ', '', ln))}</li>")
        else:
            close(); out.append(f"<p>{inline(ln.strip('*') if ln.startswith('*') and not ln.startswith('**') else ln)}</p>")
        i += 1
    close()
    return "\n".join(out)


body = []
nav = " · ".join(f"<a href='#s{i}'>{t}</a>" for i, (_, t) in enumerate(FILES))
for i, (f, t) in enumerate(FILES):
    body.append(f"<section id='s{i}'>{md((ROOT / 'policy' / f).read_text(encoding='utf-8'))}</section>")
page = f"""<!doctype html><html lang="th"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>นโยบาย — FloodRescue AI</title><style>
body{{font-family:"Sukhumvit Set","Noto Sans Thai",system-ui,sans-serif;max-width:860px;margin:0 auto;padding:20px;line-height:1.6;color:#16212c}}
@media (prefers-color-scheme:dark){{body{{background:#0f151b;color:#e6edf3}}th{{background:#1d2a36!important}}}}
h2{{color:#1f4e79;border-top:3px solid #1f4e79;padding-top:16px;margin-top:40px}}table{{border-collapse:collapse;width:100%;font-size:14px;margin:10px 0}}
th,td{{border:1px solid #c9d3dc;padding:6px 8px;vertical-align:top;text-align:left}}th{{background:#dce6f0}}.note{{color:#5d6b78;font-size:14px;margin:2px 0}}
code{{background:rgba(127,127,127,.15);padding:0 4px;border-radius:4px}}nav{{position:sticky;top:0;background:inherit;padding:8px 0;font-size:14px}}
</style></head><body><nav>{nav}</nav>
<!-- สร้างจาก policy/*.md ด้วย webapp/build_policy.py — อย่าแก้ไฟล์นี้ตรง ๆ -->
{''.join(body)}</body></html>"""
(Path(__file__).parent / "policy.html").write_text(page, encoding="utf-8")
print("wrote webapp/policy.html")
