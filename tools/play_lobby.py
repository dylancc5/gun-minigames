"""The lobby. Parts: booths, names, player (1v1 by right-clicking someone), again (Play again)."""
import math, pathlib, sys
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from lan import *
A, B, C = NAMES = ("Alpha", "Bravo", "Charlie")
LABELS = {"BATTLE ROYALE", "TEAM DEATHMATCH", "FREE FOR ALL", "GUN GAME", "KING OF THE HILL", "ONE IN THE CHAMBER", "KILL CONFIRM", "BLACKOUT", "SHOOTING RANGE"}

def click(g, n): g[n]("mouse 1 1"); time.sleep(.12); g[n]("mouse 1 0"); time.sleep(.6)
def screen(g, n): return g[n].state()["screen"].partition(":")[2]
def head(g): return g.matches()[-1][0]
def told(g, n, text): return any(text in l for l in g.chat(n)) or text in g[n].state().get("overlay", "")
def texts(g):
    """Every floating text in the lobby, one entry per entity."""
    out = []
    g.host("tag @e[type=text_display] remove seen")
    while "Added" in g.host("tag @e[type=text_display,tag=!seen,limit=1] add now"):
        raw = g.host("data get entity @e[type=text_display,tag=now,limit=1] text"); m = re.search(r'"text":"([^"]*)"|^[^:]*data: \'"([^"]*)"\'', re.sub(r"\\+(n|\n)", " ", raw)); out.append((m[1] or m[2] or "") if m else raw)
        g.host("tag @e[type=text_display,tag=now] add seen"); g.host("tag @e[type=text_display,tag=now] remove now")
    return out
def exact(g, label):
    t = texts(g); g.check(label, len(t) == 11 and LABELS <= set(t), t); return t
def home(g): g.host("games cancel"); until(lambda: g.in_lobby(NAMES), 12, "lobby"); time.sleep(.4)
def face(g, by, to):
    """Two blocks apart in the middle of the lobby, looking at each other."""
    g.tp(by, .5, 64, 6.5); g.tp(to, .5, 64, 4.3); time.sleep(.6); g[by]("lookat 0.5 65.2 4.3"); g[to]("lookat 0.5 65.2 6.5"); time.sleep(.4)

def booths(g):
    g.tp(A, .5, 64, 8.5); g[A]("look 180 0"); time.sleep(.5); g[A]("shot lobby_arrival"); g[A]("use"); until(lambda: "Pick a mode" in screen(g, A), 4, "menu"); time.sleep(.3); g[A]("shot lobby_menu"); slots = g[A].state()["slots"]
    g.check("the compass menu is symmetric", sorted(int(s.split("=")[0]) for s in slots if int(s.split("=")[0]) < 27) == [1, 3, 5, 7, 10, 12, 14, 16, 20, 24], slots); g[A]("close")
    for x, z, name in BOOTHS:
        at_booth(g, B, x, z); click(g, B); g.check(f"{name}: compass in hand, the click opens its vote", screen(g, B).startswith(name), screen(g, B)); g.host("games cancel"); time.sleep(.4)
    g.tp(B, .5, 64, 13.5); time.sleep(.5); g[B]("lookat 0.5 65.5 16.5"); time.sleep(.3); click(g, B); s = g[B].state(); g.check("the range booth leads to the range, with no menu on top", s["x"] > 1700 and s["screen"] == "", (s["x"], s["screen"]))
    g.tp(C, .5, 64, 13.5); time.sleep(.5); g[C]("lookat 0.5 65.5 16.5"); time.sleep(.3); click(g, C); g[B]("slot 0"); b = g[B].state(); g.tp(C, b["x"], 64, b["z"] - 2.2); time.sleep(.5); g[B](f"lookat {b['x']} 65.2 {b['z'] - 2.2}"); time.sleep(.3); click(g, B)
    g.check("aiming at someone on the range is no challenge", screen(g, B) == "" and not g[B].state()["canChallenge"], screen(g, B))

def names(g):
    t = exact(g, "each name once after loading a saved world"); g.check("the middle says what to do, and no Play again yet", "PICK A MODE" in t and "" in t, t)
    g.menu(A, "br"); time.sleep(1.2); t = texts(g); g.check("the middle shows the vote", any(re.fullmatch(r"BATTLE ROYALE STARTS IN \d+S", x) for x in t), t); g[B]("close"); g.tp(B, .5, 64, 8.5); g[B]("look 180 0"); time.sleep(.5); g[B]("shot lobby_vote")
    until(lambda: "vote" in screen(g, C), 5, "vote screen"); g[C]("click 26"); g[B]("use"); g.ready(A, B); until(lambda: g[A].state()["gliding"], 10, "start"); time.sleep(1); t = exact(g, "still once with a match on"); g.check("the middle shows the match", "BATTLE ROYALE IN PROGRESS" in t, t)
    g.menu(C, "br"); time.sleep(15); home(g); time.sleep(.5); t = exact(g, "each name once after everyone was far away"); g.check("Play again shows", "PLAY AGAIN" in t and "PICK A MODE" in t, t)

