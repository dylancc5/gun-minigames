"""Screenshots of the maps from one real client. Usage: shoot_maps.py map[:shot,shot] ...  Run check_maps.py first."""
import pathlib, re, shutil, subprocess, sys, time
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from harness import *

# name: (center x, {shot: (x, y, z, yaw, pitch)}); y is above the floor (None: on the ground there), "night" in the name means midnight and "rain" bad weather;
# "target" puts someone the size of a player 25 blocks ahead
CAMERAS = {
    "lobby": (0, dict(top=(0, 26, 0, 180, 90), tilt=(-15, 13, 17, 215, 35), spawn=(0, 0, -1, 180, 0), front=(0, 1, 5, 180, 0), range=(10, 1, 4, 0, 0), lounge=(0, 1, -4, 0, 5), garden=(-3, 2, 9, 135, 10), night=(0, 1, 5, 180, 0), nightlounge=(-4, 1, -4, 340, 5))),
    "long_street": (1000, dict(top=(0, 62, 0, 180, 90), tilt=(-26, 30, 34, 215, 38), street=(1, 1, 28, 180, 2), middle=(-7, 1, -12, 325, 0), window=(-10, 5, 0, 250, 8),
                               alley=(-26, 1, -27, 0, 0), theatre=(4, 1, -12, 165, -12), hotel=(17, 6, 6, 60, 10), diner=(-10, 1, -9, 40, 0), night=(1, 1, 28, 180, 2), nightalley=(26, 1, 25, 180, 0), rain=(1, 1, 28, 180, 2), nighttarget=(1, 0, 20, 180, 0))),
    "midtown": (1200, dict(top=(0, 62, 0, 180, 90), tilt=(-28, 30, 36, 215, 38), square=(-12, 2, 3, 257, -8), middle=(5, 1, -26, 10, -5), bridge=(-7, 6, 15, 270, 5), market=(-24, 1, 27, 170, 2),
                           traffic=(24, 1, -26, 0, 0), bank=(-11, 1, -20, 40, 5), grocer=(-11, 1, 21, 140, 5), upstairs=(-11, 6, -7, 140, 5), night=(5, 1, -26, 10, -5), nightmarket=(-27, 1, 2, 200, 0), nighttarget=(-1, 0, 28, 180, 0))),
    "close_quarters": (1400, dict(top=(0, 58, 0, 180, 90), tilt=(-28, 34, 40, 215, 42), atrium=(-9, 1, 9, 215, -15), gallery=(-9, 8, 9, 225, 28), arcade=(13, 1, -17, 135, 0), noodles=(-13, 1, -17, 215, 0),
                                  servers=(28, 1, -17, 130, 0), club=(1, 1, 17, 315, 5), corridor=(-6, 1, -13, 270, 0), grocery=(-17, 1, 13, 130, 0), nightplant=(28, 1, 28, 130, 0), nightatrium=(9, 1, -9, 40, -10))),
    "desert_canyon": (1600, dict(top=(0, 80, 0, 180, 90), tilt=(-34, 38, 44, 215, 36), river=(-8, 4, 30, 200, 5), temple=(-18, 7, 14, 235, 8), bridge=(12, 3, 16, 195, 0), mesa=(23, 9, -24, 50, 8),
                                village=(10, 9, 32, 235, 15), tower=(-24, 10, 21, 215, 8), camp=(-14, 6, -12, 135, 12), bay=(-37, None, 0, 270, 0), night=(-8, 4, 30, 200, 5))),
    "snowy_valley": (2500, dict(top=(0, 96, 0, 180, 90), tilt=(-40, 44, 56, 215, 36), crest=(-14, None, -33, 0, 12), back=(14, None, 33, 180, 12), lodge=(-12, 5, 12, 225, 5), plane=(-14, 6, 14, 125, 12), camp=(14, 6, 6, 235, 12),
                               tunnel=(18, 7, -18, 180, 0), trench=(-6, 6, -16, 140, 0), behind=(-25, None, -45, 0, 0), night=(-14, None, -33, 0, 12))),
    "airfield": (3500, dict(top=(0, 100, 0, 180, 90), tilt=(-34, 44, 62, 215, 36), runway=(3, 3, 44, 180, 2), plane=(-14, 6, 12, 235, 14), hangar=(-10, 4, -14, 130, 5), tower=(8, 8, -2, 220, 5), depot=(-10, 8, 22, 140, 15), spawn=(33, 2, 6, 90, 0), night=(3, 3, 44, 180, 2))),
    "rice_terraces": (4000, dict(top=(0, 100, 0, 180, 90), tilt=(-38, 44, 54, 215, 36), across=(6, None, -28, 0, 8), stream=(-16, 5, -8, 285, 5), farm=(-12, 10, -10, 130, 12), barn=(8, 10, -18, 240, 8), shrine=(-9, 5, 7, 235, 0), spawn=(-36, None, -34, 315, 0), night=(6, None, -28, 0, 8))),
    "duel_rooftop": (2000, dict(top=(0, 34, 0, 180, 90), tilt=(-15, 16, 20, 215, 38), spawn=(0, 0, -13, 0, 0), side=(-13, 1, -13, 325, 5), lift=(-8, 4, -9, 320, 10), room=(-3, 0, -2, 300, 0), night=(0, 0, 13, 180, 0), nightside=(13, 1, 2, 130, 0))),
    "range": (1800, dict(line=(0, 0, 42, 180, 0), wall=(0, 0, 45, 0, -10), top=(0, 60, 0, 180, 90))),
    "duel_desert": (2250, dict(top=(0, 48, 0, 180, 90), tilt=(-17, 20, 22, 215, 38), spawn=(0, None, -17, 0, 0), side=(-15, None, 3, 235, 5), middle=(9, None, 9, 135, 5))),
    "duel_snow": (2350, dict(top=(0, 48, 0, 180, 90), tilt=(-17, 20, 22, 215, 38), spawn=(0, None, -17, 0, 0), side=(-15, None, 3, 235, 5), middle=(8, None, 8, 135, 5))),
    "duel_yard": (2100, dict(top=(0, 34, 0, 180, 90), tilt=(-13, 15, 14, 215, 40), spawn=(0, 0, -13, 0, 0), side=(-14, 1, -14, 320, 0), tunnel=(-8, 0, 0, 270, 0), roof=(4, 5, 1, 150, 10), night=(0, 0, 13, 180, 0), nightside=(13, 1, 13, 140, 0))),
    "island": (3000, dict(top=(0, 165, 0, 180, 90), tilt=(-70, 60, 90, 215, 35), village=(-24, 22, 30, 215, 30), square=(-3, 1, 11, 200, -5), church=(28, 1, -26, 90, 0), tavern=(8, 1, 17, 270, 5),
                          farm=(-36, 14, 62, 120, 25), ruins=(-44, 14, -40, 135, 25), keep=(38, 16, -34, 225, 0), pond=(12, 10, 70, 130, 30), cabin=(46, 12, 40, 291, 20), lighthouse=(98, 5, 16, 141, -15), woods=(-40, None, -25, 200, 0), meadow=(34, None, 60, 150, 0), shore=(60, 3, -92, 180, 8),
                          dock=(-12, 7, -99, 315, 20), camp=(16, 7, 72, 309, 20), stones=(-66, 11, 4, 125, 20), quarry=(26, 14, -42, 180, 35), belfry=(10, 17, -26, 30, 10),
                          night=(-3, 1, 11, 200, -5), nightfarm=(-36, 14, 62, 120, 25), nightwide=(-24, 22, 30, 215, 30))),
}

