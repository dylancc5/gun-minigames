"""Battle royale over Open to LAN with a one-minute storm.
win:  loot, reload, healing, storm, comeback, second death, supply drop, winner, second match, cancel, TDM afterwards.
lose: armor damage, dropped gun, lost roll, disconnect, everyone dying to the storm at once, gliding off the island, twists.
full: the shipped storm timing at five times the speed, with nobody fighting; the final zone; one of three leaving.
sky:  a burst of screenshots during the opening drop."""
import sys, pathlib, traceback, time, math
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from harness import *
SCENE = sys.argv[1]; WIN = SCENE == "win"
RUN = ROOT / "run/clientAlpha"; DEBUG = RUN / "logs/debug.log"
MODES = dict(br="Battle Royale", tdm="Team Deathmatch", gungame="Gun Game", ffa="Free for All")
AUTO = {"ak47", "ak12", "ak74m", "aug", "g36k", "hk416d", "m4a1", "m16a1", "mk18", "qbz_191", "qbz_95", "qr_24", "scar_h", "scar_l", "type_81", "urgi", "uzi",
        "ump45", "vector45", "p90", "hk_mp5a5", "hk_mp7a1", "mcx_spear_lt", "m249", "pkm", "rpk", "fn_evolys", "cz75", "b93r", "tec_9"}
TWISTS = {"Double speed": None, "Vampire": None, "Headshots only": None,
          "Snipers only": {"ai_awp", "hm50b", "kar98", "m107", "m700", "m95", "mrad", "springfield1873", "svd", "m1866", "mk14", "scar_mk20", "sks_tactical", "spr15hb"},
          "Shotguns only": {"aa12", "db_long", "db_short", "m1014", "m1897", "m870", "spas_12"},
          "Pistols only": {"b93r", "cz75", "deagle", "deagle_golden", "glock_17", "hk_mk23", "lonetrail", "m1911", "m9a4", "p320", "rhino357", "taurus500", "taurus943", "tec_9", "timeless50"}}
STORM = [(26, 8, 45, 1), (8, 6, 20, 2), (8, 6, 7, 3), (5, 8, 0, 6)]
one_session(); t0 = time.time(); cs = []; failed = []; names = {}; seen = 0

def log(*a): print(f"[{time.time()-t0:5.1f}]", *a, flush=True)
def check(name, ok, *detail):
    log("PASS" if ok else "FAIL", name, *detail)
    if not ok: failed.append(name)
def tune(storm=STORM, **more):
    (RUN / "config").mkdir(parents=True, exist_ok=True)
    (RUN / "config/gungames.json").write_text(json.dumps(dict(version=4, voteSeconds=15, comebackEarly=float(WIN), comebackLate=float(WIN), tdmKills=2,
        brStorm=[dict(waitSeconds=w, shrinkSeconds=s, radius=r, damagePerSecond=d) for w, s, r, d in storm], **dict(supplyFirstSeconds=42 if WIN else 75), **more)))
def events(kind=None):
    """Events of the current match, live from the debug log."""
    out = []
    for l in DEBUG.read_text(errors="replace")[seen:].splitlines():
        i = l.find('{"event":')
        if i > 0: out.append(json.loads(l[i:]))
    return [e for e in out if kind in (None, e["event"])]
def dump(evs): print(*[json.dumps(e) for e in evs if e["event"] not in ("loot", "gun")], sep="\n")

def start(mode, twists=()):
    """Starts a mode, voting for the first offered twist out of the given ones, and returns it."""
    global seen
    seen = len(DEBUG.read_text(errors="replace"))
    for x in cs: x("slot 0")
    b("use"); until(lambda: "mode" in b.state()["screen"], 5, "main menu"); b("click " + next(i.split("=")[0] for i in until(lambda: b.state().get("slots"), 5, "modes") if i.endswith("=" + MODES[mode])))
    until(lambda: all("vote" in x.state()["screen"] for x in cs), 5, "vote open")
    slot, picked = next(((s.split("=")[0], t) for s in cs[0].state()["slots"] for t in twists if s.split("=")[1].startswith(t)), (None, None))
    if picked:
        for x in cs: x("click " + slot)
    if mode == "br": b("click 18"); time.sleep(.2)
    for x in cs: x("click 22")
    until(lambda: events("match"), 8, "match start")
    return picked
