"""Alpha hosts over Open to LAN, everyone else joins as a non-op. Shared by the play_*.py scripts."""
import re, traceback, zipfile
from harness import *
from lag import slow

MENU = dict(br=1, tdm=3, ffa=5, gungame=7, king=10, chamber=12, confirm=14, blackout=16, challenge=20, range=24)
RED, ANY, BLUE = 18, 19, 20
READY, SIT_OUT, GUARDS = 22, 26, 18
RIFLES = ["tacz:ak47", "tacz:m4a1", "tacz:hk416d", "tacz:scar_l", "tacz:g36k", "tacz:hk_mp5a5", "tacz:ump45", "tacz:aug", "tacz:qbz_95", "tacz:ak12"]
PISTOLS = ["tacz:glock_17", "tacz:cz75", "tacz:m1911", "tacz:p320", "tacz:m9a4", "tacz:hk_mk23"]

BOOTHS = [(-11, -2, "Battle Royale"), (-9, -6, "Team Deathmatch"), (-6, -9, "Free for All"), (-2, -11, "Gun Game"),
          (2, -11, "King of the Hill"), (6, -9, "One in the Chamber"), (9, -6, "Kill Confirm"), (11, -2, "Blackout")]
def at_booth(g, name, x, z):
    """In front of a lobby booth and looking at it."""
    near = 1 - 2.7 / (x * x + z * z) ** .5; g.tp(name, round(x * near, 2) + .5, 64, round(z * near, 2) + .5); time.sleep(.5); g[name](f"lookat {x + .5} 65.5 {z + .5}"); time.sleep(.3)

def types():
    """Every gun id in the TaCZ jar and its type."""
    jar = zipfile.ZipFile(next((ROOT / "libs").glob("tacz-*.jar")))
    return {f"{m[1]}:{m[2]}": re.search(r'"type"\s*:\s*"(\w+)"', jar.read(n).decode())[1]
            for n in jar.namelist() if (m := re.search(r"/data/([^/]+)/index/guns/(.+)\.json$", n))}

def only(*guns):
    return [g for g in types() if g not in guns]

class Lan:
    def __init__(self, names, port, **tuning):
        one_session(); port += int(os.environ.get("GUNGAMES_PORT_OFFSET", 0))
        self.t0, self.failed, self.clients, self.lines = time.time(), [], {}, {n: [] for n in names}
        self.logs = ROOT / "run/clientAlpha/gungames-logs"
        self.old = set(self.logs.glob("*"))
        conf = ROOT / "run/clientAlpha/config"; conf.mkdir(parents=True, exist_ok=True)
        self.tune(**tuning)
        self.clients = {n: client(n) for n in names}
        for c in self.clients.values(): c.wait()
        self["Alpha"]("open Games")
        until(lambda: "mode" in self["Alpha"].state(), 40, "host world")
        self.host = Box(ROOT / "run/clientAlpha/integrated")
        build_stage(self.host)
        if os.environ.get("GUNGAMES_PUBLIC"): a = self["Alpha"]; a("lanscreen"); time.sleep(.4); a("widget Public address"); time.sleep(.2); a("close")
        self["Alpha"](f"publish {port}")
        self.port = port
        lag = [int(v) for v in os.environ.get("GUNGAMES_LAG", "0").split(",")]
        for i, n in enumerate(names[1:]): ms = lag[i % len(lag)]; self[n](f"connect 127.0.0.1:{slow(port, ms) if ms else port}")
        for n in names[1:]: until(lambda: "mode" in self[n].state(), 40, n + " joins")
        time.sleep(1); self.log("everyone in the lobby")
    def tune(self, **tuning):
        (ROOT / "run/clientAlpha/config/gungames.json").write_text(json.dumps({k: v for k, v in {"version": 4, **tuning}.items() if v is not None}))
    def __getitem__(self, name): return self.clients[name]
    def log(self, *a): print(f"[{time.time() - self.t0:5.1f}]", *a, flush=True)
    def check(self, label, ok, detail=""):
        self.log("PASS" if ok else "FAIL", label, "" if ok and not detail else f"| {detail}")
        if not ok: self.failed.append(label)
        return ok
    def chat(self, name):
        self.lines[name] += [l for l in self[name]("chat").splitlines() if l]
        return self.lines[name]
    def menu(self, name, mode):
        self[name]("use"); until(lambda: self[name].state().get("slots"), 5, "menu"); self[name](f"click {MENU[mode]}")
    def ready(self, *names, guards=False):
        """Guards would wander into staged fights, so battle royale starts without them unless a test wants them."""
        for n in names: until(lambda: "vote" in self[n].state()["screen"], 5, "vote screen")
        if not guards and any("Guards: on" in s for s in self[names[0]].state()["slots"]): self[names[0]](f"click {GUARDS}"); time.sleep(.2)
        for n in names: self[n](f"click {READY}")
    def kill(self, victim, by):
        """Outright, and not by hand, which some modes ignore."""
        self.host(f"damage {victim} 1000 minecraft:player_attack by {victim} from {by}")
    def tp(self, name, x, y, z): self.host(f"tp {name} {x} {y} {z}")
    def slot(self, name, slot): return self.host(f"data get entity {name} Inventory[{{Slot:{slot}b}}]").partition("data: ")[2]
    def gun_id(self, name, slot=0):
        m = re.search(r'GunId: "([^"]+)"', self.slot(name, slot)); return m and m[1]
    def shoot(self, shooter, victim, done, ticks=60, tries=5):
        """Real client gunfire at a tracked player until done() is true."""
        s = self[shooter]; s("slot 0"); s("track " + victim)
        for _ in range(tries):
            time.sleep(.5); s(f"shoot {ticks}")
            try:
                until(done, ticks / 20 + 1.2, "kill"); s("shoot 0"); s("track "); return True
            except TimeoutError: s("reload"); time.sleep(2.2)
        s("track "); return False
    def matches(self):
        return [[json.loads(l) for l in f.read_text().splitlines()] for f in sorted(set(self.logs.glob("*")) - self.old)]
    def in_lobby(self, names):
        def there(n):
            s = self[n].state(); return s.get("held") == "Games" and abs(s["x"]) < 15 and s["mode"] == "adventure" and s["armor"] == 0
        return all(there(n) for n in names)
    def clean(self, names):
        """No match state left on anyone."""
        for n in names:
            inv = self.host(f"data get entity {n} Inventory")
            speed = self.host(f"attribute {n} minecraft:generic.movement_speed get")
            inert = self.host(f"data get entity {n} Invulnerable")
            self.check(f"{n} clean in lobby", inv.count("Slot:") == 1 + ("Play again" in inv) and "compass" in inv and speed.endswith(" 0.10000000149011612") and "0b" in inert, f"{speed} | {inert[-3:]} | {inv.count('Slot:')} item")
    def finish(self):
        for n, c in self.clients.items():
            for e in c.errors()[:6]: print(n, e[:220])
        close(None, list(self.clients.values()))
        self.log("FAILED: " + ", ".join(self.failed) if self.failed else "ALL PASSED")
        return bool(self.failed)

def run(play, names, port, **tuning):
    g = None
    try:
        g = Lan(names, port, **tuning); play(g)
    except Exception:
        traceback.print_exc()
        if g:
            g.failed.append("crashed")
            for n, c in g.clients.items():
                try: g.log(n, c.state(), g.chat(n)[-6:])
                except Exception as e: g.log(n, repr(e))
    raise SystemExit(g.finish() if g else 1)
