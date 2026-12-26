"""Shield, kill cam, spectating, outlines and screen text with three real clients. Scenes: br, comeback, gungame, tdm, duel."""
import math, pathlib, sys
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from lan import *
A, B, C = NAMES = ("Alpha", "Bravo", "Charlie")
BR = STAGE - 2000

def cam(g, n): return g[n]("cam").split()
def replaying(g, victim, killer): v = g[victim]("replay").split("|"); return len(v) > 3 and v[2:4] == [killer, victim] and hud(g, victim)[3:5] == ["KILL_CAM", killer]
def hud(g, n): return g[n]("hud").split("|")
def watch(g, n, seconds):
    end, seen = time.time() + seconds, []
    while time.time() < end:
        v = g[n]("cam")
        if not seen or seen[-1] != v: seen.append(v)
        time.sleep(.04)
    return seen
def give(g, n, slot, gun, mode="SEMI", extra=""):
    g.host(f'item replace entity {n} hotbar.{slot} with tacz:modern_kinetic_gun[minecraft:custom_data={{GunId:"{gun}",GunCurrentAmmoCount:30,GunFireMode:"{mode}",HasBulletInBarrel:1b{extra}}}]')
def kill(g, victim, by): g.host(f"damage {victim} 1000 minecraft:player_attack by {by}")
def health(g, n): return g[n].state()["health"]
def see(g, viewer): return {p.split()[0]: p.split()[1:] for p in g[viewer]("see").split(";") if p}
HOME = {}
def settle(g):
    """Remembers where the arena spawned everyone."""
    time.sleep(.3)
    for n in NAMES: v = g[n].state(); HOME[n] = (v["x"], v["y"], v["z"])
def spread(g):
    """Everyone back to their first spawn, past spawn protection."""
    for n in NAMES: g.tp(n, *HOME[n])
    time.sleep(1.5)
def deck(g, block="smooth_stone"): g.host(f"fill {BR - 20} 119 -20 {BR + 20} 119 20 {block}")

