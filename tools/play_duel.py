"""Challenges with four real clients: picker, decline, two duels at once, freeze, identical kits, trade, time cap, forfeit, full arenas.
`play_duel.py soak` plays best-of-five challenges in both arenas back to back with every gun in the pool."""
import pathlib, sys
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from lan import *

def challenge(g, by, to, answer=None):
    g.menu(by, "challenge")
    slots = until(lambda: "Challenge" in g[by].state()["screen"] and g[by].state().get("slots"), 5, "picker")
    g[by]("click " + next(s.split("=")[0] for s in slots if s.endswith("=" + to)))
    until(lambda: "challenges you" in g[to].state()["screen"], 5, "invite")
    if answer: g[to]("click " + dict(accept="20", decline="24")[answer])
    return slots

def soak(g):
    names = ("Alpha", "Bravo", "Charlie", "Delta"); pairs = [names[:2], names[2:]]
    kits, uneven, torn, end = [], [], 0, time.time() + 75
    g.host("tick rate 60"); g.tune(duelRoundSeconds=2); challenge(g, *pairs[0], "accept"); time.sleep(6); g.host("games cancel")
    ends = [r for r in until(g.matches, 5, "log")[-1] if r["event"] == "round_end"]
    g.check("equal health at the time cap replays the round", len(ends) >= 2 and all((r["winner"], r["reason"], r["score"]) == ("", "time", [0, 0]) for r in ends), ends)
    until(lambda: g.in_lobby(names), 9, "lobby"); g.tune(); before = len(g.matches())
    while time.time() < end:
        for pair in pairs:
            if g.in_lobby(pair): challenge(g, *pair, "accept")
            elif all(g.gun_id(n) for n in pair):
                read = lambda n: [g.slot(n, s) for s in (0, 1, 2, 100, 101, 102, 103)]
                a, b, again = read(pair[0]), read(pair[1]), read(pair[0])
                if a != again: torn += 1; continue
                kits.append(a)
                if a != b: uneven.append([(x, y) for x, y in zip(a, b) if x != y])
                g.host(f"damage {pair[len(kits) % 2]} 1000 minecraft:generic")
    until(lambda: not g.host("games cancel") and g.in_lobby(names), 9, "lobby"); g.host("tick rate 20"); time.sleep(.5)
    rounds = [r for m in g.matches()[before:] for r in m if r["event"] == "round"]
    g.log(len(g.matches()) - before, "duels,", len(rounds), "rounds,", len({r["primary"] for r in rounds}), "primaries,", len({r["sidearm"] for r in rounds}), "sidearms",
          {k: sum(r[f] == k for r in rounds) for f in ("armor", "gadget") for k in sorted({r[f] for r in rounds})})
    g.check("every sampled kit identical", len(kits) > 15 and not uneven, f"{len(kits)} compared, {torn} skipped because the round changed mid-read, differing: {uneven}")
    g.check("no gun repeats inside a duel", all(len(p) == len(set(p)) for m in g.matches()[before:] for p in [[r["primary"] for r in m if r["event"] == "round"]]))
    g.clean(names)

