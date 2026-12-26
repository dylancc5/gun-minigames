"""The kill cam replay with real clients. Parts: gungame, br, duel, edge. play_modes.py covers the deathmatches."""
import sys, pathlib, math
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from lan import *
from lag import WORST
A, B, C = NAMES = ("Alpha", "Bravo", "Charlie")

def frame(text):
    """What the replay shows right now, or None."""
    if text == "off": return None
    head, camera, killer, victim, *ghosts = text.split("|"); at, length, shots = map(int, head.split("/"))
    who = {}
    for g in ghosts:
        name, pos, shown, dead, held = g.split(" ", 4); who[name] = dict(pos=tuple(map(float, pos.split(","))), shown=shown == "true", dead=int(dead), held=held)
    return dict(at=at, length=length, shots=shots, camera=tuple(map(float, camera.split(","))), killer=killer, victim=victim, who=who)

def record(g, viewer, seconds, shots=()):
    """Every frame the viewer sees until the replay ends."""
    until(lambda: g[viewer]("replay") != "off", 2, "replay starts"); t0 = time.time(); out = []; shots = list(shots)
    while time.time() < t0 + seconds:
        f = frame(g[viewer]("replay"))
        if not f: break
        if not out or f["at"] != out[-1]["at"]: out.append(f)
        if shots and f["at"] >= shots[0][0]: g[viewer]("shot " + shots.pop(0)[1])
        time.sleep(.015)
    return out, time.time() - t0

def kills(g):
    lines = (ROOT / "run/clientAlpha/logs/debug.log").read_text(errors="replace").splitlines()
    return [json.loads(l[l.index('{"event"'):]) for l in lines if '{"event":"kill"' in l]

DECK = 120
def deck(g):
    """A flat floor above the arena, close enough that whoever waits up there has it loaded."""
    s = g[A].state(); x, z = int(s["x"]), int(s["z"])
    g.host(f"fill {x - 14} {DECK - 1} {z - 14} {x + 14} {DECK - 1} {z + 14} grass_block"); g.host(f"fill {x - 14} {DECK} {z + 14} {x + 14} {DECK + 4} {z + 14} bricks")
    return x, z

def judge(g, label, viewer, killer, frames, took, want):
    """The last recorded frame has to be the kill in the match log."""
    log = kills(g)[-1]; end = [f for f in frames if f["at"] >= f["length"] - 1][0]; near = lambda a, b: all(-.2 <= p - q <= 1.2 for p, q in zip(a, b))
    g.check(f"{label}: the right two players", (end["killer"], end["victim"]) == (killer, viewer), (end["killer"], end["victim"]))
    k, v = end["who"][killer]["pos"], end["who"][viewer]["pos"]
    g.check(f"{label}: ends where the kill happened", near(k, log["killerPos"]) and near(v, log["victimPos"]), (k, log["killerPos"], v, log["victimPos"]))
    g.check(f"{label}: both visible", end["who"][killer]["shown"] and end["who"][viewer]["shown"])
    d = math.dist(end["camera"][:3], k); g.check(f"{label}: camera at the killer's shoulder", d < 4, f"{d:.1f} blocks")
    seen = [in_view(f, killer, viewer) for f in frames if f["length"] - 20 <= f["at"] <= f["length"]]; g.check(f"{label}: the victim in view for the last second", all(seen), seen)
    g.check(f"{label}: lasts {want} s", abs(took - want) < .6, f"{took:.2f} s"); g.check(f"{label}: the victim falls", max(f["who"][viewer]["dead"] for f in frames) > 5)

def in_view(f, killer, viewer):
    """Whether the victim is on screen and not behind the killer."""
    cx, _, cz, yaw, _ = f["camera"]; (kx, _, kz), (vx, _, vz) = f["who"][killer]["pos"], f["who"][viewer]["pos"]; away = math.hypot(vx - cx, vz - cz)
    angle = abs((math.degrees(math.atan2(-(vx - cx), vz - cz)) - yaw + 180) % 360 - 180); hidden = math.hypot(kx - cx, kz - cz) > 1.1 and abs((vx - cx) * (kz - cz) - (vz - cz) * (kx - cx)) / away < .4
    return angle < 30 and not hidden

