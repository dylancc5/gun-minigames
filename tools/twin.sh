#!/bin/zsh
# Run two playtests at once, the second from a copy of this folder. Usage: twin.sh "patch br" "patch tdm" [copy folder]
# Six clients at most: check free memory first.
cd "$(dirname "$0")/.."
COPY=${3:-${TMPDIR:-/tmp}/gungames-twin}
export JAVA_HOME=~/Library/Java/JavaVirtualMachines/ms-21.0.8/Contents/Home
./gradlew compileDevJava processResources --console=plain -q || exit 1
mkdir -p run/results "$COPY"
rsync -a --delete --exclude .gradle --exclude build --exclude run/results --exclude screenshots --exclude logs --exclude gungames-logs --exclude 'client*/saves' ./ "$COPY/"
mkdir -p "$COPY/run/clientAlpha/saves" && rsync -a --delete run/clientAlpha/saves/Games "$COPY/run/clientAlpha/saves/"
rm -f "$COPY/run/clientAlpha/saves/Games/session.lock"
for c in "$COPY"/run/client*; do mkdir -p "$c/logs"; touch "$c/logs/debug.log" "$c/harness.out"; done
(cd "$COPY" && ./gradlew compileDevJava processResources --console=plain -q) || exit 1
one() { python3 -I tools/play_${1%% *}.py ${=1#* } > "$OUT/${1// /_}.txt" 2>&1; echo "exit $?" >> "$OUT/${1// /_}.txt"; }
OUT=$PWD/run/results
one "$1" &
(cd "$COPY" && GUNGAMES_PORT_OFFSET=40 GUNGAMES_LOCK=~/.cache/gungames-twin.lock one "$2") &
wait
grep -hE "FAIL|ALL PASSED|Error|crashed" "$OUT/${1// /_}.txt" "$OUT/${2// /_}.txt" | cut -c1-500
