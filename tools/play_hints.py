"""Hints that point to where shots came from, with three real clients. Parts: turn, rules, teams, blast, royale, looks."""
import sys, pathlib
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from play_new import *
import play_patch
AK = "tacz:ak47"; QUIET = ',AttachmentMUZZLE:{id:"tacz:attachment",count:1,components:{"minecraft:custom_data":{AttachmentId:"tacz:muzzle_silencer_phantom_s1"}}}'

def hints(g, n):
    keys = ("who", "color", "angle", "strength", "left", "x", "z"); return [dict(zip(keys, [int(v[0]), v[1], *map(float, v[2:])])) for h in g[n]("hints").split(";") if (v := h.split())]
def off(a, b): return abs((a - b + 180) % 360 - 180)
def place(g, n, x, y, z, yaw=None): g.host(f"tp {n} {x} {y} {z}" + ("" if yaw is None else f" {yaw} 0"))
def arm(g, n, gun=AK, extra="", mode="SEMI"): give(g, n, gun, mode, extra); g[n]("slot 0"); time.sleep(1.4)
def true_angle(g, viewer, shooter): v, s = g[viewer].state(), g[shooter].state(); return v, s, math.degrees(math.atan2(s["z"] - v["z"], s["x"] - v["x"])) - 90
def miss(g, n, ticks=1): g[n]("look 0 -89"); time.sleep(.15); g[n](f"shoot {ticks}"); time.sleep(.25)
def hit(g, by, on):
    """Shoots until one lands, sights up. The victim stays hurt, so a hit without a red hint can't pass for a miss."""
    heal(g, on); g[by]("aim true"); time.sleep(.5)
    for _ in range(8):
        s = g[on].state(); g[by](f"lookat {s['x']} {s['y'] + 1.1} {s['z']}"); time.sleep(.2); g[by]("shoot 1"); time.sleep(.3)
        if health(g, on) < 20 or g[on].state()["mode"] != "adventure": break
        time.sleep(.4)
    g[by]("aim false"); return 20 - health(g, on)
def blasts(g): return [tuple(map(float, m)) for m in re.findall(r"BLAST (-?[\d.]+) (-?[\d.]+)", g[A].log.read_text(errors="replace"))]
def quiet(g, *names): until(lambda: not any(hints(g, n) for n in names), 5, "hints run out")
def floor(g, reach):
    x, z = deck(g); g.host(f"forceload add {x - reach} {z - 4} {x + reach} {z + 4}"); time.sleep(.5); g.host(f"fill {x - reach} {DECK - 1} {z - 3} {x + reach} {DECK - 1} {z + 3} smooth_stone"); return x, z

def turn(g):
    start_solo(g); x, z = deck(g); arm(g, A); place(g, C, x - 12, DECK, z - 12); wrong, loose, leaks, exact = [], [], [], []
    for i in range(8):
        a = math.radians(i * 45 + 13); yaw = (i * 100) % 360 - 180; place(g, B, x + .5, DECK, z + .5, yaw); place(g, A, x + .5 + 9 * math.cos(a), DECK, z + .5 + 9 * math.sin(a)); time.sleep(.7); g[B](f"look {yaw} 0"); miss(g, A); h = hints(g, B); v, s, world = true_angle(g, B, A)
        if len(h) != 1 or h[0]["color"] != "white" or off(h[0]["angle"], world - yaw) > 22.6: wrong.append((i, h, world - yaw)); continue
        loose.append(round(off(h[0]["angle"], world - yaw))); d = math.dist((h[0]["x"], h[0]["z"]), (s["x"], s["z"])); leaks += [d] if d < 5000 else []
        before = h[0]["angle"]; g[B](f"look {yaw + 70} 0"); time.sleep(.1); now = hints(g, B); wrong += [] if now and off(now[0]["angle"], before - 70) < 1.5 else [("turning", now)]
        hit(g, A, B); h = hints(g, B); exact.append(h and h[0]["color"] == "red" and off(h[0]["angle"], world - yaw - 70) < 1.5); heal(g, B); g[B]("look 0 0"); quiet(g, B)
    g.check("a miss points the right way from all sides, and slides as you turn", not wrong, wrong); g.check("but only roughly", max(loose) >= 9, loose); g.check("and never carries the shooter's position", not leaks, leaks); g.check("a hit points exactly", all(exact), exact)
    over(g, NAMES)