def br(g):
    g.menu(B, "br"); g.ready(*NAMES); until(lambda: g[A].state()["gliding"], 8, "glide")
    until(lambda: all(not g[n].state()["gliding"] and g[n].state()["y"] < 105 for n in NAMES), 35, "land"); time.sleep(1); deck(g)
    g.check("no name tags after landing", all(v[0] == "notag" for n in NAMES for v in see(g, n).values()), see(g, A))
    for i, n in enumerate(NAMES): g.tp(n, BR + i * 6, 120, 0)
    time.sleep(1)

    with_item = lambda name: [c["pos"] for c in chests() if any(i.split(" x")[0] == name for i in c["items"])]
    boxes = with_item("minecraft:paper")[:3]
    for pos in boxes: loot(g, A, pos, "Bandage")
    stacks = [i for i in g[A].state()["inv"] if "Bandage" in i]
    g.check("bandages from three chests make one stack", len(boxes) == 3 and len(stacks) == 1 and int(stacks[0].split(" x")[1]) >= 3, stacks)
    small, big = with_item("minecraft:prismarine_crystals"), with_item("minecraft:heart_of_the_sea")
    g.check("chests hold shields", len(small) >= 6 and len(big) >= 4, (len(small), len(big)))
    hp = [health(g, A)]; g.host(f"clear {A}"); loot(g, A, small[0], "Small Shield"); hp.append(health(g, A)); loot(g, A, big[0], "Big Shield"); hp.append(health(g, A)); g.tp(A, BR, 120, 0); time.sleep(.5); hp.append(health(g, A)); g.log("health at start, small, big, deck", hp, small[0], big[0], g[A].state()["y"])
    where = {i.split("=")[1].split(" x")[0]: i.split("=")[0] for i in g[A].state()["inv"]}
    g[A]("look 0 0"); g[A]("slot " + where["Small Shield"]); time.sleep(.4); g[A]("press 28"); time.sleep(1.8); first = float(hud(g, A)[2])
    g[A]("slot " + where["Big Shield"]); time.sleep(.4); g[A]("press 58"); time.sleep(3.4); second = float(hud(g, A)[2]); g[A]("shot patch_shield")
    g.check("small then big shield", (first, second) == (5, 15), (first, second))
    g.host(f"damage {A} 6 minecraft:player_attack by {B}"); time.sleep(.4)
    g.check("shield takes player damage", health(g, A) == 20 and abs(float(hud(g, A)[2]) - (15 - 6 / 4.6 / 12 * 20)) < .01, (health(g, A), hud(g, A)[2])); time.sleep(.6)
    g.host(f"damage {A} 6 minecraft:generic"); time.sleep(.4)
    g.check("other damage skips the shield", health(g, A) == 14 and abs(float(hud(g, A)[2]) - (15 - 6 / 4.6 / 12 * 20)) < .01, (health(g, A), hud(g, A)[2])); time.sleep(.6)
    give(g, B, 0, "tacz:ak47"); g[B]("slot 0"); g.tp(B, BR + 5, 120, 0); time.sleep(1.2); g.shoot(B, A, lambda: float(hud(g, A)[2]) < 12, 4)
    left = float(hud(g, A)[2]); g.check("a bullet hits the shield, and same-team bullets still hurt", left < 12, (health(g, A), left))

    g.host(f"damage {C} 8 minecraft:player_attack by {B}"); time.sleep(.4); g.check("a 4.6th of the raw damage from players", abs(health(g, C) - (20 - 8 / 4.6)) < .01, health(g, C))
    g[B]("track "); g[B]("shoot 0"); g.host(f"effect give {B} minecraft:instant_health 1 5"); time.sleep(.5)
    give(g, A, 0, "tacz:ak47"); g[A]("slot 0"); time.sleep(1); g[A]("track Bravo")
    g.shoot(A, B, lambda: g[B].state()["mode"] == "spectator", 25, 8); time.sleep(.3)
    g.check("the kill is replayed", replaying(g, B, A), (g[B]("replay"), hud(g, B)))
    g[B]("shot patch_br_killcam"); time.sleep(1.8); g[B]("shot patch_br_roll"); time.sleep(2.4)
    g.check("then spectates the killer", cam(g, B)[0] == A and hud(g, B)[3:5] == ["SPECTATE", A], hud(g, B)); g[B]("shot patch_spectate")
    time.sleep(2.5)
    g.check("stays spectating after a lost roll", g[B].state()["mode"] == "spectator" and hud(g, B)[3] == "SPECTATE", hud(g, B))
    seen = watch(g, B, 8); g.check("camera holds", seen == [f"{A} THIRD_PERSON_BACK"], seen)
    g.tp(A, BR - 60, g.host(f"games ground {BR - 60} 110 40").strip(), 40); seen = watch(g, B, 3); s = g[A].state(); at = [float(v) for v in re.findall(r"(-?[\d.]+)d", g.host(f"data get entity {B} Pos"))]
    g.check("camera holds when the player is far away", seen == [f"{A} THIRD_PERSON_BACK"] and math.dist((s["x"], s["z"]), (at[0], at[2])) < 6, (seen, s["x"], at)); g.tp(A, BR, 120, 0); time.sleep(.5)
    g[B]("key attack"); time.sleep(.4); g.check("click goes to the next player", cam(g, B)[0] == C, cam(g, B))
    g[B]("key use"); time.sleep(.4); g.check("right click goes back", cam(g, B)[0] == A, cam(g, B))
    g[B]("sneak 3"); time.sleep(.6); s = g[B].state(); g[B]("look 90 0"); g[B]("walk 20"); time.sleep(1.2); t = g[B].state(); g[B]("shot patch_free")
    g.check("Shift flies freely", cam(g, B) == [B, "FIRST_PERSON"] and hud(g, B)[3] == "FREE" and math.dist((s["x"], s["z"]), (t["x"], t["z"])) > 3, (cam(g, B), s["x"], t["x"]))
    g[B]("key attack"); time.sleep(.5); g.check("click follows again", cam(g, B)[0] == A, cam(g, B)); g[B]("key attack"); time.sleep(.5)
    g.check("names stay hidden after a death", all(v[0] == "notag" for n in NAMES for v in see(g, n).values()), see(g, A))
    kill(g, C, A); time.sleep(1); g.check("moves on when the followed player dies", cam(g, B)[0] == A, cam(g, B))
    until(lambda: g.in_lobby(NAMES), 14, "lobby"); time.sleep(.3)
    g.check("own camera back in the lobby", all(cam(g, n) == [n, "FIRST_PERSON"] and hud(g, n)[3] == "OFF" for n in NAMES), [cam(g, n) for n in NAMES]); g.clean(NAMES)
    g.check("20 health points in the lobby, no shield", all(health(g, n) == 20 and float(hud(g, n)[2]) == 0 for n in NAMES))

