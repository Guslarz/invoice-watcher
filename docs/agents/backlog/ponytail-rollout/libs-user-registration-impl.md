---
title: Review user-registration-impl with Ponytail
kind: tech-debt
area: persistence
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/user-registration/impl`](../../../../libs/user-registration/impl/build.gradle.kts).
Review registration request and mapping code for duplication. Preserve ownership checks, validation,
consent handling and session behavior.

Check the [applicable spec](../../specs/user-registration.md) and run `./gradlew :libs:user-registration-impl:check`.
