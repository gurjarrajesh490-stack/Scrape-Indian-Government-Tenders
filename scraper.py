"""Automated Indian Government Tender Scraper for India Tender Hub.

Reads Firebase Admin credentials from the FIREBASE_SERVICE_ACCOUNT environment
variable (raw JSON string or path to a service account JSON file) and upserts
normalized tender records into Firestore `tenders/{tender_id}`.

Optional environment variables:
  - FIRESTORE_DATABASE_ID: Named Firestore database ID (leave empty for "(default)").
  - REQUEST_DELAY_SECONDS: Polite delay between portal requests (default: 2.5).
  - DRY_RUN: Set to "1" to parse and print tenders without writing to Firestore.
"""

from __future__ import annotations

import hashlib
import json
import logging
import os
import re
import time
from datetime import datetime, timedelta, timezone
from typing import Any, Dict, List
from urllib.parse import urljoin

import firebase_admin
import requests
from bs4 import BeautifulSoup
from firebase_admin import credentials, firestore

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(message)s",
)
logger = logging.getLogger("india-tender-scraper")

DEFAULT_DATABASE_ID = ""
COLLECTION_NAME = "tenders"
REQUEST_DELAY_SECONDS = float(os.getenv("REQUEST_DELAY_SECONDS", "2.5"))

BROWSER_HEADERS = {
    "User-Agent": (
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
        "AppleWebKit/537.36 (KHTML, like Gecko) "
        "Chrome/124.0.0.0 Safari/537.36"
    ),
    "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
    "Accept-Language": "en-IN,en-US;q=0.9,en;q=0.8",
    "Connection": "keep-alive",
}

KNOWN_CITIES = [
    ("kotputli", "rajasthan"),
    ("jaipur", "rajasthan"),
    ("alwar", "rajasthan"),
    ("jodhpur", "rajasthan"),
    ("udaipur", "rajasthan"),
    ("kota", "rajasthan"),
    ("bikaner", "rajasthan"),
    ("ajmer", "rajasthan"),
    ("bharatpur", "rajasthan"),
    ("sikar", "rajasthan"),
    ("new delhi", "delhi"),
    ("delhi", "delhi"),
    ("noida", "uttar pradesh"),
    ("lucknow", "uttar pradesh"),
    ("kanpur", "uttar pradesh"),
    ("varanasi", "uttar pradesh"),
    ("mumbai", "maharashtra"),
    ("pune", "maharashtra"),
    ("nagpur", "maharashtra"),
    ("bengaluru", "karnataka"),
    ("bangalore", "karnataka"),
    ("hyderabad", "telangana"),
    ("chennai", "tamil nadu"),
    ("kolkata", "west bengal"),
    ("ahmedabad", "gujarat"),
    ("surat", "gujarat"),
    ("patna", "bihar"),
    ("bhopal", "madhya pradesh"),
    ("indore", "madhya pradesh"),
    ("chandigarh", "chandigarh"),
    ("dehradun", "uttarakhand"),
    ("guwahati", "assam"),
    ("bhubaneswar", "odisha"),
    ("kochi", "kerala"),
    ("thiruvananthapuram", "kerala"),
    ("raipur", "chhattisgarh"),
    ("ranchi", "jharkhand"),
]

KNOWN_STATES = [
    "rajasthan",
    "uttar pradesh",
    "maharashtra",
    "delhi",
    "gujarat",
    "karnataka",
    "telangana",
    "tamil nadu",
    "west bengal",
    "bihar",
    "madhya pradesh",
    "haryana",
    "punjab",
    "uttarakhand",
    "assam",
    "odisha",
    "kerala",
    "chhattisgarh",
    "jharkhand",
    "himachal pradesh",
    "jammu and kashmir",
    "andhra pradesh",
]


def stable_hash_id(prefix: str, text: str) -> str:
    digest = hashlib.sha1(text.encode("utf-8", errors="ignore")).hexdigest()[:10].upper()
    return f"{prefix}_{digest}"


