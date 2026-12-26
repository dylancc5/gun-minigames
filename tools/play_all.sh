#!/bin/zsh
# Fresh world, then every playtest, two at a time (six clients). Results in run/results/. Usage: play_all.sh [copy folder]
cd "$(dirname "$0")/.."
COPY=${1:-${TMPDIR:-/tmp}/gungames-twin}
mkdir -p run/results; rm -f run/results/*.txt
./tools/fresh_world.sh > run/results/world.txt 2>&1
python3 -I tools/check_maps.py > run/results/maps.txt 2>&1; echo "exit $?" >> run/results/maps.txt
TESTS=${TESTS:-"br full,br win,br lose,gungame,gungame specials,duel,tdm,patch br,patch comeback,patch gungame,patch tdm,patch duel,move sprint,move slide,modes teams12,modes pick,modes shared,modes fight,modes minimap,replay gungame,replay br,replay duel,replay edge,move switch,new firstshot,new stars,new gungame,new headshots,new vampire,new guards,new supplies,new king,new chamber,range practice,range challenge,range pulled,maps canyon,maps valley,maps duels,signs all,signs wall,hints turn,hints rules,hints teams,hints blast,hints royale,hints fps,net ping,net screen,net news,net private,net public,patch glide"}
for a b in "${(@s:,:)TESTS}"; do
  if [[ -n $b ]]; then ./tools/twin.sh "$a" "$b" "$COPY"
  else python3 -I tools/play_${a%% *}.py ${=${a#* }} > "run/results/${a// /_}.txt" 2>&1; echo "exit $?" >> "run/results/${a// /_}.txt"; fi
done
grep -L "^exit 0" run/results/*.txt | grep -v world.txt
