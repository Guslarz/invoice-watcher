---
title: Review mail-attachment-api with Ponytail
kind: tech-debt
area: mail-scanning
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/mail-attachment/api`](../../../../libs/mail-attachment/api/build.gradle.kts).
Review attachment interfaces and records. Preserve the bounded capture and replay contracts.

Check the [applicable spec](../../specs/mail-attachments.md) and run `./gradlew :libs:mail-attachment-api:check`.