def land(n=3):
    until(lambda: all(x.state()["gliding"] for x in cs), 5, "all gliding")
    for x in cs:
        s = x.state(); x("look {} 75".format(math.degrees(math.atan2(s["x"] - 3000, -s["z"]))))
    until(lambda: len(events("land")) == n, 30, "all landed"); time.sleep(.3)
def lobby(who=None):
    who = who or cs
    until(lambda: all(x.state().get("held") == "Games" for x in who), 12, "back in lobby")
    s = [x.state() for x in who]
    check("everyone back in the lobby", all(abs(v["x"]) < 60 and v["mode"] == "adventure" and v["health"] == 20 and {i.split("=")[1] for i in v["inv"]} <= {"Games x1", "Play again x1"} for v in s), [(v["mode"], v["inv"]) for v in s])
def clean():
    chests = [c["pos"] for c in events("loot")[0]["chests"]] + [e["pos"] for e in events("supply_land")]
    host("forceload add 2890 -110 3110 110"); time.sleep(2)
    standing = [p for p in chests if "passed" not in host("execute if block {} {} {} air".format(*p))]
    loose = host("execute if entity @e[type=!player,x=2850,y=-60,z=-150,dx=300,dy=300,dz=300]")
    host("forceload remove all")
    check("no chests or items left", not standing and "passed" not in loose, len(chests), "spots checked", standing, loose)
def rules(): return [host("gamerule " + r).split()[-1] for r in ("naturalRegeneration", "doMobSpawning", "doDaylightCycle", "doImmediateRespawn", "fallDamage")]

def outside(c, x, z): return math.hypot(x - c["x"], z - c["z"]) - c["radius"]
def circle(k): return events("storm")[0]["circles"][k]
def heal(x): host(f"effect give {names[x]} minecraft:instant_health 1 5"); time.sleep(.4)
def tp(x, px, pz, y=None):
    """To the middle of a block, so nobody ends up inside the wall next to it."""
    px, pz = math.floor(px) + .5, math.floor(pz) + .5; host(f"tp {names[x]} {px:.2f} {y or host(f'games ground {math.floor(px)} 110 {math.floor(pz)}')} {pz:.2f}")
DECK = 121
def deck(at, block="smooth_stone"):
    """A platform above the hills for staged gunfights; block "air" takes it away again."""
    x, z = math.floor(at[0]), math.floor(at[1]); host(f"fill {x-12} {DECK-1} {z-12} {x+12} {DECK-1} {z+12} {block}")
def hold(x, want):
    """Selects the hotbar slot whose item name contains the text."""
    slot = next((i.split("=")[0] for i in x.state()["inv"] if want in i and int(i.split("=")[0]) < 9))
    x("slot " + slot); time.sleep(.4)
def hold_gun(x):
    for i in x.state()["inv"]:
        n = int(i.split("=")[0])
        if n < 9:
            x(f"slot {n}")
            if x.state().get("gun", "tacz:none")[5:] in AUTO: time.sleep(.5); return x.state()
    raise RuntimeError("no automatic gun in the hotbar")
def arm(x):
    host('item replace entity ' + names[x] + ' hotbar.0 with tacz:modern_kinetic_gun[minecraft:custom_data={GunId:"tacz:ak47",GunCurrentAmmoCount:30,GunFireMode:"SEMI",HasBulletInBarrel:1b}]')
    x("slot 0"); time.sleep(1)
def standing(name):
    """1 while CBR still counts the player, so its storm can hurt them."""
    host(f"execute store result storage br:test n int 1 run battleroyale api teamManager hasStandingGamePlayer {name}")
    return int(host("data get storage br:test n").split()[-1])
def open_chest(x, pos):
    """Walk up and open it the way a player does, through the use key."""
    px, py, pz = pos
    host(f"tp {names[x]} " + host(f"games stand {px} {py} {pz}")); time.sleep(.5)
    x(f"lookat {px+0.5} {py+0.5} {pz+0.5}"); time.sleep(.2); x("press")
    until(lambda: x.state()["screen"].endswith((":Chest", ":Barrel")), 4, f"chest opens at {pos} holding {x.state()['held']}")
    return [s for s in x.state()["slots"] if int(s.split("=")[0]) < 27]
