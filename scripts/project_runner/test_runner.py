import contextlib
import hashlib
import io
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch
import zipfile

from cryptography.exceptions import InvalidTag

import backend
import client
import envelope
import worker


class RunnerTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.path = Path(tmp.name)
        env = patch.dict(os.environ, {
            "GH_TOKEN": "fixture-secret", "GITHUB_OUTPUT": str(self.path / "output"),
            "RUNNER_TEMP": tmp.name, "PROJECT_RUNNER_STATE": str(self.path / "keys"),
            "GITHUB_RUN_ID": "83",
        })
        env.start()
        self.addCleanup(env.stop)
        self.operations = [{"op": "list"}]

    def dispatch(self):
        reply = subprocess.CompletedProcess([], 0, b'{"workflow_run_id":83}', b'')
        with patch.object(client.subprocess, "run", return_value=reply) as send:
            self.assertEqual(client.submit(self.operations), 83)
            self.assertIn("repos/jack-chung/dictate-keyboard/actions/workflows/project-runner.yml/dispatches",
                          send.call_args.args[0])
            raw = send.call_args.kwargs["input"]
            self.assertNotIn(b"fixture-secret", raw)
            request = json.loads(raw)
            self.assertTrue(request["return_run_details"])
            self.assertEqual(request["ref"], "main")
            inputs = request["inputs"]
            self.keyfile = client.state_dir() / inputs["request_id"]
            self.assertEqual(self.keyfile.stat().st_mode & 0o777, 0o600)
            self.assertNotIn(self.keyfile.read_bytes().hex(), raw.decode())
            self.run_info = {
                "actor": {"login": "jack-chung"}, "event": "workflow_dispatch",
                "path": ".github/workflows/project-runner.yml", "head_branch": "main",
                "run_attempt": 1, "display_title": client.PREFIX + inputs["request_id"],
                "status": "completed", "conclusion": "success",
            }
            os.environ.update({k.upper(): v for k, v in inputs.items() if k != "public_key"})
            os.environ["RESPONSE_KEY"] = inputs["public_key"]

    def roundtrip(self, failure):
        self.dispatch()
        result = [{"op": "list", "title": "sensitive title"}]
        error = backend.BackendError("Step 2: GitHub CLI request failed") if failure else None
        with patch.object(backend, "execute", return_value=result, side_effect=error) as execute:
            with contextlib.redirect_stdout(io.StringIO()) as logs:
                self.assertEqual(worker.main(), int(failure))
                self.assertEqual(logs.getvalue(), "")
            execute.assert_called_once_with(self.operations)
        self.assertEqual((self.path / "output").read_text(), "sealed=yes\n")
        data = (self.path / "response.bin").read_bytes()
        self.assertNotIn(b"sensitive title", data)
        with self.assertRaises(InvalidTag):
            envelope.decrypt(self.keyfile.read_bytes(), data, "84")
        with self.assertRaises(InvalidTag):
            envelope.decrypt(self.keyfile.read_bytes(), data + b"x", "83")
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, "w") as z:
            z.writestr("response.bin", data)
        if failure:
            self.run_info["conclusion"] = "failure"
        replies = [dict(self.run_info, status="queued"), self.run_info,
                   {"artifacts": [{"name": "project-response", "id": 98, "expired": False,
                                   "digest": "sha256:" + hashlib.sha256(buf.getvalue()).hexdigest()}]},
                   buf.getvalue()]
        with patch.object(client, "api", side_effect=replies), patch.object(client.time, "sleep"), \
                patch.object(client, "emit") as emit:
            self.assertEqual(client.check(83, True, 100), int(failure))
            response = emit.call_args.args[0]["response"]
            self.assertEqual(response["ok"], not failure)
            if failure:
                self.assertIn("Step 2", response["error"])
            else:
                self.assertEqual(response["results"], result)

    def test_wait_and_read(self):
        self.roundtrip(False)

    def test_failure_still_returns_encrypted_error(self):
        self.roundtrip(True)

    def test_reject_bad_public_key_before_writes(self):
        self.dispatch()
        os.environ["RESPONSE_KEY"] = "00" * 32
        with patch.object(backend, "execute") as execute, self.assertRaises(SystemExit):
            worker.main()
        execute.assert_not_called()

    def test_invalid_batch_never_dispatched(self):
        with patch.object(client, "api") as api, self.assertRaises(ValueError):
            client.submit([{"op": "exec", "args": "gh auth token"}])
        api.assert_not_called()

    def test_pending_and_wrong_run(self):
        self.dispatch()
        with patch.object(client, "api", return_value=self.run_info), patch.object(client, "emit"):
            self.run_info["status"] = "in_progress"
            self.assertEqual(client.check(83, False, 10), 2)
            self.assertEqual(client.check(83, True, 0), 2)
            self.run_info["run_attempt"] = 2
            with self.assertRaises(client.ClientError):
                client.check(83, True, 1)

    def test_untrusted_archive(self):
        path = self.path / "fake.zip"
        path.write_bytes(b"fake archive")
        metadata = {"artifacts": [{"name": "project-response", "expired": False,
                                   "digest": "sha256:" + "0" * 64}]}
        with patch.object(client, "api", return_value=metadata):
            with self.assertRaisesRegex(client.ClientError, "digest"):
                client.read_result(83, "request", path)

    def test_missing_secret(self):
        os.environ.pop("GH_TOKEN")
        with self.assertRaisesRegex(SystemExit, "PROJECTS_PAT"):
            worker.main()
