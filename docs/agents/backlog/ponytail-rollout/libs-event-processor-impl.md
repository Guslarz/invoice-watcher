---
title: Review event-processor-impl with Ponytail
kind: tech-debt
area: events
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/event-processor/impl`](../../../../libs/event-processor/impl/build.gradle.kts).
Review shared processing, replay and outbox orchestration. Preserve persistence ordering and
recovery after retries or partial failures.

Check the [applicable spec](../../specs/event-processing.md) and run `./gradlew :libs:event-processor-impl:check`.