def take(x, slots):
    for s in slots: x("quickmove " + s.split("=")[0])
    x("close"); time.sleep(.3)
def duel(shooter, victim, at, timeout=25):
    n = len(events("kill"))
    deck(at); tp(shooter, at[0] - 3, at[1], DECK); tp(victim, at[0] + 3, at[1], DECK)
    shooter("track " + names[victim]); time.sleep(.6); end = time.time() + timeout
    while time.time() < end and len(events("kill")) == n:
        shooter("shoot 25"); time.sleep(.5)
        if shooter.state().get("ammo") == 0: shooter("reload"); time.sleep(2.5)
    shooter("track "); tp(shooter, *at, host(f"games ground {math.floor(at[0])} {DECK-2} {math.floor(at[1])}")); deck(at, "air")
    return events("kill")[n]
def chest_with(*wants):
    """The chest nearest to the first circle holding an item for each test given."""
    found = [c for c in events("loot")[0]["chests"] if all(any(w(i.split(" x")[0]) for i in c["items"]) for w in wants)]
    return min(found, key=lambda c: outside(circle(0), c["pos"][0], c["pos"][2]))
AUTO_GUN = lambda i: i[5:] in AUTO
AMMO = lambda i: i == "minecraft:arrow"
HEALING = lambda i: i in ("minecraft:paper", "minecraft:golden_apple")

