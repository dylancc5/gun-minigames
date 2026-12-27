"""What 0.4.0 added, with three real clients. Parts: firstshot, stars, gungame, headshots, vampire, guards, supplies, king, chamber."""
import sys, pathlib
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from play_modes import *
import play_modes
play_modes.g_names = list(NAMES)
STORM = lambda *stages: [dict(waitSeconds=w, shrinkSeconds=s, radius=r, damagePerSecond=1) for w, s, r in stages]
GUN = lambda nbt: (int(re.search(r"GunCurrentAmmoCount: (\d+)", nbt)[1]), "HasBulletInBarrel: 1b" in nbt)
count = lambda g, kind: int((re.search(r"(\d+)", g.host(f"execute if entity @e[type={kind}]").partition("ount")[2] or "0") or [0, 0])[1])

def begin_with(g, mode, twist=None, **ready):
    """Votes until the wanted twist is offered."""
    for _ in range(12):
        g.menu(B, mode)
        for n in NAMES: until(lambda: "vote" in g[n].state()["screen"], 5, "vote screen")
        slot = next((s.split("=")[0] for s in g[A].state()["slots"] if twist and s.split("=")[1].startswith(twist)), None)
        if slot or not twist: break
        g.host("games cancel"); time.sleep(.6)
    if twist:
        for n in NAMES: g[n](f"click {slot}")
    g.ready(*NAMES, **ready)
def stage(g, gap=6):
    x, z = deck(g); g.tp(A, x, DECK, z); g.tp(B, x + gap, DECK, z); g.tp(C, x, DECK, z + 9); time.sleep(1.2); return x, z
def wound(g, n, amount): heal(g, n); g.host(f"damage {n} {amount} minecraft:generic"); time.sleep(.6)
def fire(g, shooter, victim, height):
    s = g[victim].state(); g[shooter](f"lookat {s['x']} {s['y'] + height} {s['z']}"); time.sleep(.15); g[shooter]("shoot 2"); time.sleep(.7)
def firstshot(g):
    """Each guest's very first shot after joining has to count, on the host too."""
    start_solo(g); stage(g)
    for n in (C, B):
        g[n]("slot 0"); g[n]("look 0 -80"); time.sleep(1.5); was = sum(GUN(g.slot(n, 0))); g[n]("shoot 1"); time.sleep(.8); now = sum(GUN(g.slot(n, 0))); g.check(f"{n}: the first shot counts", now == was - 1, (was, now, g[n].state()["lastShot"]))
        g[n]("shoot 1"); time.sleep(.8); g.check(f"{n}: and the second", sum(GUN(g.slot(n, 0))) == was - 2, g[n].state()["lastShot"])
    over(g, NAMES)
def start_solo(g, twist=None): begin_with(g, "ffa", twist); until(lambda: g.gun_id(A), 8, "start"); time.sleep(.5); close_all(g); time.sleep(.3)

def stars(g):
    start_solo(g); x, z = stage(g); wound(g, A, 12); wound(g, C, 12); low = health(g, A); time.sleep(9.5); g.check("no automatic healing", health(g, A) == low == 8, (low, health(g, A)))
    g[C]("slot 0"); g[C]("look 0 -80"); time.sleep(.4); full = g[C].state(); g[C]("shoot 12"); time.sleep(1); used = g[C].state()
    g.host(f"damage {B} 1000 minecraft:player_attack by {A}"); time.sleep(.6); g[A]("shot star"); g.check("the dead player leaves a star", count(g, "item") == 1, g.host("execute if entity @e[type=item]"))
    g.check("the killer isn't healed by the kill itself", health(g, A) == 8, health(g, A)); time.sleep(.8); g.check("standing a few blocks off does nothing", count(g, "item") == 1)
    g.tp(C, x + 6, DECK, z); time.sleep(.6); now = g[C].state(); g.check("anyone can take it: full health and ammo", now["health"] == 20 and used["ammo"] < full["ammo"] <= now["ammo"] and now["reserve"] >= full["reserve"] and count(g, "item") == 0, (used["ammo"], now["ammo"], now["health"]))
    g.check("it never enters the bag", not any("Star" in i for i in now["inv"]), now["inv"]); time.sleep(5); stage(g); g.host(f"damage {B} 1000 minecraft:player_attack by {A}"); t = time.time(); time.sleep(.5); there = count(g, "item"); until(lambda: count(g, "item") == 0, 12, "star fades")
    g.check("it fades after 10 s", there == 1 and 9 < time.time() - t < 11.2, round(time.time() - t, 1)); stage(g); g.host(f"damage {B} 1000 minecraft:player_attack by {A}"); time.sleep(.4); over(g, NAMES); g.check("none left after the match", count(g, "item") == 0)
    begin_with(g, "tdm"); loadout_menus(g); close_all(g); x, z = stage(g); red = [n for n in NAMES if team(g, n) == "Red"]; foe = next(n for n in NAMES if (n in red) != (A in red)); g.host(f"damage {foe} 1000 minecraft:player_attack by {A}"); time.sleep(.5)
    g.check("team deathmatch too", count(g, "item") == 1); over(g, NAMES)

