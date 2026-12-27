"""Playing over the internet. Parts: ping (the delay readout, with GUNGAMES_LAG), screen (Open to LAN), news (the lobby board)."""
import sys, pathlib, statistics
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from play_new import *
LAG = dict(zip(NAMES[1:], (40, 150)))

def shown(g, n): return {m[1]: int(m[2]) for m in re.finditer(r"(\w+)  (\d+) ms;", g[n]("tabnames"))}
def ping(g):
    time.sleep(8); v = shown(g, B); g.check("Tab shows everyone's delay", set(v) == set(NAMES), v); g.check("the numbers are right", v[A] <= 5 and all(abs(v[n] - ms) <= 20 for n, ms in LAG.items()), v)
    start_solo(g); stage(g); time.sleep(6); g[B]("tab true"); time.sleep(.4); g[B]("shot net_tab"); g[B]("tab false"); g.host("games cancel"); d = until(lambda: events(g, "delay"), 5, "delay in the log")[0]
    g.check("the match log has them", set(d["typical"]) == set(NAMES) and all(abs(d["typical"][n] - ms) <= 20 and d["worst"][n] >= d["typical"][n] for n, ms in LAG.items()), d)
def screen(g):
    a = g[A]; a("lanscreen"); time.sleep(.5); w = a("widgets"); a("shot net_lan"); g.check("the port is filled in", "box=25565;" in w and "Public address: OFF" in w, w)
    a("widget Public address"); time.sleep(.2); g.check("the switch turns on", "Public address: ON" in a("widgets")); a("lanscreen"); time.sleep(.3); g.check("and stays on while the game runs", "Public address: ON" in a("widgets")); a("widget Public address"); time.sleep(.2); g.check("and off again", "Public address: OFF" in a("widgets")); a("close")
def news(g):
    g.tp(A, -6.5, 64, 14.5); time.sleep(.5); g[A]("lookat -6.5 66.5 17.9"); time.sleep(.6); g[A]("shot net_news"); text = " ".join(g.host(f"data get block {x} {y} 17 front_text.messages") for x, y in ((-7, 67), (-6, 66), (-7, 66), (-8, 66)))
    want = [l for l in (ROOT / "src/main/resources/gungames/news.txt").read_text().splitlines() if l.strip()]; g.check("the board has the version and the changes", re.search(r"^mod_version=(.+)$", (ROOT / "gradle.properties").read_text(), re.M)[1] in text and all(w.split()[0] in text for w in want), text)
    g.tp(A, 0.5, 64, 8.5); time.sleep(.4); g[A]("lookat 0.5 65.5 17"); time.sleep(.5); g[A]("shot net_lobby")
def log(g): return g[A].log.read_text(errors="replace")
def address(g): return (m := re.search(r"hosted on domain \[(\S+?)\]", log(g))) and m[1]
def private(g): time.sleep(8); g.check("no public address, and no contact with e4mc, unless it's switched on", not address(g) and "broker req" not in log(g), address(g))
def public(g):
    before = log(g).count("Bravo joined the game"); at = until(lambda: address(g), 20, "public address"); g[B]("connect " + at); time.sleep(3); until(lambda: "mode" in g[B].state(), 40, "join through it"); time.sleep(9)
    v = shown(g, B); g.check("a friend can join through the public address", B in v and log(g).count("Bravo joined the game") > before, v)
    g.log("direct between the two games" if "dialtone child active" in log(g) else "through e4mc's relay")
def trigger(g):
    """How long the trigger takes out of a sprint, after a gun change and standing still, and whether the host agrees. Measures only."""
    b, x = g[B], STAGE
    def gun(slot, id): g.host(f'item replace entity {B} hotbar.{slot} with tacz:modern_kinetic_gun[minecraft:custom_data={{GunId:"{id}",GunCurrentAmmoCount:17,GunFireMode:"SEMI",HasBulletInBarrel:1b,DummyAmmo:90,MaxDummyAmmo:90}}]')
    def press(hold): b("mouse 0 1"); time.sleep(hold); b("mouse 0 0"); time.sleep(.35); return b("fired")
    def total(): return sum(int(v) for s in (0, 1) for v in re.findall(r"GunCurrentAmmoCount: (\d+)", g.slot(B, s)))
    def tries(label, prepare, hold, n=6):
        out = []
        for _ in range(n): gun(0, "tacz:ak47"); gun(1, "tacz:glock_17"); b("slot 0"); time.sleep(.9); prepare(); had = total(); shot = press(hold); time.sleep(.2); out.append((shot, had - total()))
        ms = sorted(int(s) for s, _ in out if s != "no"); g.log(f"{label}, held {hold} s: fired {len(ms)} of {n}, middle {ms[len(ms) // 2] if ms else '-'} ms, all {ms}; host used {sum(u for _, u in out)}"); return out
    def run(): g.tp(B, x, 64, -28); time.sleep(.4); b("look 0 0"); b("walk 60"); b("sprint 4"); time.sleep(.9)
    gun(0, "tacz:ak47"); b("slot 0"); time.sleep(1); b("shoot 1"); time.sleep(1.2)
    for hold in (.25, 1): tries("running", run, hold)
    tries("standing", lambda: None, .1); tries("just switched", lambda: b("slot 1"), 1)
if __name__ == "__main__":
    part = sys.argv[1]
    if part == "ping": os.environ["GUNGAMES_LAG"] = ",".join(map(str, LAG.values()))
    if part == "public": os.environ["GUNGAMES_PUBLIC"] = "1"
    if part == "trigger": os.environ["GUNGAMES_LAG"] = sys.argv[2]
    run(globals()[part], {"ping": NAMES, "trigger": NAMES[:2], "public": NAMES[:2]}.get(part, [A]), 25645, voteSeconds=20)
