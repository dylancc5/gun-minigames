"""TDM over Open to LAN: Alpha hosts, Bravo and Charlie join as non-ops."""
import sys, pathlib, traceback, time, glob
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from harness import *
one_session(); t0 = time.time(); cs = []; failed = []
def log(*a): print(f"[{time.time()-t0:5.1f}]", *a, flush=True)
conf = ROOT / "run/clientAlpha/config"; conf.mkdir(parents=True, exist_ok=True)
(conf / "gungames.json").write_text(json.dumps(dict(version=4, tdmKills=4, voteSeconds=15)))
try:
    cs = [client(n) for n in ("Alpha", "Bravo", "Charlie")]
    [c.wait() for c in cs]; log("clients up")
    a, b, c = cs
    a("open Games"); until(lambda: "mode" in a.state(), 40, "host world")
    host = Box(ROOT / "run/clientAlpha/integrated")
    build_stage(host); log("publish", a(f"publish {PORT}")); 
    for x in (b, c): x(f"connect 127.0.0.1:{PORT}")
    for x in (b, c): until(lambda: "mode" in x.state(), 40, "join")
    time.sleep(1); log(host("list")); b("shot lobby")
    b("use"); until(lambda: b.state().get("slots"), 5, "main menu"); log("menu", b.state()["slots"]); b("shot menu")
    b("click " + next(i.split("=")[0] for i in b.state()["slots"] if i.endswith("=Team Deathmatch")))
    until(lambda: all("vote" in x.state()["screen"] for x in cs), 5, "vote open"); log("vote", c.state()["slots"]); c("click 12"); c("shot vote")
    for x in cs: x("click 22")
    until(lambda: all("Loadout" in x.state()["screen"] for x in cs), 8, "loadouts"); a("shot loadout")
    a("click 12"); time.sleep(.6)
    [x("close") for x in cs]; time.sleep(1.2)
    for x in cs: log(x.dir.name, x.state())
    names = {a: "Alpha", b: "Bravo", c: "Charlie"}
    teams = {n: next((t for t in ("Red", "Blue") if n in host(f"team list gungames_{t}")), None) for n in names.values()}
    log("teams", teams)
    shooter = next(x for x in cs if list(teams.values()).count(teams[names[x]]) == 1)
    foes = [x for x in cs if x is not shooter]
    # friendly fire
    host(f"tp {names[foes[1]]} 5000 64 0"); host(f"tp {names[foes[0]]} 5006 64 0"); time.sleep(.4)
    foes[1]("slot 0"); foes[1]("track " + names[foes[0]]); time.sleep(1); foes[1]("shoot 15"); time.sleep(1.2)
    if foes[0].state()["health"] < 20: failed.append("friendly fire hurt")
    log("friendly fire target health", foes[0].state()["health"]); foes[1]("track ")
    kills = 0
    for i in range(12):
        v = foes[i % 2]; sn = names[shooter]
        host(f"tp {sn} 5000 64 0"); host(f"tp {names[v]} 5007 64 0"); host(f"tp {names[foes[(i+1)%2]]} 5000 64 25")
        shooter("shoot 0"); shooter("reload"); time.sleep(3.5); shooter("track " + names[v]); time.sleep(.5); shooter("shoot 90")
        logs = ROOT / "run/clientAlpha/gungames-logs"
        before = set(logs.glob("*")) if i == 0 else before
        dead = lambda: v.state()["y"] > 75 or set(logs.glob("*")) - before
        try:
            until(lambda: dead() or shooter.state().get("ammo") == 0, 6, "kill or an empty gun")
            if not dead(): shooter("shoot 0"); shooter("reload"); time.sleep(3.5); shooter("shoot 90"); until(dead, 6, "kill")
        except TimeoutError: failed.append("no kill"); log("no kill", v.state()["health"], shooter.state().get("ammo")); continue
        kills += 1; log("kill", kills, names[v], v.state()["screen"]); v("shot benched")
        if kills == 1: v("click 14"); shooter("shot hud")
        if set(logs.glob("*")) - before: break
        until(lambda: v.state()["y"] < 80, 9, "respawn")
    shooter("shot win"); time.sleep(6.5)
    for x in cs: log("lobby?", x.dir.name, x.state()["held"], round(x.state()["x"]), x.state()["mode"])
    if kills != 4 or any(x.state()["held"] != "Games" for x in cs): failed.append("match end")
    log("teams left", host("team list")); log("rules", host("gamerule naturalRegeneration"))
    f = sorted(glob.glob(str(ROOT / "run/clientAlpha/gungames-logs/*")))[-1]; print(open(f).read())
except Exception:
    failed.append("crashed"); traceback.print_exc(); [log(x.dir.name, x.state()) for x in cs]
finally:
    close(None, cs)
    for g in cs: print(g.dir.name, g.errors()[:8])
    log("FAILED: " + ", ".join(failed) if failed else "ALL PASSED")
    if failed: sys.exit(1)
