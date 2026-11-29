---
title: Review dao-event-processing-jpa-impl with Ponytail
kind: tech-debt
area: persistence
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/dao/event-processing/jpa-impl`](../../../../libs/dao/event-processing/jpa-impl/build.gradle.kts).
Review JPA queries and mapping. Preserve keys, transaction boundaries and processing state
transitions.

Check the [applicable spec](../../specs/event-processing.md) and run `./gradlew :libs:dao-event-processing-jpa-impl:check`.
