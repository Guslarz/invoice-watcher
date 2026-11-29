---
title: Review dao-event-processing-firestore-impl with Ponytail
kind: tech-debt
area: persistence
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/dao/event-processing/firestore-impl`](../../../../libs/dao/event-processing/firestore-impl/build.gradle.kts).
Review Firestore query and mapping duplication. Preserve storage keys, atomic state changes,
recovery and outbox behavior.

Check the [applicable spec](../../specs/event-processing.md) and run `./gradlew :libs:dao-event-processing-firestore-impl:check`.
