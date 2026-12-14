#!/usr/bin/env bash
# Serves the website locally.
#
#   website/serve.sh            development: website/public/ as is; edits show on reload, no offline play
#   website/serve.sh -b         built: what deploy.sh would upload, with the service worker and offline play
#   website/serve.sh -p 9000    this port exactly (default: 8000, or the next free one)
#
# With an Android phone connected over adb, it also forwards the port, so the phone can open
# http://localhost:PORT/challenge.html (localhost counts as secure, so the service worker works there too).
set -euo pipefail

SRC="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PORT=8000
PORT_GIVEN=0
BUILT=0
while getopts "bp:" opt; do
    case $opt in
        b) BUILT=1 ;;
        p) PORT="$OPTARG"; PORT_GIVEN=1 ;;
        *) sed -n '2,10p' "$0"; exit 1 ;;
    esac
done

if [[ $BUILT == 1 ]]; then
    echo "Build version: $("$SRC/build.sh" "$SRC/build")"
    ROOT="$SRC/build"
else
    "$SRC/build.sh"
    ROOT="$SRC/public"
fi

busy() { lsof -nP -iTCP:"$1" -sTCP:LISTEN > /dev/null 2>&1; }
if busy "$PORT"; then
    if [[ $PORT_GIVEN == 1 ]]; then
        echo "Port $PORT is in use by:" >&2
        lsof -nP -iTCP:"$PORT" -sTCP:LISTEN >&2
        exit 1
    fi
    while busy "$PORT"; do PORT=$((PORT + 1)); done
fi

if command -v adb > /dev/null && adb get-state > /dev/null 2>&1; then
    adb reverse "tcp:$PORT" "tcp:$PORT" > /dev/null && echo "Android phone: http://localhost:$PORT/challenge.html"
fi
echo "This machine:  http://localhost:$PORT/challenge.html"
echo "Ctrl+C to stop"

# no-store, so a reload always gets the files you just edited
cd "$ROOT"
exec python3 -c '
import http.server, sys
class H(http.server.SimpleHTTPRequestHandler):
    def end_headers(self):
        self.send_header("Cache-Control", "no-store")
        super().end_headers()
http.server.ThreadingHTTPServer(("127.0.0.1", int(sys.argv[1])), H).serve_forever()
' "$PORT"
