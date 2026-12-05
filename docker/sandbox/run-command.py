import json
import os
from pathlib import Path
import shutil
import stat as statmod
import subprocess
import sys

WORKSPACE = Path("/workspace")
MAX_READ_BYTES = 256 * 1024
MAX_WRITE_BYTES = 1024 * 1024
MAX_PROJECT_INSTRUCTION_BYTES = 32 * 1024

def die(msg: str, code: int = 1):
    sys.stderr.write("ERROR: " + msg + "\n")
    sys.exit(code)

def resolve(raw: str) -> Path:
    if raw is None or raw == "":
        die("empty path")
    rel = Path(raw)
    if rel.is_absolute():
        die("absolute paths are not allowed")
    p = (WORKSPACE / rel).resolve()
    if not p.is_relative_to(WORKSPACE):
        die("path escapes /workspace: " + raw)
    return p

def op_exec(req):
    relative_path = Path(req["cwd"])
    cwd = (WORKSPACE / relative_path).resolve()
    if relative_path.is_absolute() or not cwd.is_relative_to(WORKSPACE) or not cwd.is_dir():
        die("working directory must exist inside /workspace")
    shell = req.get("shell", "bash")
    if shell == "bash":
        shell_args = ["/bin/bash", "-c"]
    elif shell == "pwsh":
        shell_args = ["/usr/bin/pwsh", "-NoLogo", "-NoProfile", "-NonInteractive", "-Command"]
    else:
        die("unsupported shell: expected bash or pwsh")

    environment = os.environ | req["env"]
    command = [
        "/usr/bin/timeout", "--kill-after=2s", f'{req["timeout_sec"]}s',
        "/usr/bin/env", "-i", "--",
        *(f"{k}={v}" for k, v in environment.items()),
        *shell_args, req["command"],
    ]
    exit_code = subprocess.call(command, cwd=cwd, stdin=subprocess.DEVNULL)
    sys.exit(128 - exit_code if exit_code < 0 else exit_code)

def op_read_file(req):
    p = resolve(req["path"])
    if not p.exists():
        die("not found: " + req["path"])
    if not p.is_file():
        die("not a regular file")
    limit = min(MAX_READ_BYTES, max(1, int(req.get("max_bytes", MAX_READ_BYTES))))
    size = p.stat().st_size
    with p.open("rb") as f:
        data = f.read(limit)
    text = data.decode("utf-8", errors="replace")
    header = (
        f"path: {req['path']}\n"
        f"size_bytes: {size}\n"
        + (f"truncated: true (showing {limit} bytes)\n" if size > limit else "")
    )
    sys.stdout.write(header + "--- content ---\n" + text)

def op_project_instructions(req):
    target = resolve(req["path"])
    directory = target if target.is_dir() else target.parent
    relative = directory.relative_to(WORKSPACE)
    instructions = []
    remaining = MAX_PROJECT_INSTRUCTION_BYTES

    for ancestor in (*reversed(relative.parents), relative):
        file = WORKSPACE / ancestor / "AGENTS.md"
        if file.is_symlink():
            die("AGENTS.md must not be a symbolic link: " + file.relative_to(WORKSPACE).as_posix())
        if not file.exists():
            continue
        if not file.is_file():
            die("AGENTS.md must be a regular file: " + file.relative_to(WORKSPACE).as_posix())

        path = file.relative_to(WORKSPACE).as_posix()
        try:
            with file.open("rb") as stream:
                content = stream.read(remaining + 1)
            if len(content) > remaining:
                die("AGENTS.md exceeds the combined 32 KiB limit: " + path)
            remaining -= len(content)
            text = content.decode("utf-8-sig")
        except (OSError, UnicodeError):
            die("cannot read AGENTS.md as UTF-8: " + path)

        if text.strip():
            instructions.append({"path": path, "content": text})

    sys.stdout.write(json.dumps({
        "directory": relative.as_posix(),
        "instructions": instructions,
    }, ensure_ascii=False, separators=(",", ":")))

