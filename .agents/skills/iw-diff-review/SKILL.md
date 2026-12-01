---
name: iw-diff-review
description: "Review changes or files for regressions and missing coverage"
---

<!-- Generated from .claude/commands/diff-review.md; do not edit by hand. -->

Resolve repository paths from the worktree root. Read `AGENTS.md` before following the workflow.

Inputs: `uncommitted | staged | git range | files (optional)`. Use the inputs supplied with `$iw-diff-review`; ask for missing required inputs before dependent work.

Review the supplied target. With no target, review the current staged, unstaged and untracked
changes. Ask for a target if the working tree is clean.

Read the relevant specs, callers and tests. Check for incorrect behavior, broken contracts,
failure handling, security issues, and missing tests for changed behavior. Consider performance
and accessibility where the change affects them.

Report actionable findings in severity order. Give each finding a file and line, the scenario
that triggers it, and the impact. If there are no findings, say so. Identify any important checks
you could not verify. Keep the review read-only.

the inputs supplied alongside this skill invocation
