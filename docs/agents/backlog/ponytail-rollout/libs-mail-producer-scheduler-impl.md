---
title: Review mail-producer-scheduler-impl with Ponytail
kind: tech-debt
area: mail-scanning
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/mail-producer/scheduler/impl`](../../../../libs/mail-producer/scheduler/impl/build.gradle.kts).
Review scheduler wiring and task dispatch. Preserve immediate first execution, fixed-rate scheduling
and property validation.

Check the [applicable spec](../../specs/mail-scanning.md) and run `./gradlew :libs:mail-producer-scheduler-impl:check`.
