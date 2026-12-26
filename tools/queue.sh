#!/bin/zsh
# queue.sh <workers> "test a,test b,...": each worker has its own copy and takes the next test when free.
SP=~/.cache/gungames-side; T=${0:A:h}; mkdir -p $SP; Q=$SP/queue.txt; print -l "${(@s:,:)2}" > $Q
work() { while true; do t=$(/usr/bin/lockf -k $Q.lock zsh -c "head -1 $Q; tail -n +2 $Q > $Q.n; mv $Q.n $Q"); [[ -z $t ]] && break; r=~/projects/gun-games/run/results/${t// /_}.txt; rm -f "$r"; $T/side.sh $1 "$t" > $SP/q$1.txt 2>&1; echo "$t: $(grep -hE 'FAILED|ALL PASSED|crashed' $r | tail -1 | cut -c1-400)"; done }
for i in {1..$1}; do work $i & done; wait