def walkers(g, victim, killer, x, z, gap=9):
    """Killer behind, victim strafing in front, so a replay that shows the wrong moment gets the positions wrong."""
    g.tp(victim, x + 6, DECK, z + gap); g.tp(killer, x, DECK, z); time.sleep(1.3)
    g[killer]("slot 0"); g[killer]("track " + victim); g[victim]("look 90 0"); g[victim]("walk 50"); time.sleep(.8); g[killer]("shoot 60")

def shot_down(g, victim, killer, x, z, dead):
    for _ in range(4):
        walkers(g, victim, killer, x, z)
        try: until(dead, 4.5, "kill"); break
        except TimeoutError: g[killer]("shoot 0"); g[killer]("reload"); time.sleep(2.5)
    g[killer]("shoot 0"); g[killer]("track ")

def gungame(g):
    g.menu(B, "gungame"); time.sleep(.5); g.ready(*NAMES); until(lambda: g.gun_id(A), 6, "start")
    for n in NAMES: g[n]("close")
    x, z = deck(g); g.tp(C, x - 8, DECK, z + 5); playing = lambda: g[B]("replay") != "off"; g[B]("key skip"); g[B]("key skip")
    shot_down(g, B, A, x, z, playing); frames, took = record(g, B, 5, [(5, "replay_gg_1"), (20, "replay_gg_2"), (34, "replay_gg_3"), (42, "replay_gg_4")])
    judge(g, "gun game", B, A, frames, took, 2.5); g.check("gun game: the killer's shots replay", frames[-1]["shots"] >= 1, frames[-1]["shots"])
    moved = math.dist(frames[0]["who"][B]["pos"], frames[-1]["who"][B]["pos"]); g.check("gun game: players move in it", moved > 1, f"{moved:.1f}")
    time.sleep(.3); g.check("live players are back", g[B]("cam").split() == [B, "FIRST_PERSON"] and g[B]("replay") == "off", g[B]("cam"))
    shot_down(g, B, A, x, z, playing); time.sleep(.3)
    for key in ("jump", "attack", "use"): g[B]("key " + key); time.sleep(.15)
    g[B]("sneak 3"); g[B]("hop 3"); time.sleep(.4); g.check("Space, clicks and Shift don't skip", playing()); t = time.time(); g[B]("key skip"); until(lambda: not playing(), 1, "skip"); time.sleep(.3)
    g.check("X skips", time.time() - t < .8 + 2 * WORST and g[B].state()["y"] < 90, g[B].state()["y"])
    time.sleep(1.5); shot_down(g, B, A, x, z, playing); g.host(f"damage {A} 1000 minecraft:player_attack by {C}"); time.sleep(.5)
    g.check("a dying killer doesn't cut the replay", playing() and g[A]("replay") != "off"); time.sleep(3); g.check("no stand-ins left", all(g[n]("replay") == "off" and len([p for p in g[n]("see").split(";") if p]) == 2 for n in NAMES), [g[n]("see") for n in NAMES])
    g.host("games cancel"); until(lambda: g.in_lobby(NAMES), 9, "lobby"); g.clean(NAMES)
    g.menu(B, "gungame"); time.sleep(.5); g.ready(*NAMES); until(lambda: g.gun_id(A), 6, "start"); time.sleep(1.05); g.host(f"damage {B} 1000 minecraft:player_attack by {A}"); f = until(lambda: frame(g[B]("replay")), 2, "replay")
    g.check("an early kill shows nothing from the match before", f["length"] <= kills(g)[-1]["tick"] + 1, (f["length"], kills(g)[-1]["tick"])); g.host("games cancel"); until(lambda: g.in_lobby(NAMES), 9, "lobby")

def give(g, n, gun="tacz:ak47", mode="AUTO", extra=""):
    g.host(f'item replace entity {n} hotbar.0 with tacz:modern_kinetic_gun[minecraft:custom_data={{GunId:"{gun}",GunCurrentAmmoCount:30,GunFireMode:"{mode}",HasBulletInBarrel:1b,DummyAmmo:90,MaxDummyAmmo:90{extra}}}]')

