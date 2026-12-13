import json
import os
import threading
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

DATA_DIR = "/data"
EVENT_FILE = os.path.join(DATA_DIR, "notifications.jsonl")
LOCK = threading.Lock()
MAX_BODY = 1024 * 1024

os.makedirs(DATA_DIR, exist_ok=True)


class Handler(BaseHTTPRequestHandler):
    def respond(self, status, payload):
        body = json.dumps(payload).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.path == "/healthz":
            self.respond(200, {"status": "UP"})
        else:
            self.respond(404, {"error": "not found"})

    def do_POST(self):
        if self.path != "/alerts":
            self.respond(404, {"error": "not found"})
            return

        try:
            length = int(self.headers.get("Content-Length", "0"))

            if length <= 0 or length > MAX_BODY:
                self.respond(413, {"error": "invalid body size"})
                return

            payload = json.loads(self.rfile.read(length))

            if not isinstance(payload, dict):
                raise ValueError("invalid payload")

            if payload.get("status") not in ("firing", "resolved"):
                raise ValueError("invalid notification status")

            if not isinstance(payload.get("alerts"), list):
                raise ValueError("missing alerts")

            event = {
                "receivedAt": datetime.now(timezone.utc).isoformat(),
                "notification": payload,
            }

            with LOCK:
                with open(EVENT_FILE, "a", encoding="utf-8") as output:
                    output.write(json.dumps(event) + "\n")
                    output.flush()
                    os.fsync(output.fileno())

            self.respond(200, {"status": "accepted"})

        except (ValueError, TypeError):
            self.respond(400, {"error": "invalid notification"})

        except OSError:
            self.respond(503, {"error": "notification storage unavailable"})

    def log_message(self, fmt, *args):
        print(
            datetime.now(timezone.utc).isoformat(),
            fmt % args,
            flush=True,
        )


ThreadingHTTPServer(("0.0.0.0", 8080), Handler).serve_forever()