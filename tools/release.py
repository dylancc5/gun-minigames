#!/usr/bin/env python3
"""Send a new version to everyone: release.py 0.7.1 "what changed" "another change"
Friends get it the next time they press Play. --rollback 0.7.0 sends everyone back; --check stops before publishing."""
import argparse, concurrent.futures, getpass, os, pathlib, re, shutil, socket, subprocess, sys, tempfile, time, urllib.request, zipfile
import package, pack
ROOT = pack.ROOT
NEWS, PROPERTIES = ROOT / "src/main/resources/gungames/news.txt", ROOT / "gradle.properties"
CHANGES, WIDTH, LINES = 3, 15, 4
PAGE_WAIT = 20 * 60

def run(*cmd, cwd=ROOT, **kw): return subprocess.run([str(c) for c in cmd], cwd=cwd, check=True, text=True, capture_output=True, **kw).stdout.strip()
def number(v): return tuple(map(int, v.split(".")))

def wrap(text):
    lines = []
    for word in text.split():
        if lines and len(lines[-1]) + 1 + len(word) <= WIDTH: lines[-1] += " " + word
        else: lines.append(word)
    return lines

def fits(change): lines = wrap(change); return len(lines) <= LINES and all(len(l) <= WIDTH for l in lines)

def private_words():
    """Read from this computer, so the public source never lists them. .claude/private-words.txt adds one per line."""
    words = {str(pathlib.Path.home()), getpass.getuser(), socket.gethostname().split(".")[0], subprocess.run(["git", "config", "--global", "user.email"], capture_output=True, text=True).stdout.strip()}
    extra = ROOT / ".claude/private-words.txt"
    return {w.lower() for w in words | set(extra.read_text().splitlines() if extra.exists() else []) if len(w) > 3}

def scan():
    """Stops the release if a file that would become public mentions something private."""
    words, address = private_words(), re.compile(r"\b(?:192\.168|100\.(?:6[4-9]|[7-9]\d|1[01]\d|12[0-7]))\.\d{1,3}\.\d{1,3}\b|[\w.+-]+@(?!users\.noreply)[\w-]+\.(?:com|edu|net|org)\b")
    found = []
    for name in run("git", "ls-files", "--cached", "--others", "--exclude-standard").splitlines():
        if not (ROOT / name).exists(): continue
        text = name + "\n" + (ROOT / name).read_bytes().decode("latin-1").lower().replace(pack.OWNER, "")
        found += [f"{name}: {w}" for w in words if w in text] + [f"{name}: {m[0]}" for m in address.finditer(text)]
    if found: sys.exit("private info in files that would be public:\n" + "\n".join(found))

def checks():
    """The build and every quick check. The game tests and the match run side by side, each in its own copy."""
    gradle = lambda *a: run(ROOT / "gradlew", *a, "--console=plain", "-q", env=os.environ | {"JAVA_HOME": str(package.JAVA.parent)})
    gradle("build")
    jar = ROOT / f"build/libs/gungames-{version()}.jar"
    if any("gungames/dev" in n or "gungames/quiet" in n for n in zipfile.ZipFile(jar).namelist()): sys.exit("test code is inside the mod")
    def rules(): gradle("runGameTestServer"); return "game tests passed"
    def maps():
        out = run("python3", "-I", ROOT / "tools/check_maps.py", "")
        if "FAIL" in out or "PASS" not in out: raise RuntimeError(out)
        return "maps passed"
    def match():
        out = run(ROOT / "tools/queue.sh", 1, "net news,tdm")
        if out.count("ALL PASSED") != 2: raise RuntimeError(out)
        return "two-client match passed"
    with concurrent.futures.ThreadPoolExecutor() as pool:
        jobs = [pool.submit(lambda: (rules(), maps())), pool.submit(match)]
        for j in jobs: print(j.result(), flush=True)
    return jar

def version(): return re.search(r"^mod_version=(.+)$", PROPERTIES.read_text(), re.M)[1].strip()

def site(folder):
    run("git", "clone", "-q", "--branch", "gh-pages", "--single-branch", run("git", "remote", "get-url", "origin"), folder, cwd=ROOT)
    for key in ("user.name", "user.email"): run("git", "config", key, run("git", "config", key), cwd=folder)
    return folder

def push_site(folder, message):
    run("git", "add", "-A", cwd=folder); run("git", "commit", "-qm", message, cwd=folder); run("git", "push", "-q", cwd=folder)

