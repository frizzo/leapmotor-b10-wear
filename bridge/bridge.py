#!/usr/bin/env python3
"""Ponte B10: espone pochi comandi di LeapMotor Mate all'app telefono/orologio.

Solo libreria standard di Python 3.9+, nessuna dipendenza.

Cosa fa
- ascolta SOLO sull'indirizzo Tailscale del computer (mai LAN, mai internet);
- ogni richiesta deve avere `Authorization: Bearer <chiave>` (file `token`, permessi 600);
- accetta solo i comandi in ALLOWED; dopo 5 chiavi sbagliate da un IP lo blocca 15 minuti;
- ogni comando finisce nel log con IP, esito e durata;
- inoltra i comandi a LeapMotor Mate (che fa cooldown, blocco in marcia e conferma dall'auto);
- legge lo stato dell'auto dal database di Mate, in sola lettura.

Configurazione (variabili d'ambiente, tutte facoltative tranne MATE_DB per lo stato)
  MATE_URL        dove gira Mate, default http://127.0.0.1:4000
  MATE_PASSWORD   password di Mate (MATE_AUTH_PASSWORD), se l'hai impostata. Consigliato.
  MATE_DB         percorso del file leapmotor_mate.db (con Docker: la cartella ./data montata su /data)
  BRIDGE_BIND     indirizzo su cui ascoltare; default: indirizzo Tailscale del computer
  BRIDGE_PORT     default 8788
  BRIDGE_TOKEN_FILE  default: ./token accanto a questo file
"""
import hmac
import http.cookiejar  # noqa: F401  (tenuto per chiarezza: i cookie qui si gestiscono a mano)
import json
import os
import shutil
import sqlite3
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

HERE = os.path.dirname(os.path.abspath(__file__))
MATE = os.environ.get("MATE_URL", "http://127.0.0.1:4000").rstrip("/")
MATE_PASSWORD = os.environ.get("MATE_PASSWORD", "")
MATE_DB = os.environ.get("MATE_DB", "")
PORT = int(os.environ.get("BRIDGE_PORT", "8788"))
BIND = os.environ.get("BRIDGE_BIND", "")
COOKIE_NAME = "mate_session"
ALLOWED = {"lock", "unlock", "open_trunk", "close_trunk", "find_car",
           "quick_heat", "quick_cool", "ac_off", "windshield_defrost", "unlock_charger"}

TOKEN_FILE = os.environ.get("BRIDGE_TOKEN_FILE", os.path.join(HERE, "token"))
try:
    TOKEN = open(TOKEN_FILE).read().strip()
except OSError:
    sys.exit(f"Manca il file della chiave: {TOKEN_FILE} (vedi README: openssl rand -hex 24 > token)")
if len(TOKEN) < 24:
    sys.exit("La chiave è troppo corta: usa almeno 24 caratteri (openssl rand -hex 24)")

_fail = {}           # ip -> (conteggio, primo_errore)
_lock = threading.Lock()
_cookie = {"v": None, "t": 0.0}


def log(msg):
    print(time.strftime("%Y-%m-%d %H:%M:%S"), msg, flush=True)


class _NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *a, **k):  # noqa: D401
        return None


_opener = urllib.request.build_opener(_NoRedirect)


def tailscale_ip():
    """Indirizzo Tailscale del computer. All'avvio Tailscale può arrivare dopo di noi: aspetta fino a 5 minuti."""
    exe = shutil.which("tailscale") or next(
        (p for p in ("/opt/homebrew/bin/tailscale", "/usr/local/bin/tailscale",
                     "/Applications/Tailscale.app/Contents/MacOS/Tailscale") if os.path.exists(p)), None)
    if not exe:
        sys.exit("Tailscale non trovato: installalo, oppure imposta BRIDGE_BIND con l'indirizzo su cui ascoltare")
    for _ in range(60):
        try:
            ip = subprocess.run([exe, "ip", "-4"], capture_output=True, text=True,
                                timeout=10).stdout.strip().splitlines()[0]
            if ip.startswith("100."):
                return ip
        except Exception:  # noqa: BLE001
            pass
        time.sleep(5)
    sys.exit("Tailscale non disponibile")


def mate_login():
    """Login a Mate con la password: restituisce il cookie di sessione (valido 30 giorni)."""
    data = urllib.parse.urlencode({"password": MATE_PASSWORD}).encode()
    try:
        r = _opener.open(urllib.request.Request(MATE + "/login", data=data, method="POST"), timeout=15)
    except urllib.error.HTTPError as e:   # il login risponde con un 303: per noi è la risposta buona
        r = e
    for h in r.headers.get_all("Set-Cookie") or []:
        if h.startswith(COOKIE_NAME + "="):
            return h.split(";", 1)[0].split("=", 1)[1]
    log(f"login a Mate non riuscito (HTTP {getattr(r, 'code', '?')}): password sbagliata?")
    return None


