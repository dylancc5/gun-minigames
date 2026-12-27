"""Every mode on the 0.5.0 maps with three real clients. Parts: canyon, valley, duels."""
import sys, pathlib
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from play_new import *
SHARED = dict(canyon=("desert_canyon", 1600, "Desert canyon", 41, 41, (-3, 11), (33, -30)), valley=("snowy_valley", 2500, "Snowy valley", 35, 51, (-13, -33), (13, 33)),
              airfield=("airfield", 3500, "Airfield", 37, 51, (30, -44), (-28, 46)), terraces=("rice_terraces", 4000, "Rice terraces", 43, 43, (-30, -30), (30, 30)))

def start_on(g, mode, arena, slot):
    g.menu(B, mode)
    for n in NAMES: until(lambda: "vote" in g[n].state()["screen"], 5, "vote screen")
    spot = next(s.split("=")[0] for s in until(lambda: g[A].state().get("slots"), 5, "maps") if s.split("=")[1].lower().startswith(slot.lower()))
    for n in NAMES: g[n](f"click {spot}")
    g.ready(*NAMES); until(lambda: g.gun_id(A), 9, "start"); time.sleep(.6); close_all(g); time.sleep(.3)
    g.check(f"{mode}: the vote picks the map", events(g, "match")[-1]["arena"] == arena, events(g, "match")[-1]["arena"])
def on_map(g, n, cx, rx, rz): s = g[n].state(); return abs(s["x"] - cx) < rx and abs(s["z"]) < rz and 64 <= s["y"] < 90 and s["ground"]

def shared(g, part):
    arena, cx, slot, rx, rz, near, far = SHARED[part]
    for mode in ("ffa", "tdm", "gungame", "king", "chamber", "confirm"):
        start_on(g, mode, arena, slot); first = [on_map(g, n, cx, rx, rz) for n in NAMES]; end = time.time() + 3
        while time.time() < end and not all(on_map(g, n, cx, rx, rz) for n in NAMES): time.sleep(.2)
        where = [(s["x"] - cx, s["y"], s["z"], s["ground"], s["mode"]) for n in NAMES for s in [g[n].state()]]; g.check(f"{mode}: everyone stands on the map", all(on_map(g, n, cx, rx, rz) for n in NAMES), (first, where)); g[A](f"shot {part}_{mode}")
        if mode == "ffa":
            g[A]("hold map true"); time.sleep(.4); g[A](f"shot {part}_map"); g[A]("hold map false"); seen, off, spots = 0, 0, set()
            g.host(f"tp {A} {cx + near[0]} {g.host(f'games ground {cx + near[0]} 88 {near[1]}').strip()} {near[1]}")
            for _ in range(8):
                g.kill(B, A); time.sleep(.5); until(lambda: g.gun_id(B) and g[B]("replay") == "off" and g[B].state()["health"] == 20, 9, "respawn"); time.sleep(.3); g[B]("close"); s = g[B].state()
                spots.add((round(s["x"]), round(s["z"]))); seen += "yes" in g.host(f"cansee {A} {B}"); off += not on_map(g, B, cx, rx, rz); time.sleep(1.2)
            g.check("nobody respawns in an enemy's view", seen == 0, seen); g.check("in more than one place", len(spots) >= 2 and off == 0, spots)
            put = lambda n, x, z: g.host(f"tp {n} {cx + x} {g.host(f'games ground {cx + x} 88 {z}').strip()} {z}")
            for one, two in [(near, far)] + [((x, -28), (u, v)) for x in (18, 23, 27) for u in (-28, -20, -8, 5, 30) for v in (28, 34)]:
                put(A, *one); put(B, *two); time.sleep(.3)
                if math.dist(one, two) > 50 and "yes" in g.host(f"cansee {A} {B}"): break
            g.tp(C, cx, 85, 0); time.sleep(.8); give(g, A, "tacz:ai_awp", "SEMI"); time.sleep(.4); g[A]("slot 0"); time.sleep(1.5); heal(g, B); a, b = g[A].state(), g[B].state(); d = math.dist((a["x"], a["z"]), (b["x"], b["z"])); hurt_ = False; g[A]("aim true"); time.sleep(.8)
            clear = "yes" in g.host(f"cansee {A} {B}")
            for _ in range(5):
                if g.gun_id(A) != "tacz:ai_awp": give(g, A, "tacz:ai_awp", "SEMI"); time.sleep(2)
                g[A](f"lookat {b['x']} {b['y'] + 1.3} {b['z']}"); time.sleep(.2); g[A]("shoot 1"); time.sleep(1.9)
                if health(g, B) < 20 or g[B]("replay") != "off": hurt_ = True; break
            g[A](f"shot {part}_long"); g[A]("aim false"); g.check(f"a rifle hits across {round(d)} blocks", hurt_ and clear, (clear, health(g, B)))
        over(g, NAMES)
def canyon(g): shared(g, "canyon")
def valley(g): shared(g, "valley")
def airfield(g): shared(g, "airfield")
def terraces(g): shared(g, "terraces")

def duels(g):
    seen = {}
    for _ in range(16):
        g.menu(A, "challenge"); slots = until(lambda: "Challenge" in g[A].state()["screen"] and g[A].state().get("slots"), 5, "picker"); g[A]("click " + next(s.split("=")[0] for s in slots if s.endswith("=" + B))); until(lambda: "challenges you" in g[B].state()["screen"], 5, "invite"); g[B]("click 20"); until(lambda: g.gun_id(A), 8, "duel"); time.sleep(.5)
        arena = events(g, "match")[-1]["arena"]; a, b = g[A].state(), g[B].state()
        if arena not in seen: seen[arena] = ("no" in g.host(f"cansee {A} {B}"), a["y"] == b["y"], round(math.dist((a["x"], a["z"]), (b["x"], b["z"])))); g[A](f"shot duel_{arena}")
        over(g, NAMES)
        if len(seen) == 4: break
    g.check("all four duel maps come up", len(seen) == 4, seen); g.check("fair, hidden starts on each", all(v[0] and v[1] for v in seen.values()), seen)

if __name__ == "__main__": run(globals()[sys.argv[1]], list(NAMES), 25630, voteSeconds=20, twists=False)
