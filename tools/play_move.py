"""Sprinting and sliding with real clients: a guest moves on the stage while the host watches. Parts: sprint, slide, switch."""
import sys, pathlib
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from lan import *
from lag import WORST
A, B = "Alpha", "Bravo"
RUN, WALK = 4.95, 4.7

def play(g):
    wrong = []; mark = [0]
    def corrections(): return [l for l in g[A].log.read_text(errors="replace").splitlines() if "moved wrongly" in l or "moved too quickly" in l]
    b, x = g[B], STAGE
    z = lambda: b.state()["z"]
    def speed(seconds=.5):
        z0, t0 = z(), time.time(); time.sleep(seconds); z1 = z(); return (z1 - z0) / (time.time() - t0)
    def gun(slot, id="tacz:ak47", ammo=10):
        g.host(f'item replace entity {B} hotbar.{slot} with tacz:modern_kinetic_gun[minecraft:custom_data={{GunId:"{id}",GunCurrentAmmoCount:{ammo},GunFireMode:"SEMI",HasBulletInBarrel:1b,DummyAmmo:90,MaxDummyAmmo:90}}]')
    def start(seconds=6):
        """Taps the sprint key once, then only holds W."""
        wrong.extend(corrections()[mark[0]:]); b("walk 0"); time.sleep(.3); g.tp(B, x, 64, -28); time.sleep(.5); b("look 0 0"); time.sleep(.2); mark[0] = len(corrections()); b(f"walk {int(seconds * 20)}"); b("sprint 4"); time.sleep(.7)
    def sees(): return next(p.split()[3] for p in g[A]("see").split(";") if p.startswith(B))

    g.tp(A, x + 8, 64, 0); gun(0); gun(1, "tacz:glock_17", 17); b("slot 0"); time.sleep(1); b("shoot 1"); time.sleep(1.2); gun(0); time.sleep(.6)
    if part == "switch": return switch_part(g, b, z, speed, gun, start, wrong, corrections, mark)
    if part == "slide": return slides_part(g, b, x, z, speed, gun, start, sees, wrong, corrections, mark)
    start(); v = speed(); g.check("a tap on sprint keeps sprinting", v > RUN, f"{v:.1f}")
    ammo = b.state()["ammo"]; b(f"shoot {12 + int(WORST * 60)}"); time.sleep(1.1 + 4 * WORST); v = speed()
    g.check("sprint returns after a shot", v > RUN and b.state()["ammo"] < ammo, f"{v:.1f} blocks/s, ammo {ammo} to {b.state()['ammo']}")
    start(); b("aim true"); time.sleep(.6); slow = speed(.3); b("aim false"); time.sleep(.5); v = speed(); g.check("sprint returns after aiming", v > RUN and slow < v - .3, f"{slow:.1f} then {v:.1f}")
    start(9); b("reload"); time.sleep(.3); slow = speed(.3); time.sleep(3.2); v = speed(); g.check("sprint returns after a reload", v > RUN and slow < v - .3, f"{slow:.1f} then {v:.1f}")
    start(); b("slot 1"); time.sleep(.6); v = speed(); g.check("sprint survives a gun change", v > RUN, f"{v:.1f}"); b("slot 0")
    start(); gun(0, "tacz:m4a1"); time.sleep(.6); v = speed(); g.check("sprint survives getting a new gun", v > RUN, f"{v:.1f}")
    start(); b("sneak 3"); time.sleep(1.1); v = speed(); g.check("sprint returns after a slide", v > RUN, f"{v:.1f}")
    start(); b("walk 0"); time.sleep(.4); b("walk 60"); time.sleep(.4); v = speed(); g.check("letting go of W ends the sprint", 3.5 < v < WALK, f"{v:.1f}")

    finish(g, wrong, corrections, mark)