def comeback(g):
    g.menu(B, "br"); g.ready(*NAMES); time.sleep(1)
    until(lambda: all(not g[n].state()["gliding"] and g[n].state()["y"] < 105 for n in NAMES), 35, "land"); time.sleep(1); deck(g)
    for i, n in enumerate(NAMES): g.tp(n, BR + i * 6, 120, 0)
    time.sleep(1); kill(g, B, C); time.sleep(.5); g[B]("key skip"); time.sleep(.5)
    g.check("X skips the kill cam to spectating", hud(g, B)[3] == "SPECTATE", hud(g, B))
    until(lambda: g[B].state()["gliding"], 9, "comeback"); time.sleep(.4)
    g.check("comeback gives the camera back", cam(g, B) == [B, "FIRST_PERSON"] and hud(g, B)[3] == "OFF", cam(g, B))
    g.check("names hidden after a comeback", see(g, A)[B][0] == "notag", see(g, A)); g.host("games cancel"); until(lambda: g.in_lobby(NAMES), 9, "lobby")

def chests():
    """The current match's loot chests, from the log."""
    log = next(l for l in reversed((ROOT / "run/clientAlpha/logs/debug.log").read_text(errors="replace").splitlines()) if '{"event":"loot"' in l)
    return json.loads(log[log.index('{"event"'):])["chests"]
def loot(g, n, pos, want):
    g.host(f"tp {n} " + g.host("games stand {} {} {}".format(*pos))); time.sleep(.5)
    g[n]("lookat {} {} {}".format(*(v + .5 for v in pos))); time.sleep(.2); g[n]("press")
    for s in until(lambda: g[n].state().get("slots"), 4, "chest"):
        if int(s.split("=")[0]) < 27 and want in s: g[n]("quickmove " + s.split("=")[0])
    g[n]("close"); time.sleep(.3)

def glide(g):
    """Five landings each: nobody may lose health by the time they stand still."""
    lost, down = [], []
    for _ in range(5):
        g.menu(B, "br"); g.ready(*NAMES); until(lambda: g[A].state()["gliding"], 8, "glide")
        ends = time.time() + 35; seen = {n: [] for n in NAMES}
        while time.time() < ends:
            for n in NAMES: v = g[n].state(); seen[n].append((round(v["x"], 1), round(v["y"], 1), round(v["z"], 1), v["health"], v["gliding"], v["ground"]))
            if all(not s[-1][4] and s[-1][1] < 105 and s[-1][5] for s in seen.values()): break
        time.sleep(1.5)
        for n in NAMES:
            v = g[n].state(); down.append(v["health"])
            if v["health"] < 20: lost.append((n, v["health"], "now", (round(v["x"], 1), round(v["y"], 1), round(v["z"], 1)), "path", seen[n][-7:]))
        g.host("games cancel"); until(lambda: g.in_lobby(NAMES), 12, "lobby"); time.sleep(.5)
    g.check("nobody is hurt by landing", not lost, (down, lost))

