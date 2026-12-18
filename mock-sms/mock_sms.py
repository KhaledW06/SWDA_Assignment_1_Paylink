from http.server import BaseHTTPRequestHandler, HTTPServer

state = {"fail": False, "received": 0}


class Handler(BaseHTTPRequestHandler):
    def _send(self, code, body=b""):
        self.send_response(code)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_POST(self):
        length = int(self.headers.get("Content-Length", 0))
        self.rfile.read(length)
        if self.path == "/admin/fail":
            state["fail"] = True
            self._send(200, b"provider now failing (503)")
        elif self.path == "/admin/ok":
            state["fail"] = False
            self._send(200, b"provider healthy")
        elif self.path == "/sms":
            state["received"] += 1
            self._send(503 if state["fail"] else 200)
        else:
            self._send(404)

    def do_GET(self):
        if self.path == "/admin/status":
            self._send(200, str(state).encode())
        else:
            self._send(404)


HTTPServer(("0.0.0.0", 8081), Handler).serve_forever()
