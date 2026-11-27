import json
import os
from pathlib import Path
import subprocess
import sys

workspace = Path("/workspace")
request = json.load(sys.stdin)
relative_path = Path(request["cwd"])
cwd = (workspace / relative_path).resolve()
if relative_path.is_absolute() or not cwd.is_relative_to(workspace) or not cwd.is_dir():
    sys.exit("Рабочая директория должна существовать внутри /workspace.")

environment = os.environ | request["env"]
command = [
    "/usr/bin/timeout",
    "--kill-after=2s",
    f'{request["timeout_sec"]}s',
    "/usr/bin/env",
    "-i",
    "--",
    *(f"{key}={value}" for key, value in environment.items()),
    "/bin/bash",
    "-c",
    request["command"],
]
exit_code = subprocess.call(command, cwd=cwd, stdin=subprocess.DEVNULL)
sys.exit(128 - exit_code if exit_code < 0 else exit_code)
