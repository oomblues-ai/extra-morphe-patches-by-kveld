#!/usr/bin/env python3
"""
Shared helper for resolving repository slug and current branch from git.
"""

import re
import subprocess


def git_remote_slug(cwd=None) -> str:
    cmd = ["git", "config", "--get", "remote.origin.url"]
    try:
        res = subprocess.run(
            cmd,
            cwd=cwd,
            capture_output=True,
            text=True,
            check=True,
        )
    except subprocess.CalledProcessError as exc:
        raise RuntimeError(f"git config --get remote.origin.url failed: {exc}") from exc

    url = res.stdout.strip()
    clean = re.sub(r"\.git$", "", url.rstrip("/"))
    match = re.search(r"[:/]([^/:]+/[^/:]+)$", clean)
    if not match:
        raise RuntimeError(
            f"git config --get remote.origin.url failed: cannot parse owner/repo from '{url}'"
        )
    return match.group(1)


def current_branch(cwd=None) -> str:
    cmd = ["git", "rev-parse", "--abbrev-ref", "HEAD"]
    try:
        res = subprocess.run(
            cmd,
            cwd=cwd,
            capture_output=True,
            text=True,
            check=True,
        )
    except subprocess.CalledProcessError as exc:
        raise RuntimeError(f"git rev-parse --abbrev-ref HEAD failed: {exc}") from exc

    branch = res.stdout.strip()
    if not branch or branch == "HEAD":
        raise RuntimeError(
            f"git rev-parse --abbrev-ref HEAD failed: detached HEAD or empty branch ('{branch}')"
        )
    return branch
