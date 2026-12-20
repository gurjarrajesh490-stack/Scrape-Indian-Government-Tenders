"""Automated Indian Government Tender Scraper for India Tender Hub.

Reads Firebase Admin credentials from the FIREBASE_SERVICE_ACCOUNT environment
variable (raw JSON string or path to a service account JSON file) and upserts
normalized tender records into Firestore `tenders/{tender_id}`.

Optional environment variables:
  - FIRESTORE_DATABASE_ID: Named Firestore database ID (Enterprise edition).
  - REQUEST_DELAY_SECONDS: Polite delay between portal requests (default: 2.5).
  - DRY_RUN: Set to "1" to parse and print tenders without writing to Firestore.
"""

from __future__ import annotations

import json
import logging
import os
import re
import time
from datetime import datetime, timedelta, timezone
from typing import Any, Dict, List

import requests
from bs4 import BeautifulSoup
import firebase_admin
from firebase_admin import credentials, firestore

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(message)s",
)
logger = logging.getLogger("india-tender-scraper")

DEFAULT_DATABASE_ID = ""
COLLECTION_NAME = "tenders"
REQUEST_DELAY_SECONDS = float(os.getenv("REQUEST_DELAY_SECONDS", "2.5"))
HEADERS = {
    "User-Agent": (
        "IndiaTenderHubBot/1.0 (+https://github.com/example/india-tender-hub; "
        "respectful public tender aggregator)"
    )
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
    ("delhi", "delhi"),
    ("new delhi", "delhi"),
    ("noida", "uttar pradesh"),
    ("lucknow", "uttar pradesh"),
    ("kanpur", "uttar pradesh"),
    ("mumbai", "maharashtra"),
    ("pune", "maharashtra"),
    ("nagpur", "maharashtra"),
    ("bengaluru", "karnataka"),
    ("hyderabad", "telangana"),
    ("chennai", "tamil nadu"),
    ("kolkata", "west bengal"),
    ("ahmedabad", "gujarat"),
    ("patna", "bihar"),
    ("bhopal", "madhya pradesh"),
    ("indore", "madhya pradesh"),
    ("chandigarh", "chandigarh"),
]


def sanitize_tender_id(raw_id: str) -> str:
    cleaned = re.sub(r"[^a-zA-Z0-9_-]", "_", raw_id.strip())
    cleaned = re.sub(r"_+", "_", cleaned).strip("_")
    return cleaned[:128] or f"TND_{int(time.time())}"


def infer_city_and_state(text: str, default_city: str = "delhi", default_state: str = "delhi") -> tuple[str, str]:
    lowered = text.lower()
    for city, state in KNOWN_CITIES:
        if city in lowered:
            return city, state
    return default_city.lower().strip(), default_state.lower().strip()


def infer_category(title: str) -> str:
    lowered = title.lower()
    if any(k in lowered for k in ("road", "bridge", "building", "drain", "cc ", "pipeline", "water tank", "construction", "civil")):
        return "Construction"
    if any(k in lowered for k in ("waste", "recycl", "compost", "bio-cng", "e-waste", "sanitation")):
        return "Recycling"
    if any(k in lowered for k in ("bus", "fleet", "vehicle", "transport", "tipper", "compactor", "truck", "hire")):
        return "Transport"
    if any(k in lowered for k in ("software", "server", "cyber", "cctv", "it ", "computer", "portal", "biometric", "anpr")):
        return "IT"
    return "Supply"


def parse_inr_amount(raw: str) -> float:
    cleaned = raw.lower().replace(",", "").replace("₹", "").replace("rs.", "").replace("rs", "").strip()
    match = re.search(r"(\d+(?:\.\d+)?)", cleaned)
    if not match:
        return 0.0
    value = float(match.group(1))
    if "cr" in cleaned or "crore" in cleaned:
        return round(value * 10_000_000.0, 2)
    if "lac" in cleaned or "lakh" in cleaned or re.search(r"\bl\b", cleaned):
        return round(value * 100_000.0, 2)
    return round(value, 2)


def normalize_date(raw: str) -> str:
    raw = raw.strip()
    for fmt in ("%Y-%m-%d", "%d-%b-%Y", "%d-%m-%Y", "%d/%m/%Y", "%d %b %Y"):
        try:
            return datetime.strptime(raw, fmt).strftime("%Y-%m-%d")
        except ValueError:
            continue
    return (datetime.now(timezone.utc) + timedelta(days=7)).strftime("%Y-%m-%d")


def normalize_record(record: Dict[str, Any]) -> Dict[str, Any]:
    tender_id = sanitize_tender_id(str(record.get("tender_id", "")))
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


