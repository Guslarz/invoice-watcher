---
title: Review dao-mail-attachment-firestore-impl with Ponytail
kind: tech-debt
area: persistence
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/dao/mail-attachment/firestore-impl`](../../../../libs/dao/mail-attachment/firestore-impl/build.gradle.kts).
Review document and transaction handling. Preserve key compatibility and independent expiry.

Check the [applicable spec](../../specs/mail-attachments.md) and run `./gradlew :libs:dao-mail-attachment-firestore-impl:check`.
