---
title: Review user-registration-frontend-app with Ponytail
kind: tech-debt
area: build
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`apps/user-registration-frontend-app`](../../../../apps/user-registration-frontend-app/build.gradle.kts).
Review the Angular application shell in `frontend/apps/user-registration` and its Gradle wrapper.
Preserve registration flows, accessibility and browser checks.

Check the [applicable spec](../../specs/user-registration.md) and run `./gradlew :apps:user-registration-frontend-app:check`.
