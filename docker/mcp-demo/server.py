import json
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

NOTES = []

TOOLS = [
    {
        "name": "note_add",
        "description": "Добавляет текстовую заметку и возвращает её номер.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "text": {"type": "string", "description": "Текст заметки."}
            },
            "required": ["text"],
            "additionalProperties": False,
        },
    },
    {
        "name": "note_list",
        "description": "Показывает все сохранённые заметки с номерами и временем создания.",
        "inputSchema": {"type": "object", "properties": {}, "additionalProperties": False},
    },
]


def text_content(text):
    return {"content": [{"type": "text", "text": text}]}


def call_tool(name, arguments):
    if name == "note_add":
        note = arguments.get("text")
        if not isinstance(note, str) or not note.strip():
            return {"content": [{"type": "text", "text": "Укажите непустой текст заметки."}], "isError": True}
        NOTES.append((time.strftime("%d.%m.%Y %H:%M"), note.strip()))
        return text_content("Заметка №%d добавлена." % len(NOTES))
    if name == "note_list":
        if not NOTES:
            return text_content("Заметок пока нет.")
        return text_content("\n".join("%d. [%s] %s" % (i, t, n) for i, (t, n) in enumerate(NOTES, 1)))
    raise KeyError(name)


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path == "/health":
            self._send(200, {"status": "ok"})
        else:
            self._send(405, {"error": "method not allowed"})

    def do_POST(self):
        if self.path != "/mcp":
            self._send(404, {"error": "not found"})
            return
        length = int(self.headers.get("Content-Length", 0))
        message = json.loads(self.rfile.read(length) or b"{}")
        method = message.get("method")
        if method == "initialize":
            result = {
                "protocolVersion": "2025-06-18",
                "capabilities": {"tools": {}},
                "serverInfo": {"name": "ai-helper-demo", "version": "1.0"},
            }
            self._send(200, self._reply(message.get("id"), result))
        elif method == "notifications/initialized":
            self.send_response(202)
            self.send_header("Content-Length", "0")
            self.end_headers()
        elif method == "tools/list":
            self._send(200, self._reply(message.get("id"), {"tools": TOOLS}))
        elif method == "tools/call":
            try:
                result = call_tool(message["params"]["name"], message["params"].get("arguments") or {})
                self._send(200, self._reply(message.get("id"), result))
            except KeyError:
                self._send(200, self._reply(message.get("id"), {
                    "content": [{"type": "text", "text": "Неизвестный инструмент."}],
                    "isError": True,
                }))
        else:
            self._send(200, self._reply(message.get("id"), {
                "error": {"code": -32601, "message": "method not found"}
            }))

    def _reply(self, message_id, payload):
        return {"jsonrpc": "2.0", "id": message_id, "result": payload}

    def _send(self, status, payload):
        body = json.dumps(payload, ensure_ascii=False).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, fmt, *args):
        pass


if __name__ == "__main__":
    ThreadingHTTPServer(("0.0.0.0", 8085), Handler).serve_forever()