def rules(g):
    start_solo(g); x, z = floor(g, 75); place(g, B, x + .5, DECK, z + .5, 0); place(g, C, x + 6, DECK, z + 2.5); arm(g, A); arm(g, C); seen = {}
    for d in (15, 35, 57, 64): place(g, A, x + .5 - d, DECK, z + .5); time.sleep(1.2); miss(g, A); h = hints(g, B); seen[d] = h[0]["strength"] if h else 0; quiet(g, B)
    g.check("fades with distance and stops past 60 blocks", seen[15] == 1 and 1 > seen[35] > seen[57] >= .2 and seen[64] == 0, seen)
    hit(g, A, B); h = hints(g, B)
    g.check("a hit from 64 blocks shows red at full strength", h and h[0]["color"] == "red" and h[0]["strength"] == 1, h); heal(g, B); quiet(g, B)
    place(g, A, x - 8, DECK, z + .5); time.sleep(1); miss(g, A); t = time.time(); until(lambda: not hints(g, B), 4, "white ends"); white = time.time() - t + .25; hit(g, A, B); t = time.time(); until(lambda: not hints(g, B), 4, "red ends"); red = time.time() - t + .3; g.check("white lasts 1.5 s, red 2.5 s", 1.2 < white < 1.85 and 2.2 < red < 2.9, (round(white, 2), round(red, 2)))
    heal(g, B); hit(g, A, B); miss(g, A); h = hints(g, B); g.check("another shot doesn't turn red back to white", len(h) == 1 and h[0]["color"] == "red", h); quiet(g, B); g.check("the shooter sees no hint for their own shot", not hints(g, A), hints(g, A))
    miss(g, A); miss(g, C); h = hints(g, B); g.check("two shooters, two hints", len(h) == 2 and len({k["who"] for k in h}) == 2, h); quiet(g, B); arm(g, A, mode="AUTO"); miss(g, A, 16); time.sleep(.5); h = hints(g, B); g.check("automatic fire is one hint", len(h) == 1, h); quiet(g, B)
    arm(g, A, extra=QUIET); g.check("the silencer is on", "silencer" in g.slot(A, 0)); miss(g, A); h = hints(g, B); hit(g, A, B); r = hints(g, B); g.check("silenced: nothing for a miss, red for a hit", not h and r and r[0]["color"] == "red", (h, r)); heal(g, B); quiet(g, B)
    g.host(f"damage {B} 2 minecraft:player_attack by {A}"); g.host(f"damage {B} 2 minecraft:fall"); time.sleep(.3); g.check("knives and falls show nothing", not hints(g, B), hints(g, B)); heal(g, B)
    hit(g, A, B); was = hints(g, B); g.host(f"damage {B} 1000 minecraft:player_attack by {A}"); time.sleep(.5); g.check("dying clears hints", was and not hints(g, B) and g[B]("replay") != "off", (was, hints(g, B))); miss(g, C); g.check("none in the kill cam", not hints(g, B)); until(lambda: g[B]("replay") == "off" and g.gun_id(B), 9, "respawn"); g[B]("close")
    place(g, B, x + .5, DECK, z + .5); time.sleep(1.5); miss(g, C); was = hints(g, B); g.host("games cancel"); until(lambda: g.in_lobby([B]), 9, "lobby"); g.check("the lobby has none", was and not hints(g, B), (was, hints(g, B))); g.clean(NAMES)

