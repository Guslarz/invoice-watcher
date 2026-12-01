---
title: Review mail-producer-scheduler-api with Ponytail
kind: tech-debt
area: mail-scanning
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/mail-producer/scheduler/api`](../../../../libs/mail-producer/scheduler/api/build.gradle.kts).
Review the scheduling interface and its callers for unnecessary indirection. Preserve the task
contract.

Check the [applicable spec](../../specs/mail-scanning.md) and run `./gradlew :libs:mail-producer-scheduler-api:check`.
