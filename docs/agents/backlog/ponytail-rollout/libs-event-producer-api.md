---
title: Review event-producer-api with Ponytail
kind: tech-debt
area: events
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/event-producer/api`](../../../../libs/event-producer/api/build.gradle.kts).
Review publishing contracts and records for redundant layers. Preserve broker-independent callers
and event identity.

Check the [applicable spec](../../specs/event-publishing.md) and run `./gradlew :libs:event-producer-api:check`.
