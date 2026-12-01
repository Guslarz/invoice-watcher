---
title: Review mail-producer-app with Ponytail
kind: tech-debt
area: mail-scanning
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`apps/mail-producer-app`](../../../../apps/mail-producer-app/build.gradle.kts).
Review application wiring and reuse between startup paths. Preserve scan scheduling and event
hand-off.

Check the [applicable spec](../../specs/mail-scanning.md) and run `./gradlew :apps:mail-producer-app:check`.