def main():
    jobs = [(a.split(":")[0], a.split(":")[1].split(",") if ":" in a else None) for a in sys.argv[1:]]
    options = ROOT / "run/clientAlpha/options.txt"
    before = options.read_text()
    seen = re.sub(r"renderDistance:\d+", "renderDistance:16", before)
    if any(name == "island" for name, _ in jobs): seen = re.sub(r"renderClouds:.*\n", "", seen) + 'renderClouds:"false"\n'
    options.write_text(seen)
    shots = ROOT / "run/clientAlpha/screenshots"
    c = client("Alpha")
    try:
        c.wait()
        c("open Games")
        until(lambda: "mode" in c.state(), 60, "world")
        host = Box(ROOT / "run/clientAlpha/integrated")
        time.sleep(1)
        host("gamerule sendCommandFeedback false")
        host("gamemode spectator Alpha")
        for name, only in jobs:
            cx, cameras = CAMERAS[name]
            night = None
            host(f"tp Alpha {cx} 100 0"); time.sleep(4)
            for shot, (x, y, z, yaw, pitch) in cameras.items():
                if only and shot not in only: continue
                host(f"time set {18000 if 'night' in shot else 5000}")
                spot = f"{cx + x}.5 {64 + (y or 0)} {z}.5"
                host(f"tp Alpha {spot} {yaw} {pitch}" if y is not None else
                     f"execute positioned {spot} positioned over motion_blocking_no_leaves run tp Alpha ~ ~ ~ {yaw} {pitch}")
                if "rain" in shot: host("weather rain"); time.sleep(6)
                time.sleep(0.9 if night == ("night" in shot) else 1.8)
                night = "night" in shot
                if "target" in shot: host(f"summon villager {cx + x}.5 64 {z - 25}.5 {{NoAI:1b,Silent:1b}}"); time.sleep(1)
                (shots / f"{name}-{shot}.png").unlink(missing_ok=True)
                c(f"shot {name}-{shot}")
                until((shots / f"{name}-{shot}.png").exists, 5, shot)
                if "rain" in shot: host("weather clear"); time.sleep(6)
                if "target" in shot: host("kill @e[type=villager]")
        time.sleep(0.5)
        print("errors", c.errors()[:5])
    finally:
        close(None, [c])
        options.write_text(before)

if __name__ == "__main__": main()
