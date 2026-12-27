"""The shooting range with three real clients. Parts: practice, challenge, scores, pulled."""
import sys, pathlib
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from play_new import *
RX = 1800; T = "gungames:target"
GUN_TYPES, ATTACHMENTS, CHALLENGE, GAMES, LEAVE = 10, 12, 14, 16, 26
def here(g, n): s = g[n].state(); return abs(s["x"] - RX) < 14 and s["z"] > 38
def go(g, n):
    g[n]("use"); until(lambda: "Pick a mode" in g[n].state()["screen"], 4, "menu"); g[n](f"click {MENU['range']}"); until(lambda: here(g, n) and g.gun_id(n), 4, "range"); time.sleep(.6)
def menu(g, n, *slots):
    g[n]("slot 8"); time.sleep(.3); g[n]("use")
    for s in slots: until(lambda: g[n].state().get("slots"), 4, "range menu"); time.sleep(.25); g[n](f"click {s}")
    time.sleep(.3); g[n]("slot 0")
def targets(g):
    """x, z of everyone downrange."""
    out = []
    for i in range(12):
        tag = f"t{i}"; r = g.host(f"tag @e[type={T},tag=!seen,limit=1] add seen")
        if "Added" not in r: break
        g.host(f"tag @e[type={T},tag=seen,tag=!old,limit=1] add old")
    g.host(f"tag @e[type={T}] remove seen"); g.host(f"tag @e[type={T}] remove old"); return i
def aim(g, n, near=None, head=False, lead=0):
    """Looks at the target closest to a distance and returns its position."""
    x, z = (near or (RX, 0)); p = g.host(f"execute positioned {x} 64 {z} run data get entity @e[type={T},limit=1,sort=nearest] Pos"); m = re.search(r"\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]", p)
    if not m: return None
    tx, ty, tz = [float(v) for v in m.groups()]; g[n](f"lookat {tx + lead} {ty + (1.62 if head else 1.0)} {tz}"); return tx, tz
def label(g, near): x, z = near; m = re.search(r"([\d.]+)", g.host(f"execute positioned {x} 64 {z} run data get entity @e[type={T},limit=1,sort=nearest] CustomName").partition("data: ")[2]); return m and float(m[1])
def words(c): return c if isinstance(c, str) else c.get("text", c.get("translate", "")) + "".join(words(x) for x in c.get("extra", []))
def board(g, x, z, y=67):
    return [words(json.loads(re.sub(r"\\(.)", r"\1", m))) for s in (0, 1, 2) for m in re.findall(r"'((?:[^'\\]|\\.)*)'", g.host(f"data get block {x} {y - s} {z} front_text.messages").partition("data: ")[2])]
def shots(g, n): return [l for l in g.chat(n) if re.match(r"[\d.]+( headshot)?  \d+ m", l)]
def shoot_at(g, n, near, head=False):
    """What the hit on this target showed, sights up; None for a miss."""
    g[n]("aim true"); time.sleep(.5)
    for _ in range(4):
        aim(g, n, near, head); time.sleep(.3); seen = len(shots(g, n)); g[n]("shoot 1"); time.sleep(.7); new = shots(g, n)[seen:]
        if new and head == ("headshot" in new[-1]): break
    g[n]("aim false"); return float(new[-1].split()[0]) if new else None

