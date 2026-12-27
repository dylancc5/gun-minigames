"""What 0.7.1 changed, with three real clients. Parts: flash, vote, melee, explosives, gadgets, duels, loot."""
import collections, sys, pathlib
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from play_new import *

def frames(text): return [(int(t), float(x), float(y), float(z)) for t, x, y, z in (f.split() for f in text.split(";") if f)]
def flash(g):
    """Someone standing still dies and comes back: every frame another player draws them in must be at one of those two places."""
    for mode in ("ffa", "gungame", "chamber"):
        begin_with(g, mode); until(lambda: g.gun_id(A), 8, "start"); time.sleep(.5); close_all(g); time.sleep(1.5)
        for again in range(3):
            s = g[B].state(); died = (s["x"], s["y"], s["z"]); g[A]("watch " + B); g[C]("watch " + B); time.sleep(.3)
            g.kill(B, A); time.sleep(6.5); g[B]("close"); time.sleep(.3); s = g[B].state(); back = (s["x"], s["y"], s["z"])
            views = {n: frames(g[n]("watch")) for n in (A, C)}; g.check(f"{mode} {again + 1}: {B} was on screen", max(map(len, views.values())) > 60, {n: len(v) for n, v in views.items()})
            for n, seen in views.items():
                stray = [f for f in seen if min(math.dist(f[1:], died), math.dist(f[1:], back)) > 1.5]
                g.check(f"{mode} {again + 1}: {n} never sees {B} in between", not stray, (len(seen), "frames,", len(stray), "stray:", [f[1:] for f in stray[:6]], "died", died, "back", back))
        over(g, NAMES)

HANDS = {"minecraft:wooden_sword", "minecraft:stone_sword", "minecraft:iron_sword", "minecraft:diamond_sword", "minecraft:netherite_sword"}
LAUNCHERS = {"tacz:rpg7", "tacz:m320"}
def has(g, n, what): return next((int(i.split(" x")[-1]) for i in g[n].state()["inv"] if i.split("=")[1].startswith(what)), 0)
def twists(g, n): return [s.split("=")[1].split("  ")[0] for s in g[n].state()["slots"] if 9 <= int(s.split("=")[0]) < 18]
def in_vote(g, n): return "vote" in g[n].state()["screen"]
def loadout(g, n, row):
    until(lambda: "Loadout" in g[n].state()["screen"], 8, "loadouts"); g[n](f"click {10 + 2 * row}"); time.sleep(.3)
def die(g, victim, by, row=None):
    """Killed, then back in, picking a loadout on the way."""
    g.kill(victim, by); time.sleep(3)
    if row is not None: loadout(g, victim, row)
    until(lambda: g[victim]("replay") == "off" and g[victim].state()["armor"] and g[victim].state()["y"] < 95, 8, "respawn"); g[victim]("close"); time.sleep(1.2)

def vote(g):
    seen = {}
    for mode, want in (("ffa", 5), ("tdm", 5), ("king", 5), ("br", 5), ("confirm", 5), ("gungame", 4), ("chamber", 4), ("blackout", 4)):
        for i in range(4 if want == 4 else 2):
            g.menu(B, mode); until(lambda: all(in_vote(g, n) for n in NAMES), 5, "vote"); offered = twists(g, A); seen.setdefault(mode, []).append(offered)
            if i == 0: g[A]("shot vote_" + mode)
            g.host("games cancel"); time.sleep(.4)
        g.check(f"{mode}: no twist and {want - 1} others", all(len(set(o)) == want and o[0] == "No twist" for o in seen[mode]), seen[mode])
    odd = {t for m in ("gungame", "chamber", "blackout") for o in seen[m] for t in o} & {"Explosives only", "Melee only"}; g.check("the new twists stay out of gun game, one in the chamber and blackout", not odd, odd)
    g.menu(B, "ffa"); until(lambda: all(in_vote(g, n) for n in NAMES), 5, "vote"); g[C]("click 26"); g[A]("close"); time.sleep(.4); ready = lambda: next(s for s in g[B].state()["slots"] if s.startswith("22="))
    g.check("both screens are closed", not in_vote(g, A) and not in_vote(g, C)); g[A]("use"); g[C]("use"); until(lambda: in_vote(g, A) and in_vote(g, C), 3, "the compass reopens the vote"); g.check("the compass reopens the vote", True)
    g[A](f"click {READY}"); g[B](f"click {READY}"); time.sleep(.6); g.check("sitting out is undone: the vote waits for them", in_vote(g, B) and len(events(g, "match")) == 0); g[C](f"click {READY}"); until(lambda: events(g, "match"), 3, "start")
    g.check("and they play", set(events(g, "match")[0]["players"]) == set(NAMES)); time.sleep(.5); over(g, NAMES)
    g[C]("disconnect"); time.sleep(1); g.menu(B, "ffa"); until(lambda: in_vote(g, A), 5, "vote"); g[C](f"connect 127.0.0.1:{g.port}"); until(lambda: g[C].state().get("held") == "Games", 30, "rejoin"); time.sleep(.5); g[C]("use")
    until(lambda: in_vote(g, C), 3, "vote for a late joiner"); g.check("the compass lets someone who just joined in", True); g.host("games cancel"); time.sleep(.5)

