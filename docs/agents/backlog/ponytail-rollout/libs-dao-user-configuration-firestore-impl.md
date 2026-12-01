---
title: Review dao-user-configuration-firestore-impl with Ponytail
kind: tech-debt
area: persistence
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/dao/user-configuration/firestore-impl`](../../../../libs/dao/user-configuration/firestore-impl/build.gradle.kts).
Review mapper and service duplication. Preserve existing document compatibility, ownership and
transaction boundaries.

Check the [applicable spec](../../specs/user-configuration.md) and run `./gradlew :libs:dao-user-configuration-firestore-impl:check`.
