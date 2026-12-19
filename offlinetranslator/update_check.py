"""Opt-in check for a newer app release on GitHub.

This is the only place the desktop app contacts the internet on its own.
It is OFF by default, is blocked by Offline Network Lockdown, sends one
anonymous GET to the public GitHub releases API (no user data, no
translation content), and never downloads or installs anything: it only
tells the user that a newer version exists and links to the release page.
"""

from __future__ import annotations

import re
from typing import Any

import httpx

RELEASES_API = "https://api.github.com/repos/wilderko/perfect-offline-translator/releases/latest"
RELEASES_PAGE = "https://github.com/wilderko/perfect-offline-translator/releases/latest"

_VERSION_RE = re.compile(r"(\d+)\.(\d+)(?:\.(\d+))?")


def parse_version(text: str) -> tuple[int, int, int] | None:
    """Return (major, minor, patch) from strings like 'v1.5.5' or '1.5.5 - title'."""
    m = _VERSION_RE.search(text or "")
    if not m:
        return None
    return int(m.group(1)), int(m.group(2)), int(m.group(3) or 0)


def is_newer(latest: str, current: str) -> bool:
    lv, cv = parse_version(latest), parse_version(current)
    return bool(lv and cv and lv > cv)


def fetch_latest_release(timeout: float = 5.0) -> dict[str, Any]:
    """Ask GitHub for the latest published (non-draft, non-prerelease) release."""
    headers = {"Accept": "application/vnd.github+json", "User-Agent": "perfect-offline-translator-update-check"}
    with httpx.Client(timeout=timeout, follow_redirects=True) as client:
        r = client.get(RELEASES_API, headers=headers)
        r.raise_for_status()
        data = r.json()
    tag = str(data.get("tag_name") or "")
    url = str(data.get("html_url") or RELEASES_PAGE)
    if not url.startswith("https://github.com/"):
        url = RELEASES_PAGE
    return {"tag": tag, "url": url}


def check_for_update(current: str, fetch=fetch_latest_release) -> dict[str, Any]:
    """Compare the running version with the latest release. Never raises."""
    result: dict[str, Any] = {"checked": False, "current": current, "update_available": False}
    try:
        latest = fetch()
    except Exception as exc:  # network down, rate limit, bad JSON: stay silent
        result["error"] = str(exc)[:200]
        return result
    latest_version = parse_version(latest.get("tag", ""))
    if latest_version is None:
        result["error"] = "Could not read the latest release version."
        return result
    result.update(
        {
            "checked": True,
            "latest": "{}.{}.{}".format(*latest_version),
            "url": latest.get("url") or RELEASES_PAGE,
            "update_available": is_newer(latest.get("tag", ""), current),
        }
    )
    return result