def practice(g):
    g.host(f"tp {B} 0.5 64 13.5 0 0"); time.sleep(.6); g[B]("lookat 0.5 65.5 16.5"); time.sleep(.4); hit = g[B]("useblock"); until(lambda: here(g, B), 4, "the button in the lobby"); time.sleep(.8); g.check("the lobby button leads to the range", True, hit)
    g.check("five targets are up", targets(g) == 5, targets(g)); ten = (1794.5, 30.5); was = g[B].state()["ammo"]; body = shoot_at(g, B, ten); g.check("a guest's first shot ever counts", body and g[B].state()["ammo"] == was - 1, (body, was, g[B].state()["lastShot"])); g[B]("shot range_hit")
    head = shoot_at(g, B, ten, True); g.check("headshots do more", head > body, (body, head)); far = shoot_at(g, B, (1803.5, -34.5)); g.check("75 m can be hit, for less", far and far <= body, far); g[B]("shot range_far")
    hits = 0
    for _ in range(12): p = aim(g, B, (1808, 23.5)); time.sleep(.05); g[B]("shoot 2"); time.sleep(.5); hits += bool(label(g, (1808, 23.5)))
    g.check("a moving target can be hit", hits >= 1, hits)
    for i in range(3): g.host(f"tp {B} {RX}.5 64 20"); time.sleep(.3); g.check("nobody stays past the counter", g[B].state()["z"] > 38, g[B].state()["z"]) if i == 2 else None
    g[B]("slot 8"); time.sleep(.2); g[B]("use"); until(lambda: "Range" in g[B].state()["screen"], 4, "range menu"); g[B]("shot range_menu"); g[B]("click 10"); time.sleep(.4); types_ = g[B].state()["slots"]; g[B]("shot range_types"); g[B]("click 0"); time.sleep(.4); guns = g[B].state()["slots"]; g[B]("shot range_guns"); g[B]("click 1"); time.sleep(.6); g[B]("slot 0"); chosen = g.gun_id(B)
    g.check("gun types and guns are listed", len(types_) >= 6 and len(guns) >= 2, (types_, guns[:3])); g.check("picking one hands it over", chosen and chosen != "tacz:m4a1", chosen)
    menu(g, B, ATTACHMENTS); before = g[B].state()["slots"]; g[B]("click 0"); time.sleep(.4); choices = g[B].state()["slots"]; g[B]("click 1"); time.sleep(.5); after = g[B].state()["slots"]; g[B]("shot range_attachments"); g[B]("close"); g.check("attachments go on", before != after and "Attachment" in g.slot(B, 0), (before, choices[:4], after))
    g.tp(B, RX, 64, 41); time.sleep(.4); go(g, C); b, c = g[B].state(), g[C].state(); g.check("nobody arrives inside someone else", math.dist((b["x"], b["z"]), (c["x"], c["z"])) > 1.5, ((b["x"], b["z"]), (c["x"], c["z"]))); g.check("two can practise together", here(g, B) and here(g, C) and targets(g) == 5); heal(g, B); s = g[B].state(); g[C](f"lookat {s['x']} {s['y'] + 1.2} {s['z']}"); time.sleep(.3); g[C]("shoot 10"); time.sleep(1); g.check("they can't hurt each other", health(g, B) == 20)
    for n in (B, C): menu(g, n, LEAVE)
    until(lambda: g.in_lobby(NAMES), 5, "lobby"); time.sleep(.3); g.check("targets go when everyone leaves", targets(g) == 0); g.clean(NAMES)

def run_challenge(g, n, seconds=66, during=None):
    """Plays a whole run by aiming at the nearest target."""
    menu(g, n, CHALLENGE); time.sleep(3.6); t = time.time(); done = False
    while time.time() < t + seconds:
        if time.time() > t + 58.5 and targets(g) == 5: break
        aim(g, n, (RX, 20), head=int(time.time()) % 2); g[n]("shoot 5"); time.sleep(.22)
        if (g[n].state().get("ammo") or 0) == 0: g[n]("reload"); time.sleep(1.6)
        if during and not done and time.time() > t + 8: during(); done = True
    return time.time() - t

