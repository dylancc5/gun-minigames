"""Opens a copy of a world and settings file left by the last release, then compares the lobby with a freshly built one."""
import sys, pathlib, shutil, struct, zlib, gzip, io
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from play_range import board
from lan import *
import lan
FRESH, SETTINGS = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
SCORES = []
SAVE = ROOT / "run/clientAlpha/saves/Games"; CONF = ROOT / "run/clientAlpha/config/gungames.json"

def nbt(data):
    f = io.BytesIO(data); num = lambda fmt: struct.unpack(">" + fmt, f.read(struct.calcsize(fmt)))[0]; text = lambda: f.read(num("H")).decode("utf-8", "replace")
    def val(t):
        if t <= 6: return num(" bhiqfd"[t])
        if t == 8: return text()
        if t == 9: k, n = num("b"), num("i"); return [val(k) for _ in range(n)]
        if t == 10:
            d = {}
            while (k := num("b")): name = text(); d[name] = val(k)
            return d
        n = num("i"); c = {7: "b", 11: "i", 12: "q"}[t]; return struct.unpack(f">{n}{c}", f.read(n * struct.calcsize(c)))
    num("b"); text(); return val(10)

def blocks(world):
    out = {}
    for cx in range(-2, 2):
        for cz in range(-2, 2):
            raw = (world / f"region/r.{cx >> 5}.{cz >> 5}.mca").read_bytes(); i = 4 * ((cx & 31) + (cz & 31) * 32); off = int.from_bytes(raw[i:i + 3], "big") * 4096
            if not off: continue
            size, kind = struct.unpack(">ib", raw[off:off + 5]); body = raw[off + 5:off + 4 + size]; c = nbt(zlib.decompress(body) if kind == 2 else gzip.decompress(body))
            for s in c["sections"]:
                st = s.get("block_states")
                if not st: continue
                pal = [p["Name"] + str(sorted(p.get("Properties", {}).items())) for p in st["palette"]]; data = st.get("data"); bits = max(4, (len(pal) - 1).bit_length()); per = 64 // bits
                for n in range(4096):
                    name = pal[(data[n // per] >> (n % per * bits)) & ((1 << bits) - 1)] if data else pal[0]
                    if not name.startswith("minecraft:air"): out[cx * 16 + (n & 15), s["Y"] * 16 + (n >> 8), cz * 16 + (n >> 4 & 15)] = name
    return out

def play(g):
    built = [l.split("Built map ")[1] for l in g["Alpha"].log.read_text(errors="replace").splitlines() if "Built map" in l]; g.check("old arenas stay as they are, the rest is built", sorted(b.split()[0] for b in built) == sorted(sys.argv[3].split(",")), built)
    before, now = json.loads(SETTINGS.read_text()), json.loads(CONF.read_text()); g.log("settings changed", {k: (before.get(k), v) for k, v in now.items() if before.get(k) != v}); g.check("settings move to the new defaults", [now[k] for k in ("version", "brToughness", "regenDelayTicks", "regenPerSecond")] == [4, 4.6, 160, 1] and "comebackChance" not in now)
    a = g["Alpha"]; g.tp("Alpha", .5, 64, 8.5); a("lookat 0.5 66 -9"); time.sleep(1.5); a("shot upgraded_lobby")
    for x, z, name in BOOTHS:
        at_booth(g, "Alpha", x, z); hit = a("useblock"); time.sleep(.7); s = a.state(); g.check(f"{name} booth opens", name in s["screen"], (hit, s["screen"])); a("close"); g.host("games cancel"); time.sleep(.5)
    ever = [f"{i} {s['name'][:8]} {s['points']}" for i, s in enumerate(SCORES, 1)]; wall = [l for l in board(g, 8, 17)[4:] if l]; g.check("every high score is on the new wall", wall == ever[:len(wall)] and len(wall) == min(len(ever), 8), (wall, ever))
    until(lambda: g.in_lobby(["Alpha", "Bravo"]) or g.tp("Alpha", .5, 64, .5), 9, "lobby"); g.host("save-all flush"); time.sleep(2)
    old, new = blocks(SAVE), blocks(FRESH); bad = [(p, old.get(p), new.get(p)) for p in old.keys() | new.keys() if old.get(p) != new.get(p)]; g.check("same lobby as a new world, block for block", len(new) > 1000 and not bad, (len(new), len(bad), bad[:8]))

if __name__ == "__main__":
    kept = SAVE / "data/gungames_scores.dat"; SCORES = nbt(gzip.decompress(kept.read_bytes()))["data"]["ever"] if kept.exists() else []
    lan.Lan.tune = lambda self, **_: shutil.copy(SETTINGS, CONF)
    run(play, ["Alpha", "Bravo"], 25616)
