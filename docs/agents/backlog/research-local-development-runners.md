---
title: Evaluate open-source local development runners
kind: idea
area: build
added: 2026-12-01
status: later
size: M
blocked-by: []
---

Compare open-source tools that could replace the IntelliJ run configurations in [`.run/`](../../../.run/)
with a command-line workflow. Inventory the current entry points and compare how candidates handle
startup, readiness, shutdown, logs and attaching an IDE debugger.

Check how each candidate layers per-worktree overrides over shared defaults without editing tracked
files. Use two worktrees running the same local stack side by side as the evaluation scenario. Check
that each can override the frontend, backend, Kafka and H2 ports and the URLs that refer to them,
and that container names and local data stay isolated where applicable. Record the trade-offs and
recommend a tool if it meets those needs.
