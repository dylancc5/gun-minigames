"""Deathmatch choices and the numbers behind 0.3.0. Parts: teams12, pick, shared, fight, minimap."""
import sys, pathlib, math
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from play_replay import *
AUTOS = RIFLES
SILENCED = ',AttachmentMUZZLE:{id:"tacz:attachment",count:1,components:{"minecraft:custom_data":{AttachmentId:"tacz:muzzle_silencer_phantom_s1"}}}'
health = lambda g, n: g[n].state()["health"]
hud = lambda g, n: g[n]("hud").split("|")

def events(g, kind):
    lines = (ROOT / "run/clientAlpha/logs/debug.log").read_text(errors="replace").splitlines()
    return [json.loads(l[l.index('{"event"'):]) for l in lines if f'{{"event":"{kind}"' in l]
def blips(g, n):
    text = g[n]("radar")
    if text == "off": return []
    return [(k, int(x), int(z)) for k, x, z in (b.split() for b in text.split("|")[3].split(";") if b)]
def heal(g, n): g.host(f"effect give {n} minecraft:instant_health 1 5"); time.sleep(.6)
def hurt(g, victim, by, amount=8):
    """What a hit of this size really costs."""
    heal(g, victim); g.host(f"damage {victim} {amount} minecraft:player_attack by {by}"); time.sleep(.3); return 20 - health(g, victim)
def loadouts(g, n): return [s.split("=", 1)[1] for s in g[n].state().get("slots", []) if 9 <= int(s.split("=")[0]) < 18]
def vote(g, mode, picks):
    g.menu(B, mode)
    for n in g_names: until(lambda: "vote" in g[n].state()["screen"], 5, "vote screen")
    for n, slot in picks.items(): g[n](f"click {slot}")
    time.sleep(.3)
def begin(g):
    for n in g_names: g[n](f"click {READY}")
def loadout_menus(g): until(lambda: all("Loadout" in g[n].state()["screen"] for n in g_names), 8, "loadouts")
def close_all(g):
    for n in g_names: g[n]("close")
def team(g, n): return next((t for t in ("Red", "Blue") if n in g.host(f"team list gungames_{t}")), None)
def over(g, names):
    g.host("games cancel"); until(lambda: g.in_lobby(names), 9, "lobby"); g.clean(names)
def death(g, victim, by):
    """Kills outright; returns seconds until the loadout menu (or None) and until back in play."""
    time.sleep(1.2); g.host(f"damage {victim} 1000 minecraft:player_attack by {by}"); t = time.time(); menu = None; until(lambda: g[victim]("replay") != "off", 2, "replay")
    while time.time() < t + 8:
        s = g[victim].state()
        if menu is None and "Loadout" in s["screen"]: menu = round(time.time() - t, 1)
        if time.time() > t + 1 and s["y"] < 80 and s["armor"]: break
        time.sleep(.03)
    return menu, round(time.time() - t, 1)
def replayed(g, label, shot):
    x, z = deck(g); g.tp(C, x - 8, DECK, z + 5); give(g, A); shot_down(g, B, A, x, z, lambda: g[B]("replay") != "off")
    frames, took = record(g, B, 5, [(40, shot)]); judge(g, label, B, A, frames, took, 4)

