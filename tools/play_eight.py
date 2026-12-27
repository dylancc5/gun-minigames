"""What 0.8.0 added, with three real clients. Parts: tags, rockets, leave, blackout, flares."""
import subprocess, sys, pathlib
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from play_next import *
SHOTS = ROOT / "run/clientAlpha/screenshots"
HALL = "4377 63 -23 4423 73 23"

def glow(g, name, box="30%x40%"):
    """How bright the middle of Alpha's screen is, 0-255."""
    f = SHOTS / f"{name}.png"; f.unlink(missing_ok=True); g[A]("shot " + name); until(f.exists, 4, name); time.sleep(.4)
    return round(float(subprocess.run(["magick", str(f), "-alpha", "off", "-gravity", "center", "-crop", box + "+0+0", "+repage", "-colorspace", "gray", "-format", "%[fx:mean*255]", "info:"], capture_output=True, text=True).stdout), 2)
def see(g, n): return {p.split()[0]: p.split()[1:] for p in g[n]("see").split(";") if p}
def result(g): return next(iter(events(g, "result")[-1:]), None)
def tagged(g): return [(e["player"], e["count"], e["now"]) for e in events(g, "tags")]
def lying(g): return sorted(int(n) for n in re.findall(r"count: (\d+)", "".join(g.host(f"execute as @e[type=item,limit=1,sort=arbitrary,nbt={{Item:{{id:\"minecraft:name_tag\"}}}}] run data get entity @s Item").splitlines())))
def start_tags(g):
    begin_with(g, "confirm"); until(lambda: g.gun_id(A), 8, "start"); time.sleep(.5); close_all(g); time.sleep(.3); return stage(g)
def back(g, n):
    until(lambda: g[n]("replay") == "off" and g[n].state()["health"] == 20 and g.gun_id(n), 9, n + " back"); time.sleep(.3); g[n]("close")

def tags(g):
    x, z = start_tags(g); wound(g, A, 12); g.kill(B, A); time.sleep(.6); g[A]("shot tag")
    g.check("a dead player leaves one tag", count(g, "item") == 1 and lying(g) == [1], lying(g)); g.check("the kill alone scores nothing", not tagged(g) and health(g, A) == 8, (tagged(g), health(g, A)))
    g[A]("look 0 -80"); g[A]("slot 0"); full = g[A].state(); time.sleep(.4); g[A]("shoot 12"); time.sleep(1); used = g[A].state(); g.tp(A, x + 6, DECK, z); time.sleep(.6); now = g[A].state()
    g.check("picking it up scores, heals and refills", tagged(g) == [(A, 1, 1)] and now["health"] == 20 and used["ammo"] < full["ammo"] <= now["ammo"] and count(g, "item") == 0, (tagged(g), used["ammo"], now["ammo"], now["health"]))
    g.check("it never enters the bag", not any("Name Tag" in i for i in now["inv"]), now["inv"]); back(g, B); g.tp(B, x - 6, DECK, z); time.sleep(.8)
    g.kill(A, C); time.sleep(.6); g.check("dying drops your tags plus your own", lying(g) == [2], lying(g)); time.sleep(11); g.check("tags don't fade", lying(g) == [2], lying(g))
    g.tp(B, x + 6, DECK, z); time.sleep(.6); g.check("someone else can take them", tagged(g)[-1] == (B, 2, 2), tagged(g)); g[A]("close"); time.sleep(.4); g[A]("shot tag_scores"); board = g[A]("hud"); g.log("score board", board[:400])
    back(g, A); x, z = stage(g); g.kill(C, B); time.sleep(.5); s = g[C].state(); g.tp(B, x, DECK, z + 9); time.sleep(.8); g.check("they add up", tagged(g)[-1] == (B, 1, 3), tagged(g)[-1])
    g.tp(A, x - 6, DECK, z); time.sleep(1.5); g.kill(A, B); time.sleep(.5); g.tp(B, x - 6, DECK, z); until(lambda: result(g), 5, "win"); end = result(g)
    g.check("holding enough tags wins", end["winners"] == [B] and end["reason"] == "score", end); until(lambda: g.in_lobby(NAMES), 14, "lobby"); g.clean(NAMES); g.check("no tags left over", count(g, "item") == 0)
