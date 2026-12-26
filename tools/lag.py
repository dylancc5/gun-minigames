"""A slow connection for tests: passes TCP on with half the delay each way, plus a little jitter."""
import os, queue, random, socket, threading, time

WORST = max(map(int, os.environ.get("GUNGAMES_LAG", "0").split(","))) / 1000

def slow(port, ms, jitter=.1):
    """Returns a local port that leads to `port` with `ms` milliseconds there and back."""
    door = socket.create_server(("127.0.0.1", 0))
    def pump(a, b):
        line = queue.Queue()
        def send():
            while True:
                due, data = line.get()
                time.sleep(max(0, due - time.monotonic()))
                try: b.sendall(data) if data else b.shutdown(socket.SHUT_WR)
                except OSError: return
                if not data: return
        threading.Thread(target=send, daemon=True).start()
        last = 0
        while True:
            try: data = a.recv(65536)
            except OSError: data = b""
            last = max(last, time.monotonic() + ms / 2000 * (1 + random.uniform(-jitter, jitter))); line.put((last, data))
            if not data: return
    def serve():
        while True:
            guest = door.accept()[0]; host = socket.create_connection(("127.0.0.1", port))
            for s in (guest, host): s.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
            for pair in ((guest, host), (host, guest)): threading.Thread(target=pump, args=pair, daemon=True).start()
    threading.Thread(target=serve, daemon=True).start()
    return door.getsockname()[1]
