"""Frame rate on every map with the frame cap off, weather screenshots, and with "wall": real gunfights through the invisible wall block."""
import pathlib, re, sys
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from lan import *
from shoot_maps import CAMERAS
VIEWS = dict(long_street="street", midtown="square", close_quarters="atrium", duel_rooftop="spawn", duel_yard="spawn", island="village", desert_canyon="tilt", snowy_valley="tilt", duel_desert="tilt", duel_snow="tilt", range="line")

def play(g):
    a = g["Alpha"]
    a("cmd games cancel"); time.sleep(.5); a("cmd time set day"); time.sleep(.5); said = g.chat("Alpha")
    g.log("host's own commands, cheats off:", said)
    for arena, view in VIEWS.items():
        cx, shots = CAMERAS.get(arena, (1800, dict(line=(0, 0, 41, 180, 0)))); x, y, z, yaw, pitch = shots[view]
        g.host(f"tp Alpha {cx + x} {64 + y} {z} {yaw} {pitch}"); time.sleep(4)
        for w in ("DAY", "RAIN", "NIGHT", "FOG") if arena in ("long_street", "island", "desert_canyon", "snowy_valley") else ("DAY",):
            g.host("games weather " + w); time.sleep(2.2); fps = [int(a("fps")) for _ in range(3) if not time.sleep(.6)]
            a(f"shot look_{arena}_{w}"); g.check(f"{arena} {w}: smooth", min(fps) >= 60, fps)
    x, z = 2500 + 14, 33; g.host("games weather DAY"); g.host(f"tp Alpha {x} {g.host(f'games ground {x} 88 {z}').strip()} {z} 180 30"); g.host('item replace entity Alpha hotbar.0 with tacz:modern_kinetic_gun[minecraft:custom_data={GunId:"tacz:ak47",GunCurrentAmmoCount:30,GunFireMode:"AUTO",HasBulletInBarrel:1b}]'); a("slot 0"); time.sleep(2.5); a("shot look_ammo_snow")

def wall(g):
    A, B = "Alpha", "Bravo"
    g.menu(A, "tdm"); g.ready(A, B); time.sleep(1.5)
    for n in (A, B): g[n]("close")
    time.sleep(1.5)
    def killed_through(block, tries):
        g.host(f"fill {STAGE - 3} 64 3 {STAGE + 3} 68 3 {block}"); g.tp(A, STAGE, 64, 0); g.tp(B, STAGE, 64, 7); time.sleep(1.5); seen = len(g.chat(A))
        return g.shoot(A, B, lambda: any("] Bravo" in l for l in g.chat(A)[seen:]), tries=tries)
    g.check("control: a kill through air", killed_through("air", 4)); time.sleep(6.5)
    g.check("stone stops bullets", not killed_through("stone", 2))
    g.check("bullets pass the invisible wall", killed_through("gungames:boundary", 4)); time.sleep(6.5)
    g.check("a second kill through the invisible wall", killed_through("gungames:boundary", 4)); g[A]("shot wall_kill")

if __name__ == "__main__":
    options = ROOT / "run/clientAlpha/options.txt"; before = options.read_text()
    s = before
    for k, v in dict(maxFps=260, enableVsync="false", renderDistance=32, graphicsMode=1).items(): s = re.sub(rf"(?m)^{k}:.*$", f"{k}:{v}", s)
    options.write_text(s)
    try: run(wall, ["Alpha", "Bravo"], 25615, bannedGuns=only(*RIFLES, *PISTOLS)) if "wall" in sys.argv else run(play, ["Alpha"], 25615)
    finally: options.write_text(before)
