import sys, time, pathlib, traceback
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from harness import *
t0 = time.time()
srv, cs = server(), []
try:
    cs = [client(n) for n in ("Alpha", "Bravo")]
    srv.wait(); [c.wait() for c in cs]
    print("up", round(time.time() - t0, 1))
    for c in cs: c("connect 127.0.0.1:25599")
    for c in cs: until(lambda: "mode" in c.state(), 40, "join")
    print("joined", round(time.time() - t0, 1), srv("list"))
    a, b = cs
    rules = lambda: [srv("gamerule " + r).split()[-1] for r in ("naturalRegeneration", "doMobSpawning", "doDaylightCycle", "doImmediateRespawn")]
    print("rules before", rules())
    for cmd in ["config game zone switch gate", "config game gamerule switch gate", "game init"]:
        print(cmd, "->", srv("battleroyale " + cmd))
    time.sleep(.5); print("start ->", srv("battleroyale game start")); time.sleep(1.5)
    print("in game", a.state(), "\nrules", rules(), srv("team list"))
    srv("tp Alpha 0 -60 0"); srv("tp Bravo 5 -60 0")
    srv('give Alpha tacz:modern_kinetic_gun[minecraft:custom_data={GunId:"tacz:ak47",GunCurrentAmmoCount:30,GunFireMode:"AUTO",HasBulletInBarrel:1b}]')
    a("slot 0"); time.sleep(1); a("look 90 -5"); time.sleep(.3); a("shot zone1")
    srv("tp Bravo 25 -60 0")
    until(lambda: b.state()["health"] < 20, 25, "zone damage"); print("zone hurt Bravo at 25 blocks", b.state()["health"])
    srv("tp Bravo 5 -60 0"); a("shot zone2"); a("track Bravo"); time.sleep(.5); a("shoot 60"); time.sleep(4)
    print("alpha", a.state(), "\nbravo", b.state(), "\nchat", a("chat"))
    print("rules after win", rules(), srv("team list"))
    for n in ("Alpha", "Bravo"): srv("gamemode survival " + n); srv("effect give " + n + " minecraft:instant_health 1 5")
    srv("tp Alpha 60 -60 0"); srv("tp Bravo 65 -60 0"); time.sleep(4)
    print("outside old zone, after match", a.state()["health"], b.state()["health"])
    srv('item replace entity Alpha weapon.mainhand with tacz:modern_kinetic_gun[minecraft:custom_data={GunId:"tacz:ak47",GunCurrentAmmoCount:30,GunFireMode:"AUTO",HasBulletInBarrel:1b}]')
    time.sleep(1); a("shoot 40"); time.sleep(2.5); print("PvP still works after match", b.state())
except Exception:
    traceback.print_exc()
finally:
    close(srv, cs)
    for g in [srv, *cs]: print(g.dir.name, g.errors()[:6])
    print("total", round(time.time() - t0, 1))