def melee(g):
    begin_with(g, "ffa", "Melee"); until(lambda: "Loadout" in g[A].state()["screen"], 8, "loadouts"); g[A]("shot melee_menu"); rows = [s.split("=")[1] for s in g[A].state()["slots"] if 18 <= int(s.split("=")[0]) < 27]
    g.check("a choice of three gadgets", [r.split(" ")[0] for r in rows] == ["Smoke", "Ender", "Grappling"], rows)
    for n, row in ((A, 0), (B, 1), (C, 2)): loadout(g, n, row)
    inv = {n: g[n].state()["inv"] for n in NAMES}; g.check("a knife and the gadget each picked", all(has(g, n, "Knife") == 1 and has(g, n, what) for n, what in ((A, "Smoke"), (B, "Ender"), (C, "Grappling"))) and not any(g.gun_id(n, s) for n in NAMES for s in (0, 1)), inv); g[A]("hold map false"); g[A]("shot melee")
    x, z = stage(g, 2); g[A]("slot 0"); g[A]("track " + B); time.sleep(1); left = [20]
    for _ in range(6):
        g[A]("attack " + B); time.sleep(.75); left.append(health(g, B))
        s = g[B].state(); g.tp(A, s["x"] - 2, DECK, s["z"])
        if events(g, "kill"): break
    k = events(g, "kill"); g.check("three hits with the knife", k and k[0]["kind"] == "MELEE" and len(left) == 4, (left, k)); g[A]("track "); until(lambda: "Loadout" in g[B].state()["screen"], 7, "menu before the respawn"); loadout(g, B, 2); until(lambda: has(g, B, "Grappling"), 5, "respawn"); g.check("another gadget on the next respawn", not has(g, B, "Ender"), g[B].state()["inv"])
    over(g, NAMES)
    for mode in ("tdm", "king"): begin_with(g, mode, "Melee"); loadout_menus(g); close_all(g); g.check(f"{mode}: knives", all(has(g, n, "Knife") for n in NAMES), g[A].state()["inv"]); over(g, NAMES)

