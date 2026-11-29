---
title: Review dao-user-configuration-api with Ponytail
kind: tech-debt
area: persistence
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/dao/user-configuration/api`](../../../../libs/dao/user-configuration/api/build.gradle.kts).
Review user, mailbox and folder storage interfaces and records. Preserve identity, ownership and
compatibility with both backends.

Check the [applicable spec](../../specs/user-configuration.md) and run `./gradlew :libs:dao-user-configuration-api:check`.