def teams12(g):
    vote(g, "tdm", {B: BLUE, C: BLUE}); g[A](f"click {BLUE}"); time.sleep(.3); slots = g[A].state()["slots"]
    g.check("nobody can leave a side empty", any("Blue  2" in s for s in slots) and any("Someone has to play Red" in l for l in g.chat(A)), slots)
    g[A](f"click {RED}"); time.sleep(.3); g[A]("shot vote_sides"); g.check("the vote shows who picked what", any("Red  1" in s for s in g[B].state()["slots"]), g[B].state()["slots"])
    begin(g); loadout_menus(g); got = {n: team(g, n) for n in g_names}; g.check("everyone is on the side they picked", got == {A: "Red", B: "Blue", C: "Blue"}, got)
    menus = {n: loadouts(g, n) for n in g_names}; g.check("the lone player gets the same guns as the pair", menus[A] == menus[B] == menus[C], menus); close_all(g)
    time.sleep(1.2); lone, pair = hurt(g, A, B), hurt(g, B, A); g.check("1v2: the same damage both ways", abs(lone - pair) < .02 and lone > 2, (lone, pair))
    b, s = blips(g, B), g[C].state(); g.check("a teammate is on the minimap", any(k == "MATE" and math.dist((x, z), (s["x"], s["z"])) < 1.5 for k, x, z in b), (b, s["x"], s["z"]))
    for n, by in ((A, B), (B, A)): menu, back = death(g, n, by); g.check(f"{n}: menu after 4 s, back in 5", menu and 3.6 < menu < 4.6 and 4.7 < back < 5.8, (menu, back))
    replayed(g, "team deathmatch", "replay_tdm"); over(g, g_names)

def pick(g):
    vote(g, "solo", {A: 18, B: 18, C: 20}); g[A]("shot vote_solo"); begin(g); loadout_menus(g); g.check("the majority picks loadouts", events(g, "guns")[0]["shared"] is False)
    g.check("four loadouts, the same four for everyone", len(loadouts(g, A)) == 4 and loadouts(g, A) == loadouts(g, B) == loadouts(g, C), loadouts(g, A)); close_all(g)
    g.check("no name tags", all("notag" in p for n in g_names for p in g[n]("see").split(";") if p), g[A]("see")); lit, dots, t = [], [], time.time()
    while time.time() < t + 18: lit.append("glow" in g[A]("see")); dots.append(any(k == "ENEMY" for k, *_ in blips(g, A))); time.sleep(.05)
    g.check("outlines flash, and the minimap with them", .06 < sum(lit) / len(lit) < .25 and abs(sum(lit) - sum(dots)) / len(lit) < .04, (sum(lit), sum(dots), len(lit)))
    replayed(g, "solo deathmatch", "replay_solo"); menu, back = death(g, C, A); g.check("menu, then back in 5 s", menu and 4.7 < back < 5.8, (menu, back))
    time.sleep(1.2); g.host(f"damage {B} 1000 minecraft:player_attack by {A}"); time.sleep(.5); g.check("the third kill wins", "Alpha wins" in hud(g, A)[0], hud(g, A))
    g.check("the winning kill is replayed", g[B]("replay") != "off"); until(lambda: g.in_lobby(g_names), 9, "lobby"); g.clean(g_names)

def shared(g):
    vote(g, "solo", {A: 20, B: 20, C: 18}); begin(g); until(lambda: g.gun_id(A), 8, "start"); time.sleep(.3); guns = lambda: {g.gun_id(n) for n in g_names}; seen = [guns()]
    g.check("the majority shares one gun", events(g, "guns")[0]["shared"] and len(seen[0]) == 1 and not g[A].state()["screen"], seen)
    for _ in range(2): until(lambda: guns() != seen[-1], 14, "change"); time.sleep(.3); seen.append(guns())
    g.check("everyone changes to another gun together", all(len(s) == 1 for s in seen) and len({min(s) for s in seen}) == 3, seen)
    time.sleep(1.3); g[B]("slot 0"); g[B]("look 0 -60"); ammo = g[B].state()["ammo"]; g[B]("shoot 10"); time.sleep(1); g.check("the new gun fires", g[B].state()["ammo"] < ammo, (ammo, g[B].state()["ammo"]))
    menu, back = death(g, B, C); g.check("no menu when everyone shares", menu is None and 4.7 < back < 5.8, (menu, back)); time.sleep(.3); held = [guns() for _ in range(4) if not time.sleep(.3)]; g.check("respawns with the shared gun", sum(len(h) == 1 for h in held) >= 3 and len(held[-1] | held[-2]) <= 2, held)
    until(lambda: any(w in hud(g, n)[0] for n in g_names for w in ("wins", "Draw")), 40, "time runs out"); g.check("the most kills win on time", "Charlie wins" in hud(g, A)[0], hud(g, A))
    until(lambda: g.in_lobby(g_names), 9, "lobby"); g.clean(g_names)

