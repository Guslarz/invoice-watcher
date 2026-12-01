---
title: Review dao-mail-attachment-jpa-impl with Ponytail
kind: tech-debt
area: persistence
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/dao/mail-attachment/jpa-impl`](../../../../libs/dao/mail-attachment/jpa-impl/build.gradle.kts).
Review entity mapping and repository operations. Preserve keys, schema compatibility and lifecycle
behavior.

Check the [applicable spec](../../specs/mail-attachments.md) and run `./gradlew :libs:dao-mail-attachment-jpa-impl:check`.
