# Backlog

Ideas, problems and TODOs to address later — one note per file, nothing here is a commitment.
This directory is not published.

## Initiatives

Keep standalone notes at the top level. Group multi-PR initiatives under `<initiative>/`:
`README.md` holds the goal, stages, dependencies and decision gates; sibling notes describe
individual work items using the usual frontmatter. Do not duplicate task details in the roadmap.
Initiative READMEs are coordination documents, not triaged notes; tooling skips them.

Update the roadmap as work progresses and delete individual notes when addressed. Delete the
initiative directory when its goals are complete or it is abandoned, after preserving lasting
knowledge in specs, ADRs and user docs. An empty task list alone does not prove completion.
Git retains the coordination history; do not keep completed roadmaps as architecture documentation.

Note identifiers are paths relative to this backlog, without `.md`, for example
`event-processing/mail-event-source-identity`. Use these identifiers in `blocked-by`, including
for dependencies within the same initiative. Discovery and validation include nested notes.

- File name: `<slug>.md` (kebab-case, describes the idea, no numbers).
- Content: frontmatter + a few sentences. Use `docs/agents/templates/backlog.md`.
- Adding a note never needs a plan; agents may add one whenever they notice something out of
  scope of the current change (and mention it in their report instead of fixing it).
- To act on a note: start Protocol plan (or lightweight) with it as input; the pull request that
  addresses it deletes the note. A note that will not be done is deleted with a one-line reason
  in the commit message.

## Triage

Every note says when it can be done, so the next topic (or a batch for Protocol parallel) is picked
without rereading all notes. `python3 scripts/backlog.py [ready|waiting|later]` prints the overview;
it is generated on demand, not committed. `scripts/check-docs.sh` validates the fields.

When a checkout adopts the rename, use `/backlog` in place of `/inbox` in Claude Code and
OpenCode, `$iw-backlog` in place of `$iw-inbox` in Codex, and `scripts/backlog.py` in place
of `scripts/inbox.py` to report triage. For an in-flight plan that cites the former collection,
verify that the note still exists at the same relative path in the backlog and update the
plan's `source` prefix. Keep the plan file and its recorded approval phase. If the note is
missing, check how it was resolved before continuing.

- `status`:
  - `ready` — nothing blocks it and the note says what to do and what has to be decided, so an
    agent can start Protocol plan or lightweight without first asking what the note means.
  - `waiting` — blocked by something outside the repository, named in `waiting-for` (a release,
    an environment running with real users). Recheck it when that happens, not on a schedule.
  - `later` — a roadmap idea, too vague or low value for now, or blocked by other notes. New
    notes start here unless they are clearly `ready`.
- `size`: `S` (one small pull request), `M` (one pull request, needs some decisions), `L` (several
  pull requests: split it in its plan).
- `blocked-by`: backlog-relative identifiers of notes that must be done first. A `ready` note is never blocked. The pull
  request that deletes a note removes its slug from the `blocked-by` of other notes and
  re-triages them. See the [documentation structure rules](../specs/build-and-release.md#behavior)
  for dependency cycles.
- While triaging, merge notes that describe the same change, and delete notes that will not be done.