def rockets(g):
    """Real rockets around a dropped tag, with the twist that hands them out; then a knife fight."""
    begin_with(g, "confirm", "Explosives only"); until(lambda: g.gun_id(A), 8, "start"); time.sleep(.5); close_all(g); x, z = stage(g); g.tp(A, x - 6, DECK, z); g.tp(C, x - 6, DECK, z + 9); time.sleep(.5); g.kill(B, C); time.sleep(1)
    g.check("a tag is lying there", lying(g) == [1], lying(g)); g[A]("slot 0"); g[A](f"lookat {x + 6.5} {DECK} {z + .5}"); g[A]("aim true"); time.sleep(1.2)
    for _ in range(2): n = g[A].state()["ammo"]; g[A]("shoot 2"); time.sleep(1); g.log("rocket", n, "to", g[A].state()["ammo"], "tags", lying(g)); g[A]("reload"); time.sleep(4)
    g[A]("aim false"); g.check("rockets don't destroy it", lying(g) == [1], lying(g)); g.tp(C, *[float(v.rstrip("d")) for v in re.search(r"\[(.+?)\]", g.host("data get entity @e[type=item,limit=1] Pos"))[1].split(", ")]) if lying(g) else None; time.sleep(.6); g.check("and it still counts", tagged(g) == [(C, 1, 1)], tagged(g)); over(g, NAMES)
    begin_with(g, "confirm", "Melee only"); until(lambda: has(g, A, "Knife") or any("Knife" in i for i in g[A].state()["inv"]), 8, "knife"); time.sleep(.5); close_all(g); x, z = stage(g); g.kill(B, A); time.sleep(.6); g.tp(A, x + 6, DECK, z); time.sleep(.6); g.check("melee only: tags count too", tagged(g)[-1] == (A, 1, 1), tagged(g)); over(g, NAMES)
def leave(g):
    """A player who quits leaves what they carried."""
    x, z = start_tags(g); g.kill(A, C); time.sleep(.5); g.tp(C, x, DECK, z); time.sleep(.6); g.check("Charlie holds one", tagged(g)[-1] == (C, 1, 1), tagged(g)); g[C]("disconnect"); time.sleep(1.5); g.check("quitting drops it", lying(g) == [1], lying(g)); back(g, A)
    g.tp(B, x, DECK, z); time.sleep(.8); g.check("and it can be taken", tagged(g)[-1] == (B, 1, 1), tagged(g)[-1]); until(lambda: result(g), 70, "time up"); end = result(g)
    g.check("most tags wins when time is up", end["winners"] == [B] and end["reason"] != "cancelled", end)

def start_dark(g):
    g[A]("gamma 1"); g.lit = glow(g, "eight_lobby"); begin_with(g, "blackout"); until(lambda: g.gun_id(A), 8, "start"); time.sleep(1); close_all(g)
    ground = lambda x, z: float(g.host(f"games ground {4400 + x} 70 {z}").strip())
    for ax, az, bx, bz in [(x, z, x + 12, z) for z in range(-18, 19, 4) for x in (-16, -8, 0, 6)]:
        g.tp(A, 4400.5 + ax, ground(ax, az), az + .5); g.tp(B, 4400.5 + bx, ground(bx, bz), bz + .5); time.sleep(.3)
        if "yes" in g.host(f"cansee {A} {B}") and abs(ground(ax, az) - ground(bx, bz)) < .6: break
    g.host(f"tp {C} 4380 {ground(-20, 20)} 20"); time.sleep(.5); s = g[B].state(); g[A](f"lookat {s['x']} {s['y'] + 1.1} {s['z']}"); g[A]("slot 0"); time.sleep(1.2); return (ax, az), (bx, bz)