def player(g):
    face(g, A, B); g.check("looking at someone offers a challenge", g[A].state()["canChallenge"]); g[A]("shot lobby_hint"); click(g, A); g.check("the challenge opens, not the compass menu", screen(g, A) == "Challenge Bravo", screen(g, A)); g[A]("shot lobby_challenge"); g.check("nothing is sent yet", screen(g, B) == "", screen(g, B))
    g[A]("click 22"); time.sleep(.3); twist = next(s for s in g[A].state()["slots"] if s.startswith("22="))[3:]; g[A]("click 13"); until(lambda: "Alpha challenges you" in screen(g, B), 4, "invite"); g.check("the invite has the twist", any(s == "22=" + twist for s in g[B].state()["slots"]), g[B].state()["slots"]); g[B]("click 20"); until(lambda: g[A].state()["x"] > 1900, 5, "arena")
    home(g); h = head(g); g.check("the log says how it started", h["mode"] == "CHALLENGE" and h["via"] == "PLAYER" and "wait" not in h, h); g.clean(NAMES); g.check("the clock names the opponent", "1v1 against Bravo" in g.slot(A, 1) and "1v1 against Alpha" in g.slot(B, 1) and not g.slot(C, 1), g.slot(A, 1))
    spots = [(s["x"], s["z"]) for s in (g[n].state() for n in NAMES)]; g.check("nobody comes back inside someone else", all(math.dist(p, q) > 1 for i, p in enumerate(spots) for q in spots[i + 1:]), spots)
    g.tp(A, .5, 64, 6.5); g.tp(B, .5, 64, 6.5); time.sleep(.5); g[A]("slot 0"); time.sleep(.2); click(g, A); g.check("inside someone else, the compass still opens its menu", screen(g, A) == "Pick a mode", screen(g, A)); g[A]("close"); face(g, A, B)
    g[A]("slot 1"); time.sleep(.3); click(g, A); until(lambda: "Alpha challenges you" in screen(g, B), 4, "rematch"); g.check("the clock asks for a rematch with the same twist", any(s == "22=" + twist for s in g[B].state()["slots"]), g[B].state()["slots"]); g[B]("click 20"); until(lambda: g[A].state()["x"] > 1900, 5, "arena"); home(g); h = head(g); g.check("logged as Play again, with the wait", h["via"] == "AGAIN" and 0 <= h["wait"] < 60, h)
    face(g, A, B); g[A]("slot 5"); g[B]("slot 0"); time.sleep(.3); click(g, A); g.check("it works with an empty hand", screen(g, A) == "Challenge Bravo", screen(g, A)); click(g, B); g.check("and for both at once", screen(g, B) == "Challenge Alpha", screen(g, B))
    g[A]("click 13"); g[B]("click 13"); time.sleep(.8); s = (screen(g, A), screen(g, B)); g.check("two challenges at once leave one invite", sum("challenges you" in x for x in s) == 1, s); n = A if "challenges you" in s[0] else B; g[n]("click 24"); time.sleep(.5)
    face(g, A, B); g[A]("slot 0"); click(g, A); g[A]("click 13"); until(lambda: "challenges you" in screen(g, B), 4, "invite"); g[B]("disconnect"); time.sleep(1.5)
    face(g, A, C); click(g, A); g.check("after someone leaves mid-invite you can challenge the next", screen(g, A) == "Challenge Charlie", screen(g, A)); g[C]("disconnect"); time.sleep(1.5); g[A]("click 13"); time.sleep(.6); s = g[A].state(); g.check("sending to someone who just left does nothing", s["screen"] == "" and abs(s["x"]) < 15, s["screen"])
    for n in (B, C): g[n](f"connect 127.0.0.1:{g.port}")
    until(lambda: g.in_lobby(NAMES), 40, "back"); time.sleep(.5); g[A]("slot 1"); time.sleep(.3); click(g, A); until(lambda: "Alpha challenges you" in screen(g, B), 4, "rematch after rejoining"); g.check("a rematch still finds someone who rejoined", True)

def again(g):
    button = lambda: "passed" in g.host("execute if block 0 65 -1 polished_blackstone_button")
    def press(n): g.tp(n, .5, 64, 1.5); time.sleep(.5); g[n]("lookat 0.5 65.05 -0.5"); time.sleep(.3); click(g, n)
    g.check("no button before the first match", not button()); g.menu(A, "gungame"); until(lambda: "vote" in screen(g, C), 5, "vote screen"); g[C]("click 26"); g.ready(A, B); until(lambda: g.gun_id(A), 8, "start"); home(g); h = head(g); g.check("the menu is logged as the compass", h["via"] == "COMPASS", h); g.check("the button is there after a match", button())
    g.clean(NAMES); g.check("only those who played get the clock", "Gun Game" in g.slot(A, 1) and "Gun Game" in g.slot(B, 1) and not g.slot(C, 1), g.slot(C, 1)); press(C); g.check("someone who hasn't played gets no vote", screen(g, C) == "" and screen(g, A) == "", screen(g, C)); g.tp(C, .5, 64, 13)
    press(B); g.check("the button restarts the vote for the same mode", all(screen(g, n) == "Gun Game: vote" for n in NAMES), [screen(g, n) for n in NAMES]); g.ready(*NAMES); until(lambda: g.gun_id(A), 8, "start"); home(g); h = head(g); g.check("logged as Play again", h["via"] == "AGAIN" and h["wait"] >= 5, h)
    g[A]("slot 1"); time.sleep(.3); click(g, A); g.check("so does the clock", all(screen(g, n) == "Gun Game: vote" for n in NAMES), [screen(g, n) for n in NAMES]); g[A]("close"); g.host("games cancel"); time.sleep(.5)
    at_booth(g, B, *BOOTHS[6][:2]); click(g, B); g.ready(*NAMES); until(lambda: g.gun_id(A), 8, "start"); home(g); h = head(g); g.check("a booth is logged too", (h["mode"], h["via"]) == ("KILL_CONFIRM", "BOOTH"), h); g.check("the clock follows the last mode", "Kill Confirm" in g.slot(A, 1), g.slot(A, 1))

if __name__ == "__main__": run(globals()[sys.argv[1]], NAMES, 25660, voteSeconds=60)
