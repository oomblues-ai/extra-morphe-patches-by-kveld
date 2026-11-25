#!/usr/bin/env python3
"""
Synchronizes upstream application updates to Forgejo issues.
"""

import json
import os
import re
import sys
import urllib.error
from pathlib import Path
from typing import Any, Optional

# Ensure repository root and .github/scripts are in sys.path
REPO_ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(REPO_ROOT))
sys.path.insert(0, str(REPO_ROOT / ".github" / "scripts"))

from forge_api import request_json
from repo_slug import git_remote_slug
from scripts.check_app_updates import (
    STATUS_AHEAD_OF_AUTHORITY,
    compare_versions,
    format_drift_issue_body,
    format_drift_issue_title,
    format_issue_body,
    format_issue_title,
    parse_version,
)


def resolve_repo() -> str:
    """Resolve repository slug (owner/repo)."""
    env_repo = os.environ.get("GITHUB_REPOSITORY") or os.environ.get("FORGEJO_REPOSITORY")
    if env_repo and "/" in env_repo:
        return env_repo
    return git_remote_slug()


def api_call(
    endpoint: str,
    method: str = "GET",
    data: Any = None,
    allow_conflict: bool = False,
) -> Any:
    """Execute Forgejo API call with strict non-2xx exit and optional conflict tolerance."""
    try:
        return request_json(endpoint, method=method, data=data)
    except urllib.error.HTTPError as exc:
        if allow_conflict and exc.code in (409, 422):
            return None
        err = exc.read().decode("utf-8", errors="replace")
        print(f"[ERROR] API call {method} {endpoint} failed (HTTP {exc.code}): {err}", file=sys.stderr)
        sys.exit(1)
    except Exception as exc:
        print(f"[ERROR] API call {method} {endpoint} failed: {exc}", file=sys.stderr)
        sys.exit(1)


APP_UPDATE_LABEL = "app-update"


def find_label_id(labels: Any, name: str) -> Optional[int]:
    """Find a label ID by name in an API label list, or None when it is absent."""
    if isinstance(labels, list):
        for lbl in labels:
            if lbl.get("name") == name and "id" in lbl:
                return int(lbl["id"])
    return None


def list_repo_labels(repo: str) -> Any:
    """Fetch the repository label list."""
    return api_call(f"repos/{repo}/labels?limit=100")


def create_app_update_label(repo: str) -> Optional[int]:
    """Create the app-update label and return its ID, or None when it is still absent."""
    payload = {
        "name": APP_UPDATE_LABEL,
        "color": "0E8A16",
        "description": "Upstream app update available",
    }
    created = api_call(f"repos/{repo}/labels", method="POST", data=payload, allow_conflict=True)
    if isinstance(created, dict) and "id" in created:
        return int(created["id"])
    return find_label_id(list_repo_labels(repo), APP_UPDATE_LABEL)


def ensure_app_update_label(repo: str) -> int:
    """Return the app-update label ID, creating the label only when it is absent.

    Forgejo creates a second label with the same name (HTTP 201) instead of
    reporting a conflict, and a duplicated name breaks the server-side
    `labels=` issue filter, so the label must never be created twice.
    """
    existing = find_label_id(list_repo_labels(repo), APP_UPDATE_LABEL)
    if existing is not None:
        return existing
    created = create_app_update_label(repo)
    if created is None:
        print(f"[ERROR] Could not create or locate '{APP_UPDATE_LABEL}' label in {repo}", file=sys.stderr)
        sys.exit(1)
    return created


ISSUE_PAGE_SIZE = 50


def fetch_open_update_issues(repo: str) -> list[dict]:
    """Fetch every open issue, following pagination.

    Update issues are matched by title in matches_app_title and never by the
    server-side `labels=` filter: Forgejo resolves that filter by exact label
    name and returns an empty list when the name is duplicated, which hid every
    open update issue and let each run file a fresh duplicate.
    """
    issues: list[dict] = []
    page = 1
    while True:
        endpoint = f"repos/{repo}/issues?state=open&type=issues&limit={ISSUE_PAGE_SIZE}&page={page}"
        res = api_call(endpoint)
        batch = res if isinstance(res, list) else []
        issues.extend(batch)
        if len(batch) < ISSUE_PAGE_SIZE:
            return issues
        page += 1


def matches_app_title(title: str, app_name: str) -> bool:
    """Check if issue title matches ^Update: <app> \\d (case-insensitive)."""
    pattern = rf"^Update:\s+{re.escape(app_name)}\s+\d"
    return bool(re.search(pattern, title.strip(), re.IGNORECASE))


def matches_drift_title(title: str, app_name: str) -> bool:
    """Check if an issue title reports a target that is newer than the supported version."""
    pattern = rf"^Version drift:\s+{re.escape(app_name)}\s+\S+\s+ahead of\s+\S+$"
    return bool(re.search(pattern, title.strip(), re.IGNORECASE))