def sanitize_tender_id(raw_id: str) -> str:
    cleaned = re.sub(r"[^a-zA-Z0-9_-]", "_", raw_id.strip())
    cleaned = re.sub(r"_+", "_", cleaned).strip("_")
    return cleaned[:128] or stable_hash_id("TND", str(time.time()))


def infer_city_and_state(
    text: str,
    default_city: str = "india",
    default_state: str = "central",
) -> tuple[str, str]:
    lowered = text.lower()
    for city, state in KNOWN_CITIES:
        if re.search(rf"\b{re.escape(city)}\b", lowered):
            normalized_city = "delhi" if city == "new delhi" else ("bengaluru" if city == "bangalore" else city)
            return normalized_city, state
    for state in KNOWN_STATES:
        if state in lowered:
            return default_city.lower().strip(), state
    return default_city.lower().strip(), default_state.lower().strip()


def infer_category(title: str) -> str:
    lowered = title.lower()
    if any(k in lowered for k in ("road", "bridge", "building", "drain", "cc ", "pipeline", "water tank", "construction", "civil", "repair", "renovation", "painting")):
        return "Construction"
    if any(k in lowered for k in ("waste", "recycl", "compost", "bio-cng", "e-waste", "sanitation", "garbage", "housekeeping")):
        return "Recycling"
    if any(k in lowered for k in ("bus", "fleet", "vehicle", "transport", "tipper", "compactor", "truck", "hire", "taxi", "ambulance")):
        return "Transport"
    if any(k in lowered for k in ("software", "server", "cyber", "cctv", "it ", "computer", "portal", "biometric", "anpr", "network", "ups")):
        return "IT"
    return "Supply"


def normalize_date(raw: str) -> str:
    cleaned = re.sub(r"\s+", " ", raw.strip())
    # Match common Indian portal date formats inside a longer string (e.g., "24-Dec-2026 05:00 PM")
    patterns = [
        (r"(\d{4}-\d{2}-\d{2})", "%Y-%m-%d"),
        (r"(\d{1,2}-[A-Za-z]{3}-\d{4})", "%d-%b-%Y"),
        (r"(\d{1,2}-[A-Za-z]{3}-\d{2})", "%d-%b-%y"),
        (r"(\d{1,2}-\d{2}-\d{4})", "%d-%m-%Y"),
        (r"(\d{1,2}/\d{2}/\d{4})", "%d/%m/%Y"),
        (r"(\d{1,2}\s+[A-Za-z]{3}\s+\d{4})", "%d %b %Y"),
    ]
    for pattern, fmt in patterns:
        match = re.search(pattern, cleaned)
        if match:
            try:
                return datetime.strptime(match.group(1), fmt).strftime("%Y-%m-%d")
            except ValueError:
                continue
    return (datetime.now(timezone.utc) + timedelta(days=7)).strftime("%Y-%m-%d")


def normalize_record(record: Dict[str, Any]) -> Dict[str, Any]:
    raw_id = str(record.get("tender_id", "")).strip()
    if not raw_id:
        raw_id = stable_hash_id("CPPP", str(record.get("title", "")))
    tender_id = sanitize_tender_id(raw_id)

    city = str(record.get("city", "")).strip().lower()
    state = str(record.get("state", "")).strip().lower()
    if not city or not state:
        inferred_city, inferred_state = infer_city_and_state(
            f"{record.get('title', '')} {record.get('department', '')}"
        )
        city = city or inferred_city
        state = state or inferred_state

    return {
        "tender_id": tender_id,
        "title": str(record.get("title", "Government Tender Notice")).strip()[:400],
        "department": str(record.get("department", "Government Department")).strip()[:200],
        "source_portal": str(record.get("source_portal", "CPPP")).strip()[:100],
        "city": city[:100],
        "state": state[:100],
        "category": str(record.get("category") or infer_category(str(record.get("title", "")))).strip()[:100],
        "estimated_value": max(0.0, float(record.get("estimated_value", 0.0))),
        "emd_amount": max(0.0, float(record.get("emd_amount", 0.0))),
        "closing_date": normalize_date(str(record.get("closing_date", ""))),
        "pdf_url": str(record.get("pdf_url", "")).strip()[:1000],
        "updated_at": firestore.SERVER_TIMESTAMP,
    }