def slides_part(g, b, x, z, speed, gun, start, sees, wrong, corrections, mark):
    def slides(within):
        end = time.time() + within
        while time.time() < end:
            if sees() == "CROUCHING": return True
            time.sleep(.02)
        return False
    start(); b("hop 2"); until(lambda: not b.state()["ground"], 1, "in the air"); time.sleep(.3); b("sneak 3"); g.check("Shift before landing slides on landing", slides(.8) and speed(.2) > 6.5)
    time.sleep(1.8); start(); b("reload"); time.sleep(.4); z0 = z(); b("sneak 3"); time.sleep(.65); d = z() - z0; g.check("slides while reloading", d > 4.5, f"{d:.1f} blocks"); time.sleep(3)
    start(); b("aim true"); time.sleep(.4); z0 = z(); b("sneak 3"); time.sleep(.65); d = z() - z0; b("aim false"); g.check("slides while aiming", d > 4.5, f"{d:.1f} blocks"); time.sleep(1.5)
    start(8); b("sneak 3"); time.sleep(.7 + .85); z0 = z(); b("sneak 3"); time.sleep(.5); d = z() - z0; g.check("second slide after 0.75 s", d > 3.6, f"{d:.1f} blocks"); time.sleep(1.5)
    start(8); b("sneak 3"); time.sleep(.75); z0 = z(); b("sneak 12"); time.sleep(.3); d = z() - z0; g.check("no slide straight after one", d < 2, f"{d:.1f} blocks"); time.sleep(2)
    start(); z0 = z(); b("hop 2"); time.sleep(.8); plain = z() - z0; time.sleep(.5)
    start(); b("sneak 3"); time.sleep(.12); z0 = z(); b("hop 2"); time.sleep(.8); far = z() - z0; g.check("jumping out of a slide keeps speed", far > plain * 1.25 and speed() > RUN, f"{far:.1f} against {plain:.1f} blocks for a plain jump")
    g.host(f"fill {x + 1} 64 -29 {x + 1} 66 20 stone"); time.sleep(.3); start(); b("look -12 0"); time.sleep(.3); z0 = z(); b("sneak 3"); time.sleep(.65); d = z() - z0; g.check("brushing a wall doesn't stop a slide", d > 3.5, f"{d:.1f} blocks"); g.host(f"fill {x + 1} 64 -29 {x + 1} 66 20 air"); time.sleep(1.5)
    g.host(f"fill {x - 3} 64 -10 {x + 3} 67 -10 stone"); start(8); mark[0] = len(corrections()); time.sleep(1.6); b("sneak 3"); time.sleep(.9); stuck = z(); g.host(f"fill {x - 3} 64 -10 {x + 3} 67 -10 air"); time.sleep(.6); v = speed()
    g.check("a wall stops it, and running resumes when it's gone", stuck < -10 and v > RUN, f"at {stuck:.1f}, then {v:.1f}")
    finish(g, wrong, corrections, mark)

def switch_part(g, b, z, speed, gun, start, wrong, corrections, mark):
    """Right mouse held through a gun change and let go at different moments of it."""
    stuck, slow, slid = [], [], []
    gun(0, "tacz:ai_awp", 5); gun(1, "tacz:m249", 50); gun(2, "tacz:glock_17", 17); time.sleep(.5)
    full = []
    for i in range(3): b(f"slot {i}"); time.sleep(1.2); start(); full.append(speed()); time.sleep(.2)
    g.log("sprint speed per gun", [round(v, 1) for v in full])
    for i, held in enumerate((.02, .1, .2, .3, .45, .6, .8, 1.1)):
        b(f"slot {i % 3}"); time.sleep(1.4); start(); b("rmb true"); time.sleep(.45); b(f"slot {(i + 1) % 3}"); time.sleep(held); b("rmb false"); time.sleep(.9)
        s = b.state(); early = speed(.4); time.sleep(.4); v = speed(.4); fast = b.state()["sprinting"]; label = f"let go after {held}s"; g.log(label, "aiming", s["aiming"], "server", s["serverAiming"], round(s["serverAim"], 2), f"{early:.1f} then {v:.1f} blocks/s")
        if s["serverAiming"] or s["serverAim"] > 0: stuck.append(held)
        if not fast or v < 4.45: slow.append((held, fast, round(v, 1)))
        z0 = z(); b("sneak 3"); time.sleep(.65); d = z() - z0
        if d < 4: slid.append((held, round(d, 1)))
    b("slot 0"); time.sleep(1.4); start(); b("rmb true"); time.sleep(.45); b("slot 1"); time.sleep(1.6); s = b.state(); b("rmb false"); time.sleep(.4); after = b.state()
    g.check("holding aim through a switch aims the new gun", s["aiming"] and s["serverAiming"] and s["serverAim"] > .9 and not after["serverAiming"], (s["aiming"], s["serverAim"], after["serverAiming"]))
    g.check("the server never thinks you still aim", not stuck, stuck); g.check("sprint comes back after every switch", not slow, slow); g.check("a slide works after every switch", not slid, slid)
    finish(g, wrong, corrections, mark)

def finish(g, wrong, corrections, mark):
    wrong += corrections()[mark[0]:]
    g.check("no server corrections", not wrong, wrong[:3])

part = sys.argv[1]
if __name__ == "__main__": run(play, [A, B], 25621)