def gungame(g):
    begin_with(g, "gungame"); until(lambda: g.gun_id(A), 6, "start"); close_all(g); stage(g); wound(g, A, 15); wound(g, C, 10); t = time.time(); heal_c = []
    while time.time() < t + 14: heal_c.append((round(time.time() - t, 1), health(g, C))); time.sleep(.1)
    first = next((s for s, h in heal_c if h > 10), 99); after = heal_c[-1][1] - 10; g.check("healing waits 8 s", 6.8 < first < 9, first); g.check("then gives one health a second", 3 <= after <= 7 and after <= heal_c[-1][0] - first + 1.5, (first, heal_c[-1]))
    wound(g, A, 15); low = health(g, A); g.host(f"damage {B} 1000 minecraft:player_attack by {A}"); time.sleep(.4); g.check("a kill heals fully", low == 5 and health(g, A) == 20, (low, health(g, A))); g.check("and leaves no star", count(g, "item") == 0); over(g, NAMES)

def headshots(g):
    start_solo(g, "Headshots"); stage(g); g.check("the twist won the vote", events(g, "match")[-1]["twist"] == "HEADSHOTS_ONLY"); give(g, A, "tacz:ak47", "SEMI"); g[A]("slot 0"); time.sleep(1.2)
    for h in (.9, .3): fire(g, A, B, h)
    body = health(g, B); fire(g, A, B, 1.62); head = health(g, B); g.check("body shots do nothing", body == 20 and g[A].state()["ammo"] <= 27, (body, g[A].state()["ammo"])); g.check("headshots hurt", head < 20, head)
    g.host(f"item replace entity {A} hotbar.1 with iron_sword"); x = g[B].state(); g.tp(A, x["x"] - 2, DECK, x["z"]); g[A]("slot 1"); time.sleep(1.2); g[A](f"attack {B}"); time.sleep(.5); g.check("a knife still works", health(g, B) < head, (head, health(g, B))); over(g, NAMES)
    for _ in range(3):
        begin_with(g, "gungame", "Headshots"); until(lambda: g.gun_id(A), 6, "start"); guns = events(g, "ladder")[-1]["guns"]; g.check("no launchers on the ladder", len(guns) == 20 and not {"tacz:rpg7", "tacz:m320"} & set(guns), len(guns)); g.host("games cancel"); until(lambda: g.in_lobby(NAMES), 9, "lobby")

