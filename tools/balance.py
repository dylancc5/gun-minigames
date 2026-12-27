#!/usr/bin/env python3
"""Rank guns and maps from match logs. "Hard to find people" is how long a player goes, on average, without an enemy on screen. Usage: balance.py [logs folder] [--mode gun_game] [--min 5]"""
import argparse, collections, json, pathlib
PRISM = pathlib.Path.home() / "Library/Application Support/PrismLauncher/instances/Gun Minigames/minecraft/gungames-logs"
RENAMED = {"SOLO_DEATHMATCH": "FREE_FOR_ALL", "KILL_TAGS": "KILL_CONFIRM"}
ap = argparse.ArgumentParser()
ap.add_argument("folder", nargs="?", type=pathlib.Path, default=PRISM)
ap.add_argument("--mode")
ap.add_argument("--min", type=int, default=5, help="shots fired before a gun is judged")
a = ap.parse_args()
guns = collections.defaultdict(collections.Counter)
waits = collections.defaultdict(lambda: collections.defaultdict(list))
delays = collections.defaultdict(lambda: collections.defaultdict(list))
starts, between = collections.Counter(), []
modes, wins, twists, dist, reach = *(collections.Counter() for _ in range(3)), *(collections.defaultdict(list) for _ in range(2))
for f in sorted(a.folder.glob("*.jsonl")):
    rows = [json.loads(l) for l in f.read_text().splitlines()]
    head = rows[0]; head["mode"] = RENAMED.get(head["mode"], head["mode"])
    if a.mode and head["mode"].lower() != a.mode.lower(): continue
    modes[head["mode"]] += 1
    if "twist" in head: twists[head["twist"]] += 1
    if "via" in head: starts[head["via"].lower()] += 1
    if "wait" in head: between.append(head["wait"])
    winners = set(rows[-1].get("winners", []))
    wins.update(winners)
    for r in rows:
        if r["event"] == "search":
            for kind in ("unseen", "quiet"): waits[head["arena"]][kind] += [s for w in r[kind].values() for s in w]
        elif r["event"] == "delay":
            for kind in ("typical", "worst"):
                for who, ms in r[kind].items(): delays[who][kind].append(ms)
        elif r["event"] == "gun":
            guns[r["gun"]].update({k: r[k] for k in ("offered", "shots", "hits", "kills", "damage")})
        elif r["event"] == "kill" and r["weapon"] and r["weapon"] != "melee":
            g = guns[r["weapon"]]
            g["headshots"] += r["headshot"]
            g["winner_kills"] += r["killer"] in winners
            dist[r["weapon"]].append(r["distance"])
            reach[head["arena"]].append(r["distance"])
print("matches:", dict(modes) or "none", "| wins:", dict(wins), "| twists:", dict(twists))
if starts: print("started from:", dict(starts), "| typical wait between matches:", f"{sorted(between)[len(between) // 2]} s" if between else "none yet")
if waits:
    mean = lambda w: sum(w) / len(w) if w else 0
    print(f"\n{'hard to find people':22}{'seconds':>8}{'worst 10%':>11}{'between fights':>16}{'typical kill':>14}")
    for arena, w in sorted(waits.items(), key=lambda x: -mean(x[1]["unseen"])):
        u = sorted(w["unseen"]); print(f"{arena:22}{mean(u):8.1f}{u[int(len(u) * .9)] if u else 0:11}{mean(w['quiet']):16.1f}{sorted(reach[arena] or [0])[len(reach[arena]) // 2]:12.1f} m")
if delays:
    print(f"\n{'delay':22}{'typical ms':>12}{'worst ms':>10}{'matches':>9}")
    for who, d in sorted(delays.items(), key=lambda x: -max(x[1]["worst"])): print(f"{who:22}{sorted(d['typical'])[len(d['typical']) // 2]:12}{max(d['worst']):10}{len(d['typical']):9}")
used = {g: c for g, c in guns.items() if c["shots"] >= a.min}
rate = lambda c: c["damage"] / c["shots"]
if used:
    mean = sum(c["damage"] for c in used.values()) / sum(c["shots"] for c in used.values())
    print(f"\n{'gun':28}{'kills':>6}{'shots':>7}{'hit%':>6}{'dmg/shot':>9}{'head%':>7}{'range':>7}{'win%':>6}")
    for g, c in sorted(used.items(), key=lambda x: -rate(x[1])):
        k = c["kills"]
        flag = "  strong" if rate(c) > 2 * mean else "  weak" if rate(c) < mean / 2 else ""
        print(f"{g:28}{k:6}{c['shots']:7}{100*c['hits']//c['shots']:6}{rate(c):9.2f}{100*c['headshots']//k if k else 0:7}"
              f"{sum(dist[g])/len(dist[g]) if dist[g] else 0:7.0f}{100*c['winner_kills']//k if k else 0:6}{flag}")
ignored = [g for g, c in guns.items() if c["offered"] >= 3 and c["shots"] == 0]
if ignored: print("\noffered 3+ times, never fired:", ", ".join(sorted(ignored)))