def lights(g): return g.host(f"fill {HALL} air replace light")
def aimed(g): return g[A].state()["serverAim"] > .5
def blackout(g):
    start_dark(g); hip = glow(g, "eight_hip"); g.check("nothing to see without the scope, at full brightness", hip < 1 < g.lit, (hip, g.lit)); g.check("no minimap", g[A]("radar") == "off", g[A]("radar")[:60]); names = see(g, A); g.check("no name tags or outlines", names and all(v[0] == "notag" and "glow" not in v[1:] for v in names.values()), names)
    g.check("same rifle for everyone", len({g.gun_id(n) for n in NAMES}) == 1 and all("scope_reap_ir" in g.slot(n, 0) for n in NAMES), [g.gun_id(n) for n in NAMES])
    t = time.time(); g[A]("aim true"); until(lambda: aimed(g), 3, "scope up"); up = time.time(); time.sleep(.6); scope = glow(g, "eight_scope"); g.check("the scope shows a body in the dark", scope > hip + 2, (hip, scope))
    until(lambda: not aimed(g), 12, "scope runs out"); ran = time.time() - up; g.check("it runs 7 s", 6 < ran < 8.2, round(ran, 1)); time.sleep(.4); g.check("and goes dark", glow(g, "eight_empty") < 1); g[A]("aim false"); time.sleep(5.2); bar = float(g[A]("hud").split("|")[-4]); g.check("it is full again after 5 s", bar > 18, bar)
    g[A]("look 90 -40"); time.sleep(.3); s = g[A].state(); eye = f"{math.floor(s['x'])} {math.floor(s['y'] + 1.6)} {math.floor(s['z'])}"; near = lambda: any("passed" in g.host(f"execute if block {eye.split()[0]} {int(eye.split()[1]) + d} {eye.split()[2]} light") for d in (0, 1, -1)); g.check("no light before a shot", not near()); g[A]("shoot 1"); seen = []; t = time.time()
    while time.time() < t + 1.5: seen.append((round(time.time() - t, 2), near()))
    on = [s for s, v in seen if v]; g.check("a shot lights you up, briefly", on and on[-1] - on[0] < .6 and not seen[-1][1], (on[:1], on[-1:]))
    wound(g, A, 10); g.kill(C, A); time.sleep(.5); g.check("a kill refills health", health(g, A) == 20, health(g, A)); g.check("no star", count(g, "item") == 0); back(g, C); time.sleep(1); g.kill(C, A)
    until(lambda: result(g), 5, "win"); end = result(g); g.check("enough kills wins", end["winners"] == [A] and end["reason"] == "score", end); until(lambda: g.in_lobby(NAMES), 14, "lobby"); g.clean(NAMES); time.sleep(1); g.check("the lobby is lit again", glow(g, "eight_after") > g.lit / 2, g.lit)
def flares(g):
    start_dark(g); has_flare = lambda n: has(g, n, "Flare"); g.check("one flare each", [has_flare(n) for n in NAMES] == [1, 1, 1], [has_flare(n) for n in NAMES]); where = next(int(i.split("=")[0]) for i in g[A].state()["inv"] if "Flare" in i); g[A](f"slot {where}"); s = g[B].state(); time.sleep(.4); before = glow(g, "eight_noflare"); g[A](f"lookat {s['x']} {s['y'] + .3} {s['z']}"); time.sleep(.2); g[A]("use"); time.sleep(1.2); t = time.time() - .6; lit = glow(g, "eight_flare")
    g.check("a flare lights the place", lit > before + 1.5, (before, lit)); g.check("and it's used up", has_flare(A) == 0); time.sleep(max(0, 6.5 - (time.time() - t))); late = glow(g, "eight_flare_late"); time.sleep(max(0, 10 - (time.time() - t))); gone = glow(g, "eight_flare_gone"); g.check("for 8 s", late > before + 1.5 and gone < before + .5, (late, gone)); g.kill(A, B); time.sleep(1); back(g, A); g.check("a new one on respawn", has_flare(A) == 1)
    g[A](f"slot {where}"); g[A]("look 0 40"); time.sleep(.3); g[A]("use"); time.sleep(.6); over(g, NAMES); g.host("forceload add 4377 -23 4423 23"); time.sleep(2); left = lights(g); g.check("no light left in the hall", "No blocks" in left, left); g.check("the lobby is lit again", glow(g, "eight_after2") > g.lit / 2, g.lit)

if __name__ == "__main__": run(globals()[sys.argv[1]], list(NAMES), 25630, voteSeconds=20, twists=sys.argv[1] == "rockets", tagGoal=4, tagMinutes=1 if sys.argv[1] == "leave" else 5, blackoutKills=2)
