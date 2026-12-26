"""Drive a dev server and real clients through the harness mailboxes."""
import fcntl, json, os, pathlib, subprocess, time
ROOT = pathlib.Path(__file__).resolve().parent.parent
ENV = dict(os.environ, JAVA_HOME=os.path.expanduser("~/Library/Java/JavaVirtualMachines/ms-21.0.8/Contents/Home"))

PORT = 25601 + int(os.environ.get("GUNGAMES_PORT_OFFSET", 0))
_LOCK = None
def one_session():
    """Only one set of game clients on this Mac at a time, across all workspaces."""
    global _LOCK
    if _LOCK is None:
        _LOCK = open(os.path.expanduser(os.environ.get("GUNGAMES_LOCK", "~/.cache/gungames-clients.lock")), "w")
        fcntl.flock(_LOCK, fcntl.LOCK_EX)
        subprocess.Popen(["caffeinate", "-dimsu", "-w", str(os.getpid())])

class Box:
    def __init__(self, path):
        self.path, self.n = pathlib.Path(path), 0
    def __call__(self, line, timeout=10):
        self.n += 1
        with open(self.path / "harness.in", "a") as f:
            f.write(f"{self.n}\t{line}\n")
        end = time.time() + timeout
        while time.time() < end:
            for l in (self.path / "harness.out").read_text().splitlines():
                k, _, v = l.partition("\t")
                if k == str(self.n):
                    return v.replace("\\n", "\n").strip()
            time.sleep(0.03)
        raise TimeoutError(f"{self.path.name}: {line}")

class Game:
    def __init__(self, task, directory, ready):
        self.dir = ROOT / "run" / directory
        self.dir.mkdir(parents=True, exist_ok=True)
        self.log = self.dir / "console.log"
        self.ready = ready
        self.proc = subprocess.Popen(["./gradlew", task, "--console=plain"], cwd=ROOT, env=ENV,
                                     stdin=subprocess.PIPE, stdout=open(self.log, "w"), stderr=subprocess.STDOUT)
        self.box = Box(self.dir)
    def wait(self, timeout=150):
        end = time.time() + timeout
        while time.time() < end:
            if self.ready in self.log.read_text(errors="replace"):
                return self
            if self.proc.poll() is not None:
                break
            time.sleep(0.2)
        raise RuntimeError(f"{self.dir.name} not ready:\n" + self.log.read_text(errors="replace")[-3000:])
    def __call__(self, line, timeout=10):
        return self.box(line, timeout)
    def state(self):
        return json.loads(self("state"))
    def errors(self):
        return [l for l in self.log.read_text(errors="replace").splitlines() if "/ERROR]" in l or "Exception" in l]

def server():
    one_session()
    return Game("runServer", "server", "Drew the minimaps")
def client(name):
    one_session()
    return Game("runClient" + name, "client" + name, "HARNESS client ready")

def until(fn, timeout=15, what="condition"):
    end = time.time() + timeout
    while time.time() < end:
        v = fn()
        if v:
            return v
        time.sleep(0.15)
    raise TimeoutError(what)

STAGE = 5000
def build_stage(host):
    """Flat platform far from every map, so staged fights have a clear line of fire."""
    host(f"forceload add {STAGE - 30} -30 {STAGE + 30} 30")
    until(lambda: "Successfully" in host(f"fill {STAGE - 30} 63 -30 {STAGE + 30} 63 30 smooth_stone") or "No blocks" in host(f"fill {STAGE - 30} 63 -30 {STAGE + 30} 63 30 smooth_stone"), 15, "stage")

def close(srv, clients):
    for c in clients:
        try: c("quit", 5)
        except Exception: pass
    if srv:
        try: srv("stop", 5)
        except Exception: pass
    for g in [*clients, srv]:
        if g is None: continue
        try: g.proc.wait(30)
        except subprocess.TimeoutExpired: g.proc.terminate()
