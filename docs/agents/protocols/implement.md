# Protocol implement

Input: an approved root `PLAN.md`. Existing plans under `docs/agents/projects/<slug>.md`
or `docs/agents/plans/<slug>.md` remain valid inputs; use their actual recorded path.
Output: a pull request to `master` containing spec, code, tests and docs — and no plan file.

## Steps

1. Make sure you are on the plan's branch (never on `master`). If missing, create it from an
   up-to-date `master`.
   A registered worker reuses its assigned worktree and sets `implementing` using
   `python3 scripts/worker.py update <name> --phase implementing` only after plan approval here.
   For a developer-owned worker include its recorded `--owner` on lifecycle updates.
   A replacement instead reads the exact approved packet, resolved decisions/constraints,
   relevant specs/ADRs, investigation evidence, verification requirements and relevant code.
   It states understanding and reconciles discrepancies before running handoff-accept for its
   bound session; only that explicit developer-authorized transfer is an exception to local
   plan approval. Read Protocol parallel's handoff procedure. Dispatch/resume never transfers
   approval. Commit approval must occur separately in this implementation conversation.
2. **Spec first.** Apply the plan's spec changes to `docs/agents/specs/`. Set
   `status: implemented` only at the end, when tests pass.
3. **Code and tests.** Every changed clause gets at least one test that names it, e.g.
   `@DisplayName("MAIL-004: skips folders that do not exist")`.
4. **Docs.** For impact `BEHAVIOR` / `OPERATIONS` update the listed `system/` / `setup/` /
   `results/` pages that describe the changed behavior — in prose for users, without quoting or
   linking specs and ADRs. Add the ADR if planned.
5. **Verify.** Run `scripts/verify.sh`. Fix failures; do not weaken checks.
6. **Delete the plan at its actual path** and the source backlog note, if any, before commit
   review. Git history retains a source note only if it was committed; it does not retain an
   uncommitted plan. Specs preserve lasting behavior; ADRs preserve lasting decisions.
7. Stop and ask the developer to review the working tree (summarize `git status` / diff stat).
   Write `.gitmessage` and set `awaiting-commit-review` for a registered worker.
   Only after approval: commit, push the branch and open a pull request to `master`
   (`gh pr create --base master`). Never merge it.
   After PR creation, set `awaiting-merge` with `--pr <PR-URL>`; prune reconciles the merge with
   `gh` without another worker turn. Set `blocked --detail <reason>` for an interruption, never
   `done` merely because a model turn ends. See Protocol parallel for the lifecycle contract.
8. Use the report below when pausing for commit review, after opening the PR, or when a blocker
   prevents further progress. A registered worker reports the phase recorded through the
   worker launcher. An unregistered session uses the label for the same workflow stage.

   - Use `awaiting-commit-review` when the working tree is ready for the developer's commit review.
   - Use `awaiting-merge` once the PR is open and include its URL.
   - Use `blocked` when an interruption prevents progress and state the reason with the status.

   ```
   STATUS: <awaiting-commit-review | awaiting-merge | blocked — reason>
   BRANCH / PR: <branch> / <url | none>
   SPEC TRACEABILITY:
     <CLAUSE-ID> -> <TestClass#method>
   DOCS UPDATED: <paths>
   VERIFY: <pass | fail + summary>
   DEVIATIONS FROM PLAN: <none | list>
   ```