def vampire(g):
    start_solo(g, "Vampire"); stage(g); wound(g, A, 12); g.host(f"damage {B} 8 minecraft:player_attack by {A}"); time.sleep(.4); lost, got = 20 - health(g, B), health(g, A) - 8; g.check("heals half of what you deal", lost > 2 and abs(got - lost / 2) < .02, (lost, got))
    time.sleep(.6); wound(g, A, 12); wound(g, B, 17); g.host(f"damage {B} 1000 minecraft:player_attack by {A}"); time.sleep(.4); g.check("a killing blow counts only the health that was left", abs(health(g, A) - 9.5) < .01, health(g, A))
    wound(g, C, 12); g[C]("slot 1"); give(g, C, "tacz:ak47", "SEMI"); time.sleep(.5); g[C]("slot 0"); time.sleep(1.2); heal(g, A); wound(g, C, 12); s = g[A].state(); c = g[C].state(); g.tp(C, s["x"], DECK, s["z"] + 4); time.sleep(.8); fire(g, C, A, 1.2); g[C]("shot vampire_shot"); lost, got = 20 - health(g, A), health(g, C) - 8; g.check("bullets heal too", lost > 0 and abs(got - lost / 2) < .06, (lost, got, g[C].state()["ammo"], g[C].state()["lastShot"])); over(g, NAMES)
    begin_with(g, "gungame", "Vampire"); until(lambda: g.gun_id(A), 6, "start"); close_all(g); stage(g); wound(g, C, 12); time.sleep(11); g.check("no automatic healing with it", health(g, C) == 8, health(g, C)); over(g, NAMES)
    begin_with(g, "br", "Vampire"); land(g, vote=False); stage(g); wound(g, A, 12); g.host(f"damage {B} 9.2 minecraft:player_attack by {A}"); time.sleep(.4); g.check("battle royale: heals health, never the shield", abs(health(g, A) - 9) < .02 and float(hud(g, A)[2]) == 0, (health(g, A), hud(g, A)[2])); over(g, NAMES)

def land(g, vote=True, **ready):
    if vote: begin_with(g, "br", **ready)
    until(lambda: g[A].state()["gliding"], 8, "glide"); until(lambda: all(not g[n].state()["gliding"] and g[n].state()["y"] < 105 for n in NAMES), 35, "land"); time.sleep(.6)
GUARD = "gungames:guard"
def guards(g):
    g.menu(B, "br"); until(lambda: all("vote" in g[n].state()["screen"] for n in NAMES), 5, "vote"); on = g[A].state()["slots"]; g[C](f"click {GUARDS}"); time.sleep(.3); off = g[A].state()["slots"]; g[A]("shot guard_switch"); g[B](f"click {GUARDS}"); time.sleep(.3)
    g.check("guards start on and anyone can flip them", any("Guards: on" in s for s in on) and any("Guards: off" in s for s in off) and any("Guards: on" in s for s in g[A].state()["slots"]), off); g.ready(*NAMES, guards=True); land(g, vote=False)
    posts = until(lambda: len(events(g, "guards")) == 3 and events(g, "guards"), 6, "guards"); total = sum(p["count"] for p in posts); g.check("two or three guards at each of three camps", all(2 <= p["count"] <= 3 for p in posts), posts)
    g.check("camps are on the map", sum(k == "CAMP" for k, *_ in blips(g, A)) == 3, blips(g, A)); g[A]("hold map true"); time.sleep(.3); g[A]("shot guard_map"); g[A]("hold map false")
    x, z = deck(g); g.tp(B, x, DECK, z); g.tp(C, x + 8, DECK, z)
    for i, p in enumerate(posts):
        px, py, pz = p["pos"]; g.host(f"tp {A} {px + 7} {g.host(f'games ground {px + 7} 110 {pz}').strip()} {pz}"); g[A](f"lookat {px + .5} {py + .5} {pz + .5}"); time.sleep(.5); g[A](f"shot guard_camp{i}"); heal(g, A)
    px, py, pz = posts[-1]["pos"]; seen, hp, t = False, 20, time.time(); g.host(f"tp {A} " + g.host(f"games stand {px} {py} {pz}"))
    while time.time() < t + 9 and not (seen and hp < 20): hp = min(hp, health(g, A)); seen = seen or any(k == "ENEMY" for k, *_ in blips(g, B)); time.sleep(.05)
    g[A]("shot guard_attack"); g.check("they attack whoever comes close", hp < 20, hp); g.check("and that shows up on the minimap", seen); g.check("a guard's hit shows no shot hint", g[A]("hints") == "", g[A]("hints")); g.check("a hit is about a heart and a half", 2.4 <= 20 - hp <= 6.1, 20 - hp)
    g.host(f"effect give {A} minecraft:resistance 60 4"); give(g, A, "tacz:ak47", "SEMI"); g[A]("slot 0"); time.sleep(1); left, shots, orbs = total, 0, False
    for _ in range(40):
        near = g.host(f"execute at {A} run data get entity @e[type={GUARD},limit=1,sort=nearest,distance=..14] Pos"); at = [float(v) for v in re.findall(r"(-?[\d.]+)d", near)]
        if len(at) < 3: break
        g[A](f"lookat {at[0]} {at[1] + 1.1} {at[2]}"); time.sleep(.05); g[A]("shoot 2"); shots += 1; time.sleep(.3)
        if g[A].state()["ammo"] == 0: give(g, A, "tacz:ak47", "SEMI"); time.sleep(.8)
    time.sleep(1.5); left = count(g, GUARD); g.check("a few rifle shots each clear the camp", total - left == posts[-1]["count"] and shots <= 9 * posts[-1]["count"], (total, left, shots)); g.check("guards drop nothing", count(g, "experience_orb") == 0 and count(g, "item") == 0 and float(hud(g, A)[2]) == 0, hud(g, A)[2])
    s = loot_chest(g, A, posts[-1]["pos"]); g.check("the camp chest is rich", len(s) >= 5, s); g.check("an opened camp leaves the map", until(lambda: sum(k == "CAMP" for k, *_ in blips(g, A)) == 2, 3, "camp gone"))
    g.host(f"tp @e[type={GUARD},limit=1] {x} {DECK} {z + 5}"); g.host(f"damage {C} 1000 minecraft:mob_attack by @e[type={GUARD},limit=1]"); time.sleep(.5); g.check("the kill feed blames the guard", any("Charlie died [guard]" in l for l in g.chat(A)), g.chat(A)[-4:]); over(g, NAMES); g.check("no guards after the match", count(g, GUARD) == 0)
    land(g, guards=False); time.sleep(3.5); g.check("switched off: loot but no guards", count(g, GUARD) == 0 and sum(k == "CAMP" for k, *_ in blips(g, A)) == 3); over(g, NAMES)
