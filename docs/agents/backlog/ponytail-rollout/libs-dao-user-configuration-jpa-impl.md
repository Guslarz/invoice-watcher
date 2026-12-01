---
title: Review dao-user-configuration-jpa-impl with Ponytail
kind: tech-debt
area: persistence
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/dao/user-configuration/jpa-impl`](../../../../libs/dao/user-configuration/jpa-impl/build.gradle.kts).
Review mappings and service operations for local duplication. Preserve SQL compatibility, ownership
and transaction boundaries.

Check the [applicable spec](../../specs/user-configuration.md) and run `./gradlew :libs:dao-user-configuration-jpa-impl:check`.
