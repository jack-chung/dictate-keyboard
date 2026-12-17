"""Submit an asynchronous batch, check its status, or wait and decrypt results."""
import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import re
import secrets
import subprocess
import sys
import time
import zipfile

from cryptography.exceptions import InvalidTag

import backend
import envelope

ROOT = f"repos/{backend.REPO}/actions"
WORKFLOW = "project-runner.yml"
PREFIX = "Project request "


class ClientError(Exception):
    pass


def api(path, payload=None, binary=False):
    command = ["gh", "api", "--hostname", "github.com", f"{ROOT}/{path}"]
    body = None
    if payload is not None:
        command.extend(["--method", "POST", "--input", "-"])
        body = json.dumps(payload).encode()
    result = subprocess.run(command, input=body, capture_output=True, timeout=60)
    if result.returncode:
        status = re.search(rb'HTTP (\d{3})', result.stderr)
        reason = status[0].decode() if status else "check gh authentication and network access"
        raise ClientError(f"GitHub API request failed ({reason})")
    return result.stdout if binary else json.loads(result.stdout)


def state_dir():
    if "PROJECT_RUNNER_STATE" in os.environ:
        return Path(os.environ["PROJECT_RUNNER_STATE"])
    # The repository metadata directory is writable in Codex Cloud even when
    # the home directory is read-only. Keep keys out of the checkout.
    git = subprocess.run(["git", "rev-parse", "--path-format=absolute", "--git-common-dir"],
                         cwd=Path(__file__).resolve().parent, capture_output=True, text=True)
    if git.returncode == 0:
        return Path(git.stdout.strip()) / "dictate-project-runner"
    return Path.home() / ".local/state/dictate-project-runner"


def submit(ops):
    backend.validate(ops)
    request_id = secrets.token_hex(16)
    key = envelope.generate()
    directory = state_dir()
    directory.mkdir(mode=0o700, parents=True, exist_ok=True)
    path = directory / request_id
    with os.fdopen(os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), "wb") as out:
        out.write(key)
    payload = {
        "ref": "main",
        "return_run_details": True,
        "inputs": {"request_id": request_id, "public_key": envelope.public(key).hex(),
                   "operations": json.dumps(ops, separators=(",", ":"))},
    }
    # Keep the private key even on network errors. The POST may have succeeded.
    try:
        response = api(f"workflows/{WORKFLOW}/dispatches", payload)
        return int(response["workflow_run_id"])
    except (ClientError, KeyError, ValueError, OSError, TypeError, subprocess.TimeoutExpired) as error:
        raise ClientError(f"Dispatch unconfirmed ({error}). Check Actions for {PREFIX}{request_id} "
                          "before retrying.") from None


def emit(obj):
    print(json.dumps(obj), flush=True)


def read_result(run_id, request_id, archive=None):
    artifacts = api(f"runs/{run_id}/artifacts")["artifacts"]
    matches = [a for a in artifacts if a["name"] == "project-response" and not a["expired"]]
    if len(matches) != 1:
        raise ClientError("No unique live response. Check run logs, expiry and Project state.")
    artifact = matches[0]
    raw = archive.read_bytes() if archive else api(f"artifacts/{artifact['id']}/zip", binary=True)
    # The public key alone cannot authenticate the sender. Bind either source
    # to the immutable artifact associated with this GitHub run.
    if artifact.get("digest") != "sha256:" + hashlib.sha256(raw).hexdigest():
        raise ClientError("Missing or mismatched GitHub artifact digest")
    with zipfile.ZipFile(io.BytesIO(raw)) as z:
        if z.namelist() != ["response.bin"] or z.getinfo("response.bin").file_size > 16_000_000:
            raise ClientError("Unexpected artifact contents")
        data = z.read("response.bin")
    key = (state_dir() / request_id).read_bytes()
    return json.loads(envelope.decrypt(key, data, str(run_id)))


def check(run_id, wait, timeout, archive=None):
    deadline = time.monotonic() + timeout
    while True:
        run = api(f"runs/{run_id}")
        match = re.fullmatch(PREFIX + r"([a-f0-9]{32})", run["display_title"])
        if (not match or run["path"] != ".github/workflows/" + WORKFLOW
                or run["head_branch"] != "main" or run["event"] != "workflow_dispatch"
                or run["run_attempt"] != 1 or run["actor"]["login"] != "jack-chung"):
            raise ClientError("Run is not an original owner dispatch on main")
        if run["status"] == "completed":
            break
        remaining = deadline - time.monotonic()
        if not wait or remaining <= 0:
            emit({"run_id": run_id, "status": run["status"]})
            return 2
        time.sleep(min(5, remaining))
    summary = {"run_id": run_id, "status": "completed", "conclusion": run["conclusion"]}
    if run["conclusion"] not in ("success", "failure"):
        emit(summary)
        return 1
    try:
        result = read_result(run_id, match[1], archive)
    except Exception:
        emit(summary)
        raise
    emit({**summary, "response": result})
    return 0 if result["ok"] and run["conclusion"] == "success" else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(required=True, dest="command")
    send = commands.add_parser("submit")
    send.add_argument("operations", help="JSON array or - for stdin")
    send.add_argument("--wait", action="store_true")
    poll = commands.add_parser("status")
    poll.add_argument("run_id", type=int)
    poll.add_argument("--wait", action="store_true")
    poll.add_argument("--archive", type=Path, help="manually downloaded project-response ZIP")
    parser.add_argument("--timeout", type=int, default=600, help="seconds to poll before returning pending")
    args = parser.parse_args()
    if args.command == "submit":
        ops = json.loads(sys.stdin.read() if args.operations == "-" else args.operations)
        run_id = submit(ops)
        emit({"run_id": run_id, "status": "submitted",
              "url": f"https://github.com/{backend.REPO}/actions/runs/{run_id}"})
        if not args.wait:
            return 0
        return check(run_id, True, args.timeout)
    return check(args.run_id, args.wait, args.timeout, args.archive)


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (ClientError, ValueError, OSError, KeyError, subprocess.TimeoutExpired,
            InvalidTag, zipfile.BadZipFile) as error:
        emit({"error": str(error) or type(error).__name__})
        sys.exit(1)