def explosives(g):
    begin_with(g, "ffa", "Explosives"); loadout_menus(g); g[A]("shot explosives_menu"); close_all(g); got = {n: {g.gun_id(n, 0), g.gun_id(n, 1)} for n in NAMES}; g.check("both launchers and no pistol", all(v == LAUNCHERS for v in got.values()), got); x, z = stage(g, 9)
    g.host(f"fill {x - 14} {DECK} {z - 6} {x + 14} {DECK + 3} {z - 6} glass"); solid = lambda: g.host(f"execute if blocks {x - 14} {DECK - 1} {z - 14} {x + 14} {DECK + 3} {z + 14} {x - 14} {DECK - 1} {z - 14} all"); before = solid()
    for slot in (0, 1):
        heal(g, B); g[A](f"slot {slot}"); time.sleep(1.6); s = g[B].state(); g[A](f"lookat {s['x']} {s['y'] + .2} {s['z']}"); time.sleep(.3); n = len(events(g, "kill")); was = health(g, B); g[A]("shoot 2"); time.sleep(.6); g[A]("shot explosives"); time.sleep(.9); now = health(g, B)
        g.check(f"slot {slot} hurts", now < was - 3 or len(events(g, "kill")) > n, (was, now)); 
        if len(events(g, "kill")) > n: time.sleep(5); g[B]("close"); time.sleep(1.2); stage(g, 9)
    g.check("nothing breaks", solid() == before and "passed" in before, (before, solid())); g.host("kill @e[type=item]"); time.sleep(.3); g.kill(B, C); time.sleep(.5); item = g.host("data get entity @e[type=item,limit=1] Pos"); at = [float(v) for v in re.findall(r"(-?[\d.]+)d", item)]
    g[A]("slot 0"); g[A]("reload"); time.sleep(5); 
    there = count(g, "item"); g[A](f"lookat {at[0]} {at[1]} {at[2]}"); time.sleep(.2); g[A]("shoot 2"); time.sleep(1.2); g.check("a star survives a rocket", there == 1 and count(g, "item") == 1, (there, count(g, "item"), at)); stage(g, 9)
    g[A]("look 0 85"); time.sleep(.2)
    for slot in (0, 1): g[A](f"slot {slot}"); time.sleep(1.5); g[A]("shoot 2"); time.sleep(1)
    said = [l for l in g.chat(C) if "Alpha died" in l]; g.log("shooting your own feet:", health(g, A), said); over(g, NAMES)
    for mode in ("tdm", "king"): begin_with(g, mode, "Explosives"); loadout_menus(g); close_all(g); g.check(f"{mode}: launchers", all({g.gun_id(n, 0), g.gun_id(n, 1)} == LAUNCHERS for n in NAMES)); over(g, NAMES)

def gadgets(g):
    begin_with(g, "ffa", "Melee")
    for n, row in ((A, 0), (B, 1), (C, 2)): loadout(g, n, row)
    stage(g); g[A]("look 180 -30"); g[B]("look 0 -30"); g[A]("slot 2"); g[B]("slot 2"); time.sleep(.4)
    for _ in range(2): g[A]("press"); time.sleep(.5)
    g.check("both smoke grenades used", has(g, A, "Smoke") == 0, g[A].state()["inv"]); stage(g); x, z = deck(g)
    for yaw in (0, 180): g[B](f"look {yaw} 30"); time.sleep(.2); g[B]("press"); time.sleep(1.2)
    g.check("both pearls used", g[B]("cooling") == "true"); heal(g, B); g.tp(C, x + 3, DECK, z + 9); time.sleep(1); g.kill(C, B); time.sleep(.5); star = lambda: count(g, "item"); g.check("a star", star() == 1); g.tp(A, x + 3, DECK, z + 9); time.sleep(.7)
    g.check("it brings back both smoke grenades", star() == 0 and has(g, A, "Smoke") == 2 and "2=Smoke grenade x2" in g[A].state()["inv"], g[A].state()["inv"]); time.sleep(4.5); g[C]("close"); time.sleep(1.2); g.tp(C, x - 3, DECK, z + 9); g.tp(A, x + 9, DECK, z); time.sleep(1)
    g[A]("press"); time.sleep(.6); left = has(g, A, "Smoke"); g.kill(C, B); time.sleep(.5); g.tp(B, x - 3, DECK, z + 9); time.sleep(.7); g.check("and both pearls", star() == 0 and has(g, B, "Ender") == 2 and g[B]("cooling") == "false", g[B].state()["inv"])
    time.sleep(4.5); g[C]("close"); time.sleep(1.2); g.tp(B, x - 9, DECK, z); g.tp(C, x, DECK, z + 9); time.sleep(1); g.kill(C, B); time.sleep(.5); g.tp(A, x, DECK, z + 9); time.sleep(.7); g.check("one smoke left becomes two, not three", left == 1 and has(g, A, "Smoke") == 2, (left, g[A].state()["inv"])); over(g, NAMES)

