#!/bin/zsh
# Rebuild the test server's void world and copy it to the LAN host client.
set -e
cd "$(dirname "$0")/.."
rm -rf run/server/world
cat > run/server/server.properties <<'P'
online-mode=false
server-ip=127.0.0.1
server-port=25599
level-type=minecraft\:flat
generator-settings={"layers"\:[{"block"\:"minecraft\:air","height"\:1}],"biome"\:"minecraft\:plains"}
generate-structures=false
spawn-protection=0
gamemode=adventure
view-distance=8
simulation-distance=6
P
python3 -I tools/server.py --wait 1 "save-all flush" > run/server/fresh.log 2>&1
grep -E 'Built map|/ERROR|Exception' run/server/fresh.log
rm -rf run/clientAlpha/saves/Games && mkdir -p run/clientAlpha/saves && cp -R run/server/world run/clientAlpha/saves/Games && rm -f run/clientAlpha/saves/Games/session.lock
