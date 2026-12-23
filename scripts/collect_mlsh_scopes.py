#!/usr/bin/env python3
"""
臺北市立明倫高級中學（MLSH）教務處段考範圍與教科書版本例行收集腳本。
資料來源：明倫高中官方 NSS 公開公告 API（免登入、純公開資料）。
輸出：school_data/mlsh_latest.json
"""

import io
import json
import os
import re
import ssl
import urllib.request
from datetime import datetime, timezone, timedelta

try:
    from pypdf import PdfReader
except ImportError:
    PdfReader = None

MLSH_BASE = "https://www.mlsh.tp.edu.tw"
MLSH_FIND_URL = f"{MLSH_BASE}/nss/site/main/storage/5abf2d62aa93092cee58ceb4/peazTu48090/find"
OUTPUT_PATH = os.path.join("school_data", "mlsh_latest.json")

EXAM_KEYWORDS = ("期中考", "期末考", "段考", "考程", "定期考查", "模擬考")
TEXTBOOK_KEYWORDS = ("教科書", "版本使用表", "選用版本")
ALLOWED_UNITS = ("教務處", "教學組", "設備組")


def make_ssl_ctx():
    ctx = ssl.create_default_context()
    ctx.check_hostname = False
    ctx.verify_mode = ssl.CERT_NONE
    return ctx


def fetch_announcements(pages=(1, 2, 3), per_page=80):
    ctx = make_ssl_ctx()
    all_rows = []
    for page in pages:
        payload = {
            "option": {"page": page, "number": per_page, "sort": {"ctime": -1}},
            "vector": "private",
            "static": False,
        }
        req = urllib.request.Request(
            MLSH_FIND_URL,
            data=json.dumps(payload).encode("utf-8"),
            headers={"User-Agent": "Xueer-SchoolScopeBot/1.0", "Content-Type": "application/json"},
        )
        with urllib.request.urlopen(req, context=ctx, timeout=20) as resp:
            data = json.loads(resp.read().decode("utf-8", errors="replace"))
        rows = data.get("data", {}).get("result", [])
        if not rows:
            break
        all_rows.extend(rows)
    return all_rows


def infer_grade(title: str) -> str:
    found = [g for g in ("高一", "高二", "高三") if g in title]
    if len(found) == 1:
        return found[0]
    if len(found) > 1:
        return "／".join(found)
    return "全校"


def extract_pdf_text(pdf_url: str, max_chars: int = 3500) -> str:
    if PdfReader is None:
        return ""
    ctx = make_ssl_ctx()
    try:
        req = urllib.request.Request(pdf_url, headers={"User-Agent": "Xueer-SchoolScopeBot/1.0"})
        with urllib.request.urlopen(req, context=ctx, timeout=25) as resp:
            pdf_bytes = resp.read()
        reader = PdfReader(io.BytesIO(pdf_bytes))
        chunks = []
        for page in reader.pages[:6]:
            txt = (page.extract_text() or "").strip()
            if txt:
                chunks.append(txt)
        merged = "\n".join(chunks)
        merged = re.sub(r"[ \t]+", " ", merged)
        merged = re.sub(r"\n{3,}", "\n\n", merged).strip()
        return merged[:max_chars]
    except Exception as exc:
        print(f"  [warn] PDF extract failed for {pdf_url}: {exc}")
        return ""


def strip_html(raw: str) -> str:
    txt = re.sub(r"<[^>]+>", " ", raw or "")
    txt = txt.replace("&nbsp;", " ")
    return re.sub(r"\s+", " ", txt).strip()


def build_notice_item(row: dict, category: str) -> dict:
    doc_id = str(row.get("_id", ""))
    d = row.get("data", {})
    title = str(d.get("name", "")).strip()
    unit = str(d.get("annoName", "")).strip()
    updated_at = str(d.get("updateAt") or row.get("ctime", ""))[:10]
    page_url = f"{MLSH_BASE}/nss/main/freeze/5abf2d62aa93092cee58ceb4/peazTu48090/{doc_id}?vector=private&static=false"

    attachments = []
    extracted_texts = []
    for ext in d.get("ext", []) or []:
        if not isinstance(ext, dict):
            continue
        name = str(ext.get("name", "")).strip()
        rel_url = str(ext.get("url", "")).strip()
        if not rel_url:
            continue
        full_url = rel_url if rel_url.startswith("http") else f"{MLSH_BASE}{rel_url}"
        attachments.append({"name": name, "url": full_url})
        if full_url.lower().endswith(".pdf") and len(extracted_texts) < 2:
            txt = extract_pdf_text(full_url)
            if txt:
                extracted_texts.append(txt)

    body_text = strip_html(str(d.get("content", "")))
    combined_scope = "\n\n".join(t for t in ([body_text] + extracted_texts) if t).strip()

    return {
        "id": doc_id,
        "category": category,
        "grade": infer_grade(title),
        "title": title,
        "unit": unit,
        "updatedAt": updated_at,
        "pageUrl": page_url,
        "attachments": attachments,
        "scopeText": combined_scope[:4000],
    }


def main():
    rows = fetch_announcements()
    exams = []
    textbooks = []
    seen_ids = set()

    for row in rows:
        doc_id = str(row.get("_id", ""))
        if not doc_id or doc_id in seen_ids:
            continue
        d = row.get("data", {})
        title = str(d.get("name", "")).strip()
        unit = str(d.get("annoName", "")).strip()
        if unit not in ALLOWED_UNITS:
            continue
        if "轉知" in title or "甄選" in title or "營隊" in title:
            continue

        if any(k in title for k in EXAM_KEYWORDS) and len(exams) < 10:
            seen_ids.add(doc_id)
            print(f"[exam] {title}")
            exams.append(build_notice_item(row, "exam"))
        elif any(k in title for k in TEXTBOOK_KEYWORDS) and len(textbooks) < 6:
            seen_ids.add(doc_id)
            print(f"[textbook] {title}")
            textbooks.append(build_notice_item(row, "textbook"))

    tz_tw = timezone(timedelta(hours=8))
    synced_at = datetime.now(tz_tw).strftime("%Y-%m-%d %H:%M")

    output = {
        "schoolId": "mlsh",
        "schoolName": "臺北市立明倫高級中學",
        "sourceUrl": f"{MLSH_BASE}/nss/s/education/index",
        "syncedAt": synced_at,
        "exams": exams,
        "textbooks": textbooks,
    }

    os.makedirs(os.path.dirname(OUTPUT_PATH), exist_ok=True)
    with open(OUTPUT_PATH, "w", encoding="utf-8") as f:
        json.dump(output, f, ensure_ascii=False, indent=2)
    print(f"Saved {len(exams)} exam notices and {len(textbooks)} textbook notices to {OUTPUT_PATH}")


if __name__ == "__main__":
    main()
