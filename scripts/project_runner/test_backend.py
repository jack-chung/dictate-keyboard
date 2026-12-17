"""Fake gh at the process boundary so tests cover serialization without credentials."""
import json
import os
import subprocess
import unittest
from unittest.mock import patch

import backend as b

LIST = {"op": "list"}
ADD = {"op": "add", "issue": 5}
SET = {"op": "set", "issue": 5, "field": "Status", "value": "Ready"}
MOVE = {"op": "move", "issue": 5, "after": 1}


def reply(data):
    return subprocess.CompletedProcess([], 0, json.dumps({"data": data}).encode())


def issue(n, owner=b.REPO, private=False):
    return {"number": n, "id": f"I{n}", "repository": {"nameWithOwner": owner, "isPrivate": private}}


def row(n, archived=False, **kwargs):
    return {"content": issue(n, **kwargs), "id": f"item{n}", "isArchived": archived,
            "Planning": {"name": "Inbox"}, "Status": None}


def page(*rows, cursor=None):
    return reply({"user": {"projectV2": {
        "id": "P", "title": "Project",
        "Planning": {"id": "F1", "options": [{"id": "opt1", "name": "Inbox"}]},
        "Status": {"id": "F2", "options": [{"id": "opt2", "name": "Ready"}]},
        "items": {"nodes": rows, "pageInfo": {"endCursor": cursor, "hasNextPage": bool(cursor)}},
    }}})


class TestBackend(unittest.TestCase):
    def setUp(self):
        token = patch.dict(os.environ, {"GH_TOKEN": "fake-test-only"})
        token.start()
        self.addCleanup(token.stop)
        gh = patch.object(b.subprocess, "run")
        self.gh = gh.start()
        self.addCleanup(gh.stop)

    def requests(self):
        for call in self.gh.call_args_list:
            self.assertEqual(call.args, (["gh", "api", "--hostname", "github.com",
                                          "graphql", "--input", "-"],))
            self.assertNotIn("shell", call.kwargs)
            self.assertEqual(call.kwargs["env"]["GH_TOKEN"], "fake-test-only")
            self.assertNotIn(b"fake-test-only", call.kwargs["input"])
            yield json.loads(call.kwargs["input"])

    def test_validation_before_any_io(self):
        for bad in [[], [LIST] * 26, {}, None, "gh", *(
            [ADD, op] for op in (
                None, [], {"op": []}, {"op": "api"}, {"op": "list", "args": []},
                {**ADD, "repo": "private"}, {**ADD, "issue": True}, {**ADD, "issue": 0},
                {**ADD, "issue": 2**31}, {**MOVE, "after": 5}, {**MOVE, "after": "1"},
                {**SET, "field": []}, {**SET, "value": "Done; exit"},
                {**SET, "value": "Inbox"}, {**SET, "field": "Priority"},
            )
        )]:
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                b.execute(bad)
        self.gh.assert_not_called()

    def test_pages_and_scope(self):
        self.gh.side_effect = [
            page(row(3), row(2, archived=True), {"content": {}}, cursor="next"),
            page({"content": None}, row(5, owner="other/repo"), row(6, private=True), row(1)),
        ]
        result, = b.execute([LIST])
        self.assertEqual(result["items"], [
            {"issue": n, "Planning": "Inbox", "Status": None} for n in (3, 1)
        ])
        self.assertEqual(result["fields"], {"Planning": ["Inbox"], "Status": ["Ready"]})
        self.assertEqual([r["variables"]["cursor"] for r in self.requests()], [None, "next"])

    def test_add_set_move_and_refresh(self):
        self.gh.side_effect = [
            page(row(1)),
            reply({"repository": {"issue": issue(5)}}),
            reply({"addProjectV2ItemById": {"item": {"id": "item5", "isArchived": False}}}),
            reply({"updateProjectV2ItemFieldValue": {"projectV2Item": {"id": "item5"}}}),
            reply({"updateProjectV2ItemPosition": {"clientMutationId": "move"}}),
            reply({"updateProjectV2ItemPosition": {"clientMutationId": "move"}}),
            page({**row(5), "Status": {"name": "Ready"}}, row(1)),
        ]
        results = b.execute([ADD, ADD, SET, MOVE, {**MOVE, "after": None}, LIST])
        self.assertEqual([r["added"] for r in results[:2]], [True, False])
        self.assertEqual(results[-1]["items"][0]["Status"], "Ready")
        requests = list(self.requests())
        self.assertEqual([r["query"] for r in requests],
                         [b.PROJECT, b.ISSUE, b.ADD, b.SET, b.MOVE, b.MOVE, b.PROJECT])
        self.assertEqual(requests[1]["variables"], {"number": 5})
        self.assertEqual(requests[2]["variables"]["input"], {"projectId": "P", "contentId": "I5"})
        self.assertEqual(requests[3]["variables"]["input"],
                         {"projectId": "P", "itemId": "item5", "fieldId": "F2",
                          "value": {"singleSelectOptionId": "opt2"}})
        self.assertEqual(requests[4]["variables"]["input"]["afterId"], "item1")
        self.assertNotIn("afterId", requests[5]["variables"]["input"])

    def test_scope_failures(self):
        for op, responses in [
            (ADD, [page(), reply({"repository": {"issue": issue(5, owner="other/repo")}})]),
            (ADD, [page(row(5, archived=True))]),
            (SET, [page(row(5, private=True))]),
            (MOVE, [page(row(5))]),
            ({**SET, "value": "Done"}, [page(row(5))]),
        ]:
            with self.subTest(op=op):
                self.gh.reset_mock()
                self.gh.side_effect = responses
                with self.assertRaisesRegex(b.BackendError, "Step 1:"):
                    b.execute([op])
                self.assertEqual(self.gh.call_count, len(responses))

    def test_fail_fast_without_echoing_server_errors(self):
        for response in [
            subprocess.CompletedProcess([], 1, b"secret"),
            subprocess.CompletedProcess([], 0, b'{"errors":[{"message":"secret"}]}'),
            subprocess.CompletedProcess([], 0, b"secret"),
            subprocess.TimeoutExpired("secret", 1),
        ]:
            self.gh.reset_mock()
            self.gh.side_effect = [page(row(5)), response]
            with self.assertRaisesRegex(b.BackendError, "Step 2:") as err:
                b.execute([LIST, SET, SET])
            self.assertNotIn("secret", str(err.exception))
            self.assertEqual(self.gh.call_count, 2)

    def test_no_fallback_to_stored_credentials(self):
        with patch.dict(os.environ, GH_TOKEN=""), self.assertRaises(b.BackendError):
            b.execute([LIST])
        self.gh.assert_not_called()


if __name__ == "__main__":
    unittest.main()