def loot_chest(g, n, pos):
    g.host(f"tp {n} " + g.host("games stand {} {} {}".format(*pos))); time.sleep(.5); g[n]("lookat {} {} {}".format(*(v + .5 for v in pos))); time.sleep(.2); g[n]("press"); s = [i for i in until(lambda: g[n].state().get("slots"), 4, "chest") if int(i.split("=")[0]) < 27]; g[n]("close"); return s

def supplies(g):
    land(g, guards=True); x, z = deck(g)
    for i, n in enumerate(NAMES): g.tp(n, x + 6 * i, DECK, z)
    final = 20 * 70; g.host(f"damage {B} 1000 minecraft:player_attack by {A}"); early = until(lambda: events(g, "comeback"), 9, "roll")[0]; died = events(g, "kill")[0]["tick"]; g.check("a respawn is likely early on", abs(early["chance"] - (.8 - .6 * died / final)) < .001, (died, early))
    until(lambda: len(events(g, "supply_land")) == 1, 30, "first supply"); time.sleep(.3); drop = events(g, "supply_land")[0]; post = events(g, "guards")[-1]; g.check("guards land with the drop", post["pos"] == drop["pos"] and post["count"] >= 1, post)
    until(lambda: events(g, "supply")[1:], 30, "second supply"); time.sleep(.5); g.check("two closed drops, two marks", sum(k == "SUPPLY" for k, *_ in blips(g, A)) == 2, blips(g, A)); g.host(f"tp {A} " + g.host("games ground {} 110 {}".format(drop["pos"][0] + 7, drop["pos"][2])).strip().join((f"{drop['pos'][0] + 7} ", f" {drop['pos'][2]}"))); g[A]("lookat {} {} {}".format(*(v + .5 for v in drop["pos"]))); time.sleep(.3); g[A]("shot supply_guards")
    g.tp(A, x, DECK, z); heal(g, A); g.host(f"kill @e[type={GUARD}]"); got = loot_chest(g, A, drop["pos"]); g.check("opening one leaves the other", len(got) >= 6 and until(lambda: sum(k == "SUPPLY" for k, *_ in blips(g, A)) == 1, 3, "mark gone"), got); g.tp(A, x, DECK, z); heal(g, A)
    until(lambda: events(g, "supply")[2:], 30, "third supply"); g.host(f"damage {C} 1000 minecraft:player_attack by {A}"); late = until(lambda: [e for e in events(g, "comeback") if e["player"] == C], 9, "roll")[0]; died = events(g, "kill")[-1]["tick"]
    g.check("and less likely later", abs(late["chance"] - (.8 - .6 * died / final)) < .001 and late["chance"] < early["chance"], (died, late)); ticks = [e["tick"] for e in events(g, "supply")]; g.check("on schedule", ticks[:3] == [280, 520, 760], ticks); over(g, NAMES)

