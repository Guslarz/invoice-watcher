---
title: Review oauth-google-api with Ponytail
kind: tech-debt
area: secrets
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/oauth/google/api`](../../../../libs/oauth/google/api/build.gradle.kts).
Review OAuth grant and settings contracts for duplication. Preserve validation, compatibility
between registration and scanner callers, and secret handling.

Check the [applicable spec](../../specs/user-registration.md) and run `./gradlew :libs:oauth-google-api:check`.
