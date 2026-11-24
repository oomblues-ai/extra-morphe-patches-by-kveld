#!/usr/bin/env python3
"""
Syncs the Credits & Contributors section in README.md from .github/contributors.json
and audits or synchronizes closed feature requests from Forgejo issues.

Usage:
  # Regenerate README.md table from .github/contributors.json:
  python3 .github/scripts/sync_contributors.py

  # Audit for implemented feature requests not yet credited:
  python3 .github/scripts/sync_contributors.py --audit

  # Automatically sync any uncredited completed feature requests:
  python3 .github/scripts/sync_contributors.py --sync

  # Add a specific issue to contributors:
  python3 .github/scripts/sync_contributors.py --add-issue 35 [--title "Custom title"]
"""

import argparse
import difflib
import json
import os
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from forge_api import request_json, server_url_from_env
from repo_slug import git_remote_slug

START_MARKER = "<!-- CONTRIBUTORS_START -->"
END_MARKER = "<!-- CONTRIBUTORS_END -->"


def get_default_repo(repo: str | None = None) -> str:
    if repo:
        return repo

    env_repo = os.environ.get("GITHUB_REPOSITORY") or os.environ.get("FORGEJO_REPOSITORY")
    if env_repo and "/" in env_repo:
        return env_repo

    return git_remote_slug()


def load_contributors_data(path: Path) -> dict:
    if not path.exists():
        return {"contributors": []}
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def save_contributors_data(path: Path, data: dict) -> None:
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")


def format_avatar(username: str) -> str:
    return (
        f'<a href="https://github.com/{username}">'
        f'<img src="https://github.com/{username}.png" alt="@{username}" width="48" height="48" style="border-radius: 50%;" />'
        f"<br><b>@{username}</b></a>"
    )


def format_contribution_items(items: list, repo: str) -> str:
    if not items:
        return ""

    server = server_url_from_env()

    if len(items) == 1:
        it = items[0]
        return f'Feature request: Proposed {it["title"]} feature request ([#{it["issue"]}]({server}/{repo}/issues/{it["issue"]})).'

    links = [
        f'{it["title"]} ([#{it["issue"]}]({server}/{repo}/issues/{it["issue"]}))'
        for it in items
    ]

    if len(links) == 2:
        return f"Feature request: Proposed {links[0]} and {links[1]} feature requests."

    head = ", ".join(links[:-1])
    return f"Feature request: Proposed {head}, and {links[-1]} feature requests."


def format_contributor_row(entry: dict, repo: str) -> str:
    avatar = format_avatar(entry["username"])
    if "customText" in entry and entry["customText"]:
        return f"| {avatar} | {entry['customText']} |"

    items = entry.get("contributions", [])
    text = format_contribution_items(items, repo)
    return f"| {avatar} | {text} |"


def generate_markdown_table(data: dict, repo: str) -> str:
    rows = [
        "| Contributor | Role & Contributions |",
        "| :--- | :--- |",
    ]
    for c in data.get("contributors", []):
        rows.append(format_contributor_row(c, repo))
    return "\n".join(rows)


def inject_table_into_readme(readme_path: Path, table_content: str) -> bool:
    if not readme_path.exists():
        print(f"[FAIL] README file not found: {readme_path}")
        return False

    content = readme_path.read_text(encoding="utf-8")

    if START_MARKER in content and END_MARKER in content:
        pattern = re.compile(
            re.escape(START_MARKER) + r".*?" + re.escape(END_MARKER),
            re.DOTALL,
        )
        # A function replacement keeps the table literal: issue titles are user
        # written and a backslash in one used to abort the whole README sync.
        replacement = f"{START_MARKER}\n{table_content}\n{END_MARKER}"
        new_content = pattern.sub(lambda _match: replacement, content)
    else:
        # Fallback: locate ## Credits & Contributors and wrap existing table
        credits_pattern = re.compile(
            r"(##\s*[^\n]*Credits & Contributors[^\n]*\n\n)(\| Contributor \| Role & Contributions \|.*?\n\n)",
            re.DOTALL,
        )
        if not credits_pattern.search(content):
            print("[FAIL] Could not find Credits & Contributors section in README.md")
            return False
        block = f"{START_MARKER}\n{table_content}\n{END_MARKER}\n\n"
        new_content = credits_pattern.sub(lambda m: m.group(1) + block, content)

    if content != new_content:
        readme_path.write_text(new_content, encoding="utf-8")
        print(f"[SYNC] Updated Credits & Contributors in {readme_path.name}")
        return True

    print(f"[OK] {readme_path.name} is already up to date.")
    return True


def sanitize_issue_title(title: str) -> str:
    clean = re.sub(r"^(feat|feature)(\([^)]+\))?:\s*", "", title, flags=re.IGNORECASE).strip()
    clean = clean.rstrip(".")
    if clean and clean[0].islower():
        clean = clean[0].upper() + clean[1:]
    # Titles land inside a markdown table cell, so a pipe would split the row.
    return clean.replace("|", "\\|")


def collect_credited_and_ignored_issues(data: dict) -> set:
    known = set()
    for c in data.get("contributors", []):
        for item in c.get("contributions", []):
            if "issue" in item:
                known.add(item["issue"])

    for item in data.get("ignoredIssues", []):
        if isinstance(item, int):
            known.add(item)
        elif isinstance(item, dict) and "issue" in item:
            known.add(item["issue"])

    return known