JUNK_PHRASES = (
    "re-login",
    "click here to",
    "for further information",
    "session expired",
    "your session",
    "invalid session",
    "copyright",
    "disclaimer",
    "visitor",
    "skip to main",
    "screen reader",
    "best viewed",
    "national informatics centre",
    "user login",
    "forgot password",
    "site map",
    "help desk",
)


def is_junk_text(text: str) -> bool:
    lowered = text.lower()
    return any(phrase in lowered for phrase in JUNK_PHRASES)


def parse_nic_table_rows(
    html: str,
    base_url: str,
    source_portal: str,
    id_prefix: str,
    default_city: str = "delhi",
    default_state: str = "central",
    max_items: int = 35,
) -> List[Dict[str, Any]]:
    if is_junk_text(html[:800]) and "latest active tenders" not in html.lower() and "e-published" not in html.lower():
        logger.warning("[%s] Received session-expired/login page instead of tender list.", source_portal)
        return []

    soup = BeautifulSoup(html, "html.parser")
    tables = soup.find_all("table")
    logger.info("[%s] Found %d HTML tables (body len=%d).", source_portal, len(tables), len(html))

    # Candidate selectors used across CPPP / NIC GePNIC portals
    candidate_rows = soup.select(
        "table#hiddenTable tr, table#table tr, table.list_table tr, table#activeTenders tr, table.table tr"
    )
    if not candidate_rows:
        # Fallback: pick the largest table on the page
        best_table = max(tables, key=lambda t: len(t.find_all("tr")), default=None)
        if best_table:
            candidate_rows = best_table.find_all("tr")

    results: List[Dict[str, Any]] = []
    seen_ids: set[str] = set()

    for row in candidate_rows:
        cells = row.find_all("td")
        if len(cells) < 5:
            continue
        texts = [re.sub(r"\s+", " ", c.get_text(" ", strip=True)) for c in cells]
        joined = " ".join(texts).lower()

        # Skip header / footer / navigation / session-expired rows
        if (
            "s.no" in joined
            or "tender title" in joined
            or "bid submission" in joined
            or "e-published date" in joined
            or is_junk_text(joined)
        ):
            continue

        # Identify the title cell (longest descriptive cell or cell with a tender link)
        link_tag = row.find("a", href=True)
        link_text = re.sub(r"\s+", " ", link_tag.get_text(" ", strip=True)) if link_tag else ""
        title_cell = max(texts, key=len) if texts else ""
        if len(link_text) >= 15 and not is_junk_text(link_text):
            title_cell = link_text
        if len(title_cell) < 16 or is_junk_text(title_cell):
            continue

        # Extract closing date — real CPPP/GePNIC tender rows MUST contain at least one date
        date_cells = [t for t in texts if re.search(r"\d{1,2}[-/ ](?:[A-Za-z]{3}|\d{2})[-/ ]\d{2,4}", t)]
        if not date_cells:
            continue
        closing_raw = date_cells[1] if len(date_cells) >= 2 else date_cells[0]

        # Extract reference/tender ID if present in brackets or separate short cell
        ref_id = ""
        bracket_match = re.search(r"\[([A-Za-z0-9/_-]{5,60})\]", title_cell)
        if bracket_match:
            ref_id = bracket_match.group(1)
        else:
            for t in texts:
                if t != title_cell and t not in date_cells and 5 <= len(t) <= 45 and re.search(r"\d", t):
                    ref_id = t
                    break
        tender_id = sanitize_tender_id(ref_id) if ref_id else stable_hash_id(id_prefix, title_cell)
        if tender_id in seen_ids:
            continue
        seen_ids.add(tender_id)

        # Department / Organisation is usually the last non-date descriptive cell
        dept_candidates = [
            t for t in texts
            if t != title_cell and t not in date_cells and len(t) >= 4 and not t.isdigit() and t != ref_id
        ]
        department = dept_candidates[-1] if dept_candidates else "Government Department"

        pdf_url = urljoin(base_url, link_tag["href"]) if link_tag else base_url
        city, state = infer_city_and_state(
            f"{title_cell} {department}",
            default_city=default_city,
            default_state=default_state,
        )

        results.append(
            {
                "tender_id": tender_id,
                "title": title_cell,
                "department": department,
                "source_portal": source_portal,
                "city": city,
                "state": state,
                "estimated_value": 0.0,
                "emd_amount": 0.0,
                "closing_date": closing_raw,
                "pdf_url": pdf_url,
            }
        )
        if len(results) >= max_items:
            break

    return results


