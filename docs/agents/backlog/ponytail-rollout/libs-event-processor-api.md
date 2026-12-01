---
title: Review event-processor-api with Ponytail
kind: tech-debt
area: events
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/event-processor/api`](../../../../libs/event-processor/api/build.gradle.kts).
Review event processing and replay records and interfaces for redundant layers. Preserve
idempotency, outcome and replay contracts.

Check the [applicable spec](../../specs/event-processing.md) and run `./gradlew :libs:event-processor-api:check`.