def win():
    before = rules()
    log("---- match 1"); start("br"); began = time.time()
    until(lambda: all(x.state()["gliding"] for x in cs), 5, "gliding"); s = [x.state() for x in cs]; b("shot br_glide")
    check("everyone glides in", all(v["y"] > 110 and "38=Glider x1" in v["inv"] for v in s), [(round(v["x"]), round(v["y"]), round(v["z"])) for v in s])
    land(); s = [x.state() for x in cs]
    check("elytra gone, no fall damage", all(v["inv"] == [] and v["health"] == 20 and not v["gliding"] for v in s), [e["pos"] for e in events("land")], round(time.time() - began, 1), "s")
    chests = events("loot")[0]["chests"]
    check("chests stand", all("passed" in host("execute if block {} {} {} chest".format(*c["pos"])) for c in chests), len(chests))
    tp(c, *chest_with(HEALING)["pos"][::2]); first, second = chest_with(AUTO_GUN, AMMO), chest_with(HEALING)
    got = open_chest(a, first["pos"]); a("shot br_chest"); take(a, got); v = hold_gun(a); log("looted", v["inv"], v["gun"], v["ammo"], v["reserve"])
    a("look 0 -20"); a("shoot 10"); time.sleep(.8); shot = a.state()["ammo"]; a("reload"); until(lambda: a.state()["reserve"] < v["reserve"], 12, "reload"); w = a.state()
    check("loot gun fires and reloads from its reserve", shot < v["ammo"] and w["ammo"] > shot and w["reserve"] < v["reserve"], v["ammo"], shot, w["ammo"], "reserve", v["reserve"], w["reserve"])
    hold(a, "Ammo"); a("press"); time.sleep(.4); hold_gun(a); check("ammo pack tops up the gun", a.state()["reserve"] > w["reserve"], w["reserve"], a.state()["reserve"])
    hold_gun(a); got = open_chest(a, second["pos"]); check("chest opens with a gun in hand", True, got); take(a, [i for i in got if "Bandage" in i or "Medkit" in i])
    heals = next(n for n in ("Bandage", "Medkit") if any(n in i and int(i.split("=")[0]) < 9 for i in a.state()["inv"])); gain = dict(Bandage=4, Medkit=16)[heals]
    host("damage Alpha 12 minecraft:generic"); time.sleep(.5); hurt = a.state()["health"]; hold(a, heals); a("look 0 -60"); a("press " + dict(Bandage="28", Medkit="58")[heals]); time.sleep(3.4)
    check("healing item heals", a.state()["health"] == min(20, hurt + gain), heals, hurt, a.state()["health"])
    hold_gun(a); a("look 0 -40"); a("mouse 1 1"); time.sleep(.4); aimed = a.state()["aiming"]; a("mouse 1 0"); time.sleep(.4); check("right mouse aims and lets go", "gun" in a.state() and aimed and not a.state()["aiming"], a.state()["held"])
    px, py, pz = first["pos"]; host("tp Alpha " + host(f"games stand {px} {py} {pz}")); time.sleep(.5); a(f"lookat {px+0.5} {py+0.5} {pz+0.5}"); time.sleep(.2); a("mouse 1 1"); time.sleep(.15); a("mouse 1 0"); time.sleep(1)
    check("right mouse opens a chest once with a gun in hand", "gun" in a.state() and a.state()["screen"].endswith(":Chest") and not a.state()["aiming"], a.state()["held"], a.state()["screen"]); a("close"); time.sleep(.5); check("chest stays closed", a.state()["screen"] == "")
    z = circle(1)
    for x, d in ((a, -8), (b, 8)): tp(x, z["x"] + d, z["z"]); heal(x)
    until(lambda: events("match") and time.time() - began > 35.5, 60, "first shrink"); z = circle(0)
    tp(c, z["x"], z["z"]); time.sleep(.3); heal(c); time.sleep(2); safe = c.state()["health"]
    far = max([(2902, -98), (3098, -98), (2902, 98), (3098, 98)], key=lambda p: outside(z, *p))
    tp(c, *far); time.sleep(.3); c(f"lookat {z['x']} 75 {z['z']}"); time.sleep(2.7); hurt = c.state()["health"]; c("shot br_storm_outside")
    check("storm hurts outside and not inside", safe == 20 and hurt < 20, "inside", safe, "outside", hurt)
    z = circle(1); mid = (z["x"], z["z"]); tp(c, mid[0], mid[1] + 12); heal(c)
    host("give Bravo minecraft:diamond 3"); hold_gun(a); heal(b); k = duel(a, b, mid); log("kill", k)
    check("dead player rolls as a spectator", b.state()["mode"] == "spectator"); b("shot br_eliminated")
    drops = host(f"execute if entity @e[type=item,x={k['victimPos'][0]-5},y=50,z={k['victimPos'][2]-5},dx=10,dy=90,dz=10]"); check("items drop at the body", "passed" in drops, drops)
    time.sleep(2); b("shot br_reels_spin"); c("shot br_reels_watch"); time.sleep(1.7); b("shot br_reels_end")
    e = until(lambda: [x for x in events("comeback") if x["player"] == "Bravo"], 6, "comeback roll")[0]; check("comeback roll won", e["won"], e)
    until(lambda: b.state()["gliding"], 4, "Bravo gliding again"); b("shot br_comeback")
    until(lambda: any(e["player"] == "Bravo" and e["comeback"] for e in events("land")), 20, "Bravo landed"); time.sleep(.3); v = b.state()
    spot = [e for e in events("land") if e["player"] == "Bravo"][-1]["pos"]; check("a passive comeback lands in the safe zone", outside(circle(0), spot[0], spot[2]) < 0, spot, circle(0))
    check("comeback gives one gun", len(v["inv"]) == 1 and "gun" in v, v["inv"], v.get("gun"))
    full = v["health"]; tp(b, *far); time.sleep(1.5); check("storm still hurts after a comeback", b.state()["health"] < full, full, b.state()["health"])
    hold_gun(a); duel(a, b, mid); time.sleep(.5)
    check("second death is final", any(e["player"] == "Bravo" for e in events("out")) and b.state()["mode"] == "spectator", events("out"))
    sup = until(lambda: events("supply"), 30, "supply drop")[0]; px, py, pz = sup["pos"]
    until(lambda: events("supply_land") or events("result"), 20, "supply lands"); c("shot br_hud")
    a("close"); heal(c); heal(a); got = open_chest(a, sup["pos"]); a("shot br_supply_chest"); a("close"); check("supply drop loot", len(got) >= 6, events("supply_land")[0]["items"])
    last = circle(-1); tp(a, last["x"], last["z"]); heal(a)
    until(lambda: events("result"), 60, "winner"); r = events("result")[0]; time.sleep(.3); a("shot br_win"); b("shot br_win_b"); dump(events())
    check("one winner", len(r["winners"]) == 1, r); one = events()
    lobby(); clean(); check("gamerules restored", rules() == before, before, rules())
    check("no teams or scoreboards left", "no teams" in host("team list") and "no objectives" in host("scoreboard objectives list"), host("team list"), host("scoreboard objectives list"))

    pick = lambda evs, n: next(e for e in evs if e["event"] == n)
    spots = lambda evs: {tuple(c["pos"]) for c in pick(evs, "loot")["chests"]}
    log("---- match 2"); start("br"); until(lambda: events("loot"), 5, "loot")
    check("different center and loot", pick(one, "storm")["circles"] != pick(events(), "storm")["circles"] and spots(one) != spots(events()), "shared chest spots", len(spots(one) & spots(events())))
    land(); barrels = [p for p in spots(events()) if "passed" in host("execute if block {} {} {} barrel".format(*p))]
    if barrels: got = open_chest(a, barrels[0]); a("close"); check("a covered barrel opens", len(got) > 0, len(barrels), "barrels", got)
    shut = [p for p in spots(events()) if host("games stand {} {} {}".format(*p)) == "none"]; check("every chest can be opened from somewhere", not shut, shut); deck((3000, 0))
    host("item replace entity Bravo hotbar.0 with minecraft:ender_pearl"); tp(b, 3000, 0, DECK); b("slot 0"); b("look 0 -20"); time.sleep(.6); b("press"); until(lambda: b.state()["z"] > 5, 6, "pearl teleport"); check("ender pearl teleports", True, round(b.state()["z"]), "blocks, health", b.state()["health"])
    host("item replace entity Charlie hotbar.0 with minecraft:snowball"); tp(c, 3000, 0, DECK); c("slot 0"); c("lookat 3000 121 9"); time.sleep(.6); c("press"); time.sleep(2.5); c("look 0 0"); time.sleep(.3); c("shot br_smoke")
    host("games cancel"); until(lambda: events("result"), 5, "cancelled"); lobby(); clean(); host("forceload add 2980 -20 3020 20"); time.sleep(1); deck((3000, 0), "air"); host("forceload remove all")

    log("---- TDM after BR"); start("tdm"); time.sleep(1); [x("close") for x in cs]; time.sleep(1.2); build_stage(host)
    red = host("team list gungames_Red"); side = {x: names[x] in red for x in cs}
    lone = next(x for x in cs if list(side.values()).count(side[x]) == 1); foe = next(x for x in cs if x is not lone)
    host(f"tp {names[lone]} 5000 64 0"); host(f"tp {names[foe]} 5006 64 0"); host(f'item replace entity {names[lone]} hotbar.0 with tacz:modern_kinetic_gun[minecraft:custom_data={{GunId:"tacz:ak47",GunCurrentAmmoCount:30,GunFireMode:"AUTO",HasBulletInBarrel:1b}}]'); lone("slot 0"); time.sleep(1); lone("track " + names[foe]); time.sleep(.6); lone("shoot 60")
    until(lambda: events("kill"), 8, "TDM kill"); check("TDM kill after BR", True, events("kill")[0]["weapon"]); lone("track "); host("games cancel"); lobby()