def king(g):
    begin_with(g, "king"); loadout_menus(g); close_all(g); hill = lambda: events(g, "hill")[-1]["pos"]; first = hill(); far = {n: (g[n].state()["x"], g[n].state()["z"]) for n in NAMES}; g.check("nobody spawns on the hill", all(math.dist(p, (first[0], first[2])) > 12 for p in far.values()), (first, far))
    def put(n, d=0): hx, hy, hz = hill(); g.host(f"tp {n} {hx + .5 + d} {hy} {hz + .5}")
    g.check("the hill is on the minimap", any(k == "HILL" and math.dist((x, z), (first[0], first[2])) < 1.5 for k, x, z in blips(g, A)), blips(g, A))
    s = g[A].state(); time.sleep(1); put(A); t = time.time(); time.sleep(1); g[C]("shot king_far"); g[A]("shot king_hold"); time.sleep(2); put(B, 1); time.sleep(.3); g[A]("shot king_contested"); time.sleep(2.7); g.tp(B, *spot(g, B, far)); held = time.time(); g.check("still going while contested", not events(g, "result"))
    r = until(lambda: events(g, "result"), 9, "win")[0]; took = time.time() - t; g.check("a point per second alone, none while contested", r["winners"] == [A] and r["reason"] == "score" and 10.4 < took < 12.6, (round(took, 1), r)); until(lambda: g.in_lobby(NAMES), 9, "lobby"); g.clean(NAMES)
    g.tune(voteSeconds=15, hillSeconds=5, kingMinutes=1, kingPoints=60); begin_with(g, "king"); loadout_menus(g); close_all(g); until(lambda: len(events(g, "hill")) >= 6, 30, "moves"); h = events(g, "hill")[1:]; g.check("the hill keeps moving, never to the same place", all(a["pos"] != b["pos"] and b["tick"] - a["tick"] == 100 for a, b in zip(h, h[1:])), h)
    x, z = stage(g); g.host(f"damage {B} 1000 minecraft:player_attack by {A}"); time.sleep(.5); g.check("the dead leave a star here too", count(g, "item") == 1); t = time.time()
    while time.time() < t + 8: put(A); time.sleep(.4)
    r = until(lambda: events(g, "result")[1:], 60, "time")[0]; g.check("on time, the most points win", r["reason"] == "time" and r["winners"] == [A], r); until(lambda: g.in_lobby(NAMES), 9, "lobby"); g.clean(NAMES)
def spot(g, n, far): x, z = far[n]; return x, int(g.host(f"games ground {math.floor(x)} 66 {math.floor(z)}")), z