def fetch_portal(
    session: requests.Session,
    url: str,
    source_portal: str,
    id_prefix: str,
    default_city: str = "delhi",
    default_state: str = "central",
    timeout: int = 18,
    warmup_url: str = "",
) -> List[Dict[str, Any]]:
    try:
        headers = dict(BROWSER_HEADERS)
        if warmup_url:
            logger.info("[%s] Warming up session cookie: %s", source_portal, warmup_url)
            try:
                session.get(warmup_url, headers=headers, timeout=timeout)
                headers["Referer"] = warmup_url
            except Exception as warm_exc:
                logger.warning("[%s] Session warmup warning: %s", source_portal, warm_exc)

        logger.info("Fetching %s: %s", source_portal, url)
        resp = session.get(url, headers=headers, timeout=timeout)
        logger.info("[%s] HTTP %s (%d bytes)", source_portal, resp.status_code, len(resp.text))
        resp.raise_for_status()
        parsed = parse_nic_table_rows(
            html=resp.text,
            base_url=url,
            source_portal=source_portal,
            id_prefix=id_prefix,
            default_city=default_city,
            default_state=default_state,
        )
        logger.info("[%s] Parsed %d tenders.", source_portal, len(parsed))
        if not parsed:
            snippet = re.sub(r"\s+", " ", resp.text[:350])
            logger.info("[%s] HTML preview: %s", source_portal, snippet)
        return parsed
    except Exception as exc:
        logger.warning("[%s] Fetch skipped: %s", source_portal, exc)
        return []


def init_firestore_client():
    raw_cred = os.getenv("FIREBASE_SERVICE_ACCOUNT", "").strip()
    if not raw_cred:
        raise RuntimeError(
            "FIREBASE_SERVICE_ACCOUNT environment variable is not set. "
            "Add your Firebase service account JSON as a GitHub Actions secret."
        )

    if os.path.isfile(raw_cred):
        cred = credentials.Certificate(raw_cred)
    else:
        cred_info = json.loads(raw_cred)
        cred = credentials.Certificate(cred_info)

    if not firebase_admin._apps:
        firebase_admin.initialize_app(cred)

    database_id = os.getenv("FIRESTORE_DATABASE_ID", DEFAULT_DATABASE_ID).strip()
    if database_id:
        logger.info("Connecting to named Firestore database: %s", database_id)
        return firestore.client(database_id=database_id)
    logger.info("Connecting to Firestore (default) database.")
    return firestore.client()


def upsert_tenders(db, tenders: List[Dict[str, Any]]) -> int:
    if not tenders:
        logger.info("No tenders to upsert.")
        return 0

    deduped: Dict[str, Dict[str, Any]] = {}
    for raw in tenders:
        doc_data = normalize_record(raw)
        deduped[doc_data["tender_id"]] = doc_data

    written = 0
    batch = db.batch()
    for index, doc_data in enumerate(deduped.values(), start=1):
        doc_ref = db.collection(COLLECTION_NAME).document(doc_data["tender_id"])
        batch.set(doc_ref, doc_data, merge=True)
        written += 1

        if index % 400 == 0:
            batch.commit()
            batch = db.batch()

    if written % 400 != 0:
        batch.commit()

    logger.info("Successfully upserted %d tenders into Firestore '%s'.", written, COLLECTION_NAME)
    return written


