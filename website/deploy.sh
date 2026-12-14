#!/usr/bin/env bash
# Deploys website/public/ to the web server (served at the URL below).
#
#   website/deploy.sh        upload
#   website/deploy.sh -n     dry run: list what would change, upload nothing
#
# - Builds the site with build.sh into a staging directory and uploads that.
#   The repo files are untouched.
# - challenge/ is mirrored with --delete. Everything else on the server
#   (chalk-jotto.apk, ...) is left alone.
set -euo pipefail

SRC="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CONF="$SRC/.deploy.env"
[[ -f "$CONF" ]] || { echo "Missing $CONF. Copy deploy.env.example to .deploy.env and fill it in." >&2; exit 1; }
# shellcheck source=/dev/null
source "$CONF"
: "${DEPLOY_HOST:?set DEPLOY_HOST in $CONF}" "${DEPLOY_DIR:?set DEPLOY_DIR in $CONF}" "${DEPLOY_URL:?set DEPLOY_URL in $CONF}"

DRY=()
[[ "${1:-}" == "-n" ]] && DRY=(-n)

STAGE="$(mktemp -d)"
trap 'rm -rf "$STAGE"' EXIT

VERSION="$("$SRC/build.sh" "$STAGE")"
echo "Asset version: $VERSION"

RSYNC=(rsync -rzti ${DRY[@]+"${DRY[@]}"})
"${RSYNC[@]}" --exclude='/challenge/' "$STAGE/" "$DEPLOY_HOST:$DEPLOY_DIR/"
"${RSYNC[@]}" --delete "$STAGE/challenge/" "$DEPLOY_HOST:$DEPLOY_DIR/challenge/"

if [[ ${#DRY[@]} -gt 0 ]]; then
    echo "Dry run, nothing uploaded."
    exit 0
fi

# Smoke test
for p in challenge.html challenge-sw.js dm.js challenge/game.js challenge/game.css challenge/files.json challenge/manifest.json; do
    code="$(curl -s -o /dev/null -w '%{http_code}' "$DEPLOY_URL/$p?v=$VERSION")"
    echo "$code $DEPLOY_URL/$p"
    [[ "$code" == 200 ]] || exit 1
done
curl -s "$DEPLOY_URL/challenge.html" | grep -q "v=$VERSION" && echo "Live page uses v=$VERSION" \
    || echo "Warning: live page doesn't show v=$VERSION yet (Cloudflare may be rewriting or caching it)"
