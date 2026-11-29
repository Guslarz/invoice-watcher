---
title: Review dao-event-processing-api with Ponytail
kind: tech-debt
area: events
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/dao/event-processing/api`](../../../../libs/dao/event-processing/api/build.gradle.kts).
Review persistence contracts and records for duplicate representation. Preserve transaction, outbox
and replay semantics used by callers.

Check the [applicable spec](../../specs/event-processing.md) and run `./gradlew :libs:dao-event-processing-api:check`.
