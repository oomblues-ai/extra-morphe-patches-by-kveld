#!/usr/bin/env python3
"""Regenerate the Credits & Contributors table in README.md.

The credits are a manual, historical record kept in .github/contributors.json.
This script only renders that file into README.md and never talks to the issue
tracker: new contributors are credited by name in the release notes for the
version that ships their request.

Usage:
  python3 .github/scripts/sync_contributors.py          # rewrite the README table
  python3 .github/scripts/sync_contributors.py --check  # verify it is in sync
"""

import argparse
import difflib
import json
import re
import sys
from pathlib import Path

START_MARKER = "<!-- CONTRIBUTORS_START -->"
END_MARKER = "<!-- CONTRIBUTORS_END -->"
COLUMNS_PER_ROW = 7


def load_contributors_data(path: Path) -> dict:
    if not path.exists():
        return {"contributors": []}
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def format_avatar(username: str) -> str:
    return (
        f'<a href="https://github.com/{username}">'
        f'<img src="https://github.com/{username}.png" alt="" width="64" height="64" style="border-radius: 50%;" />'
        f"<br /><sub><b>@{username}</b></sub></a>"
    )


def format_contributor_cell(username: str, col_width: str = "14.28%") -> str:
    avatar = format_avatar(username)
    return f'<td align="center" valign="top" width="{col_width}">{avatar}</td>'


def generate_markdown_table(data: dict, cols: int = COLUMNS_PER_ROW) -> str:
    contributors = data.get("contributors", [])
    if not contributors:
        return ""

    width_pct = f"{100 / cols:.2f}%" if cols and (100 % cols != 0) else f"{100 // cols}%"
    cells = [format_contributor_cell(c["username"], width_pct) for c in contributors]

    rows = []
    for i in range(0, len(cells), cols):
        row_cells = cells[i : i + cols]
        rows.append("    <tr>\n      " + "\n      ".join(row_cells) + "\n    </tr>")

    return '<table width="100%">\n  <tbody>\n' + "\n".join(rows) + "\n  </tbody>\n</table>"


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
        # A function replacement keeps the table literal: a backslash in a
        # credit description must not abort the whole README sync.
        replacement = f"{START_MARKER}\n{table_content}\n{END_MARKER}"
        new_content = pattern.sub(lambda _match: replacement, content)
    else:
        # Bootstrap fallback: the markers are absent, so wrap the table that
        # follows the Credits & Contributors heading instead of appending a
        # second copy below it.
        credits_pattern = re.compile(
            r"(##\s*[^\n]*Credits & Contributors[^\n]*\n)(.*?)"
            r"(\| Contributor \| Role & Contributions \|.*?\n\n|<table.*?</table>\n)",
            re.DOTALL,
        )
        match = credits_pattern.search(content)
        if not match:
            print(f"[FAIL] Could not find a Credits & Contributors table in {readme_path.name}")
            return False
        block = f"{START_MARKER}\n{table_content}\n{END_MARKER}\n"
        new_content = (
            content[: match.start()] + match.group(1) + match.group(2) + block + content[match.end() :]
        )

    if content != new_content:
        readme_path.write_text(new_content, encoding="utf-8")
        print(f"[SYNC] Updated Credits & Contributors in {readme_path.name}")
        return True

    print(f"[OK] {readme_path.name} is already up to date.")
    return True


def main() -> None:
    repo_root = Path(__file__).resolve().parent.parent.parent

    parser = argparse.ArgumentParser(description="Regenerate the contributors table.")
    parser.add_argument(
        "--data",
        type=Path,
        default=repo_root / ".github" / "contributors.json",
        help="Path to contributors.json",
    )
    parser.add_argument(
        "--readme",
        type=Path,
        default=repo_root / "README.md",
        help="Path to README.md",
    )
    parser.add_argument(
        "--check",
        action="store_true",
        help="Verify the README table matches contributors.json without writing",
    )
    args = parser.parse_args()

    data = load_contributors_data(args.data)
    expected_table = generate_markdown_table(data)

    if args.check:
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
        if current_table != expected_table.strip():
            diff = difflib.unified_diff(
                current_table.splitlines(keepends=True),
                expected_table.strip().splitlines(keepends=True),
                fromfile=f"{args.readme.name} (current)",
                tofile="contributors.json (expected)",
            )
            print("[FAIL] Contributors table does not match .github/contributors.json:")
            sys.stdout.writelines(diff)
            print("\nRegenerate the table with: python3 .github/scripts/sync_contributors.py")
            sys.exit(1)

        print("[OK] Contributors table is in sync.")
        return

    if not inject_table_into_readme(args.readme, expected_table):
        sys.exit(1)


if __name__ == "__main__":
    main()