def parse_issue_remote_version(title: str) -> Optional[str]:
    """Parse remote version candidate from issue title."""
    if "->" not in title:
        return None
    candidate = title.split("->")[-1].strip()
    if not candidate:
        return None
    core, _ = parse_version(candidate)
    return candidate if core else None


def compare_issue_version(issue_ver: str, current_ver: str) -> str:
    """Compare issue version against currently detected remote version."""
    fwd = compare_versions(issue_ver, current_ver)
    bwd = compare_versions(current_ver, issue_ver)
    if fwd == "unknown" or bwd == "unknown":
        return "inconclusive"
    if fwd == "update-available":
        return "newer"
    if bwd == "update-available":
        return "older"
    return "equal"


def close_superseded_issue(repo: str, issue_num: int, remote_ver: str) -> None:
    """Comment on superseded issue and mark closed."""
    comment = f"Tracked remote was superseded by {remote_ver}."
    api_call(f"repos/{repo}/issues/{issue_num}/comments", method="POST", data={"body": comment})
    api_call(f"repos/{repo}/issues/{issue_num}", method="PATCH", data={"state": "closed"})
    print(f"[INFO] Closed superseded issue #{issue_num} (superseded by {remote_ver}).")


def close_resolved_issue(repo: str, issue_num: int, local_ver: str) -> None:
    """Close resolved issue when repository local version matches or exceeds upstream."""
    comment = f"Supported version in repository is now up to date ({local_ver})."
    api_call(f"repos/{repo}/issues/{issue_num}/comments", method="POST", data={"body": comment})
    api_call(f"repos/{repo}/issues/{issue_num}", method="PATCH", data={"state": "closed"})
    print(f"[INFO] Closed resolved issue #{issue_num} (current version {local_ver}).")


def create_update_issue(repo: str, app: dict, label_id: int) -> None:
    """Create a new update issue."""
    title = format_issue_title(app["name"], app["local_version"], app["remote_version"])
    body = format_issue_body(
        app["local_version"],
        app["remote_version"],
        app["source_url"],
        app.get("download_url", ""),
    )
    payload = {
        "title": title,
        "body": body,
        "labels": [label_id],
    }
    res = api_call(f"repos/{repo}/issues", method="POST", data=payload)
    num = res.get("number", "") if isinstance(res, dict) else ""
    print(f"[INFO] Created issue #{num} for {app['name']}: {title}")


def update_existing_issue(repo: str, issue_num: int, app: dict) -> None:
    """Update title and body of existing issue."""
    title = format_issue_title(app["name"], app["local_version"], app["remote_version"])
    body = format_issue_body(
        app["local_version"],
        app["remote_version"],
        app["source_url"],
        app.get("download_url", ""),
    )
    api_call(
        f"repos/{repo}/issues/{issue_num}",
        method="PATCH",
        data={"title": title, "body": body},
    )
    print(f"[INFO] Updated issue #{issue_num} for {app['name']}: {title}")


def sync_issue_if_title_differs(repo: str, num: int, current_title: str, app: dict) -> None:
    """Synchronize issue title/body if local version changed."""
    expected_title = format_issue_title(app["name"], app["local_version"], app["remote_version"])
    if current_title != expected_title:
        update_existing_issue(repo, num, app)


def drift_issue_payload(app: dict) -> dict:
    """Build the title and body of a version drift issue."""
    return {
        "title": format_drift_issue_title(
            app["name"], app["local_version"], app["remote_version"]
        ),
        "body": format_drift_issue_body(
            app["local_version"],
            app["remote_version"],
            app.get("source_name") or "the upstream patch set",
            app["source_url"],
            app.get("download_url", ""),
        ),
    }


def create_drift_issue(repo: str, app: dict, label_id: int) -> None:
    """Create an issue for a target that is newer than the supported version."""
    payload = drift_issue_payload(app)
    payload["labels"] = [label_id]
    res = api_call(f"repos/{repo}/issues", method="POST", data=payload)
    num = res.get("number", "") if isinstance(res, dict) else ""
    print(f"[INFO] Created version drift issue #{num} for {app['name']}: {payload['title']}")


def update_drift_issue(repo: str, issue_num: int, app: dict) -> None:
    """Synchronize an existing drift issue with the reported versions."""
    payload = drift_issue_payload(app)
    api_call(f"repos/{repo}/issues/{issue_num}", method="PATCH", data=payload)
    print(f"[INFO] Updated version drift issue #{issue_num}: {payload['title']}")


def close_drift_issue(repo: str, issue_num: int, local_ver: str) -> None:
    """Close a drift issue once the target matches the supported version again."""
    comment = f"Target {local_ver} is aligned with the version the external patch set supports."
    api_call(f"repos/{repo}/issues/{issue_num}/comments", method="POST", data={"body": comment})
    api_call(f"repos/{repo}/issues/{issue_num}", method="PATCH", data={"state": "closed"})
    print(f"[INFO] Closed version drift issue #{issue_num} (aligned on {local_ver}).")


