"""Boot the dev server, run console commands, stop. Usage: server.py [--wait S] cmd..."""
import subprocess, sys, threading, time, os, pathlib
root = pathlib.Path(__file__).resolve().parent.parent
args = sys.argv[1:]
wait = 3.0
if args[:1] == ["--wait"]:
    wait = float(args[1]); args = args[2:]
env = dict(os.environ, JAVA_HOME=os.path.expanduser("~/Library/Java/JavaVirtualMachines/ms-21.0.8/Contents/Home"))
p = subprocess.Popen(["./gradlew", "runServer", "--console=plain"], cwd=root, env=env, text=True,
                     stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
ready = threading.Event()
def pump():
    for line in p.stdout:
        print(line, end="", flush=True)
        if "Done (" in line: ready.set()
    ready.set()
t = threading.Thread(target=pump); t.start()
ok = ready.wait(150) and p.poll() is None
try:
    if ok:
        for c in args:
            print(">>>", c, flush=True)
            p.stdin.write(c + "\n"); p.stdin.flush(); time.sleep(wait)
        p.stdin.write("stop\n"); p.stdin.flush()
    p.wait(40)
except (subprocess.TimeoutExpired, BrokenPipeError):
    p.terminate()
t.join(10)
sys.exit(0 if ok else 1)
