# Planning and release workflow

Owner-approved 2026-12-03. The migration authorizes tracking and documentation changes,
not implementation, model evaluation spend, releases, visibility changes or relicensing.

## Record ownership

- Issues: individual goals/tasks, requirements, investigation, current priority,
  discussion, progress, test sessions and decisions in progress.
- One GitHub Project (pending): overview, execution status, planning disposition,
  ordering and saved views of those same issues. Do not duplicate issue descriptions.
- Milestones: owner-agreed release scope, including acceptance and distribution work.
- Decision records: enduring approved choices and rationale, linked from closed decision issues.
- PROJECT_CONTEXT: architecture and constraints. ROADMAP: short navigation entry point.
- Release evidence docs: dated artifact/build facts and limitations, not a parallel checklist.

## Label and field contract

Keep exactly one type label: `bug` for reported expected-behavior failures, or
`enhancement` for capabilities, evaluations, ideas, decisions and release work without
a reported defect. Investigation uncertainty must be explicit. Kind labels supplement
type; they do not replace it.

Use exactly one `kind:` label per issue: `idea`, `evaluation`, `decision`,
`implementation` or `release`. Add `roadmap` to high-level feature goals.
`needs: owner` means an actual outstanding owner decision, device check, approval
or evidence request; remove it when resolved. It is not urgency.

Priority remains the existing `priority: critical/high/medium/low` labels, at most
one and only on explicit owner choice. Leave unset otherwise. Do not create a second
Project priority field or infer priority from order, kind or milestone.

Planning disposition and execution status are separate:

- Planning: Inbox (untriaged), Exploring (assessing), Planned (provisional intention),
  Deferred (deliberately postponed).
- Status: Backlog, Ready, In progress, Waiting, In review, Done. Ready means sufficiently
  scoped for the next action, not permission to perform it. State the next action in the issue.
- While Project writes are unavailable, maintain exactly one `planning:` and one `status:`
  label as the working fallback. Use additive label changes and remove only superseded
  labels in the same family; preserve unrelated labels and owner priority.
- After Project fields/views are verified, migrate these two label families into
  fields and retire redundant labels. Keep type, kind, roadmap, owner-input and priority labels.
  Update issue templates to stop adding the retired labels and configure verified intake defaults.
  Do not maintain two independent workflow-state systems indefinitely.

Close completed work with the correct outcome. A declined idea can be closed as not
planned with rationale; a deferred idea can remain open with Deferred. A completed
evaluation records method/results/limits and a recommendation, not automatic adoption.
When closing or reopening, reconcile Status with the actual next action and issue state;
the temporary status labels are agent-maintained, not an installed GitHub automation.
No automatic assignment or PR-merge rule may close acceptance/publishing issues.

## Decisions and evaluations

Decision issues compare options, record unknowns and ask for an explicit owner choice.
Preserve the approved choice/date/rationale in a decision record, then create separately
scoped execution work. Visibility and license are independent choices. Do not assume
the fork's existing upstream material can be relicensed.

Model evaluations require representative consented audio, exact provider/model/config,
raw versus processed results, full-result latency, fidelity metrics, quota failures,
sample-size limits, current pricing/capability checks and a budget approved before paid
requests. Keep audio, raw sensitive transcripts and credentials in private storage.
Public issues hold sanitized links and conclusions. Never publish sensitive deliberations
merely because the planning system is public.

## Release work that spans sessions

For each agreed release scope, create implementation/fix issues plus a release acceptance
issue (split phone/watch when useful) and an artifact/distribution issue in its milestone.
Creating the milestone is not permission to implement, sign, install or publish.

Acceptance issues pin candidate version, source commit, APK SHA-256 and signing evidence,
device/OS and date. Record each check as Pending, Passed, Failed or Blocked. Checked boxes
mean Passed with evidence; annotate unchecked ones to distinguish untouched from failed.
Append dated session results and next steps. Do not turn partial owner reports into
completed acceptance. On changed artifacts, retain old results against the old hash and
assess which checks must be repeated.

Link failures to bug issues; the owner decides whether they block release or can be
explicitly deferred. Upgrade tests may require a later candidate; agree exclusions
rather than leaving an impossible same-version test implicit.

Distribution work records verified candidate artifacts, release notes, intended audience
and destination, acceptance outcomes, explicit publication approval, upload and download
verification. Prefer reuse of existing verified signed artifacts. Reconcile prior
distribution before proposing republishing an owner-described released baseline.

Close a release milestone after agreed acceptance and intended distribution are verified,
or record the owner's explicit scope changes. Open/closed counts do not establish
signing, device success or publication. Waiting issues and `needs: owner` expose resumable
work across sessions without implying active coding.

## Pending Project configuration

[#19 — Complete GitHub Project setup for the planning transition](https://github.com/jack-chung/dictate-keyboard/issues/19) is the authoritative setup blocker. `gh project create` reached
GitHub but the configured integration rejected `createProjectV2`; this is a Project API
permission limit. There is no Project URL, no configured fields/views and no verified
mobile Project experience. Repository Issues and milestone writes were verified.

With supported Project write access, create one user-owned **Dictate Custom** Project,
link `jack-chung/dictate-keyboard`, and add its planning issues. Start private while the
visibility decision is unresolved; linking public repository issues does not make private
notes suitable for publication. Do not change repository visibility.

Create Status and Planning fields with the values above. Preserve the provisional
roadmap order 2, 3, 4, 5, 6; these are issue numbers, not numeric priorities. Use a manual
order or an Order field. Avoid dates, iterations, sprints or a timeline until real timing
is agreed. Start with list/table views suited to mobile browsing; desktop layouts do not
prove the Android experience.

Configure these views (the filters below work as repository issue searches today):

- [Roadmap](https://github.com/jack-chung/dictate-keyboard/issues?q=is%3Aissue%20is%3Aopen%20label%3Aroadmap): `is:open label:roadmap`.
- [Active work](https://github.com/jack-chung/dictate-keyboard/issues?q=is%3Aissue%20is%3Aopen%20label%3A%22status%3Ain%20progress%22%2C%22status%3Ain%20review%22): `is:open label:"status:in progress","status:in review"`.
- [Needs your input](https://github.com/jack-chung/dictate-keyboard/issues?q=is%3Aissue%20is%3Aopen%20label%3A%22needs%3A%20owner%22): `is:open label:"needs: owner"`.
- [All work](https://github.com/jack-chung/dictate-keyboard/issues?q=is%3Aissue%20): `all issues, open and closed`.
- [Ideas & exploration](https://github.com/jack-chung/dictate-keyboard/issues?q=is%3Aissue%20is%3Aopen%20label%3A%22kind%3A%20idea%22%2C%22kind%3A%20evaluation%22): `is:open label:"kind: idea","kind: evaluation"`.
- [Decisions](https://github.com/jack-chung/dictate-keyboard/issues?q=is%3Aissue%20is%3Aopen%20label%3A%22kind%3A%20decision%22): `is:open label:"kind: decision"`.

Once fields are available, use Status for the Active work filter instead of status labels;
group All work by Status and Ideas & exploration by Planning. Filter owner input by the
owner-input label. Use the roadmap label plus manual order for Roadmap, and kind for
Decisions. Do not default to a date-based roadmap without dates.

Configure future repository-issue intake into the Project if supported and verify it;
otherwise agents add authorized issues explicitly. Merged/closed work may update the
appropriate implementation status, but acceptance and publication always require evidence.
Read back configuration and issue membership, then have the owner check the phone UI.
Record the actual Project URL in ROADMAP/AGENTS and close the setup issue only after verification.