def handle_current_issue(repo: str, issue: dict, app: dict) -> None:
    """Close open issue for an app that is already up to date."""
    num = issue.get("number")
    title = issue.get("title", "")
    issue_remote = parse_issue_remote_version(title)
    if not issue_remote:
        close_resolved_issue(repo, num, app["local_version"])
        return
    cmp_res = compare_issue_version(app["local_version"], issue_remote)
    if cmp_res in ("equal", "newer"):
        close_resolved_issue(repo, num, app["local_version"])


def evaluate_matching_issue(repo: str, issue: dict, app: dict) -> str:
    """Evaluate an open issue against the current remote version."""
    num = issue.get("number")
    title = issue.get("title", "")
    issue_remote = parse_issue_remote_version(title)
    if not issue_remote:
        return "skip"
    cmp_res = compare_issue_version(issue_remote, app["remote_version"])
    if cmp_res == "equal":
        sync_issue_if_title_differs(repo, num, title, app)
        return "reported"
    if cmp_res == "older":
        return "newer_exists"
    if cmp_res == "newer":
        close_superseded_issue(repo, num, app["remote_version"])
        return "superseded"
    return "skip"


def should_create_update_issue(repo: str, app: dict, matching: list[dict]) -> bool:
    """Check if an issue needs to be created given matching open issues."""
    if not matching:
        return True
    results = {evaluate_matching_issue(repo, issue, app) for issue in matching}
    return "reported" not in results and "newer_exists" not in results


def process_update_app(repo: str, app: dict, matching: list[dict], label_id: int) -> None:
    """Handle issue creation or roll-forward for an app with update-available."""
    if should_create_update_issue(repo, app, matching):
        create_update_issue(repo, app, label_id)


def close_duplicate_issue(repo: str, num: int, kept_num: int) -> None:
    """Close a duplicate update issue that repeats an already tracked app."""
    comment = f"Duplicate of #{kept_num}; tracking continues there."
    api_call(f"repos/{repo}/issues/{num}/comments", method="POST", data={"body": comment})
    api_call(f"repos/{repo}/issues/{num}", method="PATCH", data={"state": "closed"})
    print(f"[INFO] Closed duplicate issue #{num} of #{kept_num}.")


def deduplicate_matching_issues(repo: str, matching: list[dict]) -> list[dict]:
    """Keep the oldest matching issue and close the rest as duplicates."""
    ordered = sorted(matching, key=lambda issue: int(issue.get("number", 0)))
    if len(ordered) <= 1:
        return ordered
    kept_num = int(ordered[0].get("number", 0))
    for issue in ordered[1:]:
        close_duplicate_issue(repo, int(issue.get("number", 0)), kept_num)
    return ordered[:1]


def matching_app_issues(open_issues: list[dict], app: dict) -> list[dict]:
    """Return the open issues whose title tracks this app."""
    return [i for i in open_issues if matches_app_title(i.get("title", ""), app["name"])]


def drift_app_issues(open_issues: list[dict], app: dict) -> list[dict]:
    """Return the open drift issues that track this app."""
    return [i for i in open_issues if matches_drift_title(i.get("title", ""), app["name"])]


def close_aligned_drift_issues(repo: str, app: dict, open_issues: list[dict]) -> None:
    """Close drift issues once the target no longer runs ahead of the supported version."""
    for issue in drift_app_issues(open_issues, app):
        close_drift_issue(repo, int(issue.get("number", 0)), app["local_version"])


def process_drift_app(repo: str, app: dict, open_issues: list[dict], label_id: int) -> None:
    """Create or refresh the drift issue of an app whose target is ahead of the authority."""
    matching = deduplicate_matching_issues(repo, drift_app_issues(open_issues, app))
    if not matching:
        create_drift_issue(repo, app, label_id)
        return
    update_drift_issue(repo, int(matching[0].get("number", 0)), app)


def process_standard_app(
    repo: str, app: dict, status: str, open_issues: list[dict], label_id: int
) -> None:
    """Handle the update-available and current statuses of one app."""
    close_aligned_drift_issues(repo, app, open_issues)
    matching = deduplicate_matching_issues(repo, matching_app_issues(open_issues, app))
    if status == "current":
        for issue in matching:
            handle_current_issue(repo, issue, app)
        return
    process_update_app(repo, app, matching, label_id)


def process_app(repo: str, app: dict, open_issues: list[dict], label_id: int) -> None:
    """Process single app update entry."""
    status = app.get("status")
    if status == STATUS_AHEAD_OF_AUTHORITY:
        process_drift_app(repo, app, open_issues, label_id)
        return
    if status in ("update-available", "current"):
        process_standard_app(repo, app, status, open_issues, label_id)


def main() -> None:
    """Entry point for sync_update_issues."""
    if not os.path.isfile("updates.json"):
        print("[WARN] updates.json not found, skipping issue creation.")
        sys.exit(0)

    repo = resolve_repo()
    with open("updates.json", "r", encoding="utf-8") as f:
        report = json.load(f)

    label_id = ensure_app_update_label(repo)
    open_issues = fetch_open_update_issues(repo)

    for app in report.get("apps", []):
        process_app(repo, app, open_issues, label_id)


if __name__ == "__main__":
    main()