def duels(g):
    def begin(twist):
        g.menu(A, "challenge"); until(lambda: "Challenge" in g[A].state()["screen"], 5, "picker")
        for _ in range(12):
            if any(s == "22=" + twist for s in g[A].state()["slots"]): break
            g[A]("click 22"); time.sleep(.25)
        g[A]("shot duel_twist"); g[A]("click " + next(s.split("=")[0] for s in g[A].state()["slots"] if s.endswith("=Bravo"))); until(lambda: "challenges you" in g[B].state()["screen"], 5, "invite"); time.sleep(.3)
        g.check(f"{twist}: the invite says so", any(s == "22=" + twist for s in g[B].state()["slots"]), g[B].state()["slots"]); g[B]("shot duel_twist_invite"); g[B]("click 20"); time.sleep(.6)
    begin("Melee only"); until(lambda: all("Gadget" in g[n].state()["screen"] for n in (A, B)), 3, "gadget menus"); t = time.time(); g[A]("shot duel_gadget"); g[A]("click 13"); g[B]("click 15"); until(lambda: has(g, A, "Knife"), 8, "fight"); time.sleep(.3)
    g.check("each has a knife and their own gadget", has(g, A, "Ender") and has(g, B, "Grappling") and has(g, B, "Knife"), (g[A].state()["inv"], g[B].state()["inv"])); time.sleep(1); g.kill(B, A)
    until(lambda: all("Gadget" in g[n].state()["screen"] for n in (A, B)), 9, "menus before round two"); g[A]("click 11"); until(lambda: has(g, A, "Knife"), 8, "fight"); time.sleep(.3)
    g.check("picked again; no pick keeps the last one", has(g, A, "Smoke") and has(g, B, "Grappling") and not g[B].state()["screen"], (g[A].state()["inv"], g[B].state()["inv"], g[B].state()["screen"])); over(g, NAMES)
    begin("Explosives only"); until(lambda: g.gun_id(A), 8, "fight"); time.sleep(.3); g.check("both launchers", {g.gun_id(A, 0), g.gun_id(A, 1)} == LAUNCHERS == {g.gun_id(B, 0), g.gun_id(B, 1)}); over(g, NAMES)
    begin("Snipers only"); until(lambda: g.gun_id(A), 8, "fight"); kinds = types(); g.check("snipers", {kinds[g.gun_id(A, 0)], kinds[g.gun_id(A, 1)]} <= {"sniper", "dmr"}, (g.gun_id(A, 0), g.gun_id(A, 1))); over(g, NAMES)

def loot(g):
    names = lambda: collections.Counter(i.split(" x")[0] for c in events(g, "loot")[-1]["chests"] for i in c["items"])
    begin_with(g, "br", "Melee"); until(lambda: events(g, "loot"), 5, "loot"); found = names(); g.check("blades instead of guns, and no ammo", not any(i.startswith("tacz:") for i in found) and "minecraft:arrow" not in found and len(HANDS & set(found)) == 5, found); land(g, vote=False)
    x, z = deck(g); g.tp(A, x, DECK, z); g.tp(B, x + 9, DECK, z); g.tp(C, x - 9, DECK, z); time.sleep(.6); g.kill(B, A); until(lambda: has(g, B, "Wooden blade"), 25, "comeback"); g.check("a comeback starts with a blade", True, g[B].state()["inv"]); over(g, NAMES)
    before = len(events(g, "loot")); begin_with(g, "br", "Explosives"); until(lambda: len(events(g, "loot")) > before, 5, "loot"); found = names(); g.check("only launchers", {i for i in found if i.startswith("tacz:")} == LAUNCHERS and found["minecraft:arrow"] > 5, found); time.sleep(1); over(g, NAMES)

if __name__ == "__main__":
    part = sys.argv[1]
    tune = dict(loot=dict(comebackEarly=1, comebackLate=1))
    run(globals()[part], list(NAMES), 25628, **{"voteSeconds": 20, **tune.get(part, {})})