def land(g):
    g.menu(B, "br"); g.ready(*NAMES); until(lambda: g[A].state()["gliding"], 8, "glide")
    until(lambda: all(not g[n].state()["gliding"] and g[n].state()["y"] < 105 for n in NAMES), 35, "land"); time.sleep(1)

def fight(g):
    land(g); x, z = deck(g); g.tp(A, x, DECK, z); g.tp(B, x + 6, DECK, z); g.tp(C, x - 6, DECK, z); time.sleep(1)
    cost = hurt(g, C, B); g.check("a 4.6th of the raw damage", abs(cost - 8 / 4.6) < .05, cost)
    def hit(gun, part):
        """Health one shot to this part takes, going by what the server says was hit."""
        give(g, A, gun, "SEMI"); g[A]("slot 0"); time.sleep(1.5); g[A]("aim true"); time.sleep(.6)
        for _ in range(8):
            heal(g, B); s = g[B].state(); seen = len(g[A].log.read_text(errors="replace")); g[A](f"lookat {s['x']} {s['y'] + (1.66 if part == 'head' else 1.0)} {s['z']}"); time.sleep(.2); g[A]("shoot 1"); time.sleep(.7)
            parts = re.findall(rf"GUNHIT {gun} (\w+)", g[A].log.read_text(errors="replace")[seen:]); took = 20 - health(g, B); g.log(gun, part, parts, took); time.sleep(1.6)
            if parts == [part]: break
        g[A]("aim false"); return round(took, 2) if parts == [part] else None
    big = hit("tacz:ai_awp", "head"), hit("tacz:ai_awp", "body"); g.check("the biggest snipers hit the head as hard as the body", big == (10.87, 10.87), big)
    small = hit("tacz:kar98", "head"), hit("tacz:kar98", "body"); g.check("other headshots stop at half of full health", small[0] == 10 and small[1] == 5.65, small)
    heal(g, C); g.tp(C, x - 6, DECK + 13, z); time.sleep(1.8); g.check("a 13 block fall costs 2.5 hearts", abs(health(g, C) - 15) < .6, health(g, C)); heal(g, C)
    pearls(g); loot(g); over(g, NAMES)

def pearls(g):
    c = g[C]; count = lambda: next((int(i.split(" x")[1]) for i in c.state()["inv"] if "Ender Pearl" in i), 0)
    def throw(yaw):
        c(f"look {yaw} 20"); time.sleep(.15); before = c.state(); c("press"); time.sleep(1.3); after = c.state(); return before["health"] - after["health"], abs(after["z"] - before["z"])
    g.host(f"item replace entity {C} hotbar.3 with ender_pearl 2"); c("slot 3"); time.sleep(.5); t = time.time(); one = throw(0); left = count(); two = throw(180); empty = count(); three = throw(0)
    g.check("two pearls, 2.5 hearts each", all(abs(cost - 5) < .1 and far > 2 for cost, far in (one, two)) and left == 1, (one, two, left)); g.check("no third, but the item stays", empty == 1 and three[0] == 0 and three[1] < .2, (empty, three))
    until(lambda: c("cooling") == "false", 24, "recharge"); g.check("a charge is back after 20 s", 19 < time.time() - t < 22, round(time.time() - t, 1)); heal(g, C); four = throw(180); g.check("and it works", four[1] > 2, four)

def loot(g):
    pos = next(c["pos"] for c in events(g, "loot")[0]["chests"] if any(i.split(" x")[0] in AUTOS for i in c["items"])); g.host(f"clear {C}"); g.host(f"tp {C} " + g.host("games stand {} {} {}".format(*pos))); time.sleep(.6)
    g[C]("lookat {} {} {}".format(*(v + .5 for v in pos))); time.sleep(.2); g[C]("press"); slots = until(lambda: g[C].state().get("slots"), 4, "chest")
    for s in slots:
        if int(s.split("=")[0]) < 27: g[C]("quickmove " + s.split("=")[0])
    g[C]("close"); time.sleep(.4); found = []
    for k in range(9): g[C](f"slot {k}"); time.sleep(.15); found.append(g[C].state())
    found = [(s["gun"], s["ammo"], s["reserve"]) for s in found if s.get("gun") in AUTOS]; g.check("found guns carry three spare magazines", found and all(r == 3 * a for _, a, r in found), found)