def mate_cookie():
    if not MATE_PASSWORD:
        return None
    if not _cookie["v"] or time.time() - _cookie["t"] > 86400:
        _cookie.update(v=mate_login(), t=time.time())
    return _cookie["v"]


def mate_command(name):
    headers = {"Accept": "application/json"}
    c = mate_cookie()
    if c:
        headers["Cookie"] = f"{COOKIE_NAME}={c}"
    req = urllib.request.Request(f"{MATE}/api/command/{name}", data=b"", method="POST", headers=headers)
    try:
        with _opener.open(req, timeout=90) as r:
            return r.status, json.loads(r.read() or b"{}")
    except urllib.error.HTTPError as e:
        body = e.read()
        try:
            return e.code, json.loads(body)
        except ValueError:
            return e.code, {"ok": False, "error": f"Mate HTTP {e.code}"}
    except Exception as e:  # noqa: BLE001
        return 502, {"ok": False, "error": f"Mate non raggiungibile: {e}"}


def status():
    if not MATE_DB:
        return {"error": "MATE_DB non impostato: lo stato non è disponibile"}
    try:
        db = sqlite3.connect(f"file:{MATE_DB}?mode=ro", uri=True, timeout=5)
        db.row_factory = sqlite3.Row
        row = db.execute("SELECT * FROM positions ORDER BY id DESC LIMIT 1").fetchone()
        db.close()
    except sqlite3.Error as e:
        return {"error": f"database di Mate non leggibile: {e}"}
    s = dict(row) if row else {}
    g = s.get
    doors = [k for k in ("door_driver_open", "door_passenger_open", "door_rear_left_open", "door_rear_right_open") if g(k)]
    ts = g("frame_ts")
    lat, lon = g("latitude"), g("longitude")
    has_fix = lat is not None and lon is not None and not (abs(lat) < 1e-6 and abs(lon) < 1e-6)
    return {
        "lat": round(lat, 6) if has_fix else None, "lon": round(lon, 6) if has_fix else None,
        "locked": bool(g("is_locked")), "trunk_open": bool(g("trunk_open")), "doors_open": len(doors),
        "windows_open": bool(g("windows_open")), "soc": g("soc"), "range_km": g("range_km"),
        "fuel_pct": g("fuel_level_pct"), "combined_range_km": g("combined_range_km"),
        "charging": bool(g("charging")), "climate_on": bool(g("climate_on")),
        "inside_temp": g("inside_temp"), "outside_temp": g("outside_temp"),
        "updated_at": int(ts / 1000) if ts else None,
    }


class H(BaseHTTPRequestHandler):
    server_version = "B10Bridge/2.0"

    def log_message(self, fmt, *args):
        pass

    def _send(self, code, obj):
        data = json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(data)

    def _authorized(self):
        ip = self.client_address[0]
        with _lock:
            n, first = _fail.get(ip, (0, 0))
            if n >= 5 and time.time() - first < 900:
                self._send(429, {"ok": False, "error": "troppi tentativi"})
                return False
        got = self.headers.get("Authorization", "").removeprefix("Bearer ").strip()
        if hmac.compare_digest(got.encode(), TOKEN.encode()):
            _fail.pop(ip, None)
            return True
        with _lock:
            n, first = _fail.get(ip, (0, time.time()))
            _fail[ip] = (n + 1, first if n else time.time())
        log(f"{ip} chiave non valida")
        self._send(401, {"ok": False, "error": "non autorizzato"})
        return False

    def do_GET(self):
        if not self._authorized():
            return
        if self.path == "/v1/status":
            return self._send(200, status())
        if self.path == "/v1/ping":
            return self._send(200, {"ok": True})
        self._send(404, {"ok": False, "error": "not found"})

    def do_POST(self):
        if not self._authorized():
            return
        if self.path.startswith("/v1/command/"):
            name = self.path.rsplit("/", 1)[-1]
            if name not in ALLOWED:
                return self._send(400, {"ok": False, "error": "comando non consentito"})
            t0 = time.time()
            code, payload = mate_command(name)
            if code in (401, 403):               # sessione scaduta: rifai il login e riprova una volta
                _cookie["v"] = None
                code, payload = mate_command(name)
            log(f"{self.client_address[0]} {name} -> {code} {json.dumps(payload)[:200]} ({time.time() - t0:.1f}s)")
            payload.setdefault("ok", code == 200)
            payload["status"] = status()
            return self._send(code, payload)
        self._send(404, {"ok": False, "error": "not found"})


if __name__ == "__main__":
    ip = BIND or tailscale_ip()
    srv = ThreadingHTTPServer((ip, PORT), H)
    log(f"Ponte B10 su http://{ip}:{PORT} (Mate: {MATE})")
    srv.serve_forever()