def chamber(g):
    begin_with(g, "chamber"); until(lambda: g.gun_id(A), 6, "start"); time.sleep(.4); loaded = lambda n: sum(GUN(g.slot(n, 0))); guns = {g.slot(n, 0) for n in NAMES}; g.check("everyone has the same gun with one bullet", len(guns) == 1 and loaded(A) == 1, GUN(g.slot(A, 0))); g.check("and nothing else", all(len(g[n].state()["inv"]) == 5 for n in NAMES), g[A].state()["inv"])
    x, z = stage(g); g[C]("look 0 -80"); g[C]("shoot 30"); until(lambda: loaded(C) == 0, 2, "one shot"); t = time.time(); g[C]("reload"); time.sleep(2.5); g[C]("shot chamber_wait"); g.check("nothing to reload", loaded(C) == 0)
    until(lambda: loaded(C) == 1, 8, "the bullet comes back"); took = time.time() - t; said = [l for l in g.chat(C) if "Bullet in" in l]; g.check("an empty gun gets a bullet after 7 s, counted down", 6.5 < took < 7.6 and [l.split()[-1] for l in said] == list("7654321"), (round(took, 1), said))
    s = g[C].state(); g.tp(A, s["x"], DECK, s["z"] - 2); time.sleep(.8); g[A]("track " + C); time.sleep(.3)
    for how in ("melee", "attack " + C, "slot 4", "attack " + C): g[A](how); time.sleep(.9)
    g[A]("track "); g[A]("slot 0"); g.check("hitting someone does nothing", health(g, C) == 20 and not events(g, "kill"), health(g, C)); g.check("waiting never gives a second bullet", loaded(C) == loaded(A) == 1, (loaded(C), loaded(A))); stage(g)
    def shoot(victim):
        n = len(events(g, "kill")); s = g[victim].state(); g[A](f"lookat {s['x']} {s['y'] + .8} {s['z']}"); time.sleep(.3); g[A]("shoot 1"); until(lambda: len(events(g, "kill")) > n, 4, "one-shot kill"); time.sleep(.4)
    shoot(B); k = events(g, "kill")[-1]; g.check("a body shot kills", k["kind"] == "GUN" and not k["headshot"], k["weapon"]); g.check("and gives the bullet back", loaded(A) == 1, loaded(A)); g.check("no star", count(g, "item") == 0); until(lambda: g[B].state()["y"] < 100 and g.gun_id(B), 6, "respawn"); g.check("back in under 4 s with one bullet", loaded(B) == 1, loaded(B))
    g.kill(C, A); time.sleep(.5); g.check("a kill with a bullet left saves up a second", loaded(A) == 2, loaded(A)); until(lambda: g[C].state()["y"] < 100 and g.gun_id(C), 6, "respawn"); stage(g); shoot(B); g.check("both still there after a kill with one", loaded(A) == 2, loaded(A))
    until(lambda: g[B].state()["y"] < 100 and g.gun_id(B), 6, "respawn"); stage(g); shoot(B); r = until(lambda: events(g, "result"), 3, "win")[0]; g.check("first to the goal wins", r["winners"] == [A] and r["reason"] == "score", r); until(lambda: g.in_lobby(NAMES), 9, "lobby"); g.clean(NAMES)
    for revolver in ("tacz:taurus500", "tacz:taurus943"):
        g.tune(voteSeconds=20, bannedGuns=only(revolver)); begin_with(g, "chamber"); until(lambda: g.gun_id(A), 6, "start"); x, z = stage(g); time.sleep(1.2); s = g[B].state(); g[A](f"lookat {s['x']} {s['y'] + .8} {s['z']}"); time.sleep(.3); before, n = GUN(g.slot(A, 0)), len(events(g, "kill"))
        g[A]("mouse 0 1"); time.sleep(.8); g[A]("mouse 0 0"); time.sleep(.6); g.check("holding the trigger fires " + revolver, g.gun_id(A) == revolver and sum(before) == 1 and len(events(g, "kill")) == n + 1 and sum(GUN(g.slot(A, 0))) == 1, (g.gun_id(A), before, GUN(g.slot(A, 0)), events(g, "kill")[n:], g[A].state()["screen"], g[A].state()["lastShot"])); over(g, NAMES)

if __name__ == "__main__":
    part = sys.argv[1]
    tune = dict(guards=dict(comebackEarly=0, comebackLate=0), supplies=dict(supplyFirstSeconds=14, supplyEverySeconds=12, brStorm=STORM((60, 10, 60), (60, 10, 0))), king=dict(kingPoints=8), chamber=dict(chamberKills=4, bannedGuns=only("tacz:p320", "tacz:deagle", "tacz:glock_17", "tacz:m1911")), vampire=dict(comebackEarly=0, comebackLate=0), firstshot=dict(bannedGuns=only("tacz:ak47", "tacz:hk_g3", "tacz:p320", "tacz:glock_17"))).get(part, {})
    run(globals()[part], list(NAMES), 25626, **{"voteSeconds": 20, **tune})
