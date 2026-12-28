"""The radio's companion on a computer: makes fresh records and hands them to a paired phone.

    python companion.py <ace-step source> <work folder>

Each run composes --per-run new records (about an hour's work), then only hands them out. They
collect in <work folder>/library; past --limit-mb the oldest make way. The phone fetches each one
as it is finished, whenever it can reach this computer (same network, or Tailscale). Ctrl+C stops it.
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
from make_music import STATIONS  # noqa: E402

FIRST = ["amber", "velvet", "quiet", "midnight", "smoky", "honey", "copper", "sleepy", "slow", "walnut", "cinnamon", "rainy", "late", "warm"]
SECOND = ["saucer", "window", "tram", "lantern", "pour", "corner", "ember", "spoon", "terrace", "stair", "cup", "alley", "letter", "moon"]
TAILNET = ipaddress.ip_network("100.64.0.0/10")


def allowed(address):
    ip = ipaddress.ip_address(address.split("%")[0])
    return ip.is_loopback or ip in TAILNET or (ip.is_private and not ip.is_unspecified)


def addresses():
    """Where a phone might find this computer: the tailnet first, then the local network."""
    found = []
    try:
        found += subprocess.run(["tailscale", "ip", "-4"], capture_output=True, text=True, timeout=5).stdout.split()
    except (OSError, subprocess.TimeoutExpired):
        pass
    try:
        probe = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        probe.connect(("10.255.255.255", 1))  # sends nothing; only picks the outgoing interface
        found.append(probe.getsockname()[0])
        probe.close()
    except OSError:
        pass
    return list(dict.fromkeys(found))


def library(folder):
    """The records on the shelf, newest first."""
    names = [n for n in os.listdir(folder) if n.endswith(".m4a") and n.split("-")[0] in STATIONS]
    return sorted(names, key=lambda n: os.path.getmtime(os.path.join(folder, n)), reverse=True)


def keep_making(folder, args, stop):
    from make_music import Composer
    composer = None
    made = 0
    while made < args.per_run and not stop.is_set():
        names = library(folder)
        try:
            composer = composer or Composer(args.source, args.work)
            # whichever station has fewest
            station = min(STATIONS, key=lambda s: sum(n.startswith(s + "-") for n in names))
            seed = secrets.randbelow(10 ** 6)
            name = f"{station}-{random.choice(FIRST)}-{random.choice(SECOND)}-{seed:06d}.m4a"
            began = time.time()
            composer.make(station, seed, os.path.join(folder, name))
            made += 1
            print(f"made {name} in {time.time() - began:.0f} s ({made} of {args.per_run})", flush=True)
            trim(folder, args.limit_mb * 1_000_000)
        except Exception as e:  # a failed record must not take the server down
            print(f"could not make a record: {e}", flush=True)
            stop.wait(60)
    if not stop.is_set():
        print("That is this run's share. Still handing them out; Ctrl+C to stop.", flush=True)


def trim(folder, limit):
    """Drops the oldest records until what is left fits."""
    total = 0
    for name in library(folder):  # newest first
        path = os.path.join(folder, name)
        total += os.path.getsize(path)
        if total > limit:
            os.remove(path)


def pairing_link(urls, token):
    return "cindercream://pair?" + urllib.parse.urlencode([("url", u) for u in urls] + [("token", token)])


def handler(folder, token, port):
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
            if path == "/library":
                records = [{"file": n, "size": os.path.getsize(os.path.join(folder, n))} for n in library(folder)]
                return self.reply(200, json.dumps(records).encode())
            name = path.removeprefix("/record/")
            if path.startswith("/record/") and name in library(folder):  # only a name that is on the shelf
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
    ap.add_argument("--limit-mb", type=int, default=500)
    ap.add_argument("--per-run", type=int, default=12)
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

    server = ThreadingHTTPServer((args.host, args.port), handler(folder, token, args.port))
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
        threading.Thread(target=keep_making, args=(folder, args, stop), daemon=True).start()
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