def br(g):
    g.menu(B, "br"); g.ready(*NAMES); until(lambda: g[A].state()["gliding"], 8, "glide")
    until(lambda: all(not g[n].state()["gliding"] and g[n].state()["y"] < 105 for n in NAMES), 35, "land"); time.sleep(1)
    x, z = deck(g); g.tp(C, x - 8, DECK, z + 5); give(g, A); playing = lambda: g[B]("replay") != "off"
    shot_down(g, B, A, x, z, playing); frames, took = record(g, B, 5, [(30, "replay_br_1"), (64, "replay_br_2")]); judge(g, "battle royale", B, A, frames, took, 4)
    g.check("battle royale: seconds of fight before the hit", frames[0]["length"] >= 60, frames[0]["length"]); time.sleep(.4)
    g.check("then watches the killer live", g[B]("hud").split("|")[3:5] == ["SPECTATE", A] and g[B]("replay") == "off", g[B]("hud"))
    n = len(kills(g)); g.host(f"damage {C} 1000 minecraft:generic"); until(lambda: len(kills(g)) > n, 3, "death"); time.sleep(.3); g.check("no kill cam without a killer", g[C]("replay") == "off")
    until(lambda: g.in_lobby(NAMES), 14, "lobby"); g.clean(NAMES)

def edge(g):
    """A killer with their back to a wall, then one ninety blocks away."""
    g.menu(B, "br"); g.ready(*NAMES); until(lambda: g[A].state()["gliding"], 8, "glide")
    until(lambda: all(not g[n].state()["gliding"] and g[n].state()["y"] < 105 for n in NAMES), 35, "land"); time.sleep(1); x, z = deck(g); g.tp(C, x - 8, DECK, z + 5); give(g, A)
    for _ in range(4):
        g.tp(B, x + 3, DECK, z + 5); g.tp(A, x, DECK, z + 13); time.sleep(1.3); g[A]("slot 0"); g[A]("track " + B); g[B]("look 90 0"); g[B]("walk 40"); time.sleep(.6); g[A]("shoot 60")
        try: until(lambda: g[B]("replay") != "off", 4.5, "kill"); break
        except TimeoutError: g[A]("reload"); time.sleep(2.5)
    g[A]("shoot 0"); frames, took = record(g, B, 5, [(30, "replay_wall_1"), (60, "replay_wall_2")]); judge(g, "back to a wall", B, A, frames, took, 4)
    far = x - 90 if x > 3000 else x + 90; g.host(f"fill {far - 6} {DECK - 1} {z - 6} {far + 6} {DECK - 1} {z + 6} stone"); g.tp(A, far, DECK, z); g.tp(C, x, DECK, z); g[A]("track " + C); time.sleep(4)
    g.host(f"damage {C} 1000 minecraft:player_attack by {A}"); frames, took = record(g, C, 5, [(30, "replay_far_1"), (60, "replay_far_2")]); judge(g, "ninety blocks away", C, A, frames, took, 4)
    until(lambda: g.in_lobby(NAMES), 14, "lobby"); g.clean(NAMES)

def duel(g):
    g.menu(A, "challenge"); slots = until(lambda: "Challenge" in g[A].state()["screen"] and g[A].state().get("slots"), 5, "picker")
    g[A]("click " + next(s.split("=")[0] for s in slots if s.endswith("=Bravo"))); until(lambda: "challenges you" in g[B].state()["screen"], 5, "invite"); g[B]("click 20")
    for round in (1, 2):
        until(lambda: not g.gun_id(A), 9, "countdown"); until(lambda: g.gun_id(A), 9, "fight"); time.sleep(1.2); x, z = deck(g); playing = lambda: g[B]("replay") != "off"
        shot_down(g, B, A, x, z, playing); frames, took = record(g, B, 5, [(40, f"replay_duel_{round}")]); judge(g, f"duel round {round}", B, A, frames, took, 4)
    until(lambda: g.in_lobby(NAMES), 9, "lobby"); g.clean(NAMES)

if __name__ == "__main__":
    part = sys.argv[1]
    run(dict(gungame=gungame, br=br, duel=duel, edge=edge)[part], list(NAMES), 25622, voteSeconds=15, comebackEarly=0, comebackLate=0, duelRoundsToWin=2, bannedGuns=only("tacz:glock_17", "tacz:cz75", "tacz:p320", *RIFLES))