def fetch_cppp_latest_tenders() -> List[Dict[str, Any]]:
    """Attempts to fetch public active tender listings from CPPP (etenders.gov.in)."""
    url = "https://etenders.gov.in/eprocure/app?page=FrontEndLatestActiveTenders&service=page"
    results: List[Dict[str, Any]] = []
    try:
        logger.info("Fetching public tenders from CPPP: %s", url)
        resp = requests.get(url, headers=HEADERS, timeout=20)
        resp.raise_for_status()
        soup = BeautifulSoup(resp.text, "html.parser")
        rows = soup.select("table.list_table tr")
        for row in rows[1:25]:
            cells = [c.get_text(" ", strip=True) for c in row.find_all("td")]
            if len(cells) < 5:
                continue
            title_cell = cells[0]
            ref_id = cells[1] if len(cells) > 1 else ""
            closing_raw = cells[2] if len(cells) > 2 else ""
            department = cells[4] if len(cells) > 4 else "Central / State Dept"
            link_tag = row.find("a", href=True)
            pdf_url = (
                f"https://etenders.gov.in{link_tag['href']}"
                if link_tag and link_tag["href"].startswith("/")
                else "https://etenders.gov.in/eprocure/app"
            )
            city, state = infer_city_and_state(f"{title_cell} {department}")
            results.append(
                {
                    "tender_id": ref_id or f"CPPP_{abs(hash(title_cell)) % 10_000_000}",
                    "title": title_cell,
                    "department": department,
                    "source_portal": "CPPP",
                    "city": city,
                    "state": state,
                    "estimated_value": 0.0,
                    "emd_amount": 0.0,
                    "closing_date": closing_raw,
                    "pdf_url": pdf_url,
                }
            )
        logger.info("Parsed %d tenders from CPPP.", len(results))
    except Exception as exc:
        logger.warning("CPPP live fetch skipped (%s).", exc)
    return results


def fetch_eproc_rajasthan_tenders() -> List[Dict[str, Any]]:
    """Attempts to fetch public active tender listings from eProc Rajasthan."""
    url = "https://eproc.rajasthan.gov.in/nicgep/app?page=FrontEndLatestActiveTenders&service=page"
    results: List[Dict[str, Any]] = []
    try:
        logger.info("Fetching public tenders from eProc Rajasthan: %s", url)
        resp = requests.get(url, headers=HEADERS, timeout=20)
        resp.raise_for_status()
        soup = BeautifulSoup(resp.text, "html.parser")
        rows = soup.select("table.list_table tr")
        for row in rows[1:25]:
            cells = [c.get_text(" ", strip=True) for c in row.find_all("td")]
            if len(cells) < 5:
                continue
            title_cell = cells[0]
            ref_id = cells[1] if len(cells) > 1 else ""
            closing_raw = cells[2] if len(cells) > 2 else ""
            department = cells[4] if len(cells) > 4 else "Rajasthan Govt Dept"
            city, _ = infer_city_and_state(
                f"{title_cell} {department}",
                default_city="jaipur",
                default_state="rajasthan",
            )
            results.append(
                {
                    "tender_id": ref_id or f"RJ_{abs(hash(title_cell)) % 10_000_000}",
                    "title": title_cell,
                    "department": department,
                    "source_portal": "eProc Rajasthan",
                    "city": city,
                    "state": "rajasthan",
                    "estimated_value": 0.0,
                    "emd_amount": 0.0,
                    "closing_date": closing_raw,
                    "pdf_url": "https://eproc.rajasthan.gov.in/nicgep/app",
                }
            )
        logger.info("Parsed %d tenders from eProc Rajasthan.", len(results))
    except Exception as exc:
        logger.warning("eProc Rajasthan live fetch skipped (%s).", exc)
    return results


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
    return firestore.client()


def upsert_tenders(db, tenders: List[Dict[str, Any]]) -> int:
    if not tenders:
        logger.info("No tenders to upsert.")
        return 0

    written = 0
    batch = db.batch()
    for index, raw in enumerate(tenders, start=1):
        doc_data = normalize_record(raw)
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


def main() -> None:
    collected: List[Dict[str, Any]] = []

    collected.extend(fetch_cppp_latest_tenders())
    time.sleep(REQUEST_DELAY_SECONDS)

    collected.extend(fetch_eproc_rajasthan_tenders())

    if os.getenv("DRY_RUN") == "1":
        logger.info("DRY_RUN enabled. Parsed %d tenders.", len(collected))
        for item in collected[:5]:
            logger.info("Sample normalized: %s", {k: v for k, v in normalize_record(item).items() if k != "updated_at"})
        return

    if not collected:
        logger.warning("No live records fetched in this cycle; exiting cleanly without overwriting existing data.")
        return

    db = init_firestore_client()
    upsert_tenders(db, collected)


if __name__ == "__main__":
    main()
