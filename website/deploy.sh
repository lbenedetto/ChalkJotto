#!/usr/bin/env bash
# Deploys website/ to the web server (served at the URL below).
#
#   website/deploy.sh        upload
#   website/deploy.sh -n     dry run: list what would change, upload nothing
#
# - Stamps ?v=<hash of game.js + game.css> into challenge.html in a staging copy,
#   so Cloudflare's cache can't serve a stale script. The repo file is untouched.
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

# Stage real files (rsync -L resolves symlinks); rsync fails on a dangling link
rsync -rLt --exclude='.DS_Store' --exclude='deploy.sh' --exclude='.deploy.env' --exclude='deploy.env.example' "$SRC/" "$STAGE/"

VERSION="$(cat "$STAGE/challenge/game.js" "$STAGE/challenge/game.css" | shasum | cut -c1-8)"
sed -E "s/(game\.(js|css))\?v=[0-9A-Za-z]+/\1?v=$VERSION/g" "$STAGE/challenge.html" > "$STAGE/challenge.html.new"
mv "$STAGE/challenge.html.new" "$STAGE/challenge.html"
echo "Asset version: $VERSION"

RSYNC=(rsync -rzti ${DRY[@]+"${DRY[@]}"})
"${RSYNC[@]}" --exclude='/challenge/' "$STAGE/" "$DEPLOY_HOST:$DEPLOY_DIR/"
"${RSYNC[@]}" --delete "$STAGE/challenge/" "$DEPLOY_HOST:$DEPLOY_DIR/challenge/"

if [[ ${#DRY[@]} -gt 0 ]]; then
    echo "Dry run, nothing uploaded."
    exit 0
fi

# Smoke test
for p in challenge.html challenge/game.js challenge/game.css; do
    code="$(curl -s -o /dev/null -w '%{http_code}' "$DEPLOY_URL/$p?v=$VERSION")"
    echo "$code $DEPLOY_URL/$p"
    [[ "$code" == 200 ]] || exit 1
done
curl -s "$DEPLOY_URL/challenge.html" | grep -q "v=$VERSION" && echo "Live page uses v=$VERSION" \
    || echo "Warning: live page doesn't show v=$VERSION yet (Cloudflare may be rewriting or caching it)"
