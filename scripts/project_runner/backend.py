"""Restricted GitHub Projects operations for Dictate Custom. No shell or free-form queries."""

import json
import os
import subprocess

REPO = "jack-chung/dictate-keyboard"
OPTIONS = {
    "Planning": ("Inbox", "Exploring", "Planned", "Deferred"),
    "Status": ("Backlog", "Ready", "In progress", "Waiting", "In review", "Done"),
}
PARAMS = {
    "list": {"op"},
    "add": {"op", "issue"},
    "set": {"op", "issue", "field", "value"},
    "move": {"op", "issue", "after"},
}

PROJECT = """
query($cursor: String) {
  user(login: "jack-chung") {
    projectV2(number: 1) {
      id title
      Planning: field(name: "Planning") { ... on ProjectV2SingleSelectField { id options { id name } } }
      Status: field(name: "Status") { ... on ProjectV2SingleSelectField { id options { id name } } }
      items(first: 100, after: $cursor, archivedStates: [NOT_ARCHIVED, ARCHIVED]) {
        pageInfo { hasNextPage endCursor }
        nodes {
          id isArchived
          content { ... on Issue { number repository { nameWithOwner isPrivate } } }
          Planning: fieldValueByName(name: "Planning") { ... on ProjectV2ItemFieldSingleSelectValue { name } }
          Status: fieldValueByName(name: "Status") { ... on ProjectV2ItemFieldSingleSelectValue { name } }
        }
      }
    }
  }
}
"""
ISSUE = """
query($number: Int!) {
  repository(owner: "jack-chung", name: "dictate-keyboard") {
    issue(number: $number) { id number repository { nameWithOwner isPrivate } }
  }
}
"""
ADD = """
mutation($input: AddProjectV2ItemByIdInput!) {
  addProjectV2ItemById(input: $input) { item { id isArchived } }
}
"""
SET = """
mutation($input: UpdateProjectV2ItemFieldValueInput!) {
  updateProjectV2ItemFieldValue(input: $input) { projectV2Item { id } }
}
"""
MOVE = """
mutation($input: UpdateProjectV2ItemPositionInput!) {
  updateProjectV2ItemPosition(input: $input) { clientMutationId }
}
"""


class BackendError(Exception):
    """Safe failure description. A failed write may have reached GitHub."""


def validate(ops):
    if type(ops) is not list or not 1 <= len(ops) <= 25:
        raise ValueError("Expected a list of 1 to 25 operations")
    for step, op in enumerate(ops, 1):
        action = op.get("op") if type(op) is dict else None
        if type(action) is not str or set(op) != PARAMS.get(action):
            raise ValueError(f"Step {step}: invalid operation or keys")
        for key in ("issue", "after"):
            if key not in op or (key == "after" and op[key] is None):
                continue
            if type(op[key]) is not int or not 1 <= op[key] <= 2**31 - 1:
                raise ValueError(f"Step {step}: invalid issue number")
        if action == "move" and op["issue"] == op["after"]:
            raise ValueError(f"Step {step}: cannot move issue after itself")
        if action == "set" and (type(op["field"]) is not str
                                or op["value"] not in OPTIONS.get(op["field"], ())):
            raise ValueError(f"Step {step}: invalid field or option")


def _query(query, **variables):
    token = os.environ.get("GH_TOKEN")
    if not token:
        raise BackendError("missing Project credential")
    response = subprocess.run(
        ["gh", "api", "--hostname", "github.com", "graphql", "--input", "-"],
        input=json.dumps({"query": query, "variables": variables}).encode(),
        stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, timeout=45,
        env={"GH_TOKEN": token, "GH_PROMPT_DISABLED": "1", "GH_NO_UPDATE_NOTIFIER": "1",
             "PATH": os.environ["PATH"], "HOME": os.environ["HOME"]},
    )
    if response.returncode:
        raise BackendError("GitHub CLI request failed")
    result = json.loads(response.stdout)
    if result.get("errors") or not result.get("data"):
        raise BackendError("GitHub rejected the request")
    return result["data"]


def _in_scope(issue):
    return issue and issue.get("repository") == {"nameWithOwner": REPO, "isPrivate": False}


def _snapshot():
    items, cursors = {}, set()
    cursor = None
    while True:
        project = _query(PROJECT, cursor=cursor)["user"]["projectV2"]
        if not project:
            raise BackendError("Project unavailable")
        page = project["items"]
        for item in page["nodes"]:
            issue = item["content"]
            if _in_scope(issue):
                items[issue["number"]] = item
        info = page["pageInfo"]
        if not info["hasNextPage"]:
            return project, items
        cursor = info["endCursor"]
        if not cursor or cursor in cursors:
            raise BackendError("invalid pagination")
        cursors.add(cursor)


def _active(items, number):
    if number not in items or items[number]["isArchived"]:
        raise BackendError("issue absent or archived")
    return items[number]["id"]


def _listing(project, items):
    return {
        "op": "list",
        "title": project["title"],
        "fields": {key: [o["name"] for o in (project[key] or {}).get("options", [])]
                   for key in OPTIONS},
        "items": [
            {"issue": number, **{key: (item[key] or {}).get("name") for key in OPTIONS}}
            for number, item in items.items() if not item["isArchived"]
        ],
    }


def _apply(op, project, items):
    number = op["issue"]
    params = {"projectId": project["id"]}
    if op["op"] == "add":
        if number in items:
            _active(items, number)
            return {**op, "added": False}
        issue = _query(ISSUE, number=number)["repository"]["issue"]
        if not _in_scope(issue) or issue["number"] != number:
            raise BackendError("issue unavailable")
        result = _query(ADD, input={**params, "contentId": issue["id"]})
        items[number] = result["addProjectV2ItemById"]["item"]
        _active(items, number)
        return {**op, "added": True}

    params["itemId"] = _active(items, number)
    if op["op"] == "set":
        field = project[op["field"]]
        matches = [o["id"] for o in (field or {}).get("options", []) if o["name"] == op["value"]]
        if len(matches) != 1:
            raise BackendError("missing or ambiguous option")
        params.update(fieldId=field["id"], value={"singleSelectOptionId": matches[0]})
        result = _query(SET, input=params)
        if result["updateProjectV2ItemFieldValue"]["projectV2Item"]["id"] != params["itemId"]:
            raise BackendError("field update unconfirmed")
    else:
        if op["after"] is not None:
            params["afterId"] = _active(items, op["after"])
        result = _query(MOVE, input={**params, "clientMutationId": "move"})
        if result["updateProjectV2ItemPosition"]["clientMutationId"] != "move":
            raise BackendError("position update unconfirmed")
    return op.copy()


def execute(ops):
    """Validate the full request shape before I/O. Writes are sequential and non-atomic."""
    validate(ops)
    results = []
    dirty = False
    for step, op in enumerate(ops, 1):
        try:
            # Reuse IDs between writes, but read current field values and order for a later list.
            if step == 1 or (dirty and op["op"] == "list"):
                project, items = _snapshot()
                dirty = False
            if op["op"] == "list":
                results.append(_listing(project, items))
            else:
                results.append(_apply(op, project, items))
                dirty = True
        except BackendError as error:
            raise BackendError(f"Step {step}: {error}") from None
        except (KeyError, ValueError, TypeError, AttributeError, OSError, subprocess.SubprocessError):
            raise BackendError(f"Step {step}: CLI or response failure") from None
    return results
