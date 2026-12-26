"""Gun game with three real clients: climbing, late guns, melee setback, late join, knife win, last player standing.
`play_gungame.py specials` covers rocket double kills, endless minigun ammo, the time cap and full 20-gun ladders."""
import pathlib, sys
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from lan import *

SPAWNS = set()

def play(g):
    A, B, C = "Alpha", "Bravo", "Charlie"
    ladder = [None] * 3
    kills = lambda: sum("] " in l for l in g.chat(A))
    def kill(shooter, victim, spare, far=5):
        n = kills()
        g.tp(spare, 5000, 64, 25); g.tp(shooter, 5000, 64, 0); g.tp(victim, 5000 + far, 64, 0)
        time.sleep(1.1)
        return g.shoot(shooter, victim, lambda: kills() > n)
    def knife(attacker, victim):
        n = kills()
        g.tp(attacker, 5000, 64, 0); g.tp(victim, 5002, 64, 0); g[attacker]("slot " + ("0" if "Knife" in g[attacker].state()["held"] else "1"))
        time.sleep(1.2); g[attacker]("track " + victim); time.sleep(.2); g[attacker]("attack " + victim); g[attacker]("track ")
        until(lambda: kills() > n, 3, "knife kill"); time.sleep(2.3)

    g.menu(B, "gungame"); time.sleep(.6); g[A]("shot gg_vote"); g.ready(A, B, C)
    until(lambda: g.gun_id(A), 5, "start"); time.sleep(.6)
    for n in (A, B, C): g[n]("close")
    first = {n: g.slot(n, 0) for n in (A, B, C)}
    g.check("same first gun and attachments for all", len(set(first.values())) == 1, g.gun_id(A))
    g.check("knife carried", all("Knife" in g.slot(n, 1) for n in (A, B, C)))
    g.check("no armor", all(g[n].state()["armor"] == 0 for n in (A, B, C)))
    ladder[0] = g.gun_id(A); g[A]("shot gg_start")
    g.host("setblock 5000 62 28 barrel"); g.host(f"item replace block 5000 62 28 container.0 from entity {A} hotbar.0")

    g.check("gun kill", kill(A, B, C)); time.sleep(.3)
    ladder[1] = g.gun_id(A)
    g.check("kill advances one level", ladder[1] and ladder[1] != ladder[0], f"{ladder[0]} -> {ladder[1]}")
    g.check("new gun full", g[A].state().get("ammo", 0) > 0, g[A].state())
    until(lambda: g[B].state()["y"] < 75, 4, "respawn"); s = g[B].state()
    g.check("respawns after the kill cam with own gun", s["health"] == 20 and s["y"] < 75 and s["mode"] == "adventure" and g.gun_id(B) == ladder[0], s)
    g[A]("shot gg_levelup")

    g.host(f"item replace entity {A} hotbar.0 from block 5000 62 28 container.0")
    g.check("kill with previous gun", kill(A, C, B)); time.sleep(2.4)
    late = g.gun_id(A)
    knife(B, A); time.sleep(.3)
    g.check("melee sets the victim back", g.gun_id(A) == ladder[0], g.gun_id(A))
    g.check("melee kill does not advance the killer", g.gun_id(B) == ladder[0], g.gun_id(B))
    g.check("previous gun did not advance", late == ladder[0], "still holding the swapped-in gun")
    knife(C, A); time.sleep(.3)
    g.check("never below the first level", g.gun_id(A) == ladder[0])
    g.host("damage Charlie 1000 minecraft:generic"); time.sleep(.4)
    g.check("world death costs nothing", g.gun_id(C) == ladder[0])

    g[C]("disconnect"); time.sleep(1)
    g.check("gun kill", kill(A, B, "@e[type=marker]")); time.sleep(2.4)
    g.check("gun kill", kill(B, A, "@e[type=marker]")); time.sleep(2.4)
    g[C](f"connect 127.0.0.1:{g.port}"); until(lambda: "mode" in g[C].state(), 40, "rejoin"); time.sleep(1)
    g.menu(C, "gungame"); until(lambda: g.gun_id(C), 5, "late join"); time.sleep(.3)
    g.check("late join at the lowest level", g.gun_id(C) == ladder[1], g.gun_id(C))
    g.check("gun kill", kill(A, B, C)); time.sleep(2.4)
    ladder[2] = g.gun_id(A)
    g.check("gun kill", kill(A, C, B)); time.sleep(2.4)
    s = g[A].state()
    g.check("knife level: knife only", "Knife" in s["held"] and not g.slot(A, 1), s["held"])
    g.check("knife announced", any("on the knife" in l for l in g.chat(B)))
    g[A]("shot gg_knife"); g[B]("shot gg_guest")
    knife(A, C); time.sleep(.5); g[C]("shot gg_win")
    until(lambda: g.in_lobby((A, B, C)), 9, "lobby"); g.clean((A, B, C))
    rows = g.matches()[-1]
    for r in rows: print("   ", json.dumps(r))
    g.check("ladder in log is distinct", rows[1]["guns"] == ladder and len(set(ladder)) == 3, rows[1]["guns"])
    ups = [r["tick"] for r in rows if r["event"] == "level" and r["change"] == 1]
    late_tick = next(r["tick"] for r in rows if r["event"] == "kill" and r["victim"] == C)
    g.check("late kill logged without a level", late_tick not in ups and len(ups) == 5, (late_tick, ups))
    g.check("winner by knife", rows[-1]["winners"] == [A] and rows[-1]["reason"] == "knife")

    g.menu(C, "gungame"); g.ready(A, B, C); until(lambda: g.gun_id(A), 5, "second match"); time.sleep(.5)
    g.check("second match starts over", len({g.slot(n, 0) for n in (A, B, C)}) == 1, g.gun_id(A))
    g[B]("disconnect"); time.sleep(.6); g[C]("disconnect")
    until(lambda: g.in_lobby((A,)), 9, "lobby"); g.clean((A,))
    g.check("last player wins", g.matches()[-1][-1]["winners"] == [A] and g.matches()[-1][-1]["reason"] == "last player", g.matches()[-1][-1])

