"""What 0.7.1 changed, with three real clients. Parts: flash."""
import sys, pathlib
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from play_new import *

def frames(text): return [(int(t), float(x), float(y), float(z)) for t, x, y, z in (f.split() for f in text.split(";") if f)]
def flash(g):
    """Someone standing still dies and comes back: every frame another player draws them in must be at one of those two places."""
    for mode in ("solo", "gungame", "chamber"):
        begin_with(g, mode); until(lambda: g.gun_id(A), 8, "start"); time.sleep(.5); close_all(g); time.sleep(1.5)
        for again in range(3):
            s = g[B].state(); died = (s["x"], s["y"], s["z"]); g[A]("watch " + B); g[C]("watch " + B); time.sleep(.3)
            g.host(f"damage {B} 1000 minecraft:player_attack by {A}"); time.sleep(6.5); g[B]("close"); time.sleep(.3); s = g[B].state(); back = (s["x"], s["y"], s["z"])
            views = {n: frames(g[n]("watch")) for n in (A, C)}; g.check(f"{mode} {again + 1}: {B} was on screen", max(map(len, views.values())) > 60, {n: len(v) for n, v in views.items()})
            for n, seen in views.items():
                stray = [f for f in seen if min(math.dist(f[1:], died), math.dist(f[1:], back)) > 1.5]
                g.check(f"{mode} {again + 1}: {n} never sees {B} in between", not stray, (len(seen), "frames,", len(stray), "stray:", [f[1:] for f in stray[:6]], "died", died, "back", back))
        over(g, NAMES)

if __name__ == "__main__":
    part = sys.argv[1]
    tune = dict()
    run(globals()[part], list(NAMES), 25628, **{"voteSeconds": 20, **tune.get(part, {})})
