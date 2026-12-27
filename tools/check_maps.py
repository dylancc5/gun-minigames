"""Build every map in a fresh void world, run the map checker, and copy the world to client Alpha. Usage: check_maps.py [map...] [spots:map...] [detours:map...]"""
import pathlib, re, shutil, socket, sys, time
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from harness import *

def port_free():
    with socket.socket() as s: return s.connect_ex(("127.0.0.1", 25599)) != 0

until(port_free, 230, "port 25599 to be free")
run = ROOT / "run/server"
shutil.rmtree(run / "world", ignore_errors=True)
srv = Game("runServer", "server", "Drew the minimaps")
try:
    srv.wait()
    log = srv.log.read_text(errors="replace")
    if "unexpected exception" in log: sys.exit(log[log.index("unexpected exception"):][:1500])
    for x, r in {0: 16, 1000: 32, 1200: 32, 1400: 32, 1600: 58, 1800: 52, 2500: 68, 3500: 82, 4000: 80, 4400: 24, 2250: 32, 2350: 32, 2000: 16, 2100: 16, 3000: 104}.items(): srv(f"forceload add {x - r} {-r} {x + r} {r}")
    light = [None]
    def settled():
        light.append(re.findall(r"block light .*", srv("games check", 200)))
        return light[-1] == light[-2] or time.sleep(2)
    until(settled, 90, "the light engine to settle")
    results = [srv(re.sub(r"check (spots|detours):", r"\1 ", f"games check {m}".strip()), 200) for m in (sys.argv[1:] or [""])]
    print("\n".join(l for l in srv.log.read_text(errors="replace").splitlines() if "Built map" in l or "/ERROR]" in l))
    print("\n".join(results))
    srv("forceload remove all")
    srv("save-all flush", 60)
finally:
    close(srv, [])
save = ROOT / "run/clientAlpha/saves/Games"
shutil.rmtree(save, ignore_errors=True)
shutil.copytree(run / "world", save, ignore=shutil.ignore_patterns("session.lock"))
sys.exit(any("MAPCHECK FAIL" in r for r in results))
