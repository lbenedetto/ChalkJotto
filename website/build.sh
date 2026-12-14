#!/usr/bin/env bash
# Builds the website's derived assets into public/challenge/ (gitignored), and optionally a deployable copy.
# public/ is the site: everything in it is deployed, and nothing outside it is.
#
#   website/build.sh           public/challenge/ in place; public/ can then be served as is for
#                              development (see serve.sh). The service worker caches nothing in this mode.
#   website/build.sh OUT       also write the deployable site to OUT, with offline play working
#
# Derived assets:
# - fonts, images and sounds copied from the app's res/
# - the target word lists from tools/challenge-gen/words/, and guess_only.txt split by length
#   (guess_only_four.txt ... guess_only_seven.txt), so a game downloads only its own length
# - the title logo shrunk from 3522px wide, if cwebp is installed
# - the PWA icons and the favicon (challenge/favicon.png, and public/favicon.ico for the other pages)
#
# OUT also gets challenge/files.json (every file the service worker may cache, with a content
# hash) and the build version stamped into challenge.html and challenge-sw.js.
set -euo pipefail

SRC="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$SRC/.."
RES="$ROOT/app/src/main/res"
WORDS="$ROOT/tools/challenge-gen/words"
PUB="$SRC/public"
C="$PUB/challenge"

# rm first: a leftover symlink would have cp write through into the app's own file.
# -p keeps the source's modification time, so an unchanged file keeps its ETag across deploys
# and caches (Cloudflare's, the browser's) don't download it again.
put() { rm -f "$2"; cp -p "$1" "$2"; }

for f in architects_daughter.ttf chawp.otf; do put "$RES/font/$f" "$C/$f"; done
for f in button_white.webp cap.png chalkboard.jpg divider.png green_chalkboard.webp new_game.webp \
         key_blue.webp key_green.webp key_pink.webp key_red.webp key_white.webp key_yellow.webp; do
    put "$RES/drawable/$f" "$C/$f"
done
for f in pen_click pen_click_down pen_click_up tap; do put "$RES/raw/$f.mp3" "$C/$f.mp3"; done
put "$RES/mipmap-xxxhdpi/ic_launcher.png" "$C/icon_192.png"
put "$RES/mipmap-xhdpi/ic_launcher_round.png" "$C/favicon.png"
# /favicon.ico, for pages without a <link rel="icon"> (the privacy policy): the 48px round icon,
# wrapped as is in an ICO header (ICO files may hold a PNG)
rm -f "$PUB/favicon.ico"
perl -e 'local $/; open my $f, "<", $ARGV[0] or die; binmode $f; my $p = <$f>; binmode STDOUT;
    print pack("vvv", 0, 1, 1), pack("CCCCvvVV", 48, 48, 0, 0, 1, 32, length $p, 22), $p' \
    "$RES/mipmap-mdpi/ic_launcher_round.png" > "$PUB/favicon.ico"
touch -r "$RES/mipmap-mdpi/ic_launcher_round.png" "$PUB/favicon.ico"
put "$ROOT/Art Assets/PlayStoreTemp.png" "$C/icon_512.png"

rm -f "$C/logo_full.webp"
if command -v cwebp > /dev/null; then
    cwebp -quiet -q 85 -resize 1200 0 "$RES/drawable/logo_full.webp" -o "$C/logo_full.webp"
    touch -r "$RES/drawable/logo_full.webp" "$C/logo_full.webp"
else
    echo "cwebp not found, using the full-size logo (brew install webp)" >&2
    cp -p "$RES/drawable/logo_full.webp" "$C/logo_full.webp"
fi

for name in four five six seven; do
    for tier in top middle bottom; do put "$WORDS/${tier}_$name.txt" "$C/${tier}_$name.txt"; done
done
for pair in 4:four 5:five 6:six 7:seven; do
    rm -f "$C/guess_only_${pair#*:}.txt"
    awk -v n="${pair%%:*}" 'length($0) == n' "$WORDS/guess_only.txt" > "$C/guess_only_${pair#*:}.txt"
    touch -r "$WORDS/guess_only.txt" "$C/guess_only_${pair#*:}.txt"
done

[[ $# -ge 1 ]] || exit 0

OUT="$1"
rm -rf "$OUT"
mkdir -p "$OUT"
rsync -rt --exclude='.DS_Store' "$PUB/" "$OUT/"

hash() { shasum "$1" | cut -c1-8; }

# game.js asks for each word list, sound and the logo by its own hash, so a deploy only
# makes browsers download the ones that changed
HASHES="$(cd "$OUT/challenge" && for f in *.txt *.mp3 logo_full.webp; do printf '"%s":"%s",' "$f" "$(hash "$f")"; done)"
sed -E "s|^( *)const FILE_HASHES = \{\};|\1const FILE_HASHES = {${HASHES%,}};|" "$OUT/challenge/game.js" > "$OUT/challenge/game.js.new"
mv "$OUT/challenge/game.js.new" "$OUT/challenge/game.js"
grep -q 'const FILE_HASHES = {"' "$OUT/challenge/game.js" || { echo "Couldn't stamp game.js" >&2; exit 1; }
# The service worker gets a fresh copy of exactly the files whose hash changed
{
    echo '{'
    first=1
    for f in challenge.html $(cd "$OUT" && find challenge -type f ! -name files.json | sort); do
        [[ $first == 1 ]] || echo ','
        first=0
        printf '  "%s": "%s"' "$f" "$(hash "$OUT/$f")"
    done
    echo
    echo '}'
} > "$OUT/challenge/files.json"
VERSION="$(hash "$OUT/challenge/files.json")"

# ?v= keeps Cloudflare from serving a stale script, stylesheet, service worker or file list
sed -E "s/\?v=[0-9A-Za-z]+/?v=$VERSION/g" "$OUT/challenge.html" > "$OUT/challenge.html.new"
mv "$OUT/challenge.html.new" "$OUT/challenge.html"
sed -E "s/^const VERSION = \"[^\"]*\";/const VERSION = \"$VERSION\";/" "$OUT/challenge-sw.js" > "$OUT/challenge-sw.js.new"
mv "$OUT/challenge-sw.js.new" "$OUT/challenge-sw.js"
grep -q "const VERSION = \"$VERSION\";" "$OUT/challenge-sw.js" || { echo "Couldn't stamp challenge-sw.js" >&2; exit 1; }

echo "$VERSION"
