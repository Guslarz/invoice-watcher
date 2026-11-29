---
title: Review event-processor-kafka-impl with Ponytail
kind: tech-debt
area: events
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/event-processor/kafka-impl`](../../../../libs/event-processor/kafka-impl/build.gradle.kts).
Review consumer lifecycle and event adaptation. Preserve topic selection, offsets, retry behavior
and lifecycle shutdown.

Check the [applicable spec](../../specs/event-processing.md) and run `./gradlew :libs:event-processor-kafka-impl:check`.
