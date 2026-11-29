---
title: Review mail-producer-task with Ponytail
kind: tech-debt
area: mail-scanning
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/mail-producer/task`](../../../../libs/mail-producer/task/build.gradle.kts).
Review the scan orchestration for duplicate flow. Preserve mailbox and folder order, the hand-off
boundary and progress after a failure.

Check the [applicable spec](../../specs/mail-scanning.md) and run `./gradlew :libs:mail-producer-task:check`.
