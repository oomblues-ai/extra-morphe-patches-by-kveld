#!/usr/bin/env bash
#
# Publish a release to the self-hosted Forgejo instance.
#
# Usage:
#   scripts/release.sh [semantic-release options]
#
# The Forgejo access token is read from $FORGEJO_TOKEN when set, otherwise
# from $FORGEJO_TOKEN_FILE (default: ~/.config/forgejo/token). It is used as
# FORGEJO_TOKEN to create the release and upload the .mpp.
#
# `package.json` declares the public HTTPS repository so changelog links point
# at git.kvkdns.org. Git operations are rewritten to `origin` (the LAN SSH
# remote), so the release commit and tag are pushed over SSH without embedding
# credentials in a public URL and without depending on the public endpoint.

set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

read_token() {
    if [ -n "${FORGEJO_TOKEN:-}" ]; then
        printf '%s' "$FORGEJO_TOKEN"
        return
    fi

    local token_file="${FORGEJO_TOKEN_FILE:-$HOME/.config/forgejo/token}"
    if [ ! -f "$token_file" ]; then
        echo "[ERROR] Missing Forgejo token file: $token_file" >&2
        echo "[ERROR] Create it with mode 600 or set FORGEJO_TOKEN_FILE." >&2
        return 1
    fi

    tr -d '[:space:]' < "$token_file"
}

if ! TOKEN="$(read_token)" || [ -z "$TOKEN" ]; then
    echo "[ERROR] No Forgejo token available; aborting." >&2
    exit 1
fi

if [ ! -d "$REPO_ROOT/node_modules/semantic-release" ]; then
    echo "[ERROR] semantic-release is not installed in $REPO_ROOT/node_modules." >&2
    echo "[ERROR] Run 'npm ci' in the repository root first." >&2
    exit 1
fi

PUBLIC_URL="$(node -p "require('${REPO_ROOT}/package.json').repository.url")"
ORIGIN_URL="$(git -C "$REPO_ROOT" config --get remote.origin.url)"

export FORGEJO_API_URL="${FORGEJO_API_URL:-https://git.kvkdns.org/api/v1}"
export FORGEJO_TOKEN="$TOKEN"

if [ "$ORIGIN_URL" != "$PUBLIC_URL" ] && [[ "$ORIGIN_URL" == ssh://* || "$ORIGIN_URL" == *@*:* ]]; then
    export GIT_CONFIG_COUNT=1
    export GIT_CONFIG_KEY_0="url.${ORIGIN_URL}.insteadOf"
    export GIT_CONFIG_VALUE_0="$PUBLIC_URL"
    echo "[INFO] Release links: $PUBLIC_URL"
    echo "[INFO] Git transport: $ORIGIN_URL"
fi

cd "$REPO_ROOT"
npx semantic-release --noCi "$@"

MIRROR_ARGS=()
for arg in "$@"; do
    if [ "$arg" = "--dry-run" ] || [ "$arg" = "-d" ]; then
        MIRROR_ARGS+=("--dry-run")
        break
    fi
done

node "${REPO_ROOT}/.github/scripts/mirror-codeberg.js" "${MIRROR_ARGS[@]}"
