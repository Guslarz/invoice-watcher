---
title: Review user-registration-backend-app with Ponytail
kind: tech-debt
area: build
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`apps/user-registration-backend-app`](../../../../apps/user-registration-backend-app/build.gradle.kts).
Review application assembly and duplicate configuration. Preserve sign-in, session and owner-scoped
registration wiring.

Check the [applicable spec](../../specs/user-registration.md) and run `./gradlew :apps:user-registration-backend-app:check`.