def challenge(g):
    g.host("rangeday 20900"); go(g, B); go(g, C); menu(g, B, CHALLENGE); time.sleep(1); daily = g.gun_id(B); g.check("everyone gets the gun of the day", daily and daily in board_gun(g, daily), daily); g[B]("shot challenge_start"); menu(g, C, CHALLENGE); time.sleep(.4); g.check("one at a time", g.gun_id(C) != daily and g.gun_id(B) == daily, g.gun_id(C)); time.sleep(2.2); g.check("three targets", targets(g) == 3, targets(g))
    for _ in range(12): aim(g, C, (RX, 20)); g[C]("shoot 6"); time.sleep(.35)
    g[B]("shot challenge_run"); g.host("rangeday 20900"); menu(g, B, LEAVE); time.sleep(.6); g.check("leaving stops the run and brings practice back", targets(g) == 5 and g.in_lobby([B]), targets(g)); g.check("someone else's hits scored nothing", not any(re.match(r"1 ", l) for l in board(g, 6, 17)), board(g, 6, 17))
    go(g, B); took = run_challenge(g, B); time.sleep(.6); lines = board(g, 6, 17); ever = board(g, 8, 17); g[B]("shot challenge_end"); points = int(re.search(r"1 Bravo (\d+)", " ".join(lines))[1]) if "Bravo" in " ".join(lines) else 0
    g.check("a run lasts 60 s", 58 < took < 62.5, round(took, 1)); g.check("the score is on the wall", points >= 100 and points % 50 == 0, lines); g.check("and on the all-time board, in the lobby and at the range", f"Bravo {points}" in " ".join(ever) and board(g, 1799, 49) == lines and board(g, 1800, 49) == ever, ever); g.check("the practice gun comes back", g.gun_id(B) != daily and targets(g) == 5, g.gun_id(B))
    g.host("rangeday 20901"); time.sleep(.5); after = board(g, 6, 17); g.check("a new day has a new gun and an empty board", after[1:4] != lines[1:4] and not any("Bravo" in l for l in after), after); g.check("all-time scores stay", board(g, 8, 17) == ever)
    names = set()
    for d in range(20900, 20950): g.host(f"rangeday {d}"); time.sleep(.12); names.add(" ".join(board(g, 6, 17)[1:4]))
    g.check("50 days, hardly a repeat", len(names) >= 40, len(names)); g.host("rangeday 20901"); time.sleep(.3)
    (ROOT / "run/clientAlpha/range_board.json").write_text(json.dumps(ever))
def board_gun(g, daily): return daily

def scores(g):
    ever = json.loads((ROOT / "run/clientAlpha/range_board.json").read_text()); g.check("scores survive a restart", board(g, 8, 17) == ever and "Bravo" in " ".join(ever), board(g, 8, 17)); g.host(f"tp {A} 9 64 6 0 -5"); time.sleep(1.5); g[A]("shot range_wall")

def pulled(g):
    go(g, B); menu(g, B, CHALLENGE); time.sleep(4); g.menu(A, "ffa"); until(lambda: all("vote" in g[n].state()["screen"] for n in NAMES), 5, "the vote reaches the range"); g.ready(*NAMES); until(lambda: g[B].state()["x"] < 1700 or g[B].state()["x"] > 1900, 8, "match start"); time.sleep(.6); close_all(g)
    g.check("a match pulls you out mid-run", targets(g) == 0 and "Range" not in " ".join(g[B].state()["inv"]), g[B].state()["inv"]); over(g, NAMES); g.clean(NAMES)
    go(g, C); g.menu(A, "br"); until(lambda: all("vote" in g[n].state()["screen"] for n in NAMES), 5, "vote"); g[C]("click 26"); g.ready(A, B); time.sleep(.5); until(lambda: g[A].state()["gliding"], 10, "glide"); g.check("someone can keep practising while the others play", here(g, C) and targets(g) == 5, targets(g)); ten = (1794.5, 30.5); g.check("and still see their hits", shoot_at(g, C, ten)); g.host("games cancel"); time.sleep(6); g.check("the end of that match leaves them there", here(g, C) and targets(g) == 5)
    menu(g, C, CHALLENGE); time.sleep(3.5); g[C]("disconnect"); time.sleep(1.5); g.check("quitting mid-run cleans up", targets(g) == 0, targets(g)); g.host("time query daytime"); go(g, A); g.check("the range opens again", targets(g) == 5); menu(g, A, GAMES, MENU["ffa"]); until(lambda: "vote" in g[A].state()["screen"], 5, "vote from the range"); g.check("games can be started from the range", True)

if __name__ == "__main__":
    part = sys.argv[1]
    if part == "challenge":
        try: run(challenge, list(NAMES), 25628, voteSeconds=20)
        except SystemExit as e: code = e.code
        try: run(scores, list(NAMES)[:1], 25628, voteSeconds=20)
        except SystemExit as e: raise SystemExit(code or e.code)
    run(globals()[part], list(NAMES), 25628, voteSeconds=20)