def lose():
    log("---- match 1"); start("br"); land()
    z = circle(0); deck((z["x"], z["z"])); tp(a, z["x"] + 1, z["z"], DECK); tp(c, z["x"] + 4, z["z"], DECK); tp(b, z["x"], z["z"] + 20)
    arm(a); slots = dict(head="helmet", chest="chestplate", legs="leggings", feet="boots")
    for kind in ("none", "leather", "iron", "diamond"):
        for slot, piece in slots.items(): host(f"item replace entity Charlie armor.{slot} with " + ("minecraft:air" if kind == "none" else f"minecraft:{kind}_{piece}"))
        heal(c); s = c.state(); a(f"lookat {s['x']} {s['y']+0.9} {s['z']}"); time.sleep(.6); a("shoot 1"); until(lambda: c.state()["health"] < 20, 3, "armor hit"); time.sleep(.2)
        log(f"AK-47 body shot, {kind} armor {c.state()['armor']}: {20 - c.state()['health']:.2f} damage")
    a("drop"); time.sleep(.6); gone = a.state().get("gun"); on_floor = host("execute if entity @e[type=item,name=!Alpha]"); host("tp @e[type=item] Alpha"); time.sleep(2.5); a("slot 0"); time.sleep(.5)
    check("a dropped gun can be picked up again", gone is None and a.state().get("gun") == "tacz:ak47", gone, on_floor, a.state()["inv"])
    tp(c, z["x"], z["z"] + 20); k = duel(a, b, (z["x"], z["z"])); time.sleep(3.2); b("shot br_lose_spin")
    e = until(lambda: events("comeback"), 6, "roll")[0]; time.sleep(.3); b("shot br_out")
    check("lost roll is out for good", not e["won"] and events("out")[0]["place"] == 3 and b.state()["mode"] == "spectator", e, events("out"))
    check("Charlie is still alive before leaving", c.state()["mode"] == "adventure"); c("disconnect"); r = until(lambda: events("result"), 5, "win by disconnect")[0]; check("last player wins when the other leaves", r["winners"] == ["Alpha"], r); dump(events())
    lobby([a, b]); clean(); c(f"connect 127.0.0.1:{PORT}"); until(lambda: "mode" in c.state(), 30, "rejoin"); lobby()

    log("---- match 2: nobody fights"); tune([(12, 3, 5, 10), (30, 5, 3, 10), (5, 5, 0, 10)]); start("br"); land(); far = [(2905, -95), (3095, -95), (2905, 95)]
    if outside(circle(0), *far[0]) < 0 or outside(circle(0), *far[1]) < 0 or outside(circle(0), *far[2]) < 0: far = [(3095, 95)] * 3
    for x, p in zip(cs, far): tp(x, *p)
    r = until(lambda: events("result"), 30, "all dead"); dump(events()); deaths = [e["tick"] for e in events("kill")]
    check("everyone dying at once is a draw after the rolls", len(set(deaths)) == 1 and r[0]["winners"] == [] and r[0]["tick"] >= deaths[0] + 110 and all(e["place"] == 1 for e in events("out")), deaths, r); lobby(); clean()

    log("---- gliding away from the island"); tune(); start("br"); until(lambda: all(x.state()["gliding"] for x in cs), 5, "gliding"); up = time.time()
    away = lambda s: c("look {} 0".format(math.degrees(math.atan2(-(s["x"] - 3000), s["z"])))); far = []
    while time.time() < up + 50 and not any(e["player"] == "Charlie" for e in events("land")):
        s = c.state(); far.append(max(abs(s["x"] - 3000), abs(s["z"]))); time.sleep(.15)
        if s["gliding"]: away(s)
    hp = c.state()["health"]; lands = {e["player"]: e for e in events("land")}; spot = lands.get("Charlie", {}).get("pos", [3000, 0, 0]); in_storm = outside(circle(0), spot[0], spot[2]) > 0
    check("players who never steer land on the island", all(p in lands and lands[p]["tick"] < 200 and abs(lands[p]["pos"][0] - 3000) < 100 and abs(lands[p]["pos"][2]) < 100 for p in ("Alpha", "Bravo")), lands)
    check("a player who keeps gliding off is brought down", max(far) < 170 and "Charlie" in lands and lands["Charlie"]["tick"] < 800 and (hp == 20 or in_storm), "furthest", round(max(far)), "health", hp, "landed in the storm" if in_storm else "landed in the safe area", lands.get("Charlie")); host("games cancel"); lobby()

    tune(); left = list(TWISTS)
    for _ in range(3):
        twist = start("br", left); left.remove(twist); log("---- twist:", twist); until(lambda: events("loot"), 5, "loot")
        guns = {i[5:] for c in events("loot")[0]["chests"] for i in c["items"] if i.startswith("tacz:")}
        t = time.time(); land(); s = [x.state() for x in cs]; health = 20
        check(f"{twist}: loot, landing and health", events("match")[0]["twist"] == twist.upper().replace(" ", "_") and guns <= (TWISTS[twist] or guns) and all(v["health"] == health for v in s),
              len(guns), "kinds of gun, landed in", round(time.time() - t, 1), "s, health", [v["health"] for v in s], sorted(guns) if TWISTS[twist] else "")
        host("games cancel"); lobby()