def teams(g):
    g.menu(B, "tdm"); time.sleep(.5); g[A](f"click {RED}"); g[B](f"click {BLUE}"); g[C](f"click {BLUE}"); g.ready(*NAMES); until(lambda: g.gun_id(A), 9, "start"); time.sleep(.5); loadout_menus(g); close_all(g); x, z = stage(g); g.check("sides", team(g, B) == team(g, C) != team(g, A), [team(g, n) for n in NAMES]); arm(g, C); miss(g, C); mate, enemy = hints(g, B), hints(g, A)
    g.check("only enemies see a shot", not mate and len(enemy) == 1, (mate, enemy)); over(g, NAMES)
    start_solo(g, "Headshots"); stage(g); arm(g, A, extra=QUIET); hit(g, A, B); landed = len(re.findall(r"GUNHIT \S+ body", g[A].log.read_text(errors="replace"))); g.check("Headshots only: a body shot that does nothing shows nothing", landed and health(g, B) == 20 and not hints(g, B), (landed, health(g, B), hints(g, B))); over(g, NAMES)

def blast(g):
    start_solo(g); x, z = deck(g); place(g, A, x + .5 - 11, DECK, z + .5); place(g, B, x + .5, DECK, z + .5, 0); place(g, C, x + 12, DECK, z - 12); arm(g, A, "tacz:rpg7"); g[A](f"lookat {x + 2} {DECK - .5} {z + 3}"); g[A]("aim true"); time.sleep(1); g[A]("shoot 2"); time.sleep(.9); g[A]("aim false"); h = [k for k in hints(g, B) if k["color"] == "red"]; hurt_ = 20 - health(g, B)
    g.check("a blast points to where it went off", h and hurt_ > 0 and math.dist((h[0]["x"], h[0]["z"]), blasts(g)[-1]) < .1 and math.dist(blasts(g)[-1], (x + .5 - 11, z + .5)) > 6, (h, blasts(g), hurt_)); g.check("the shooter sees nothing", not hints(g, A))
    heal(g, B); quiet(g, B); place(g, B, x + 12, DECK, z + 12); arm(g, A, "tacz:rpg7"); g[A](f"look -90 60"); time.sleep(.3); was = len(blasts(g)); g[A]("shoot 2"); time.sleep(.9); g.check("your own rocket shows nothing", len(blasts(g)) > was and not hints(g, A), (health(g, A), hints(g, A), blasts(g))); over(g, NAMES)

def royale(g):
    land(g); circle = events(g, "storm")[-1]["circles"][0]; big = next(c for c in events(g, "loot")[-1]["chests"] if any("heart_of_the_sea" in i for i in c["items"])); play_patch.loot(g, B, big["pos"], "Big Shield")
    slot = next(s.split("=")[0] for s in g[B].state()["inv"] if "Big Shield" in s); g[B]("slot " + slot); g[B]("look 0 0"); time.sleep(.4); g[B]("press 58"); time.sleep(3.4); shield = lambda: float(hud(g, B)[2])
    g.host(f"tp {A} {circle['x']} 110 {circle['z']}"); time.sleep(.3); x, z = deck(g); place(g, A, x + .5, DECK, z + .5); place(g, B, x + 6.5, DECK, z + .5, 0); place(g, C, x + .5, DECK, z + 9); time.sleep(1); g.host(f"item replace entity {B} hotbar.3 with air"); arm(g, A); quiet(g, B)
    miss(g, A); g.check("battle royale shows misses too", [h["color"] for h in hints(g, B)] == ["white"], hints(g, B)); heal(g, B); before = shield(); g[A]("aim true"); time.sleep(.5)
    for _ in range(8):
        s = g[B].state(); g[A](f"lookat {s['x']} {s['y'] + 1.1} {s['z']}"); time.sleep(.2); g[A]("shoot 1"); time.sleep(.35)
        if shield() < before: break
    g[A]("aim false"); g.check("a hit the shield takes is red too", before > 0 and shield() < before and health(g, B) == 20 and [h["color"] for h in hints(g, B)] == ["red"], (before, shield(), health(g, B), hints(g, B))); quiet(g, B)
    for cx, cz in ((2902, -98), (3098, -98), (2902, 98), (3098, 98)):
        heal(g, C); place(g, C, cx + .5, g.host(f"games ground {cx} 110 {cz}").strip(), cz + .5); time.sleep(2.3)
        if health(g, C) < 20: break
    g.check("the storm shows nothing", health(g, C) < 20 and not hints(g, C), (health(g, C), hints(g, C)))
    g.host(f"damage {C} 1000 minecraft:player_attack by {A}"); until(lambda: g[C].state()["mode"] == "spectator", 6, "Charlie is out"); time.sleep(3); miss(g, A); g.check("spectators see none", not hints(g, C) and hints(g, B), hints(g, C)); over(g, NAMES)