def minimap(g):
    land(g); g[A]("look 40 10"); time.sleep(.6); g[A]("shot map_round"); g[A]("hold map true"); time.sleep(.3); g[A]("shot map_full"); g.check("M opens the whole island", "|full|storm" in g[A]("radar"), g[A]("radar")); g[A]("hold map false")
    for c in events(g, "loot")[0]["chests"][:16]:
        g.host(f"tp {C} " + g.host("games stand {} {} {}".format(*c["pos"]))); time.sleep(.6)
        if g[C]("radar").startswith("indoors"): break
    g[C]("shot map_indoors"); cost = [int(g[C]("radar").split("|")[4]) for _ in range(12) if not time.sleep(.25)]; g.check("indoors shows the floor you're on, and drawing stays under 8 ms", g[C]("radar").startswith("indoors") and sorted(cost)[6] < 8000, cost)
    x, z = deck(g); g.tp(A, x, DECK, z); g.tp(B, x + 8, DECK, z + 4); g.tp(C, x - 8, DECK, z); time.sleep(1)
    def watch(n, seconds):
        out, t = [], time.time()
        while time.time() < t + seconds: out += [(time.time() - t, b) for b in blips(g, n) if b[0] == "ENEMY"]; time.sleep(.04)
        return out
    def fires(ticks, seconds): ammo = g[B].state()["ammo"]; g[B](f"shoot {ticks}"); seen = watch(A, seconds); return seen, g[B].state()["ammo"] < ammo
    seen = watch(A, 2); g.check("a quiet enemy eight blocks away is never sent", not seen, seen[:3])
    give(g, B, "tacz:ak47", "SEMI", SILENCED); g[B]("slot 0"); g[B]("look 0 -70"); time.sleep(1.5); seen, fired = fires(12, 2.5); g.check("nor is a silenced shot", "silencer" in g.slot(B, 0) and fired and not seen, (fired, seen[:3], g.slot(B, 0)[:200]))
    give(g, B, "tacz:ak47", "SEMI"); time.sleep(1.5); seen, fired = fires(3, 3.5); s = g[B].state()
    g.check("a loud shot shows a red dot where they stand", fired and seen and all(math.dist(b[1:], (s["x"], s["z"])) < 1.5 for _, b in seen), (fired, seen[:2], s["x"], s["z"])); g.check("for two seconds", seen and 1.8 < seen[-1][0] - seen[0][0] < 2.4, seen and round(seen[-1][0] - seen[0][0], 2))
    g[B]("shoot 3"); time.sleep(.5); g[A]("shot map_enemy"); g.host(f"damage {C} 1000 minecraft:player_attack by {B}"); time.sleep(5); g.check("watching someone shows their map", hud(g, C)[3] == "SPECTATE" and g[C]("radar") != "off", (hud(g, C), g[C]("radar"))); g[C]("shot map_spectate")
    seen = watch(B, 1); g.check("the dead are never sent", not seen, seen[:3]); g.host("games cancel"); until(lambda: g.in_lobby(NAMES), 9, "lobby"); time.sleep(2.2); g.check("no minimap in the lobby", all(g[n]("radar") == "off" for n in NAMES)); g.clean(NAMES)

if __name__ == "__main__":
    part = sys.argv[1]; g_names = list(NAMES)
    tune = dict(teams12={}, pick=dict(soloKills=3), shared=dict(sharedGunSeconds=10, soloMinutes=1), fight=dict(comebackEarly=0, comebackLate=0), minimap=dict(comebackEarly=0, comebackLate=0))[part]
    run(globals()[part], g_names, 25623, voteSeconds=20, **tune)
