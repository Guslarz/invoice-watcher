---
title: Review dao-mail-attachment-api with Ponytail
kind: tech-debt
area: persistence
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/dao/mail-attachment/api`](../../../../libs/dao/mail-attachment/api/build.gradle.kts).
Review mail attachment DAO interfaces and records. Preserve content identity, lifecycle and replay
behavior for callers.

Check the [applicable spec](../../specs/mail-attachments.md) and run `./gradlew :libs:dao-mail-attachment-api:check`.