def play(g):
    A, B, C, D = names = ("Alpha", "Bravo", "Charlie", "Delta")
    says = lambda n, text: any(text in l for l in g.chat(n))
    armed = lambda n: until(lambda: g.gun_id(n), 9, "fight")
    disarmed = lambda n: until(lambda: not g.gun_id(n), 9, "next countdown")
    kit = lambda n: [g.slot(n, s) for s in (0, 1, 2, 100, 101, 102, 103)]
    def names_of(k): return [m for s in k for m in re.findall(r'GunId: "([^"]+)"', s) or re.findall(r'id: "(minecraft:[^"]+)"', s)[:1]]

    slots = challenge(g, A, B); g.check("picker lists the other three", len([s for s in slots if s.split("=")[1] in names]) == 3, slots)
    time.sleep(.3); g[B]("shot duel_invite"); g[B]("click 24"); time.sleep(.4)
    g.check("decline reaches the challenger", says(A, "Bravo declined"))
    challenge(g, A, B)
    g.menu(C, "tdm"); time.sleep(.6)
    g.check("a vote replaces an open invite", "vote" in g[B].state()["screen"] and g[A].state()["mode"] == "adventure", g[B].state()["screen"])
    g.host("games cancel"); time.sleep(.4)

    challenge(g, A, B, "accept"); time.sleep(.5)
    a0, b0 = g[A].state(), g[B].state()
    g[A]("walk 25"); g[B]("walk 25"); hit = g.host(f"damage {B} 5 minecraft:generic")
    g[A]("jump"); time.sleep(.15); y = g[A].state()["y"]
    g[A]("shot duel_countdown"); time.sleep(1)
    a1, b1 = g[A].state(), g[B].state()
    g.check("countdown: nobody moves", all(abs(p[k] - q[k]) < .01 for p, q in ((a0, a1), (b0, b1)) for k in "xyz"), (a0, a1))
    g.check("countdown: no jumping", y == a0["y"], y)
    g.check("countdown: nobody is hurt", b1["health"] == 20, hit)
    g.check("countdown: no guns yet", not g.gun_id(A) and not g.gun_id(B))
    g.check("opposite ends", abs(a0["x"] - b0["x"]) + abs(a0["z"] - b0["z"]) > 20, (a0["x"], a0["z"], b0["x"], b0["z"]))
    challenge(g, C, D, "accept"); time.sleep(.5)
    c0 = g[C].state()
    g.check("two duels at once in different arenas", abs(c0["x"] - a0["x"]) > 50, (a0["x"], c0["x"]))
    armed(A); time.sleep(.3); k1 = kit(A)
    g.check("identical kit A/B", k1 == kit(B), names_of(k1))
    g[A]("shot duel_fight")
    x = STAGE
    g[A]("walk 10"); time.sleep(.7); g.check("free after the countdown", abs(g[A].state()["x"] - a0["x"]) + abs(g[A].state()["z"] - a0["z"]) > 1)
    g[A]("jump"); time.sleep(.15); g.check("jumps after the countdown", g[A].state()["y"] > a0["y"])
    armed(C); time.sleep(.3); kc = kit(C)
    g.check("identical kit C/D", kc == kit(D), names_of(kc)); g.check("the two duels differ", kc != k1)
    g.tp(A, x, 64, -3); g.tp(B, x, 64, 4)
    g.check("round 1 by real gunfire", g.shoot(A, B, lambda: says(A, "Alpha [")))
    g[D]("disconnect"); time.sleep(.5); g[C]("shot duel_forfeit")

    disarmed(A); armed(A); time.sleep(.3); k2 = kit(A)
    g.check("new kit in round 2, identical", k2 != k1 and k2 == kit(B), names_of(k2))
    g.host(f"tag {A} add ab"); g.host(f"tag {B} add ab"); g.host("execute as @a[tag=ab] run damage @s 1000 minecraft:generic"); time.sleep(.4)
    g[A]("shot duel_trade")
    g[D](f"connect 127.0.0.1:{g.port}"); until(lambda: g[D].state().get("held") == "Games", 40, "rejoin")
    g.clean((D,))
    disarmed(A); armed(A); k3 = kit(A); g.check("replay with a new kit", k3 != k2 and k3 == kit(B), names_of(k3))
    g[C]("shot duel_c"); g.host(f"damage {B} 6 minecraft:generic"); time.sleep(.5); low = g[B].state()["health"]
    until(lambda: g.in_lobby((C,)), 9, "Charlie home"); g.menu(C, "gungame"); time.sleep(.4)
    g.check("other modes wait for the duel", says(C, "already running"))
    time.sleep(6.2); g.check("no regeneration", low < 20 and g[B].state()["health"] == low, (low, g[B].state()["health"]))
    until(lambda: any(r[0]["players"] == [A, B] for r in g.matches()), 12, "time cap ends the duel")
    g[B]("shot duel_result"); until(lambda: g.in_lobby(names), 9, "lobby"); g.clean(names)

    challenge(g, B, A, "accept"); time.sleep(1); g[A]("shot duel_countdown2"); g.host("tick rate 5")
    g[C]("cmd games lobby"); challenge(g, C, D, "accept"); time.sleep(1.5)
    g[B]("disconnect"); g[D]("disconnect"); time.sleep(.5)
    for n in (B, D): g[n](f"connect 127.0.0.1:{g.port}")
    for n in (B, D): until(lambda: g[n].state().get("held") == "Games", 15, "rejoin")
    busy = [g[n].state()["x"] for n in (A, C)]; challenge(g, B, D, "accept"); time.sleep(1.5); third = g[B].state()["x"]
    g.check("a third duel gets a free arena", all(abs(third - x) > 50 for x in busy) and third > 1900, (busy, third)); g.host("games cancel")
    g.host("tick rate 20"); until(lambda: g.in_lobby(names), 12, "lobby"); g.clean(names)

    all_rows = g.matches()
    for rows in all_rows: print("   ", *[json.dumps(r) for r in rows if r["event"] != "gun"], sep="\n    ")
    ab = next(r for r in all_rows if r[0]["players"] == [A, B])
    ends = [(r["winner"], r["reason"], r["score"]) for r in ab if r["event"] == "round_end"]
    g.check("rounds: kill, trade, time", ends == [(A, "kill", [1, 0]), ("", "trade", [1, 0]), (A, "time", [2, 0])] and ab[-1]["winners"] == [A], ends)
    forfeits = [r[-1] for r in all_rows if r[-1]["reason"] == "forfeit"]
    g.check("leaving forfeits", [f["winners"] for f in forfeits] in ([[C], [A], [C]], [[C], [C], [A]]), forfeits)

if __name__ == "__main__":
    if "soak" in sys.argv: run(soak, ["Alpha", "Bravo", "Charlie", "Delta"], 25612)
    run(play, ["Alpha", "Bravo", "Charlie", "Delta"], 25612, duelRoundsToWin=2, duelRoundSeconds=12, duelGadgetChance=.7, voteSeconds=15,
        regenDelayTicks=40, bannedGuns=only(*RIFLES, *PISTOLS))
