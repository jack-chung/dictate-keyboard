# Dictate Custom Project runner

Manage [Project 1](https://github.com/users/jack-chung/projects/1) on demand.
Use the normal GitHub integration for issue text, labels and milestones. This
runner handles only the Project side. It never synchronizes automatically.
Keep planning and status labels consistent with the fields until the owner
approves their retirement. Follow the [planning policy](../../docs/planning/README.md).

## Enable once

1. Review the workflow and Python code before merging to `main`. GitHub only
   accepts workflow dispatches for workflows on the default branch.
2. In [repository environments](https://github.com/jack-chung/dictate-keyboard/settings/environments)
   create `project-runner`. Under deployment branches and tags choose selected
   branches and tags and allow only the **branch** `main`. Protect main and
   review future changes to all workflows that can use this environment.
   Anyone who can change code on main can change how the secret is used.
   A required environment reviewer is an optional additional gate.
3. Add an **environment secret** named `PROJECTS_PAT` there. Use the owner's
   classic token with [project scope](https://docs.github.com/en/issues/planning-and-tracking-with-projects/automating-your-project/using-the-api-to-manage-projects)
   for this user Project and public issues. Keep the value out of chat, workflow
   inputs, repository files and logs. The token's scope may cover other user
   projects. Set an expiry and rotate it in GitHub. A same-named repository
   or organization secret would defeat the environment restriction.
4. Enable Actions and allow the pinned official checkout and artifact actions.
   The hosted Ubuntu job uses system Python 3 with cryptography and the GitHub
   CLI. The caller needs Python 3.10+, `cryptography` (distribution package
   `python3-cryptography` on Ubuntu), Git, and `gh` authenticated as
   `jack-chung` with Actions read/write on this repo. The caller needs no PAT
   for Project access. Test a read before any changes.

## Use from the checkout root

Submit a read-only batch. The client prints a JSON receipt with a numeric run ID
and URL and exits as soon as GitHub accepts the dispatch. Use the returned ID
in place of 12345 below.

```sh
python3 scripts/project_runner/client.py submit '[{"op":"list"}]'
python3 scripts/project_runner/client.py status 12345
python3 scripts/project_runner/client.py status 12345 --wait
```

To submit and wait in one command, including a final read for verification:

```sh
python3 scripts/project_runner/client.py --timeout 300 submit --wait - <<'JSON'
[{"op":"list"}]
JSON
```

Output is JSON Lines. Submission alone exits 0 on acceptance. Checking exits
0 for a completed successful response, 2 for pending or polling timeout, and 1
for errors. Timeout applies to polling and never cancels a run. The runner
continues after the caller exits. It does not notify a chat on completion.

### Operations

Supply an array of 1–25 objects. **Treat all input as public**, including issue
numbers, requested changes and the response public key. No raw commands, free
text, secret values, custom URLs, or GraphQL queries are accepted.

| Example object | Effect |
| --- | --- |
| `{"op":"list"}` | Project title, Planning and Status options, and active Dictate issues in Project position order with current field values |
| `{"op":"add","issue":20}` | Add a public Dictate issue if absent |
| `{"op":"set","issue":20,"field":"Planning","value":"Planned"}` | Set Planning to Inbox, Exploring, Planned or Deferred |
| `{"op":"set","issue":20,"field":"Status","value":"Ready"}` | Set Status to Backlog, Ready, In progress, Waiting, In review or Done |
| `{"op":"move","issue":21,"after":20}` | Move immediately after issue 20. Use JSON null for first position |

Moves affect overall Project order. Saved views with an explicit sort can display
a different order. Only active issues from this public repository are eligible.
There are no operations to edit issues, delete items, change schema or archive.
A structurally invalid batch fails before dispatch. GitHub availability and
field options are checked during execution. Operations run sequentially and
stop on the first failure. Earlier writes can persist and a timed-out write may
have succeeded. Append a list for readback. After any uncertainty, inspect the
run and submit a fresh list before deciding what to retry. Never blindly replay.
The workflow rejects reruns. If a dispatch loses its response, find its request
ID in [Actions](https://github.com/jack-chung/dictate-keyboard/actions/workflows/project-runner.yml).
Use a single batch for dependent operations. GitHub's concurrency queue
serializes runs but independent dispatches may start in a different order.

### Results and troubleshooting

The workflow seals JSON with an ephemeral X25519 exchange, HKDF-SHA256 and
AES-GCM bound to the run ID. Only ciphertext goes into the one-day artifact.
The client checks the run identity and GitHub's artifact digest. The private
key is kept in the checkout's common Git metadata directory under
`dictate-project-runner/<request ID>` (fallback outside Git is
`~/.local/state/dictate-project-runner`). For another location set
`PROJECT_RUNNER_STATE` to an owner-only directory outside the working tree
before submission and keep it for polling. Never share these files. Delete
expired key files after use. On a new machine without the key, issue a fresh
read. The decrypted output is private too.

If a download redirect is blocked, download the original project-response ZIP
from the run page, then use `status 12345 --archive /path/to/project-response.zip`
before the artifact expires. This still checks GitHub metadata and the digest.
For failed jobs without an artifact, inspect run logs for environment, secret,
runner or upload errors. Missing or expired secrets must be fixed in GitHub.
An unavailable Project does not imply an empty Project.

Run offline tests from the checkout root with
`python3 -B -m unittest discover -s scripts/project_runner -v`.