def gungame(g):
    x = STAGE
    g.menu(B, "gungame"); time.sleep(.5); g.ready(*NAMES); until(lambda: g.gun_id(A), 6, "start"); settle(g); g[A]("shot patch_gg_start")
    for n in NAMES: g[n]("close")
    g.check("no name tags in gun game", all(v[0] == "notag" for v in see(g, A).values()), see(g, A))
    for i, n in enumerate(NAMES): g.tp(n, x + 6 * i, 64, 0)
    glows = []; t0 = time.time()
    while time.time() < t0 + 17:
        on = see(g, A)[B][1] == "glow"
        if not glows or glows[-1][1] != on:
            glows.append((round(time.time() - t0, 1), on))
            if on and len(glows) < 3: g[A]("shot patch_reveal")
        time.sleep(.05)
    on = [t for t, v in glows if v]; off = [t for t, v in glows[1:] if not v]
    g.check("outlines flash for 1 s every 8 s", len(on) >= 2 and all(abs(b - a - 8) < .6 for a, b in zip(on, on[1:])) and all(.6 < o - max(t for t in on if t < o) < 1.5 for o in off if any(t < o for t in on)), glows)
    until(lambda: see(g, A)[B][1] == "dark", 3, "flash over"); time.sleep(.2)
    loud = g.slot(B, 0); silenced = "silencer" in loud; g[B]("look 0 -80"); ammo = g[B].state()["ammo"]; g[B]("shoot 10"); until(lambda: g[B].state()["ammo"] < ammo, 4, "shot"); time.sleep(.15); lit = see(g, A)[B][1]
    g.check("a shot shows the shooter unless silenced", (lit == "glow") != silenced, (lit, "silenced" if silenced else "loud"))
    g[A]("tab true"); time.sleep(.3); g[A]("shot patch_gg_tab"); g[A]("tab false")
    spread(g); kill(g, B, C); time.sleep(.5); g.check("gun game kill cam", replaying(g, B, C), (g[B]("replay"), hud(g, B))); g[B]("shot patch_gg_killcam")
    g.check("waiting players have no outline", see(g, A).get(B, [0, "dark"])[1] == "dark"); g[B]("key skip"); time.sleep(.5)
    g.check("skip respawns at once", cam(g, B) == [B, "FIRST_PERSON"] and g[B].state()["y"] < 75 and g.gun_id(B), g[B].state()["y"])
    spread(g); kill(g, B, C); time.sleep(.2); kill(g, C, A); time.sleep(.4)
    g.check("the replay goes on when the killer dies", replaying(g, B, C) and replaying(g, C, A), (g[B]("replay"), g[C]("replay")))
    until(lambda: g[C].state()["y"] < 75, 4, "respawn"); time.sleep(.4); g.host("damage Bravo 1000 minecraft:generic"); time.sleep(.4); g.check("no cam without a killer", cam(g, B)[0] == B and g[B].state()["y"] < 75, cam(g, B))
    g.tp(A, x, 64, 0); g.tp(B, x + 5, 64, 0); time.sleep(1.2); before = g.gun_id(A); g.shoot(A, B, lambda: g.gun_id(A) != before); time.sleep(.15); g[A]("shot patch_gg_levelup")
    g.check("level-up shows only the number", hud(g, A)[0] == "" and re.fullmatch(r"2/\d+", hud(g, A)[1]), hud(g, A))
    g.host("games cancel"); until(lambda: g.in_lobby(NAMES), 9, "lobby"); g.clean(NAMES)