def cleanup_junk_docs(db) -> int:
    """Deletes any previously ingested session-expired/re-login junk rows from Firestore."""
    removed = 0
    for doc in db.collection(COLLECTION_NAME).stream():
        data = doc.to_dict() or {}
        title = str(data.get("title", ""))
        dept = str(data.get("department", ""))
        if is_junk_text(f"{title} {dept}"):
            doc.reference.delete()
            removed += 1
            logger.info("Deleted junk tender doc: %s (%s)", doc.id, title[:60])
    return removed


def fetch_gem_bids(session: requests.Session, max_pages: int = 2, timeout: int = 18) -> List[Dict[str, Any]]:
    """Best-effort live fetcher for GeM ongoing bids using session cookies + CSRF token."""
    base_url = "https://bidplus.gem.gov.in/all-bids"
    api_url = "https://bidplus.gem.gov.in/all-bids-data"
    results: List[Dict[str, Any]] = []
    try:
        logger.info("[GeM] Warming up session: %s", base_url)
        home_resp = session.get(base_url, headers=BROWSER_HEADERS, timeout=timeout)
        logger.info("[GeM] Home HTTP %s (%d bytes)", home_resp.status_code, len(home_resp.text))
        if home_resp.status_code != 200:
            return []

        csrf_token = session.cookies.get("csrf_bd_gem_nk") or ""
        if not csrf_token:
            match = re.search(r"csrf_bd_gem_nk['\"]?\s*[:=]\s*['\"]([A-Za-z0-9]+)['\"]", home_resp.text)
            if match:
                csrf_token = match.group(1)

        if not csrf_token:
            logger.warning("[GeM] csrf_bd_gem_nk token not found (WAF/JS challenge likely).")
            return []

        ajax_headers = dict(BROWSER_HEADERS)
        ajax_headers.update({
            "Accept": "application/json, text/javascript, */*; q=0.01",
            "Content-Type": "application/x-www-form-urlencoded; charset=UTF-8",
            "Origin": "https://bidplus.gem.gov.in",
            "Referer": base_url,
            "X-Requested-With": "XMLHttpRequest",
        })

        for page_num in range(1, max_pages + 1):
            payload = {
                "param": {"searchBid": "", "searchType": "fullText"},
                "filter": {
                    "bidStatusType": "ongoing_bids",
                    "byType": "all",
                    "highBidValue": "",
                    "byEndDate": {"from": "", "to": ""},
                    "sort": "Bid-End-Date-Oldest",
                },
                "page": page_num,
            }
            resp = session.post(
                api_url,
                data={
                    "payload": json.dumps(payload),
                    "csrf_bd_gem_nk": csrf_token,
                },
                headers=ajax_headers,
                timeout=timeout,
            )
            logger.info("[GeM] API page %d HTTP %s (%d bytes)", page_num, resp.status_code, len(resp.text))
            if resp.status_code != 200:
                break
            data = resp.json()
            docs = (
                data.get("response", {})
                .get("response", {})
                .get("docs", [])
            )
            if not isinstance(docs, list) or not docs:
                snippet = re.sub(r"\s+", " ", resp.text[:250])
                logger.info("[GeM] Empty docs on page %d. Preview: %s", page_num, snippet)
                break

            for doc in docs:
                raw_bid_no = doc.get("b_bid_number")
                bid_no = raw_bid_no[0] if isinstance(raw_bid_no, list) and raw_bid_no else str(raw_bid_no or "")
                raw_cat = doc.get("b_category_name")
                category_name = raw_cat[0] if isinstance(raw_cat, list) and raw_cat else str(raw_cat or "")
                raw_min = doc.get("ba_official_details_minName")
                ministry = raw_min[0] if isinstance(raw_min, list) and raw_min else str(raw_min or "")
                raw_dept = doc.get("ba_official_details_deptName")
                dept = raw_dept[0] if isinstance(raw_dept, list) and raw_dept else str(raw_dept or "")
                raw_end = doc.get("final_end_date_sort")
                end_date = raw_end[0] if isinstance(raw_end, list) and raw_end else str(raw_end or "")
                raw_id = doc.get("b_id")
                b_id = raw_id[0] if isinstance(raw_id, list) and raw_id else str(raw_id or "")

                title = category_name.strip() or f"GeM Bid {bid_no}".strip()
                if not title or is_junk_text(title):
                    continue
                department = " / ".join([p.strip() for p in (dept, ministry) if p and p.strip()]) or "GeM Buyer"
                pdf_url = f"https://bidplus.gem.gov.in/showbidDocument/{b_id}" if b_id else base_url
                city, state = infer_city_and_state(
                    f"{title} {department}",
                    default_city="delhi",
                    default_state="central",
                )
                results.append({
                    "tender_id": sanitize_tender_id(bid_no or f"GEM_{b_id}"),
                    "title": title,
                    "department": department,
                    "source_portal": "GeM",
                    "city": city,
                    "state": state,
                    "estimated_value": 0.0,
                    "emd_amount": 0.0,
                    "closing_date": end_date,
                    "pdf_url": pdf_url,
                })
            time.sleep(1.5)

        logger.info("[GeM] Parsed %d live bids.", len(results))
    except Exception as exc:
        logger.warning("[GeM] Fetch skipped: %s", exc)
    return results


