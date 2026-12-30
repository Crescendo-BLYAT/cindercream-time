"""The radio's companion on a computer: makes fresh records and hands them to a paired phone.

    python companion.py <ace-step source> <work folder>

It fills <work folder>/library up to --keep records, so a phone always has plenty for when this computer is out of reach,
and then keeps --per-run of them unheard. Paired devices say
what they have played; a record every one of its listeners has played is replaced by a newly composed
one. Past --limit-mb (2 GB) heard records make way first, then the oldest. Devices fetch each record
as it is finished, whenever they can reach this computer (same network, or Tailscale). Ctrl+C stops it.
Only addresses on a private network or a tailnet are answered, and only with the pairing token.
"""
import argparse
import ipaddress
import json
import os
import random
import secrets
import socket
import subprocess
import sys
import threading
import time
import webbrowser
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_music import STATIONS, station_of  # noqa: E402

FIRST = ["amber", "velvet", "quiet", "midnight", "smoky", "honey", "copper", "sleepy", "slow", "walnut", "cinnamon", "rainy", "late", "warm"]
SECOND = ["saucer", "window", "tram", "lantern", "pour", "corner", "ember", "spoon", "terrace", "stair", "cup", "alley", "letter", "moon"]
TAILNET = ipaddress.ip_network("100.64.0.0/10")


def allowed(address):
    ip = ipaddress.ip_address(address.split("%")[0])
    return ip.is_loopback or ip in TAILNET or (ip.is_private and not ip.is_unspecified)


def addresses():
    """Where a phone might find this computer: the local network first, then the tailnet for when it is away from it."""
    found = []
    try:
        probe = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        probe.connect(("10.255.255.255", 1))  # sends nothing; only picks the outgoing interface
        found.append(probe.getsockname()[0])
        probe.close()
    except OSError:
        pass
    for tool in ("tailscale", os.path.join(os.environ.get("ProgramFiles", ""), "Tailscale", "tailscale.exe")):
        try:
            found += subprocess.run([tool, "ip", "-4"], capture_output=True, text=True, timeout=5,
                                    creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0)).stdout.split()
            break
        except (OSError, subprocess.TimeoutExpired):
            pass
    return list(dict.fromkeys(found))


def library(folder):
    """The records on the shelf, newest first."""
    names = [n for n in os.listdir(folder) if n.endswith(".m4a") and station_of(n) in STATIONS]
    return sorted(names, key=lambda n: os.path.getmtime(os.path.join(folder, n)), reverse=True)


class Plays:
    """Which devices hold each record and which of them have played it, kept in a file."""

    def __init__(self, path):
        self.path, self.lock = path, threading.Lock()
        try:
            with open(path) as f:
                self.records = json.load(f)
        except (OSError, ValueError):
            self.records = {}

    def note(self, name, device, played=False):
        with self.lock:
            entry = self.records.setdefault(name, {"got": [], "played": []})
            for key in ("got", "played") if played else ("got",):
                if device not in entry[key]:
                    entry[key].append(device)
            with open(self.path + ".part", "w") as f:
                json.dump(self.records, f)
            os.replace(self.path + ".part", self.path)

    def anywhere(self, name):
        """Played by at least one device."""
        with self.lock:
            return bool(self.records.get(name, {}).get("played"))

    def heard(self, name):
        """Played by every device that has it."""
        with self.lock:
            entry = self.records.get(name)
            return bool(entry and entry["played"] and set(entry["got"]) <= set(entry["played"]))


def keep_making(folder, args, stop, plays):
    import gc, math
    from make_music import Composer
    composer = None
    current_station = None
    while not stop.is_set():
        names = library(folder)
        unheard = [n for n in names if not plays.heard(n)]
        short = len(names) < args.keep
        if not short and len(unheard) >= args.per_run:
            print("STATE full", flush=True)
            stop.wait(30)
            continue
        try:
            if not composer:
                print("STATE warming", flush=True)
                composer = Composer(args.source, args.work)
            print("STATE composing", flush=True)
            # stick to one station until it reaches its share (no interleaving across genres)
            pool = names if short else unheard
            target = math.ceil((args.keep if short else args.per_run) / max(1, len(STATIONS)))
            counts = {s: sum(station_of(n) == s for n in pool) for s in STATIONS}
            if current_station not in counts or counts[current_station] >= target:
                next_station = min(STATIONS, key=lambda s: counts[s])
                if current_station is not None and next_station != current_station:
                    try:
                        import torch
                        gc.collect()
                        if torch.cuda.is_available():
                            torch.cuda.empty_cache()
                    except Exception:
                        pass
                current_station = next_station
            station = current_station
            seed = secrets.randbelow(10 ** 6)
            name = f"{station}-{random.choice(FIRST)}-{random.choice(SECOND)}-{seed:06d}.m4a"
            began = time.time()
            # made under a name no one is offered, so a half-written record is never handed out
            making = os.path.join(folder, ".making-" + name)
            composer.make(station, seed, making)
            os.replace(making, os.path.join(folder, name))
            print(f"made {name} in {time.time() - began:.0f} s", flush=True)
            # the new one takes the place of the oldest heard one of its station
            spent = [n for n in names if station_of(n) == station and plays.heard(n)]
            if spent and len(names) >= args.keep:
                os.remove(os.path.join(folder, spent[-1]))
            trim(folder, args.limit_mb * 1_000_000, plays)
        except Exception as e:  # a failed record must not take the server down
            print(f"could not make a record: {e}", flush=True)
            print("STATE failed", flush=True)
            stop.wait(60)