def specials(g):
    A, B, C = names = ("Alpha", "Bravo", "Charlie")
    def start(**tuning):
        g.tune(voteSeconds=15, **tuning)
        g.menu(B, "gungame"); g.ready(*names); until(lambda: g.gun_id(A), 5, "start"); time.sleep(.3)
        for n in names: g[n]("close")
    def stop():
        g.host("games cancel"); g.host("tick sprint 110"); until(lambda: g.in_lobby(names), 9, "lobby")

    start(gunGameGuns=2, gunGameMaxSpecials=9999, bannedGuns=only("tacz:rpg7", "tacz:m320", *RIFLES))
    while g.gun_id(A) != "tacz:rpg7": stop(); start(gunGameGuns=2, gunGameMaxSpecials=9999, bannedGuns=only("tacz:rpg7", "tacz:m320", *RIFLES))
    first = g.gun_id(A); g[A]("shot gg_rocket")
    g.tp(A, 5000, 64, 0); g.tp(B, 5015, 64, 0); g.tp(C, 5015, 64, 1); time.sleep(1.1)
    g.check("one rocket, two kills", g.shoot(A, B, lambda: sum("] " in l for l in g.chat(A)) >= 2, 10))
    until(lambda: all(g[n].state()["y"] < 75 for n in (B, C)), 5, "both respawn"); path = []
    for _ in range(12): path.append([(round(q["x"], 1), round(q["y"], 1), round(q["z"], 1)) for q in (g[B].state(), g[C].state())]); time.sleep(.06)
    SPAWNS.update(tuple(map(float, l.split())) for l in g.host("games spawns").splitlines())
    g.check("respawned victims are not thrown by the blast", all(q in SPAWNS for p in path for q in p), sorted({q for p in path for q in p}))
    time.sleep(.4); g.check("double kill is one level", g.gun_id(A) not in (None, first) and "Knife" not in g[A].state()["held"], g.gun_id(A))
    stop()
    rows = g.matches()[-1]; kills = [r for r in rows if r["event"] == "kill"]
    print("   ", *[json.dumps(r) for r in rows if r["event"] in ("ladder", "kill", "level")], sep="\n    ")
    g.check("both kills credit the launcher in the same tick", len(kills) == 2 and {k["weapon"] for k in kills} == {first} and kills[0]["tick"] == kills[1]["tick"])
    g.check("one level event", sum(r["event"] == "level" for r in rows) == 1)

    start(gunGameGuns=1, gunGameMaxSpecials=9999, gunGameMinutes=1, bannedGuns=only("tacz:minigun", *RIFLES))
    reserve = re.search(r"MaxDummyAmmo: (\d+)", g.slot(A, 0))[1]
    g[A]("look 0 -60"); g[A]("shoot 200"); time.sleep(10.5)
    g.log("minigun", reserve, re.search(r"[^x]DummyAmmo: (\d+)", g.slot(A, 0)))
    g.host("tick sprint 1200"); until(lambda: g.in_lobby(names), 15, "time cap"); rows = g.matches()[-1]
    shots = sum(r["shots"] for r in rows if r["event"] == "gun")
    g.check("minigun outlasts its reserve", shots > int(reserve) * 1.5, f"{shots} shots, {reserve} in reserve")
    g.check("time cap with equal levels is a draw", rows[-1]["reason"] == "draw" and rows[-1]["winners"] == [], rows[-1])

    kind = types()
    for i in range(6):
        start(); stop()
        guns = g.matches()[-1][1]["guns"]; t = [kind[x] for x in guns]
        special = [x for x in guns if kind[x] == "rpg" or x == "tacz:minigun"]
        g.check(f"ladder {i + 1}", len(guns) == len(set(guns)) == 20 and len(special) <= 2 and all(a != b for a, b in zip(t, t[1:])),
                f"{len(set(t))} types, specials {special}: " + " ".join(x[5:] for x in guns))

if __name__ == "__main__":
    scenario = specials if "specials" in sys.argv else play
    run(scenario, ["Alpha", "Bravo", "Charlie"], 25611, gunGameGuns=3, voteSeconds=15, bannedGuns=only(*RIFLES))