def add_or_update_contributor(data: dict, username: str, title: str, issue_num: int) -> None:
    contributors = data.setdefault("contributors", [])
    target = next((c for c in contributors if c.get("username") == username), None)

    if target is None:
        target = {
            "username": username,
            "contributions": [],
        }
        contributors.append(target)

    contributions = target.setdefault("contributions", [])
    if any(item.get("issue") == issue_num for item in contributions):
        return

    contributions.append({"title": title, "issue": issue_num})
    contributions.sort(key=lambda x: x.get("issue", 0))


def is_qualifying_feature_issue(issue: dict) -> bool:
    if issue.get("pull_request") is not None:
        return False
    title = issue.get("title", "")
    labels = [l.get("name", "").lower() for l in issue.get("labels", [])]
    return title.lower().startswith("feat") or any(
        l in ["feature", "enhancement"] for l in labels
    )


def fetch_page_issues(repo: str, page: int) -> list[dict]:
    endpoint = f"repos/{repo}/issues?state=closed&type=issues&limit=50&page={page}"
    try:
        res = request_json(endpoint)
        return res if isinstance(res, list) else []
    except Exception as exc:
        print(f"[WARN] Failed to fetch page {page} of issues: {exc}")
        return []


def filter_page_features(page_issues: list[dict]) -> list[dict]:
    return [i for i in page_issues if is_qualifying_feature_issue(i)]


def fetch_completed_feature_requests(repo: str) -> list:
    candidates = []
    for page in range(1, 6):
        page_issues = fetch_page_issues(repo, page)
        if not page_issues:
            break
        candidates.extend(filter_page_features(page_issues))
        if len(page_issues) < 50:
            break
    return candidates


def run_audit(data: dict, repo: str) -> list:
    server = server_url_from_env()
    print(f"[AUDIT] Checking closed issues on {server}...")
    completed_features = fetch_completed_feature_requests(repo)
    known = collect_credited_and_ignored_issues(data)

    uncredited = []
    for issue in completed_features:
        num = issue["number"]
        if num not in known:
            uncredited.append(issue)

    if not uncredited:
        print("[AUDIT] All completed feature requests are credited or accounted for.")
        return []

    print(f"[AUDIT] Found {len(uncredited)} uncredited implemented feature request(s):")
    for u in uncredited:
        print(f"  • #{u['number']} by @{u['user']['login']}: \"{u['title']}\"")

    return uncredited


def main() -> None:
    repo_root = Path(__file__).resolve().parent.parent.parent
    default_json = repo_root / ".github" / "contributors.json"
    default_readme = repo_root / "README.md"

    parser = argparse.ArgumentParser(description="Synchronize contributors and credits.")
    parser.add_argument("--repo", default=None, help="Repository slug (owner/name); defaults to the git origin remote")
    parser.add_argument("--data", type=Path, default=default_json, help="Path to contributors.json")
    parser.add_argument("--readme", type=Path, default=default_readme, help="Path to README.md")
    parser.add_argument("--audit", action="store_true", help="Audit for uncredited feature requests")
    parser.add_argument("--check", action="store_true", help="Verify README table matches contributors.json without modifying files")
    parser.add_argument("--sync", action="store_true", help="Automatically fetch and sync missing feature requests")
    parser.add_argument("--add-issue", type=int, help="Fetch issue number and add to contributors")
    parser.add_argument("--title", help="Custom title when adding an issue")

    args = parser.parse_args()
    data = load_contributors_data(args.data)
    repo = args.repo or get_default_repo()

    if args.add_issue:
        issue = request_json(f"repos/{repo}/issues/{args.add_issue}")
        username = issue["user"]["login"]
        title = args.title or sanitize_issue_title(issue["title"])
        add_or_update_contributor(data, username, title, args.add_issue)
        save_contributors_data(args.data, data)
        print(f"[ADD] Added #{args.add_issue} by @{username} to {args.data.name}")

    elif args.sync:
        uncredited = run_audit(data, repo)
        if uncredited:
            for u in uncredited:
                user = u["user"]["login"]
                title = sanitize_issue_title(u["title"])
                add_or_update_contributor(data, user, title, u["number"])
                print(f"[SYNC] Auto-credited #{u['number']} by @{user}: \"{title}\"")
            save_contributors_data(args.data, data)

    elif args.audit:
        uncredited = run_audit(data, repo)
        if uncredited:
            sys.exit(1)
        return

    elif args.check:
        expected_table = generate_markdown_table(data, repo)
        if not args.readme.exists():
            print(f"[FAIL] README file not found: {args.readme}")
            sys.exit(1)

        content = args.readme.read_text(encoding="utf-8")
        pattern = re.compile(
            re.escape(START_MARKER) + r"(.*?)" + re.escape(END_MARKER),
            re.DOTALL,
        )
        match = pattern.search(content)
        if not match:
            print(f"[FAIL] Missing contributor markers ({START_MARKER} / {END_MARKER}) in {args.readme.name}")
            sys.exit(1)

        current_table = match.group(1).strip()
        expected_table_stripped = expected_table.strip()

        if current_table != expected_table_stripped:
            diff = difflib.unified_diff(
                current_table.splitlines(keepends=True),
                expected_table_stripped.splitlines(keepends=True),
                fromfile=f"{args.readme.name} (current)",
                tofile="contributors.json (expected)",
            )
            print("[FAIL] Contributors table does not match .github/contributors.json:")
            sys.stdout.writelines(diff)
            print("\nPlease update .github/contributors.json (via --add-issue or --sync) and regenerate instead of hand-editing the table.")
            sys.exit(1)

        print("[OK] Contributors table is in sync.")
        return

    table = generate_markdown_table(data, repo)
    inject_table_into_readme(args.readme, table)


if __name__ == "__main__":
    main()