def main() -> None:
    session = requests.Session()
    collected: List[Dict[str, Any]] = []
    summary: Dict[str, int] = {}

    gem_items = fetch_gem_bids(session)
    summary["GeM"] = len(gem_items)
    collected.extend(gem_items)

    sources = [
        {
            "url": "https://eprocure.gov.in/cppp/latestactivetendersnew/cpppdata",
            "source_portal": "CPPP",
            "id_prefix": "CPPP",
            "default_city": "delhi",
            "default_state": "central",
            "timeout": 20,
            "warmup_url": "https://eprocure.gov.in/cppp/",
        },
        {
            "url": "https://eprocure.gov.in/cppp/latestactivetendersnew/mmpdata",
            "source_portal": "CPPP State",
            "id_prefix": "CPPPS",
            "default_city": "india",
            "default_state": "state",
            "timeout": 20,
            "warmup_url": "https://eprocure.gov.in/cppp/",
        },
        {
            "url": "https://etenders.gov.in/eprocure/app?page=FrontEndLatestActiveTenders&service=page",
            "source_portal": "CPPP eProc",
            "id_prefix": "ETND",
            "default_city": "delhi",
            "default_state": "central",
            "timeout": 18,
            "warmup_url": "https://etenders.gov.in/eprocure/app",
        },
        {
            "url": "https://eproc.rajasthan.gov.in/nicgep/app?page=FrontEndLatestActiveTenders&service=page",
            "source_portal": "eProc Rajasthan",
            "id_prefix": "RJ",
            "default_city": "jaipur",
            "default_state": "rajasthan",
            "timeout": 12,
            "warmup_url": "https://eproc.rajasthan.gov.in/nicgep/app",
        },
    ]

    for src in sources:
        time.sleep(REQUEST_DELAY_SECONDS)
        items = fetch_portal(session, **src)
        summary[src["source_portal"]] = len(items)
        collected.extend(items)

    logger.info("=== SCRAPE SUMMARY ===")
    for portal_name, count in summary.items():
        logger.info("  %-18s : %d tenders", portal_name, count)
    logger.info("  %-18s : %d tenders", "TOTAL", len(collected))
    logger.info("======================")

    if os.getenv("DRY_RUN") == "1":
        logger.info("DRY_RUN enabled. Total parsed: %d tenders.", len(collected))
        for item in collected[:5]:
            logger.info("Sample normalized: %s", {k: v for k, v in normalize_record(item).items() if k != "updated_at"})
        return

    db = init_firestore_client()
    cleaned = cleanup_junk_docs(db)
    if cleaned:
        logger.info("Cleaned up %d junk session/re-login document(s).", cleaned)

    if not collected:
        logger.warning("No live records fetched in this cycle; exiting cleanly without overwriting valid data.")
        return

    upsert_tenders(db, collected)


if __name__ == "__main__":
    main()
