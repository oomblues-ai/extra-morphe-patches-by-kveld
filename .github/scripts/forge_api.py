#!/usr/bin/env python3
"""
Forgejo / Gitea REST API client helper using standard library only.
"""

import json
import os
import urllib.error
import urllib.request
from typing import Any, Optional


def server_url_from_env(server_url: Optional[str] = None) -> str:
    """Resolve the Forgejo server base URL."""
    if server_url:
        return server_url.rstrip("/")
    for key in ("FORGEJO_SERVER_URL", "GITEA_SERVER_URL", "GITHUB_SERVER_URL"):
        val = os.environ.get(key)
        if val:
            return val.rstrip("/")
    return "https://git.kvkdns.org"


def api_base(url: Optional[str] = None) -> str:
    """Resolve the Forgejo / Gitea API v1 base URL."""
    if url:
        return url.rstrip("/")
    for key in ("FORGEJO_API_URL", "GITEA_API_URL"):
        val = os.environ.get(key)
        if val:
            return val.rstrip("/")
    server = os.environ.get("FORGEJO_SERVER_URL")
    if server:
        return f"{server.rstrip('/')}/api/v1"
    return "https://git.kvkdns.org/api/v1"


def token_from_env(token: Optional[str] = None) -> str:
    """Resolve API token from environment variables."""
    if token:
        return token
    for key in ("FORGEJO_TOKEN", "CODEBERG_TOKEN", "GITEA_TOKEN", "GITHUB_TOKEN"):
        val = os.environ.get(key)
        if val:
            return val
    return ""


def resolve_request_url(endpoint_or_url: str, api_url: Optional[str] = None) -> str:
    """Resolve absolute request URL."""
    if endpoint_or_url.startswith(("http://", "https://")):
        return endpoint_or_url
    return f"{api_base(api_url)}/{endpoint_or_url.lstrip('/')}"


def prepare_request(
    endpoint_or_url: str,
    method: str = "GET",
    data: Any = None,
    token: Optional[str] = None,
    api_url: Optional[str] = None,
) -> urllib.request.Request:
    """Build prepared urllib request with headers and payload."""
    url = resolve_request_url(endpoint_or_url, api_url)
    headers = {
        "Accept": "application/json",
        "User-Agent": "Forgejo-API-Client",
    }
    tok = token_from_env(token)
    if tok:
        headers["Authorization"] = f"token {tok}"

    body = None
    if data is not None:
        headers["Content-Type"] = "application/json"
        body = json.dumps(data).encode("utf-8")

    return urllib.request.Request(url, data=body, headers=headers, method=method)


def request_json(
    endpoint_or_url: str,
    method: str = "GET",
    data: Any = None,
    token: Optional[str] = None,
    api_url: Optional[str] = None,
) -> Any:
    """Perform an HTTP request against the Forgejo API and parse JSON output."""
    req = prepare_request(endpoint_or_url, method, data, token, api_url)
    with urllib.request.urlopen(req, timeout=30) as resp:
        content = resp.read().decode("utf-8")
        return json.loads(content) if content else None
