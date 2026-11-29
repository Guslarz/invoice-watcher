---
title: Review attachment-storage-api with Ponytail
kind: tech-debt
area: persistence
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/attachment-storage/api`](../../../../libs/attachment-storage/api/build.gradle.kts).
Review blob storage interfaces and records. Preserve immutable storage identity and error
contracts.

Check the [applicable spec](../../specs/mail-attachments.md) and run `./gradlew :libs:attachment-storage-api:check`.
