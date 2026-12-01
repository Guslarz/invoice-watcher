---
title: Review user-registration-api with Ponytail
kind: tech-debt
area: persistence
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/user-registration/api`](../../../../libs/user-registration/api/build.gradle.kts).
Review registration records and origin configuration. Preserve caller-facing data contracts and
validation.

Check the [applicable spec](../../specs/user-registration.md) and run `./gradlew :libs:user-registration-api:check`.