def op_write_file(req):
    target = resolve(req["path"])
    if target == WORKSPACE:
        die("path must point to a file")
    if target.is_dir():
        die("path is a directory")
    content = req.get("content", "")
    data = content.encode("utf-8")
    if len(data) > MAX_WRITE_BYTES:
        die(f"content exceeds {MAX_WRITE_BYTES} bytes")
    overwrite = bool(req.get("overwrite", False))
    create_dirs = bool(req.get("create_dirs", True))
    if create_dirs:
        target.parent.mkdir(parents=True, exist_ok=True)
    if target.exists() and not overwrite:
        die("file exists (overwrite=true to replace)")
    tmp = target.parent / (".wf-" + str(os.getpid()) + ".tmp")
    tmp.write_bytes(data)
    os.replace(tmp, target)
    sys.stdout.write(f"OK: wrote {len(data)} bytes to {req['path']}\n")

def op_list_dir(req):
    root = resolve(req.get("path", "."))
    if not root.is_dir():
        die("not a directory")
    recursive = bool(req.get("recursive", False))
    max_depth = min(10, max(1, int(req.get("max_depth", 3))))
    max_entries = min(5000, max(1, int(req.get("max_entries", 500))))
    entries = []
    if recursive:
        for dirpath, dirnames, filenames in os.walk(root):
            depth = len(Path(dirpath).relative_to(root).parts)
            if depth >= max_depth:
                dirnames[:] = []
            for name in sorted(dirnames) + sorted(filenames):
                p = Path(dirpath) / name
                if p == root:
                    continue
                entries.append(p)
    else:
        entries = sorted(root.iterdir())
    out = []
    count = 0
    for p in entries:
        if count >= max_entries:
            break
        rel = p.relative_to(root).as_posix()
        if p.is_dir():
            out.append(f"d {0:9d} {rel}\n")
        else:
            try: sz = p.stat().st_size
            except OSError: sz = 0
            out.append(f"f {sz:9d} {rel}\n")
        count += 1
    if count >= max_entries:
        out.append(f"... (truncated at {max_entries})\n")
    sys.stdout.write("".join(out))

def op_stat(req):
    p = resolve(req["path"])
    if not p.exists():
        sys.stdout.write("exists: false\n")
        return
    st = p.stat()
    kind = "dir" if statmod.S_ISDIR(st.st_mode) else "file" if statmod.S_ISREG(st.st_mode) else "other"
    mode = statmod.filemode(st.st_mode)
    import datetime
    mtime = datetime.datetime.fromtimestamp(st.st_mtime).isoformat()
    sys.stdout.write(
        "exists: true\n"
        f"type: {kind}\n"
        f"size: {st.st_size}\n"
        f"mtime: {mtime}\n"
        f"mode: {mode}\n"
        f"readable: {os.access(p, os.R_OK)}\n"
        f"writable: {os.access(p, os.W_OK)}\n"
        f"executable: {os.access(p, os.X_OK)}\n"
    )

def op_delete_path(req):
    p = resolve(req["path"])
    if p == WORKSPACE:
        die("refusing to delete /workspace itself")
    if not p.exists():
        die("not found")
    recursive = bool(req.get("recursive", False))
    if p.is_dir():
        if not recursive:
            die("is a directory (recursive=true required)")
        shutil.rmtree(p)
    else:
        p.unlink()
    sys.stdout.write(f"OK: deleted {req['path']}\n")

OPS = {
    "exec": op_exec,
    "read_file": op_read_file,
    "project_instructions": op_project_instructions,
    "write_file": op_write_file,
    "list_dir": op_list_dir,
    "stat": op_stat,
    "delete_path": op_delete_path,
}

if __name__ == "__main__":
    try:
        req = json.load(sys.stdin)
    except Exception as e:
        die("invalid request: " + str(e))
    op = req.get("op", "exec")
    handler = OPS.get(op)
    if handler is None:
        die("unknown op: " + op)
    handler(req)