def looks(g):
    for arena, slot, cond, spots in (("snow", 7, "DAY", ((2500, 22), (2494, 14), (2508, 12))), ("sand", 6, "DAY", ((1600, -20), (1606, -10), (1592, -12))), ("night", 6, "NIGHT", ((1600, -20), (1606, -10), (1592, -12)))):
        g.menu(B, "ffa")
        for n in NAMES: until(lambda: "vote" in g[n].state()["screen"], 5, "vote")
        for n in NAMES: g[n](f"click {slot}")
        g.ready(*NAMES); until(lambda: g.gun_id(A), 9, "start"); time.sleep(.6); close_all(g); g.host("games weather " + cond)
        for n, (x, z) in zip((B, A, C), spots): place(g, n, x + .5, g.host(f"games ground {x} 88 {z}").strip(), z + .5, 0)
        arm(g, B); arm(g, A); arm(g, C); g[B]("look 0 0"); time.sleep(3); miss(g, C); hit(g, A, B); miss(g, C); g[B](f"shot hints_{arena}"); time.sleep(.3)
        if arena == "snow":
            g[B]("size 854 480"); time.sleep(1); quiet(g, B); heal(g, B); hit(g, A, B); miss(g, C); g[B]("shot hints_small"); g[B]("size 1920 1080"); time.sleep(.6)
        if arena == "sand":
            for yaw in (0, 90, 180, 270): heal(g, B); g[B](f"look {yaw} 0"); hit(g, A, B); miss(g, C); g[B](f"shot hints_turn_{yaw}"); time.sleep(.3)
        over(g, NAMES)
def fps(g):
    """The same gunfire twice, silenced without hints and loud with them, so only the hints differ."""
    start_solo(g); stage(g); g[A]("look 0 0"); rates = {"": [], QUIET: []}; count_ = {}
    for extra in (QUIET, "", "", QUIET):
        for n in (B, C): arm(g, n, mode="AUTO", extra=extra); g[n]("look 0 -89")
        for n in (B, C): g[n]("shoot 90")
        time.sleep(1.4); rates[extra] += [int(g[A]("fps")) for _ in range(2) if not time.sleep(1.05)]; count_[extra] = len(hints(g, A)); time.sleep(1.2)
    quiet_, loud = (1000 * len(r) / sum(r) for r in (rates[QUIET], rates[""])); g.check("two hints cost under 0.8 milliseconds a frame", count_ == {QUIET: 0, "": 2} and min(rates[""]) > 150 and loud - quiet_ < .8, (rates[QUIET], rates[""], round(loud - quiet_, 3), list(count_.values()))); over(g, NAMES)
def uncapped():
    """The viewer's frame cap comes off for the test and goes back on after it."""
    f = ROOT / "run/clientAlpha/options.txt"; old = f.read_text(); f.write_text(re.sub(r"(?m)^(enableVsync|maxFps):.*\n?", "", old).rstrip("\n") + "\nenableVsync:false\nmaxFps:260\n"); return lambda: f.write_text(old)
if __name__ == "__main__":
    restore = uncapped() if sys.argv[1] == "fps" else lambda: None
    try: run(globals()[sys.argv[1]], list(NAMES), 25640, voteSeconds=20, killCamTicks=80, tdmPickTicks=20, comebackEarly=0, comebackLate=0, brStorm=STORM((6, 2, 75), (300, 5, 0)))
    finally: restore()