def upload(version, jar, notes):
    """A release that was interrupted before its list went out is replaced: nobody has it yet."""
    repo, tag = ("--repo", f"{pack.OWNER}/{pack.REPO}"), f"v{version}"
    if subprocess.run(["gh", "release", "view", tag, *repo], capture_output=True).returncode == 0: run("gh", "release", "delete", tag, "--yes", "--cleanup-tag", *repo)
    run("gh", "release", "create", tag, jar, "--title", version, "--notes", notes, "--target", run("git", "rev-parse", "HEAD"), *repo)

def live(folder):
    """Waits until the page serves this list. GitHub keeps the old one for up to ten minutes."""
    want, end = (folder / "pack.toml").read_bytes(), time.time() + PAGE_WAIT
    print("waiting for the page", flush=True)
    def served():
        try: return urllib.request.urlopen(pack.SITE + "/pack.toml", timeout=30).read()
        except OSError: return None
    while served() != want:
        if time.time() > end: sys.exit("the page still serves the old list")
        time.sleep(15)

def try_install(folder):
    """What a friend's game does, into an empty folder, compared with the files we meant to send."""
    index = re.search(r'file = "(index-.+?)"', (folder / "pack.toml").read_text())[1]
    metas = [(folder / m).read_text() for m in re.findall(r'file = "(mods/.+?)"', (folder / index).read_text())]
    want = {re.search(r'filename = "(.+?)"', m)[1]: re.search(r'^hash = "(.+?)"', m, re.M)[1] for m in metas}
    with tempfile.TemporaryDirectory() as t:
        package.build_updater(pathlib.Path(t) / package.FOLDER)
        run(package.JAVA / "java", "-jar", f"{package.FOLDER}/packwiz-installer-bootstrap.jar", "--bootstrap-no-update", "--bootstrap-main-jar", f"{package.FOLDER}/packwiz-installer.jar", "-g", pack.SITE + "/pack.toml", cwd=t)
        got = {f.name: pack.digest(f.read_bytes(), "sha512") for f in (pathlib.Path(t) / "mods").glob("*.jar")}
    if got != want: sys.exit(f"the installed mods differ from the list: {sorted(got)}")
    print("installed from the page:", ", ".join(sorted(got)))

def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("version", nargs="?"); ap.add_argument("changes", nargs="*"); ap.add_argument("--rollback"); ap.add_argument("--check", action="store_true"); a = ap.parse_args()
    with tempfile.TemporaryDirectory() as t:
        if a.rollback:
            s = site(pathlib.Path(t) / "site")
            if not (s / f"pack-{a.rollback}.toml").exists(): sys.exit(f"{a.rollback} was never released")
            pack.point(s, a.rollback); push_site(s, f"Back to {a.rollback}"); live(s); try_install(s); print("everyone gets", a.rollback, "on their next launch"); return
        if not a.version or not re.fullmatch(r"\d+\.\d+\.\d+", a.version): ap.error("give a version like 0.7.1")
        if not 1 <= len(a.changes) <= CHANGES: ap.error(f"give 1 to {CHANGES} changes")
        for c in a.changes:
            if not fits(c): ap.error(f"too long for the sign: {c} ({' / '.join(wrap(c))})")
        if not a.check:
            s = site(pathlib.Path(t) / "site")
            released = [p.name[5:-5] for p in s.glob("pack-*.toml")]
            if released and number(a.version) <= max(map(number, released)): sys.exit(f"already released: {', '.join(sorted(released, key=number))}")
        PROPERTIES.write_text(re.sub(r"^mod_version=.+$", f"mod_version={a.version}", PROPERTIES.read_text(), flags=re.M))
        NEWS.write_text("\n".join(a.changes) + "\n")
        scan(); jar = checks()
        if a.check: print("ready:", jar); return
        run("git", "add", "-A")
        if run("git", "status", "--porcelain"): run("git", "commit", "-qm", f"{a.version}: {', '.join(a.changes)}")
        run("git", "push", "-q", "origin", "HEAD:main")
        upload(a.version, jar, "\n".join(f"- {c}" for c in a.changes))
        pack.write(s, a.version, jar, f"https://github.com/{pack.OWNER}/{pack.REPO}/releases/download/v{a.version}/{jar.name}"); pack.point(s, a.version)
        push_site(s, a.version); live(s); try_install(s)
        print("released", a.version, "- everyone gets it on their next launch")

if __name__ == "__main__":
    try: main()
    except subprocess.CalledProcessError as e: sys.exit(f"stopped: {' '.join(map(str, e.cmd))[:200]}\n{(e.stdout or '')[-1500:]}{(e.stderr or '')[-1500:]}")
    except RuntimeError as e: sys.exit(f"stopped: {e}")