def tdm(g):
    now = json.loads((ROOT / "run/clientAlpha/config/gungames.json").read_text()); g.check("settings saved by 0.2.0 move to the new defaults", [now[k] for k in ("version", "tdmKills", "tdmMinutes", "killCamTicks", "slideCooldownTicks", "brToughness", "regenDelayTicks")] == [4, 15, 5, 80, 15, 4.6, 160], now)
    x = STAGE; g.menu(B, "tdm"); g.ready(*NAMES); until(lambda: "Loadout" in g[A].state()["screen"], 6, "start"); settle(g)
    for n in NAMES: g[n]("close")
    red = g.host("team list gungames_Red"); side = {n: n in red for n in NAMES}; lone = next(n for n in NAMES if list(side.values()).count(side[n]) == 1); one, two = [n for n in NAMES if n != lone]
    for i, n in enumerate(NAMES): g.tp(n, x + 6 * i, 64, 0)
    time.sleep(1.2); v = see(g, one); g.check("tags for teammates only", v[two][0] == "tag" and v[lone][0] == "notag", v)
    spread(g); kill(g, one, lone); t = time.time(); time.sleep(.6); v = see(g, one)
    g.check("TDM kill cam, enemy names still hidden", replaying(g, one, lone) and v[lone][0] == "notag" and not g[one].state()["screen"], (cam(g, one), v)); g[one]("shot patch_tdm_killcam")
    until(lambda: "Loadout" in g[one].state()["screen"], 5, "loadout menu"); menu = time.time() - t; until(lambda: g[one].state()["y"] < 80, 4, "respawn"); g.check("menu after 4 s, respawn after 5", 3.6 < menu < 4.6 and 4.5 < time.time() - t < 5.9, (round(menu, 1), round(time.time() - t, 1)))
    g[one]("close"); g[one]("tab true"); time.sleep(.3); g[one]("shot patch_tdm_tab"); g[one]("tab false")
    dead, gone = (one, lone) if lone != A else (lone, one); stay = [n for n in NAMES if n != gone]  # the host can't leave
    spread(g); kill(g, dead, gone); time.sleep(.4); g[gone]("disconnect"); time.sleep(.5)
    g.check("the replay goes on when the killer leaves", replaying(g, dead, gone), g[dead]("replay"))
    if gone == one: g.host("games cancel")
    until(lambda: g.in_lobby(stay), 12, "lobby")
    g[gone](f"connect 127.0.0.1:{g.port}"); until(lambda: g[gone].state().get("held") == "Games", 30, "rejoin")

def duel(g):
    g.menu(A, "challenge"); slots = until(lambda: "Challenge" in g[A].state()["screen"] and g[A].state().get("slots"), 5, "picker")
    g[A]("click " + next(s.split("=")[0] for s in slots if s.endswith("=Bravo"))); until(lambda: "challenges you" in g[B].state()["screen"], 5, "invite"); g[B]("click 20"); time.sleep(.6)
    for scale in (1, 4, 0): g[A](f"scale {scale}"); time.sleep(.25); g[A](f"shot patch_countdown_scale{scale}")
    z = g[A].state(); g[A]("sprint 10"); g[A]("walk 10"); g[A]("sneak 5"); time.sleep(.5); t = g[A].state(); g.check("no slide in the countdown", abs(z["x"] - t["x"]) + abs(z["z"] - t["z"]) < .05)
    until(lambda: g.gun_id(A), 6, "fight"); time.sleep(1.1); kill(g, B, A); time.sleep(.4)
    g.check("duel kill cam", replaying(g, B, A), (g[B]("replay"), hud(g, B)))
    for scale in (1, 4, 0): g[B](f"scale {scale}"); time.sleep(.25); g[B](f"shot patch_card_scale{scale}")
    g[A]("tab true"); time.sleep(.2); g[A]("shot patch_duel_tab"); g[A]("tab false")
    until(lambda: cam(g, B)[0] == B, 6, "cam over"); until(lambda: not g.gun_id(A), 6, "break over"); until(lambda: g.gun_id(A), 8, "round 2"); time.sleep(1.1); kill(g, B, A); time.sleep(.5)
    g.check("the winning kill gets a cam too", replaying(g, B, A) and "wins" in hud(g, B)[0], hud(g, B)); g[B]("shot patch_final")
    until(lambda: g.in_lobby(NAMES), 9, "lobby"); g.check("own camera back", cam(g, B) == [B, "FIRST_PERSON"], cam(g, B)); g.clean(NAMES)

if __name__ == "__main__":
    installed = ROOT / "tools/installed-gungames.json"
    TUNE = {"version": None, **json.loads(installed.read_text()), "voteSeconds": 15, "comebackEarly": float(sys.argv[1] == "comeback"), "comebackLate": float(sys.argv[1] == "comeback")}
    if sys.argv[1] in ("gungame", "tdm", "duel"): TUNE |= {"duelRoundsToWin": 2, "bannedGuns": only(*RIFLES, *PISTOLS)}
    run(dict(br=br, glide=glide, comeback=comeback, gungame=gungame, tdm=tdm, duel=duel)[sys.argv[1]], list(NAMES), 25616, **TUNE)
