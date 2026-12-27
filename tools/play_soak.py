"""Twenty short matches in a row with five real clients: every mode in turn, then a check that nothing piles up.
Most deaths are scripted with commands; the other playtests cover real gunfire."""
import pathlib, sys, collections
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from lan import *
NAMES = ["Alpha", "Bravo", "Charlie", "Delta", "Echo"]
STORM = [dict(waitSeconds=w, shrinkSeconds=s, radius=r, damagePerSecond=d) for w, s, r, d in ((60, 5, 30, 1), (5, 5, 0, 5))]

def play(g):
    entities = lambda: g.host("execute if entity @e[type=!player]")
    heap = lambda: int(g["Alpha"]("heap"))
    lead = lambda i: NAMES[i % 4]
    def alive(): return [n for n in NAMES if (s := g[n].state()).get("mode") == "adventure" and s.get("held") != "Games"]
    hurt = g.kill
    by_hand = lambda victim, by: g.host(f"damage {victim} 1000 minecraft:player_attack by {by}")
    before = entities(); used = []; arenas = collections.Counter()
    for i in range(20):
        mode = ("br", "tdm", "gungame", "ffa", "king", "chamber", "confirm", "blackout", "challenge")[i % 9]; n = len(g.matches())
        if mode == "challenge":
            for one, two in (NAMES[:2], NAMES[2:4]):
                g.menu(one, mode); slots = until(lambda: "Challenge" in g[one].state()["screen"] and g[one].state().get("slots"), 5, "picker")
                g[one]("click " + next(s.split("=")[0] for s in slots if s.endswith("=" + two))); until(lambda: "challenges you" in g[two].state()["screen"], 5, "invite"); g[two]("click 20"); time.sleep(.5)
        else: g.menu(lead(i), mode); g.ready(*NAMES, guards=True)
        time.sleep(2); end = time.time() + 75
        while len(g.matches()) < n + (2 if mode == "challenge" else 1) or not g.in_lobby(NAMES):
            if time.time() > end: raise TimeoutError(f"match {i + 1} {mode} never ended")
            up = alive()
            if mode == "gungame" and len(up) == 5 and "Knife" not in g["Alpha"].state()["held"]:
                g.tp("Alpha", STAGE, 64, 0); g.tp("Bravo", STAGE + 6, 64, 0); time.sleep(1); seen = len(g.chat("Alpha"))
                g.shoot("Alpha", "Bravo", lambda: any("] Bravo" in l for l in g.chat("Alpha")[seen:]), tries=2); time.sleep(.5); continue
            if mode == "challenge":
                arenas_now = {}
                for name in up: arenas_now.setdefault(round(g[name].state()["x"] / 50), []).append(name)
                for pair in arenas_now.values():
                    if len(pair) == 2: hurt(pair[1], pair[0])
            else:
                for k, victim in enumerate(up[1:]): by_hand(victim, up[0]) if mode == "gungame" else hurt(victim, up[0] if mode != "tdm" or k % 2 else up[-1])
            if mode == "confirm" and up: time.sleep(.3); g.host(f"execute at @e[type=item,limit=1] run tp {up[0]} ~ ~ ~")
            time.sleep(.6)
        for log in g.matches()[n:]:
            if "arena" in log[0]: arenas[log[0]["arena"]] += 1
        used.append(heap()); g.log(i + 1, mode, "ok,", used[-1], "MB used on the host")
    g.clean(NAMES)
    g.check("no entities pile up", entities() == before, (before, entities()))
    g.check("no teams or scoreboards left", "no teams" in g.host("team list") and "no objectives" in g.host("scoreboard objectives list"))
    g.check("host memory stays level", used[-1] < used[6] + 400, used)
    g.log("arenas used", dict(arenas)); g.log("tick time", g.host("tick query"))

if __name__ == "__main__":
    run(play, NAMES, 25614, voteSeconds=20, tdmKills=6, tdmMinutes=1, soloKills=4, soloMinutes=1, kingMinutes=1, chamberKills=6, chamberMinutes=1, tagGoal=5, tagMinutes=1, blackoutKills=6, blackoutMinutes=1, gunGameGuns=1, bannedGuns=only(*RIFLES, *PISTOLS), duelRoundsToWin=1, comebackEarly=0.0, comebackLate=0.0, brStorm=STORM)
