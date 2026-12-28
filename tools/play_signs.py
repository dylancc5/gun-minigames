"""Every gun name and the widest score rows on the score signs, measured with the real font."""
import sys, pathlib
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from play_range import *
def signs(g):
    a = g[A]; width = lambda t: int(a("width " + t)) if t else 0; lines, days = set(), {}
    for d in range(20900, 20975): g.host(f"rangeday {d}"); time.sleep(.1); b = board(g, 6, 17); days[d] = b[1:4]; lines |= set(b)
    g.check("names are names", not any("tacz." in l for l in lines), len(lines)); wide = {l: width(l) for l in lines}; g.check("every line fits a sign", max(wide.values()) <= 90, max(wide.items(), key=lambda x: x[1]))
    cut = sorted(" ".join(n) for n in days.values() if n[2]); g.log("three-line names", sorted(set(cut)))
    rows = ["5 WWWWWWWW 9950", "1 WWWWWWWWW 950"]; g.check("the widest row fits", all(width(r) <= 90 for r in rows), [width(r) for r in rows])
    g.host(f"rangeday {next(d for d, n in days.items() if n[2])}"); time.sleep(.3)
    g.host('data merge block 6 66 17 {front_text:{messages:[\'"1 WWWWWWWW 9950"\',\'"2 SomeLong 1250"\',\'"3 Bravo 900"\',\'"4 Charlie 650"\']}}'); g.host(f"tp {A} 7.5 64 14.5 0 -8"); time.sleep(1.5); a("shot range_signs")

def wall(g):
    """The island spot where a playtest once lost 5 health: right against a wall, and a quarter block away from it."""
    g.menu(B, "br"); g.ready(*NAMES); until(lambda: g[A].state()["gliding"], 8, "glide"); until(lambda: all(not g[n].state()["gliding"] for n in NAMES), 35, "land")
    lost = {}
    for z in (-45.77, -45.4):
        g.host(f"tp {C} 2953.50 69 {z}"); time.sleep(.3); heal(g, C); time.sleep(2); lost[z] = 20 - health(g, C)
    g.log("health lost", lost); g.check("only the wall hurts", lost[-45.77] >= 3 and lost[-45.4] == 0, lost)
if __name__ == "__main__":
    if "wall" in sys.argv: run(wall, list(NAMES), 25634)
    else: run(signs, [A], 25632)