def full():
    (RUN / "config/gungames.json").write_text(json.dumps(dict(version=4, voteSeconds=15)))
    start("br"); land(); z = events("storm")[0]["circles"][-1]
    host("team modify gungames_solo collisionRule never"); deck((z["x"], z["z"]))
    host("tick rate 100")
    try:
        deadline = time.time() + 200
        while not events("result") and time.time() < deadline:
            for x in cs:
                if x.state()["mode"] != "spectator": tp(x, z["x"], z["z"], DECK)
            time.sleep(1)
    finally: host("tick rate 20")
    r = until(lambda: events("result"), 5, "the storm ends the match")[0]; dump(events())
    check("a tie in the final zone is a draw with no rolls", r["winners"] == [] and not events("comeback") and [e["place"] for e in events("out")] == [1, 1, 1], events("out"))
    check("a full match ends by itself", 385 <= r["seconds"] <= 480, r["seconds"], "s", r["reason"]); check("a supply drop every 90 s until the final zone", [e["tick"] for e in events("supply")] == [1500, 3300, 5100, 6900], events("supply")); lobby(); clean()

    log("---- a roll that would end in the final zone"); tune([(12, 3, 5, 10), (4, 5, 0, 10)]); start("br"); land()
    for x in cs: tp(x, *max([(2905, -95), (3095, -95), (2905, 95), (3095, 95)], key=lambda p: outside(circle(0), *p)))
    r = until(lambda: events("result"), 30, "all dead")[0]; died = events("kill")[0]["tick"]; final = events("storm")[0]["closesAt"][-1] - 80
    check("no roll when it would end in the final zone", died < final and not events("comeback") and r["tick"] <= died + 1, "died", died, "final zone", final, r); lobby()

    log("---- one of three leaves"); tune(); start("br"); land(); mid = (circle(1)["x"], circle(1)["z"])
    box = chest_with(AUTO_GUN); take(c, open_chest(c, box["pos"])); bag = c.state()["inv"]; at = c.state(); c("disconnect")
    until(lambda: events("leave"), 5, "leave event"); time.sleep(1.5); near = host(f"execute if entity @e[type=item,x={at['x']},y={at['y']},z={at['z']},distance=..6]")
    check("the leaver's items drop and the match goes on", bag and "passed" in near and not events("result"), bag, near)
    c(f"connect 127.0.0.1:{PORT}"); until(lambda: "mode" in c.state(), 30, "rejoin"); lobby([c])
    check("the storm forgets the leaver", standing("Alpha") == 1 and standing("Charlie") == 0 and not events("result"), standing("Alpha"), standing("Charlie"))
    tp(b, *mid); heal(b); arm(a); duel(a, b, mid); r = until(lambda: events("result"), 15, "winner")[0]; check("the other two finish the match", r["winners"] == ["Alpha"], r); lobby(); clean()

