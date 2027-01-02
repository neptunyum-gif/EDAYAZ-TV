#!/usr/bin/env python3
"""Audit every bundled EDAYAZ-TV channel logo URL and build visual contact sheets."""
from __future__ import annotations

import csv
import io
import json
import os
import re
import sys
import time
import threading
from urllib.parse import urlsplit
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont
import cairosvg

ROOT = Path(__file__).resolve().parents[1]
MAP_FILE = ROOT / "app/src/main/assets/tv-logo-map-tr.json"
OUT = Path("logo-audit")
OUT.mkdir(parents=True, exist_ok=True)
MAX_BYTES = 12 * 1024 * 1024
TIMEOUT = 18
WORKERS = 12
# Avoid bursting the same image host with concurrent requests. Some CDNs (notably
# Wikimedia) throttle the audit and create false temporary warnings at high rates.
_HOSTS_GUARD = threading.Lock()
_HOST_STATES: dict[str, tuple[threading.Lock, float]] = {}
MIN_HOST_INTERVAL = 0.25


def fetch_image_response(url: str) -> tuple[int, str, bytes]:
    host = urlsplit(url).netloc.lower()
    with _HOSTS_GUARD:
        host_lock, _ = _HOST_STATES.setdefault(host, (threading.Lock(), 0.0))

    # Retry rate limiting and one Accept-header fallback; genuine missing assets remain failures.
    accept_header = "image/avif,image/webp,image/png,image/jpeg,image/*;q=0.8,*/*;q=0.1"
    for attempt in range(4):
        with host_lock:
            with _HOSTS_GUARD:
                _, last_request = _HOST_STATES[host]
            wait = MIN_HOST_INTERVAL - (time.monotonic() - last_request)
            if wait > 0:
                time.sleep(wait)
            with _HOSTS_GUARD:
                _HOST_STATES[host] = (host_lock, time.monotonic())
            try:
                with urllib.request.urlopen(
                    urllib.request.Request(
                        url,
                        headers={
                            "User-Agent": "EDAYAZ-TV-Logo-Audit/1.0 (+https://github.com/neptunyum-gif/EDAYAZ-TV)",
                            "Accept": accept_header,
                        },
                    ),
                    timeout=TIMEOUT,
                ) as response:
                    return response.status, response.headers.get("Content-Type", ""), response.read(MAX_BYTES + 1)
            except urllib.error.HTTPError as exc:
                if exc.code == 415 and accept_header != "*/*":
                    accept_header = "*/*"
                    continue
                if exc.code != 429 or attempt == 3:
                    raise
                retry_after = exc.headers.get("Retry-After", "")
                try:
                    delay = min(15.0, max(1.0, float(retry_after)))
                except (TypeError, ValueError):
                    delay = 2.0 ** (attempt + 1)
                time.sleep(delay)
    raise RuntimeError("Image request retry loop ended unexpectedly")


def check(record: dict) -> dict:
    url = str(record.get("logo", "")).strip()
    result = {
        "id": record.get("id", ""),
        "name": record.get("name", ""),
        "url": url,
        "status": "FAILED",
        "http_status": "",
        "content_type": "",
        "format": "",
        "width": "",
        "height": "",
        "bytes": 0,
        "detail": "",
        "_image": None,
    }
    if not url.startswith("https://"):
        result["detail"] = "Missing or non-HTTPS logo URL"
        return result
    try:
        http_status, content_type, data = fetch_image_response(url)
        result["http_status"] = http_status
        result["content_type"] = content_type
        if len(data) > MAX_BYTES:
            result["detail"] = f"Image exceeds {MAX_BYTES} bytes"
            return result
        try:
            image = Image.open(io.BytesIO(data))
            image.verify()
            image = Image.open(io.BytesIO(data))
            image_format = image.format or "unknown"
            image = image.convert("RGBA")
        except Exception:
            # Pillow does not decode SVG; rasterize genuine SVG documents for audit previews.
            if b"<svg" not in data[:4096].lower():
                raise
            png_data = cairosvg.svg2png(bytestring=data, output_width=480, output_height=240)
            image = Image.open(io.BytesIO(png_data)).convert("RGBA")
            image_format = "SVG"
        result.update({
            "status": "OK",
            "format": image_format,
            "width": image.width,
            "height": image.height,
            "bytes": len(data),
            "_image": image.copy(),
            "detail": "HTTP response and image decode OK",
        })
    except urllib.error.HTTPError as exc:
        result["http_status"] = exc.code
        result["status"] = "WARN" if exc.code in (403, 415, 429) or exc.code >= 500 else "FAILED"
        result["detail"] = f"HTTP {exc.code}: {exc.reason}"
    except Exception as exc:
        html_response = result["content_type"].lower().startswith(("text/html", "application/xhtml+xml"))
        result["status"] = "WARN" if isinstance(exc, urllib.error.URLError) or html_response else "FAILED"
        if html_response:
            result["detail"] = f'HTTP {result["http_status"]} returned HTML instead of image bytes ({result["content_type"]})'
        else:
            result["detail"] = f"{type(exc).__name__}: {str(exc)[:240]}"
    return result