def trim(folder, limit, plays):
    """Drops records until what is left fits: heard ones first, then the oldest."""
    total = 0
    for name in sorted(library(folder), key=plays.heard):  # unheard before heard, newest first within each
        path = os.path.join(folder, name)
        total += os.path.getsize(path)
        if total > limit:
            os.remove(path)


def pairing_link(urls, token):
    return "cindercream://pair?" + urllib.parse.urlencode([("url", u) for u in urls] + [("token", token)])


def handler(folder, token, port, plays, brewing):
    class Handler(BaseHTTPRequestHandler):
        timeout = 60

        def log_message(self, *_):
            pass

        def reply(self, code, body=b"", kind="application/json"):
            self.send_response(code)
            self.send_header("Content-Type", kind)
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def do_GET(self):
            client = self.client_address[0]
            if not allowed(client):
                return self.reply(403)
            path = urllib.parse.urlsplit(self.path).path
            # the pairing page is for this computer's own screen only
            host = self.headers.get("Host", "")
            if path == "/pair" and ipaddress.ip_address(client).is_loopback and host in (f"127.0.0.1:{port}", f"localhost:{port}"):
                import segno
                link = pairing_link([f"http://{a}:{port}" for a in addresses()], token)
                picture = segno.make(link, error="m").svg_inline(scale=6, border=3, light="#fff")
                page = ("<!doctype html><meta charset=utf-8><title>Pair Cinder&amp;Cream Time</title>"
                        "<body style='font-family:sans-serif;text-align:center;background:#1b120c;color:#f3e6c8'>"
                        f"<h2>Point your phone's camera here</h2>{picture}<p>Then tap the link and choose Pair.</p>")
                return self.reply(200, page.encode(), "text/html; charset=utf-8")
            given = self.headers.get("Authorization", "")
            if not secrets.compare_digest(given.encode(), f"Bearer {token}".encode()):
                return self.reply(401)
            if path == "/events":
                # an open phone stays on this line: one "still here" every 10 seconds, and it knows the moment we go.
                # It is told too whether anything new is being made
                self.send_response(200)
                self.send_header("Content-Type", "application/x-ndjson")
                self.send_header("Cache-Control", "no-store")
                self.end_headers()
                try:
                    while True:
                        self.wfile.write(json.dumps({"brewing": brewing}).encode() + b"\n")
                        self.wfile.flush()
                        time.sleep(10)
                except OSError:
                    return
            device = self.headers.get("X-Device", "")[:40]
            if path == "/played":
                name = urllib.parse.parse_qs(urllib.parse.urlsplit(self.path).query).get("file", [""])[0]
                if device and name in library(folder):
                    plays.note(name, device, played=True)
                return self.reply(200, b"{}")
            if path == "/library":
                records = [{"file": n, "size": os.path.getsize(os.path.join(folder, n)), "played": plays.anywhere(n)} for n in library(folder)]
                return self.reply(200, json.dumps(records).encode())
            name = path.removeprefix("/record/")
            if path.startswith("/record/") and name in library(folder):  # only a name that is on the shelf
                if device:
                    plays.note(name, device)
                with open(os.path.join(folder, name), "rb") as f:
                    return self.reply(200, f.read(), "audio/mp4")
            return self.reply(404)

    return Handler


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("source", nargs="?")
    ap.add_argument("work")
    ap.add_argument("--host", default="0.0.0.0")
    ap.add_argument("--port", type=int, default=47821)
    ap.add_argument("--limit-mb", type=int, default=2000)
    ap.add_argument("--per-run", type=int, default=12)
    ap.add_argument("--keep", type=int, default=100)
    ap.add_argument("--no-page", action="store_true", help="do not open the pairing page in the browser")
    ap.add_argument("--no-make", action="store_true", help="only hand out what is already there")
    args = ap.parse_args()
    args.work = os.path.abspath(args.work)
    folder = os.path.join(args.work, "library")
    os.makedirs(folder, exist_ok=True)
    keyfile = os.path.join(args.work, "companion-token")
    if not os.path.exists(keyfile):
        with open(keyfile, "w") as f:
            f.write(secrets.token_urlsafe(24))
    with open(keyfile) as f:
        token = f.read().strip()

    plays = Plays(os.path.join(args.work, "plays.json"))
    server = ThreadingHTTPServer((args.host, args.port), handler(folder, token, args.port, plays, not args.no_make))
    stop = threading.Event()
    if not args.no_make:
        if not args.source:
            ap.error("give the ACE-Step source folder, or --no-make")
        if os.name == "nt":  # composing takes the whole processor; let everything else go first
            import ctypes
            kernel = ctypes.windll.kernel32
            kernel.GetCurrentProcess.restype = ctypes.c_void_p
            kernel.SetPriorityClass.argtypes = [ctypes.c_void_p, ctypes.c_uint32]
            kernel.SetPriorityClass(kernel.GetCurrentProcess(), 0x4000)
        threading.Thread(target=keep_making, args=(folder, args, stop, plays), daemon=True).start()
    # for the Windows app, which draws the code on its own About page
    with open(os.path.join(args.work, "pairing-link.txt"), "w") as f:
        f.write(pairing_link([f"http://{a}:{args.port}" for a in addresses()], token))
    print(f"Pair your phone: open http://127.0.0.1:{args.port}/pair on this computer", flush=True)
    if not (args.no_make or args.no_page):
        webbrowser.open(f"http://127.0.0.1:{args.port}/pair")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        stop.set()


if __name__ == "__main__":
    main()
