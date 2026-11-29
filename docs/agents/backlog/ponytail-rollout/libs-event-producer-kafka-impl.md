---
title: Review event-producer-kafka-impl with Ponytail
kind: tech-debt
area: events
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/event-producer/kafka-impl`](../../../../libs/event-producer/kafka-impl/build.gradle.kts).
Review serialization and producer wiring. Preserve event payloads, keys, topic routing and publish
confirmation.

Check the [applicable spec](../../specs/event-publishing.md) and run `./gradlew :libs:event-producer-kafka-impl:check`.