def safe_name(value: str) -> str:
    return re.sub(r"[^A-Za-z0-9_.-]+", "_", value)[:70] or "channel"


def make_sheets(rows: list[dict]) -> None:
    valid = [r for r in rows if r["_image"] is not None]
    font = ImageFont.load_default()
    cols, cell_w, cell_h, per_sheet = 6, 190, 150, 60
    for start in range(0, len(valid), per_sheet):
        group = valid[start:start + per_sheet]
        count_rows = (len(group) + cols - 1) // cols
        sheet = Image.new("RGB", (cols * cell_w, count_rows * cell_h), "white")
        draw = ImageDraw.Draw(sheet)
        for idx, row in enumerate(group):
            x, y = (idx % cols) * cell_w, (idx // cols) * cell_h
            img = row["_image"].copy()
            img.thumbnail((cell_w - 20, 98))
            px = x + (cell_w - img.width) // 2
            py = y + 4 + (98 - img.height) // 2
            sheet.paste(img, (px, py), img if img.mode == "RGBA" else None)
            label = f'{row["name"]} [{row["id"]}]'
            draw.text((x + 6, y + 106), label[:31], fill="black", font=font)
            draw.text((x + 6, y + 122), f'{row["width"]}x{row["height"]} | {row["format"]}', fill="black", font=font)
        sheet.save(OUT / f"contact-sheet-{start // per_sheet + 1:02d}.jpg", quality=88)


def main() -> int:
    payload = json.loads(MAP_FILE.read_text(encoding="utf-8"))
    channels = payload.get("channels", [])
    results = [None] * len(channels)
    with ThreadPoolExecutor(max_workers=WORKERS) as pool:
        futures = {pool.submit(check, item): i for i, item in enumerate(channels)}
        for future in as_completed(futures):
            results[futures[future]] = future.result()
    rows = [r for r in results if r is not None]
    with (OUT / "logo-url-report.csv").open("w", newline="", encoding="utf-8-sig") as f:
        fields = ["id", "name", "url", "status", "http_status", "content_type", "format", "width", "height", "bytes", "detail"]
        writer = csv.DictWriter(f, fieldnames=fields)
        writer.writeheader()
        for row in rows:
            writer.writerow({key: row.get(key, "") for key in fields})
    make_sheets(rows)
    ok = sum(r["status"] == "OK" for r in rows)
    warnings = sum(r["status"] == "WARN" for r in rows)
    failed = sum(r["status"] == "FAILED" for r in rows)
    summary = (
        f"EDAYAZ-TV LOGO URL AUDIT\n"
        f"Checked: {len(rows)}\n"
        f"Valid image responses: {ok}\n"
        f"Temporary access/network warnings: {warnings}\n"
        f"Broken/invalid logo URLs: {failed}\n"
        f"Generated: {time.strftime('%Y-%m-%d %H:%M:%S UTC', time.gmtime())}\n"
        f"Note: URL/image validity does not prove that the image depicts the correct channel logo. "
        f"Review contact sheets for semantic accuracy.\n"
    )
    (OUT / "SUMMARY.txt").write_text(summary, encoding="utf-8")
    print(summary)
    for row in rows:
        if row["status"] != "OK":
            print(f'{row["status"]} | {row["name"]} | {row["url"]} | {row["detail"]}')
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
