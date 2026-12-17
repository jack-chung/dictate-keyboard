"""GitHub-hosted worker. Never emit plaintext results to Actions logs."""
import json
import os
from pathlib import Path
import re
import sys

import backend
import envelope


def main():
    if not os.environ.get("GH_TOKEN"):
        sys.exit("Missing PROJECTS_PAT in the project-runner environment.")
    if not re.fullmatch("[0-9a-f]{32}", os.environ["REQUEST_ID"]):
        sys.exit("Invalid request ID.")
    try:
        seal = envelope.prepare(bytes.fromhex(os.environ["RESPONSE_KEY"]))
        ops = json.loads(os.environ["OPERATIONS"])
        backend.validate(ops)
    except (TypeError, ValueError, RecursionError):
        sys.exit("Invalid request. No operations executed.")

    try:
        response = {"ok": True, "results": backend.execute(ops)}
    except backend.BackendError as error:
        response = {"ok": False, "error": str(error)}
    except Exception:
        response = {"ok": False, "error": "Unexpected runner failure. Check state before retrying."}

    data = seal(json.dumps(response).encode(), os.environ["GITHUB_RUN_ID"])
    (Path(os.environ["RUNNER_TEMP"]) / "response.bin").write_bytes(data)
    with open(os.environ["GITHUB_OUTPUT"], "a") as output:
        print("sealed=yes", file=output)
    return 0 if response["ok"] else 1


if __name__ == "__main__":
    sys.exit(main())
