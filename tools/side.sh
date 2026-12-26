#!/bin/zsh
# side.sh <n> "replay gungame": copies the project to its own folder and runs one playtest there.
cd ~/projects/gun-games; N=$1; COPY=~/.cache/gungames-side/twin$N; export JAVA_HOME=~/Library/Java/JavaVirtualMachines/ms-21.0.8/Contents/Home
mkdir -p "$COPY/run/clientAlpha/saves" run/results
rsync -a --delete --exclude .gradle --exclude build --exclude run/results --exclude screenshots --exclude logs --exclude gungames-logs --exclude 'client*/saves' ./ "$COPY/"
rsync -a --delete run/clientAlpha/saves/Games "$COPY/run/clientAlpha/saves/"; rm -f "$COPY/run/clientAlpha/saves/Games/session.lock"
for c in "$COPY"/run/client*; do mkdir -p "$c/logs"; touch "$c/logs/debug.log" "$c/harness.out"; done
cd "$COPY" && ./gradlew compileDevJava processResources --console=plain -q || exit 1
OUT=~/projects/gun-games/run/results/${2// /_}.txt
GUNGAMES_PORT_OFFSET=$((N*40)) GUNGAMES_LOCK=~/.cache/gungames-twin$N.lock python3 -I tools/play_${2%% *}.py ${=2#* } > $OUT 2>&1
echo "exit $?" >> $OUT; cut -c1-420 $OUT