def sky():
    start("br"); t = time.time(); seen_from = []
    for i in range(8):
        time.sleep(max(0, t + .5 * i - time.time())); v = b.state(); seen_from.append((round(time.time() - t, 1), round(v["y"]))); b(f"shot br_sky_{i}")
    log("height while gliding", seen_from); host("games cancel"); lobby()

tune()
try:
    cs = [client(n) for n in ("Alpha", "Bravo", "Charlie")]
    [c.wait() for c in cs]; log("clients up")
    a, b, c = cs; names = {a: "Alpha", b: "Bravo", c: "Charlie"}
    a("open Games"); until(lambda: "mode" in a.state(), 40, "host world"); host = Box(RUN / "integrated"); a(f"publish {PORT}")
    for x in (b, c): x(f"connect 127.0.0.1:{PORT}")
    for x in (b, c): until(lambda: "mode" in x.state(), 40, "join")
    time.sleep(1); dict(win=win, lose=lose, full=full, sky=sky)[SCENE]()
except Exception:
    traceback.print_exc(); failed.append("crashed")
    for x in cs:
        try: log(x.dir.name, x.state())
        except Exception as ex: log(x.dir.name, ex)
    dump(events()[-25:])
finally:
    close(None, cs)
    for g in cs: print(g.dir.name, g.errors()[:8])
    log("FAILED: " + ", ".join(failed) if failed else "ALL PASSED")
    if failed: sys.exit(1)
